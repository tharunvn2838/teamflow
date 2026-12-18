import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Bell, Check, CheckCheck, ChevronLeft, ChevronRight, Trash2 } from 'lucide-react'
import { formatDistanceToNow } from 'date-fns'
import { toast } from 'sonner'
import {
  deleteNotificationApi,
  listNotificationsApi,
  markAllNotificationsReadApi,
  markNotificationReadApi,
} from '@/lib/api/collaboration'
import { extractApiErrorMessage } from '@/lib/api/client'
import { NotificationIcon } from '@/features/notifications/NotificationBell'
import { PageHeader } from '@/components/shared/PageHeader'
import { EmptyState } from '@/components/shared/EmptyState'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Select } from '@/components/ui/select'
import { Skeleton } from '@/components/ui/skeleton'
import type { NotificationType } from '@/types/api'

const TYPE_OPTIONS: Array<{ value: NotificationType | ''; label: string }> = [
  { value: '', label: 'All Types' },
  { value: 'USER_MENTIONED', label: 'Mentions' },
  { value: 'TASK_ASSIGNED', label: 'Task Assigned' },
  { value: 'TASK_REASSIGNED', label: 'Task Reassigned' },
  { value: 'TASK_COMMENTED', label: 'Comments' },
  { value: 'COMMENT_REPLY', label: 'Replies' },
  { value: 'TASK_STATUS_CHANGED', label: 'Status Changes' },
  { value: 'TASK_PRIORITY_CHANGED', label: 'Priority Changes' },
  { value: 'TASK_DUE_DATE_CHANGED', label: 'Due Date Changes' },
  { value: 'DEADLINE_UPCOMING', label: 'Upcoming Deadlines' },
  { value: 'DEADLINE_OVERDUE', label: 'Overdue Reminders' },
  { value: 'WORKSPACE_INVITATION', label: 'Workspace Invitations' },
  { value: 'WORKSPACE_ROLE_CHANGED', label: 'Role Changes' },
]

