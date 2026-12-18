import { useEffect, useRef, useState } from 'react'
import { Client } from '@stomp/stompjs'
import { useQueryClient } from '@tanstack/react-query'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'
import { useAuthStore } from '@/features/auth/authStore'
import type { NotificationItem } from '@/types/api'

export type RealtimeConnectionState =
  'disconnected' | 'connecting' | 'connected' | 'polling-fallback'

function resolveWsBrokerUrl(): string {
  const explicit = import.meta.env.VITE_WS_URL as string | undefined
  if (explicit) return explicit
  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
  return `${protocol}//${window.location.host}/ws`
}

/**
 * Connects over authenticated STOMP WebSocket using Authorization Bearer connectHeaders
 * (never exposing JWTs in URLs), synchronizes missed events on reconnect, deduplicates
 * incoming deliveries, and falls back gracefully to TanStack Query polling when disconnected.
 */
export function useRealtimeNotifications(): RealtimeConnectionState {
  const accessToken = useAuthStore((s) => s.accessToken)
  const userId = useAuthStore((s) => s.user?.id)
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const [status, setStatus] = useState<RealtimeConnectionState>('disconnected')
  const seenIdsRef = useRef<Set<string>>(new Set())

  useEffect(() => {
    if (!accessToken || !userId || typeof WebSocket === 'undefined') {
      setStatus('disconnected')
      return
    }

    let active = true
    setStatus('connecting')

    const client = new Client({
      brokerURL: resolveWsBrokerUrl(),
      connectHeaders: {
        Authorization: `Bearer ${accessToken}`,
      },
      reconnectDelay: 5000,
      heartbeatIncoming: 15000,
      heartbeatOutgoing: 15000,
      debug: () => {
        // Silence STOMP protocol logs so tokens/frames never hit console
      },
      onConnect: () => {
        if (!active) return
        setStatus('connected')

        // Resynchronize unread count & inbox queries after connect/reconnect
        void queryClient.invalidateQueries({ queryKey: ['notifications'] })

        client.subscribe('/user/queue/notifications', (frame) => {
          if (!frame.body) return
          try {
            const item = JSON.parse(frame.body) as NotificationItem
            if (!item?.id || seenIdsRef.current.has(item.id)) {
              return
            }
            seenIdsRef.current.add(item.id)
            if (seenIdsRef.current.size > 200) {
              const first = seenIdsRef.current.values().next().value
              if (first) seenIdsRef.current.delete(first)
            }

            queryClient.setQueryData<number>(['notifications', 'unread-count'], (prev) =>
              typeof prev === 'number' ? prev + 1 : 1,
            )
            void queryClient.invalidateQueries({ queryKey: ['notifications', 'list'] })

            toast.info(item.title, {
              description: item.message,
              action: item.actionUrl
                ? {
                    label: 'View',
                    onClick: () => navigate(item.actionUrl!),
                  }
                : undefined,
            })
          } catch {
            // Ignore malformed payload
          }
        })
      },
      onWebSocketClose: () => {
        if (!active) return
        setStatus('polling-fallback')
      },
      onStompError: () => {
        if (!active) return
        setStatus('polling-fallback')
      },
    })

    client.activate()

    return () => {
      active = false
      setStatus('disconnected')
      void client.deactivate()
    }
  }, [accessToken, userId, queryClient, navigate])

  return status
}
