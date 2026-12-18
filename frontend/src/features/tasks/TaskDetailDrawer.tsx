import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  Activity as ActivityIcon,
  ArrowDown,
  ArrowUp,
  Bell,
  BellOff,
  Calendar,
  Check,
  CheckSquare,
  Clock,
  ExternalLink,
  MessageSquare,
  Plus,
  Trash2,
  Users,
  X,
} from 'lucide-react'
import { toast } from 'sonner'
import {
  attachLabelApi,
  createSubtaskApi,
  deleteSubtaskApi,
  deleteTaskApi,
  detachLabelApi,
  getTaskApi,
  listSubtasksApi,
  listWorkspaceLabelsApi,
  reorderSubtasksApi,
  updateSubtaskApi,
  updateTaskApi,
  updateTaskAssigneeApi,
  updateTaskStatusApi,
} from '@/lib/api/tasks'
import { followTaskApi, listWatchersApi, unfollowTaskApi } from '@/lib/api/collaboration'
import { getWorkspaceApi, listMembersApi } from '@/lib/api/workspaces'
import { useAuthStore } from '@/features/auth/authStore'
import { extractApiErrorMessage } from '@/lib/api/client'
import type { TaskPriority, TaskStatus } from '@/types/api'
import { PriorityBadge, TaskStatusBadge } from '@/features/tasks/TaskBadges'
import { CommentThreadPanel } from '@/features/comments/CommentThreadPanel'
import { ActivityTimeline } from '@/features/activity/ActivityTimeline'
import { ConfirmDialog } from '@/components/shared/ConfirmDialog'
import { UserAvatar } from '@/components/shared/UserAvatar'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Select } from '@/components/ui/select'
import { Skeleton } from '@/components/ui/skeleton'
import { Textarea } from '@/components/ui/textarea'

interface TaskDetailDrawerProps {
  taskId: string | null
  onClose: () => void
  canWrite: boolean
}

