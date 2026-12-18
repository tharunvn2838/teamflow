import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Activity, ChevronLeft, ChevronRight } from 'lucide-react'
import { formatDistanceToNow } from 'date-fns'
import {
  listProjectActivityApi,
  listTaskActivityApi,
  listWorkspaceActivityApi,
} from '@/lib/api/collaboration'
import { UserAvatar } from '@/components/shared/UserAvatar'
import { EmptyState } from '@/components/shared/EmptyState'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Select } from '@/components/ui/select'
import { Skeleton } from '@/components/ui/skeleton'

interface ActivityTimelineProps {
  scope: 'workspace' | 'project' | 'task'
  resourceId: string
  showFilter?: boolean
}

const ACTION_FILTER_OPTIONS = [
  { value: '', label: 'All Events' },
  { value: 'TASK_CREATED', label: 'Task Created' },
  { value: 'TASK_ASSIGNED', label: 'Task Assignment' },
  { value: 'TASK_STATUS_CHANGED', label: 'Status Changes' },
  { value: 'TASK_PRIORITY_CHANGED', label: 'Priority Changes' },
  { value: 'TASK_DUE_DATE_CHANGED', label: 'Due Date Changes' },
  { value: 'COMMENT_ADDED', label: 'Comments' },
  { value: 'COMMENT_REPLIED', label: 'Replies' },
  { value: 'SUBTASK_COMPLETED', label: 'Subtasks Completed' },
  { value: 'PROJECT_CREATED', label: 'Project Created' },
  { value: 'MILESTONE_CREATED', label: 'Milestones' },
  { value: 'MEMBER_ROLE_CHANGED', label: 'Role Changes' },
]

export function ActivityTimeline({ scope, resourceId, showFilter = true }: ActivityTimelineProps) {
  const [actionType, setActionType] = useState('')
  const [page, setPage] = useState(0)

  const query = useQuery({
    queryKey: ['activity', scope, resourceId, actionType, page],
    queryFn: () => {
      if (scope === 'task') {
        return listTaskActivityApi(resourceId, { actionType, page, size: 15 })
      }
      if (scope === 'project') {
        return listProjectActivityApi(resourceId, { actionType, page, size: 15 })
      }
      return listWorkspaceActivityApi(resourceId, { actionType, page, size: 20 })
    },
    enabled: Boolean(resourceId),
  })

  const pageData = query.data

  return (
    <div className="space-y-4">
      {showFilter && (
        <div className="flex flex-wrap items-center justify-between gap-2">
          <span className="text-xs text-muted-foreground">
            {pageData ? `${pageData.totalElements} recorded events` : 'Activity stream'}
          </span>
          <Select
            aria-label="Filter activity by event type"
            value={actionType}
            onChange={(e) => {
              setActionType(e.target.value)
              setPage(0)
            }}
            className="h-8 w-48 text-xs"
          >
            {ACTION_FILTER_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </Select>
        </div>
      )}

      {query.isLoading ? (
        <div className="space-y-2">
          <Skeleton className="h-12 w-full rounded-lg" />
          <Skeleton className="h-12 w-full rounded-lg" />
          <Skeleton className="h-12 w-full rounded-lg" />
        </div>
      ) : query.isError ? (
        <p className="rounded-md border border-destructive/30 bg-destructive/5 p-3 text-xs text-destructive">
          Unable to load activity timeline.
        </p>
      ) : !pageData || pageData.items.length === 0 ? (
        <EmptyState
          icon={Activity}
          title="No activity recorded yet"
          description="Changes to tasks, comments, milestones, and memberships appear here chronologically."
        />
      ) : (
        <>
          <ol className="divide-y rounded-lg border bg-card">
            {pageData.items.map((item) => (
              <li key={item.id} className="flex items-start gap-3 px-3.5 py-2.5 text-xs">
                <UserAvatar
                  name={item.actorName}
                  avatarUrl={item.actorAvatarUrl}
                  size="xs"
                  className="mt-0.5"
                />
                <div className="min-w-0 flex-1 space-y-0.5">
                  <p className="text-sm text-foreground">{item.description}</p>
                  <div className="flex flex-wrap items-center gap-2 text-[11px] text-muted-foreground">
                    <Badge variant="outline" className="px-1.5 py-0 font-mono text-[10px]">
                      {item.actionType}
                    </Badge>
                    <span title={new Date(item.createdAt).toLocaleString()}>
                      {formatDistanceToNow(new Date(item.createdAt), { addSuffix: true })}
                    </span>
                    <span>· {new Date(item.createdAt).toLocaleString()}</span>
                  </div>
                </div>
              </li>
            ))}
          </ol>

          {pageData.totalPages > 1 && (
            <div className="flex items-center justify-between text-xs text-muted-foreground">
              <span>
                Page {pageData.page + 1} of {pageData.totalPages}
              </span>
              <div className="flex items-center gap-1.5">
                <Button
                  size="sm"
                  variant="outline"
                  disabled={pageData.first}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                >
                  <ChevronLeft className="h-3.5 w-3.5" />
                  Prev
                </Button>
                <Button
                  size="sm"
                  variant="outline"
                  disabled={pageData.last}
                  onClick={() => setPage((p) => p + 1)}
                >
                  Next
                  <ChevronRight className="h-3.5 w-3.5" />
                </Button>
              </div>
            </div>
          )}
        </>
      )}
    </div>
  )
}