export function NotificationsPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [unreadOnly, setUnreadOnly] = useState(false)
  const [typeFilter, setTypeFilter] = useState<NotificationType | ''>('')
  const [page, setPage] = useState(0)

  const listQuery = useQuery({
    queryKey: ['notifications', 'list', unreadOnly, typeFilter, page],
    queryFn: () =>
      listNotificationsApi({
        unreadOnly,
        type: typeFilter,
        page,
        size: 20,
      }),
  })

  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: ['notifications'] })
  }

  const markReadMutation = useMutation({
    mutationFn: markNotificationReadApi,
    onSuccess: refresh,
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const markAllMutation = useMutation({
    mutationFn: markAllNotificationsReadApi,
    onSuccess: (count) => {
      toast.success(count > 0 ? `Marked ${count} notifications as read` : 'All caught up')
      refresh()
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const deleteMutation = useMutation({
    mutationFn: deleteNotificationApi,
    onSuccess: () => {
      toast.success('Notification dismissed')
      refresh()
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const pageData = listQuery.data

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      <PageHeader
        title="Notifications"
        description="Real-time alerts for mentions, assignments, replies, role updates, and due dates."
        actions={
          <Button
            variant="outline"
            size="sm"
            disabled={markAllMutation.isPending}
            onClick={() => markAllMutation.mutate()}
          >
            <CheckCheck className="h-4 w-4" />
            Mark all read
          </Button>
        }
      />

      <div className="flex flex-wrap items-center justify-between gap-3">
        <div
          role="tablist"
          aria-label="Notification read status filter"
          className="inline-flex rounded-lg border bg-muted/40 p-1"
        >
          <button
            type="button"
            role="tab"
            aria-selected={!unreadOnly}
            onClick={() => {
              setUnreadOnly(false)
              setPage(0)
            }}
            className={`rounded-md px-3 py-1 text-xs font-medium ${
              !unreadOnly
                ? 'bg-background text-foreground shadow-sm'
                : 'text-muted-foreground hover:text-foreground'
            }`}
          >
            All
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={unreadOnly}
            onClick={() => {
              setUnreadOnly(true)
              setPage(0)
            }}
            className={`rounded-md px-3 py-1 text-xs font-medium ${
              unreadOnly
                ? 'bg-background text-foreground shadow-sm'
                : 'text-muted-foreground hover:text-foreground'
            }`}
          >
            Unread Only
          </button>
        </div>

        <Select
          aria-label="Filter notifications by type"
          value={typeFilter}
          onChange={(e) => {
            setTypeFilter(e.target.value as NotificationType | '')
            setPage(0)
          }}
          className="h-9 w-52 text-xs"
        >
          {TYPE_OPTIONS.map((opt) => (
            <option key={opt.value} value={opt.value}>
              {opt.label}
            </option>
          ))}
        </Select>
      </div>

      <Card>
        <CardContent className="pt-6">
          {listQuery.isLoading ? (
            <div className="space-y-3">
              <Skeleton className="h-16 w-full rounded-lg" />
              <Skeleton className="h-16 w-full rounded-lg" />
              <Skeleton className="h-16 w-full rounded-lg" />
            </div>
          ) : !pageData || pageData.items.length === 0 ? (
            <EmptyState
              icon={Bell}
              title={unreadOnly ? 'No unread notifications' : 'No notifications yet'}
              description="When teammates mention you, reply to comments, or assign tasks, alerts appear here instantly."
            />
          ) : (
            <div className="divide-y rounded-lg border">
              {pageData.items.map((n) => (
                <div
                  key={n.id}
                  className={`flex flex-wrap items-start justify-between gap-3 p-4 transition-colors ${
                    !n.read ? 'bg-primary/5' : ''
                  }`}
                >
                  <div className="flex min-w-0 flex-1 items-start gap-3">
                    <div className="mt-1 flex h-8 w-8 shrink-0 items-center justify-center rounded-full border bg-card">
                      <NotificationIcon type={n.type} />
                    </div>
                    <div className="min-w-0 flex-1 space-y-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <button
                          type="button"
                          onClick={() => {
                            if (!n.read) markReadMutation.mutate(n.id)
                            if (n.actionUrl) navigate(n.actionUrl)
                          }}
                          className={`text-left text-sm hover:text-primary hover:underline ${
                            !n.read ? 'font-semibold' : 'font-medium'
                          }`}
                        >
                          {n.title}
                        </button>
                        {!n.read && <Badge variant="default">Unread</Badge>}
                        {n.workspaceName && (
                          <Badge variant="outline" className="text-[10px]">
                            {n.workspaceName}
                          </Badge>
                        )}
                      </div>
                      <p className="text-xs text-muted-foreground">{n.message}</p>
                      <p
                        className="text-[11px] text-muted-foreground"
                        title={new Date(n.createdAt).toLocaleString()}
                      >
                        {formatDistanceToNow(new Date(n.createdAt), { addSuffix: true })}
                      </p>
                    </div>
                  </div>

                  <div className="flex items-center gap-1">
                    {!n.read && (
                      <Button
                        size="sm"
                        variant="ghost"
                        onClick={() => markReadMutation.mutate(n.id)}
                        aria-label={`Mark ${n.title} read`}
                      >
                        <Check className="h-4 w-4" />
                        Read
                      </Button>
                    )}
                    <Button
                      size="icon"
                      variant="ghost"
                      className="h-8 w-8 text-muted-foreground hover:text-destructive"
                      onClick={() => deleteMutation.mutate(n.id)}
                      aria-label={`Dismiss ${n.title}`}
                    >
                      <Trash2 className="h-4 w-4" />
                    </Button>
                  </div>
                </div>
              ))}
            </div>
          )}

          {pageData && pageData.totalPages > 1 && (
            <div className="mt-4 flex items-center justify-between text-xs text-muted-foreground">
              <span>
                Page {pageData.page + 1} of {pageData.totalPages} ({pageData.totalElements} items)
              </span>
              <div className="flex items-center gap-2">
                <Button
                  size="sm"
                  variant="outline"
                  disabled={pageData.first}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                >
                  <ChevronLeft className="h-4 w-4" />
                  Previous
                </Button>
                <Button
                  size="sm"
                  variant="outline"
                  disabled={pageData.last}
                  onClick={() => setPage((p) => p + 1)}
                >
                  Next
                  <ChevronRight className="h-4 w-4" />
                </Button>
              </div>
            </div>
          )}
        </CardContent>
      </Card>
    </div>
  )
}