export function TaskDetailDrawer({ taskId, onClose, canWrite }: TaskDetailDrawerProps) {
  const queryClient = useQueryClient()
  const currentUserId = useAuthStore((s) => s.user?.id)
  const [editingTitle, setEditingTitle] = useState(false)
  const [titleDraft, setTitleDraft] = useState('')
  const [editingDesc, setEditingDesc] = useState(false)
  const [descDraft, setDescDraft] = useState('')
  const [newSubtaskTitle, setNewSubtaskTitle] = useState('')
  const [confirmDeleteOpen, setConfirmDeleteOpen] = useState(false)
  const [collaborationTab, setCollaborationTab] = useState<'comments' | 'activity'>('comments')

  const taskQuery = useQuery({
    queryKey: ['tasks', 'detail', taskId],
    queryFn: () => getTaskApi(taskId!),
    enabled: Boolean(taskId),
  })

  const task = taskQuery.data

  const subtasksQuery = useQuery({
    queryKey: ['tasks', 'subtasks', taskId],
    queryFn: () => listSubtasksApi(taskId!),
    enabled: Boolean(taskId),
  })

  const watchersQuery = useQuery({
    queryKey: ['tasks', 'watchers', taskId],
    queryFn: () => listWatchersApi(taskId!),
    enabled: Boolean(taskId),
  })

  const workspaceQuery = useQuery({
    queryKey: ['workspaces', task?.workspaceId],
    queryFn: () => getWorkspaceApi(task!.workspaceId),
    enabled: Boolean(task?.workspaceId),
  })

  const membersQuery = useQuery({
    queryKey: ['workspaces', task?.workspaceId, 'members'],
    queryFn: () => listMembersApi(task!.workspaceId),
    enabled: Boolean(task?.workspaceId),
  })

  const labelsQuery = useQuery({
    queryKey: ['labels', task?.workspaceId],
    queryFn: () => listWorkspaceLabelsApi(task!.workspaceId),
    enabled: Boolean(task?.workspaceId),
  })

  useEffect(() => {
    if (task) {
      setTitleDraft(task.title)
      setDescDraft(task.description || '')
    }
    setEditingTitle(false)
    setEditingDesc(false)
  }, [task])

  useEffect(() => {
    if (!taskId) return
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !confirmDeleteOpen) {
        onClose()
      }
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [taskId, confirmDeleteOpen, onClose])

  const members = membersQuery.data || []
  const labels = labelsQuery.data || []
  const subtasks = subtasksQuery.data || []

  const refreshAll = () => {
    void queryClient.invalidateQueries({ queryKey: ['tasks'] })
    void queryClient.invalidateQueries({ queryKey: ['projects'] })
    void queryClient.invalidateQueries({ queryKey: ['dashboard'] })
  }

  const updateFullMutation = useMutation({
    mutationFn: (patch: {
      title?: string
      description?: string
      priority?: TaskPriority
      dueDate?: string | null
      estimatedMinutes?: number | null
    }) =>
      updateTaskApi(task!.id, {
        title: patch.title ?? task!.title,
        description:
          patch.description !== undefined ? patch.description : task!.description || undefined,
        status: task!.status,
        priority: patch.priority ?? task!.priority,
        assigneeId: task!.assigneeId,
        dueDate: patch.dueDate !== undefined ? patch.dueDate : task!.dueDate,
        estimatedMinutes:
          patch.estimatedMinutes !== undefined ? patch.estimatedMinutes : task!.estimatedMinutes,
        version: task!.version,
      }),
    onSuccess: (updated) => {
      queryClient.setQueryData(['tasks', 'detail', taskId], updated)
      refreshAll()
      setEditingTitle(false)
      setEditingDesc(false)
      toast.success('Task updated')
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const statusMutation = useMutation({
    mutationFn: (status: TaskStatus) => updateTaskStatusApi(taskId!, status),
    onSuccess: (updated) => {
      queryClient.setQueryData(['tasks', 'detail', taskId], updated)
      refreshAll()
      toast.success('Status updated')
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const assigneeMutation = useMutation({
    mutationFn: (assigneeId: string | null) => updateTaskAssigneeApi(taskId!, assigneeId),
    onSuccess: (updated) => {
      queryClient.setQueryData(['tasks', 'detail', taskId], updated)
      refreshAll()
      toast.success('Assignee updated')
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const toggleLabelMutation = useMutation({
    mutationFn: ({ labelId, attached }: { labelId: string; attached: boolean }) =>
      attached ? detachLabelApi(taskId!, labelId) : attachLabelApi(taskId!, labelId),
    onSuccess: (updated) => {
      queryClient.setQueryData(['tasks', 'detail', taskId], updated)
      refreshAll()
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const createSubtaskMutation = useMutation({
    mutationFn: (title: string) => createSubtaskApi(taskId!, title),
    onSuccess: () => {
      setNewSubtaskTitle('')
      void queryClient.invalidateQueries({ queryKey: ['tasks', 'subtasks', taskId] })
      refreshAll()
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const toggleSubtaskMutation = useMutation({
    mutationFn: ({ subtaskId, completed }: { subtaskId: string; completed: boolean }) =>
      updateSubtaskApi(taskId!, subtaskId, { completed }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['tasks', 'subtasks', taskId] })
      refreshAll()
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const reorderMutation = useMutation({
    mutationFn: (ids: string[]) => reorderSubtasksApi(taskId!, ids),
    onSuccess: (updated) => {
      queryClient.setQueryData(['tasks', 'subtasks', taskId], updated)
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const deleteSubtaskMutation = useMutation({
    mutationFn: (subtaskId: string) => deleteSubtaskApi(taskId!, subtaskId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['tasks', 'subtasks', taskId] })
      refreshAll()
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const deleteTaskMutation = useMutation({
    mutationFn: () => deleteTaskApi(taskId!),
    onSuccess: () => {
      toast.success('Task deleted')
      setConfirmDeleteOpen(false)
      refreshAll()
      onClose()
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const watchers = watchersQuery.data || []
  const isWatching = watchers.some((w) => w.userId === currentUserId)

  const toggleWatchMutation = useMutation({
    mutationFn: async () => {
      if (isWatching) {
        await unfollowTaskApi(taskId!)
      } else {
        await followTaskApi(taskId!)
      }
    },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['tasks', 'watchers', taskId] })
      toast.success(isWatching ? 'Unfollowed task' : 'Following task')
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  if (!taskId) return null

  const moveSubtask = (index: number, delta: -1 | 1) => {
    const target = index + delta
    if (target < 0 || target >= subtasks.length) return
    const copy = [...subtasks]
    const [moved] = copy.splice(index, 1)
    copy.splice(target, 0, moved)
    reorderMutation.mutate(copy.map((s) => s.id))
  }

  return (
    <div className="fixed inset-0 z-50 flex justify-end" role="dialog" aria-modal="true">
      <div
        className="fixed inset-0 bg-black/50 backdrop-blur-xs"
        onClick={onClose}
        aria-hidden="true"
      />
      <aside className="relative z-10 flex h-full w-full max-w-xl flex-col border-l bg-card shadow-2xl">
        <div className="flex items-center justify-between border-b px-5 py-3.5">
          <div className="flex items-center gap-2">
            {task ? (
              <>
                <Badge variant="outline" className="font-mono text-xs">
                  {task.taskKey}
                </Badge>
                <Link
                  to={`/projects/${task.projectId}`}
                  onClick={onClose}
                  className="text-xs text-muted-foreground hover:text-primary hover:underline"
                >
                  {task.projectName}
                </Link>
              </>
            ) : (
              <Skeleton className="h-5 w-28" />
            )}
          </div>
          <div className="flex items-center gap-1">
            {task && (
              <Button asChild variant="ghost" size="icon" title="Open standalone task URL">
                <Link to={`/tasks/${task.id}`} aria-label="Open task permalink">
                  <ExternalLink className="h-4 w-4" />
                </Link>
              </Button>
            )}
            <Button variant="ghost" size="icon" onClick={onClose} aria-label="Close task details">
              <X className="h-4 w-4" />
            </Button>
          </div>
        </div>

        <div className="flex-1 space-y-6 overflow-y-auto p-5">
          {taskQuery.isLoading || !task ? (
            <div className="space-y-4">
              <Skeleton className="h-7 w-3/4" />
              <Skeleton className="h-24 w-full" />
              <Skeleton className="h-10 w-full" />
            </div>
          ) : (
            <>
              {/* Title */}
              <div>
                <div className="mb-2 flex flex-wrap items-center gap-2">
                  <TaskStatusBadge status={task.status} />
                  <PriorityBadge priority={task.priority} />
                  {task.overdue && <Badge variant="destructive">Overdue</Badge>}
                </div>

                {editingTitle ? (
                  <form
                    onSubmit={(e) => {
                      e.preventDefault()
                      if (titleDraft.trim().length >= 2) {
                        updateFullMutation.mutate({ title: titleDraft.trim() })
                      }
                    }}
                    className="flex gap-2"
                  >
                    <Input
                      value={titleDraft}
                      onChange={(e) => setTitleDraft(e.target.value)}
                      autoFocus
                    />
                    <Button type="submit" size="sm" disabled={updateFullMutation.isPending}>
                      <Check className="h-4 w-4" />
                    </Button>
                    <Button
                      type="button"
                      size="sm"
                      variant="ghost"
                      onClick={() => {
                        setTitleDraft(task.title)
                        setEditingTitle(false)
                      }}
                    >
                      <X className="h-4 w-4" />
                    </Button>
                  </form>
                ) : (
                  <h2
                    onClick={() => canWrite && setEditingTitle(true)}
                    className={`text-xl font-semibold tracking-tight ${
                      canWrite ? 'cursor-pointer rounded px-1 -mx-1 hover:bg-muted/60' : ''
                    }`}
                    title={canWrite ? 'Click to edit title' : undefined}
                  >
                    {task.title}
                  </h2>
                )}
              </div>

              {/* Description */}
              <div className="space-y-1.5">
                <div className="flex items-center justify-between">
                  <Label>Description</Label>
                  {canWrite && !editingDesc && (
                    <button
                      type="button"
                      onClick={() => setEditingDesc(true)}
                      className="text-xs text-primary hover:underline"
                    >
                      Edit
                    </button>
                  )}
                </div>

                {editingDesc ? (
                  <div className="space-y-2">
                    <Textarea
                      value={descDraft}
                      onChange={(e) => setDescDraft(e.target.value)}
                      rows={4}
                    />
                    <div className="flex justify-end gap-2">
                      <Button
                        size="sm"
                        variant="outline"
                        onClick={() => {
                          setDescDraft(task.description || '')
                          setEditingDesc(false)
                        }}
                      >
                        Cancel
                      </Button>
                      <Button
                        size="sm"
                        disabled={updateFullMutation.isPending}
                        onClick={() => updateFullMutation.mutate({ description: descDraft })}
                      >
                        Save Description
                      </Button>
                    </div>
                  </div>
                ) : (
                  <div
                    onClick={() => canWrite && setEditingDesc(true)}
                    className={`min-h-[60px] rounded-lg border bg-muted/30 p-3 text-sm whitespace-pre-wrap ${
                      canWrite ? 'cursor-pointer hover:bg-muted/50' : ''
                    }`}
                  >
                    {task.description || (
                      <span className="text-muted-foreground">
                        {canWrite ? 'Click to add task description...' : 'No description provided.'}
                      </span>
                    )}
                  </div>
                )}
              </div>

              {/* Properties Grid */}
              <div className="grid gap-3 sm:grid-cols-2">
                <div className="space-y-1">
                  <Label htmlFor="drawer-status">Status</Label>
                  <Select
                    id="drawer-status"
                    value={task.status}
                    disabled={!canWrite || statusMutation.isPending}
                    onChange={(e) => statusMutation.mutate(e.target.value as TaskStatus)}
                  >
                    <option value="TODO">To Do</option>
                    <option value="IN_PROGRESS">In Progress</option>
                    <option value="IN_REVIEW">In Review</option>
                    <option value="DONE">Done</option>
                  </Select>
                </div>

                <div className="space-y-1">
                  <Label htmlFor="drawer-priority">Priority</Label>
                  <Select
                    id="drawer-priority"
                    value={task.priority}
                    disabled={!canWrite || updateFullMutation.isPending}
                    onChange={(e) =>
                      updateFullMutation.mutate({
                        priority: e.target.value as TaskPriority,
                      })
                    }
                  >
                    <option value="LOW">Low</option>
                    <option value="MEDIUM">Medium</option>
                    <option value="HIGH">High</option>
                    <option value="URGENT">Urgent</option>
                  </Select>
                </div>

                <div className="space-y-1">
                  <Label htmlFor="drawer-assignee">Assignee</Label>
                  <div className="flex items-center gap-2">
                    <UserAvatar name={task.assigneeName} size="sm" />
                    <Select
                      id="drawer-assignee"
                      value={task.assigneeId || ''}
                      disabled={!canWrite || assigneeMutation.isPending}
                      onChange={(e) =>
                        assigneeMutation.mutate(e.target.value ? e.target.value : null)
                      }
                    >
                      <option value="">Unassigned</option>
                      {members.map((m) => (
                        <option key={m.userId} value={m.userId}>
                          {m.fullName}
                        </option>
                      ))}
                    </Select>
                  </div>
                </div>

                <div className="space-y-1">
                  <Label htmlFor="drawer-due">Due Date</Label>
                  <Input
                    id="drawer-due"
                    type="date"
                    value={task.dueDate || ''}
                    disabled={!canWrite || updateFullMutation.isPending}
                    onChange={(e) =>
                      updateFullMutation.mutate({
                        dueDate: e.target.value ? e.target.value : null,
                      })
                    }
                  />
                </div>
              </div>

              <div className="space-y-1">
                <Label htmlFor="drawer-estimate">Estimated Effort (minutes)</Label>
                <Input
                  id="drawer-estimate"
                  type="number"
                  min={0}
                  defaultValue={task.estimatedMinutes ?? ''}
                  disabled={!canWrite}
                  onBlur={(e) => {
                    const val = e.target.value.trim()
                    const parsed = val === '' ? null : Number(val)
                    if (parsed !== task.estimatedMinutes) {
                      updateFullMutation.mutate({ estimatedMinutes: parsed })
                    }
                  }}
                />
              </div>

              {/* Labels */}
              <div className="space-y-2">
                <Label>Labels</Label>
                {labels.length === 0 ? (
                  <p className="text-xs text-muted-foreground">
                    No labels created in this workspace yet.
                  </p>
                ) : (
                  <div className="flex flex-wrap gap-1.5">
                    {labels.map((lbl) => {
                      const attached = task.labels.some((tl) => tl.id === lbl.id)
                      return (
                        <button
                          key={lbl.id}
                          type="button"
                          disabled={!canWrite || toggleLabelMutation.isPending}
                          onClick={() => toggleLabelMutation.mutate({ labelId: lbl.id, attached })}
                          className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-xs font-medium transition-colors ${
                            attached
                              ? 'border-primary bg-primary/15 text-primary'
                              : 'border-border text-muted-foreground hover:bg-muted'
                          }`}
                        >
                          <span
                            className="h-2 w-2 rounded-full"
                            style={{ backgroundColor: lbl.color }}
                          />
                          {lbl.name}
                        </button>
                      )
                    })}
                  </div>
                )}
              </div>

              {/* Subtasks */}
              <div className="space-y-2.5 border-t pt-4">
                <Label className="flex items-center gap-1.5">
                  <CheckSquare className="h-4 w-4 text-primary" />
                  Subtasks ({subtasks.filter((s) => s.completed).length}/{subtasks.length})
                </Label>

                {subtasks.length > 0 && (
                  <div className="space-y-1.5">
                    {subtasks.map((st, idx) => (
                      <div
                        key={st.id}
                        className="flex items-center justify-between gap-2 rounded-md border px-2.5 py-1.5 text-sm"
                      >
                        <label className="flex min-w-0 flex-1 items-center gap-2">
                          <input
                            type="checkbox"
                            checked={st.completed}
                            disabled={!canWrite || toggleSubtaskMutation.isPending}
                            onChange={(e) =>
                              toggleSubtaskMutation.mutate({
                                subtaskId: st.id,
                                completed: e.target.checked,
                              })
                            }
                            className="h-4 w-4 accent-primary"
                          />
                          <span
                            className={
                              st.completed
                                ? 'truncate text-muted-foreground line-through'
                                : 'truncate'
                            }
                          >
                            {st.title}
                          </span>
                        </label>
                        {canWrite && (
                          <div className="flex items-center gap-1">
                            <Button
                              size="icon"
                              variant="ghost"
                              className="h-7 w-7"
                              disabled={idx === 0 || reorderMutation.isPending}
                              onClick={() => moveSubtask(idx, -1)}
                              aria-label="Move subtask up"
                            >
                              <ArrowUp className="h-3.5 w-3.5" />
                            </Button>
                            <Button
                              size="icon"
                              variant="ghost"
                              className="h-7 w-7"
                              disabled={idx === subtasks.length - 1 || reorderMutation.isPending}
                              onClick={() => moveSubtask(idx, 1)}
                              aria-label="Move subtask down"
                            >
                              <ArrowDown className="h-3.5 w-3.5" />
                            </Button>
                            <Button
                              size="icon"
                              variant="ghost"
                              className="h-7 w-7"
                              onClick={() => deleteSubtaskMutation.mutate(st.id)}
                              aria-label="Delete subtask"
                            >
                              <Trash2 className="h-3.5 w-3.5 text-destructive" />
                            </Button>
                          </div>
                        )}
                      </div>
                    ))}
                  </div>
                )}

                {canWrite && (
                  <form
                    onSubmit={(e) => {
                      e.preventDefault()
                      if (newSubtaskTitle.trim()) {
                        createSubtaskMutation.mutate(newSubtaskTitle.trim())
                      }
                    }}
                    className="flex gap-2"
                  >
                    <Input
                      value={newSubtaskTitle}
                      onChange={(e) => setNewSubtaskTitle(e.target.value)}
                      placeholder="Add a subtask..."
                    />
                    <Button
                      type="submit"
                      size="sm"
                      variant="outline"
                      disabled={!newSubtaskTitle.trim() || createSubtaskMutation.isPending}
                    >
                      <Plus className="h-3.5 w-3.5" />
                      Add
                    </Button>
                  </form>
                )}
              </div>

              {/* Watchers Bar */}
              <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg border bg-muted/20 px-3 py-2">
                <div className="flex items-center gap-2 text-xs">
                  <Users className="h-3.5 w-3.5 text-muted-foreground" />
                  <span className="font-medium">Watchers ({watchers.length})</span>
                  <div className="flex -space-x-1">
                    {watchers.slice(0, 5).map((w) => (
                      <UserAvatar
                        key={w.userId}
                        name={w.fullName}
                        avatarUrl={w.avatarUrl}
                        size="xs"
                      />
                    ))}
                  </div>
                </div>
                <Button
                  type="button"
                  size="sm"
                  variant={isWatching ? 'secondary' : 'outline'}
                  className="h-7 px-2.5 text-xs"
                  disabled={toggleWatchMutation.isPending}
                  onClick={() => toggleWatchMutation.mutate()}
                >
                  {isWatching ? (
                    <>
                      <BellOff className="h-3 w-3" />
                      Unfollow
                    </>
                  ) : (
                    <>
                      <Bell className="h-3 w-3" />
                      Follow
                    </>
                  )}
                </Button>
              </div>

              {/* Comments & Activity Tabs */}
              <div className="space-y-4 border-t pt-4">
                <div
                  role="tablist"
                  aria-label="Task collaboration panels"
                  className="inline-flex rounded-lg border bg-muted/40 p-1"
                >
                  <button
                    type="button"
                    role="tab"
                    aria-selected={collaborationTab === 'comments'}
                    onClick={() => setCollaborationTab('comments')}
                    className={`inline-flex items-center gap-1.5 rounded-md px-3 py-1 text-xs font-medium ${
                      collaborationTab === 'comments'
                        ? 'bg-background text-foreground shadow-sm'
                        : 'text-muted-foreground hover:text-foreground'
                    }`}
                  >
                    <MessageSquare className="h-3.5 w-3.5" />
                    Comments
                  </button>
                  <button
                    type="button"
                    role="tab"
                    aria-selected={collaborationTab === 'activity'}
                    onClick={() => setCollaborationTab('activity')}
                    className={`inline-flex items-center gap-1.5 rounded-md px-3 py-1 text-xs font-medium ${
                      collaborationTab === 'activity'
                        ? 'bg-background text-foreground shadow-sm'
                        : 'text-muted-foreground hover:text-foreground'
                    }`}
                  >
                    <ActivityIcon className="h-3.5 w-3.5" />
                    Activity
                  </button>
                </div>

                {collaborationTab === 'comments' ? (
                  <CommentThreadPanel
                    taskId={task.id}
                    members={members}
                    canWrite={canWrite}
                    userRole={workspaceQuery.data?.currentUserRole}
                  />
                ) : (
                  <ActivityTimeline scope="task" resourceId={task.id} showFilter={false} />
                )}
              </div>

              {/* Metadata & Delete */}
              <div className="space-y-3 border-t pt-4 text-xs text-muted-foreground">
                <div className="flex flex-wrap gap-4">
                  <span className="flex items-center gap-1">
                    <Calendar className="h-3.5 w-3.5" />
                    Created {new Date(task.createdAt).toLocaleString()} by {task.creatorName}
                  </span>
                  <span className="flex items-center gap-1">
                    <Clock className="h-3.5 w-3.5" />
                    Updated {new Date(task.updatedAt).toLocaleString()}
                  </span>
                </div>

                {canWrite && (
                  <div className="pt-2">
                    <Button
                      variant="destructive"
                      size="sm"
                      onClick={() => setConfirmDeleteOpen(true)}
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                      Delete Task
                    </Button>
                  </div>
                )}
              </div>
            </>
          )}
        </div>
      </aside>

      <ConfirmDialog
        open={confirmDeleteOpen}
        onOpenChange={setConfirmDeleteOpen}
        title={`Delete ${task?.taskKey || 'task'}?`}
        description="This action permanently deletes the task and all of its subtasks."
        confirmLabel="Delete Task"
        isPending={deleteTaskMutation.isPending}
        onConfirm={() => deleteTaskMutation.mutate()}
      />
    </div>
  )
}
