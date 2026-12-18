import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  AtSign,
  Bell,
  Check,
  CheckCheck,
  Clock,
  MessageSquare,
  ShieldAlert,
  UserCheck,
} from 'lucide-react'
import { formatDistanceToNow } from 'date-fns'
import {
  getUnreadNotificationCountApi,
  listNotificationsApi,
  markAllNotificationsReadApi,
  markNotificationReadApi,
} from '@/lib/api/collaboration'
import type { RealtimeConnectionState } from '@/hooks/useRealtimeNotifications'
import type { NotificationItem, NotificationType } from '@/types/api'
import { Button } from '@/components/ui/button'

interface NotificationBellProps {
  connectionState: RealtimeConnectionState
}

export function NotificationIcon({ type }: { type: NotificationType }) {
  switch (type) {
    case 'USER_MENTIONED':
      return <AtSign className="h-3.5 w-3.5 text-primary" />
    case 'TASK_COMMENTED':
    case 'COMMENT_REPLY':
      return <MessageSquare className="h-3.5 w-3.5 text-blue-500" />
    case 'TASK_ASSIGNED':
    case 'TASK_REASSIGNED':
      return <UserCheck className="h-3.5 w-3.5 text-emerald-600" />
    case 'DEADLINE_UPCOMING':
    case 'DEADLINE_OVERDUE':
      return <Clock className="h-3.5 w-3.5 text-amber-500" />
    case 'WORKSPACE_ROLE_CHANGED':
    case 'WORKSPACE_INVITATION':
      return <ShieldAlert className="h-3.5 w-3.5 text-violet-500" />
    default:
      return <Bell className="h-3.5 w-3.5 text-muted-foreground" />
  }
}

export function NotificationBell({ connectionState }: NotificationBellProps) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [open, setOpen] = useState(false)
  const containerRef = useRef<HTMLDivElement | null>(null)

  const unreadCountQuery = useQuery({
    queryKey: ['notifications', 'unread-count'],
    queryFn: getUnreadNotificationCountApi,
    // Fallback polling only when WebSocket STOMP is not actively connected
    refetchInterval: connectionState === 'connected' ? false : 30_000,
  })

  const previewQuery = useQuery({
    queryKey: ['notifications', 'list', 'preview'],
    queryFn: () => listNotificationsApi({ page: 0, size: 6 }),
    enabled: open,
  })

  const markReadMutation = useMutation({
    mutationFn: markNotificationReadApi,
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['notifications'] })
    },
  })

  const markAllMutation = useMutation({
    mutationFn: markAllNotificationsReadApi,
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['notifications'] })
    },
  })

  useEffect(() => {
    const onOutside = (e: MouseEvent) => {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) {
        setOpen(false)
      }
    }
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setOpen(false)
    }
    document.addEventListener('mousedown', onOutside)
    window.addEventListener('keydown', onKey)
    return () => {
      document.removeEventListener('mousedown', onOutside)
      window.removeEventListener('keydown', onKey)
    }
  }, [])

  const unreadCount = unreadCountQuery.data ?? 0
  const items = previewQuery.data?.items || []

  const handleOpenItem = (item: NotificationItem) => {
    if (!item.read) {
      markReadMutation.mutate(item.id)
    }
    setOpen(false)
    if (item.actionUrl) {
      navigate(item.actionUrl)
    } else {
      navigate('/notifications')
    }
  }

  return (
    <div className="relative" ref={containerRef}>
      <Button
        type="button"
        variant="ghost"
        size="icon"
        onClick={() => setOpen((v) => !v)}
        aria-label={`Notifications (${unreadCount} unread)`}
        aria-expanded={open}
        aria-haspopup="menu"
        className="relative"
        title={
          connectionState === 'connected'
            ? 'Live notifications connected'
            : 'Notifications (sync polling active)'
        }
      >
        <Bell className="h-4 w-4" />
        {unreadCount > 0 && (
          <span className="absolute -right-0.5 -top-0.5 flex h-4 min-w-[1rem] items-center justify-center rounded-full bg-primary px-1 text-[10px] font-bold text-primary-foreground">
            {unreadCount > 99 ? '99+' : unreadCount}
          </span>
        )}
      </Button>

      {open && (
        <div
          role="menu"
          aria-label="Notification center preview"
          className="absolute right-0 mt-1.5 w-80 rounded-xl border bg-card p-2 text-card-foreground shadow-xl sm:w-96"
        >
          <div className="flex items-center justify-between border-b px-2 py-2">
            <div className="flex items-center gap-2">
              <span className="text-xs font-semibold">Notifications</span>
              <span
                className={`h-2 w-2 rounded-full ${
                  connectionState === 'connected' ? 'bg-emerald-500' : 'bg-amber-400'
                }`}
                title={`Realtime: ${connectionState}`}
              />
            </div>
            {unreadCount > 0 && (
              <button
                type="button"
                onClick={() => markAllMutation.mutate()}
                disabled={markAllMutation.isPending}
                className="inline-flex items-center gap-1 text-[11px] font-medium text-primary hover:underline"
              >
                <CheckCheck className="h-3.5 w-3.5" />
                Mark all read
              </button>
            )}
          </div>

          <div className="max-h-80 divide-y overflow-y-auto py-1">
            {previewQuery.isLoading ? (
              <p className="py-6 text-center text-xs text-muted-foreground">
                Loading notifications...
              </p>
            ) : items.length === 0 ? (
              <p className="py-8 text-center text-xs text-muted-foreground">
                You are all caught up.
              </p>
            ) : (
              items.map((n) => (
                <div
                  key={n.id}
                  className={`flex items-start gap-2.5 px-2.5 py-2 transition-colors hover:bg-muted/60 ${
                    !n.read ? 'bg-primary/5' : ''
                  }`}
                >
                  <div className="mt-0.5 shrink-0">
                    <NotificationIcon type={n.type} />
                  </div>
                  <button
                    type="button"
                    onClick={() => handleOpenItem(n)}
                    className="min-w-0 flex-1 text-left"
                  >
                    <p className={`truncate text-xs ${!n.read ? 'font-semibold' : 'font-medium'}`}>
                      {n.title}
                    </p>
                    <p className="line-clamp-2 text-[11px] text-muted-foreground">{n.message}</p>
                    <p className="mt-0.5 text-[10px] text-muted-foreground">
                      {formatDistanceToNow(new Date(n.createdAt), { addSuffix: true })}
                    </p>
                  </button>
                  {!n.read && (
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation()
                        markReadMutation.mutate(n.id)
                      }}
                      aria-label={`Mark notification read: ${n.title}`}
                      className="rounded p-1 text-muted-foreground hover:bg-muted hover:text-foreground"
                    >
                      <Check className="h-3 w-3" />
                    </button>
                  )}
                </div>
              ))
            )}
          </div>

          <div className="border-t pt-1.5 text-center">
            <Link
              to="/notifications"
              onClick={() => setOpen(false)}
              className="block rounded-md py-1.5 text-xs font-medium text-primary hover:bg-muted"
            >
              View all notifications
            </Link>
          </div>
        </div>
      )}
    </div>
  )
}
