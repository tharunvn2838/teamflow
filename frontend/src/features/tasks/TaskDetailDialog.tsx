import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowDown, ArrowUp, Calendar, CheckSquare, Clock, Edit3, Plus, Trash2 } from 'lucide-react'
import { toast } from 'sonner'
import {
  attachLabelApi,
  createSubtaskApi,
  deleteSubtaskApi,
  deleteTaskApi,
  detachLabelApi,
  getTaskApi,
  listSubtasksApi,
  reorderSubtasksApi,
  updateSubtaskApi,
  updateTaskAssigneeApi,
  updateTaskStatusApi,
} from '@/lib/api/tasks'
import { extractApiErrorMessage } from '@/lib/api/client'
import type { Label as LabelType, TaskItem, TaskStatus, WorkspaceMember } from '@/types/api'
import { PriorityBadge, TaskStatusBadge } from '@/features/tasks/TaskBadges'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Select } from '@/components/ui/select'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'

interface TaskDetailDialogProps {
  taskId: string | null
  onOpenChange: (open: boolean) => void
  members: WorkspaceMember[]
  labels: LabelType[]
  canWrite: boolean
  onEditRequested: (task: TaskItem) => void
}

export function TaskDetailDialog({
  taskId,
  onOpenChange,
  members,
  labels,
  canWrite,
  onEditRequested,
}: TaskDetailDialogProps) {
  const queryClient = useQueryClient()
  const [newSubtaskTitle, setNewSubtaskTitle] = useState('')

  const taskQuery = useQuery({
    queryKey: ['tasks', 'detail', taskId],
    queryFn: () => getTaskApi(taskId!),
    enabled: Boolean(taskId),
  })

  const subtasksQuery = useQuery({
    queryKey: ['tasks', 'subtasks', taskId],
    queryFn: () => listSubtasksApi(taskId!),
    enabled: Boolean(taskId),
  })

  const task = taskQuery.data
  const subtasks = subtasksQuery.data || []

  const refreshAll = () => {
    void queryClient.invalidateQueries({ queryKey: ['tasks'] })
    void queryClient.invalidateQueries({ queryKey: ['projects'] })
  }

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
      refreshAll()
      onOpenChange(false)
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const moveSubtask = (index: number, delta: -1 | 1) => {
    const target = index + delta
    if (target < 0 || target >= subtasks.length) return
    const copy = [...subtasks]
    const [moved] = copy.splice(index, 1)
    copy.splice(target, 0, moved)
    reorderMutation.mutate(copy.map((s) => s.id))
  }

  return (
    <Dialog open={Boolean(taskId)} onOpenChange={onOpenChange}>
      <DialogContent className="max-h-[90vh] max-w-2xl overflow-y-auto">
        {taskQuery.isLoading || !task ? (
          <div className="py-8 text-center text-sm text-muted-foreground">
            Loading task details...
          </div>
        ) : (
          <>
            <DialogHeader>
              <div className="flex flex-wrap items-center gap-2 pr-8">
                <Badge variant="outline" className="font-mono text-xs">
                  {task.taskKey}
                </Badge>
                <TaskStatusBadge status={task.status} />
                <PriorityBadge priority={task.priority} />
                {task.overdue && <Badge variant="destructive">Overdue</Badge>}
              </div>
              <DialogTitle className="pt-2 text-xl">{task.title}</DialogTitle>
              <DialogDescription>
                {task.projectName} · Created by {task.creatorName} on{' '}
                {new Date(task.createdAt).toLocaleDateString()}
              </DialogDescription>
            </DialogHeader>

            <div className="space-y-5">
              {task.description && (
                <div className="rounded-lg border bg-muted/30 p-3 text-sm whitespace-pre-wrap">
                  {task.description}
                </div>
              )}

              <div className="grid gap-3 sm:grid-cols-2">
                <div className="space-y-1">
                  <Label htmlFor="detail-status">Status</Label>
                  <Select
                    id="detail-status"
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
                  <Label htmlFor="detail-assignee">Assignee</Label>
                  <Select
                    id="detail-assignee"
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

              <div className="flex flex-wrap gap-4 text-xs text-muted-foreground">
                <span className="flex items-center gap-1">
                  <Calendar className="h-3.5 w-3.5" />
                  Due: {task.dueDate || 'None'}
                </span>
                <span className="flex items-center gap-1">
                  <Clock className="h-3.5 w-3.5" />
                  Estimate: {task.estimatedMinutes !== null ? `${task.estimatedMinutes}m` : 'None'}
                </span>
                {task.completedAt && (
                  <span>Completed: {new Date(task.completedAt).toLocaleString()}</span>
                )}
              </div>

              {/* Labels */}
              <div className="space-y-2">
                <Label>Labels</Label>
                {labels.length === 0 ? (
                  <p className="text-xs text-muted-foreground">No workspace labels defined yet.</p>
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
                <div className="flex items-center justify-between">
                  <Label className="flex items-center gap-1.5">
                    <CheckSquare className="h-4 w-4 text-primary" />
                    Subtasks ({subtasks.filter((s) => s.completed).length}/{subtasks.length})
                  </Label>
                </div>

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

              {canWrite && (
                <div className="flex flex-wrap justify-between gap-2 border-t pt-4">
                  <Button
                    variant="destructive"
                    size="sm"
                    disabled={deleteTaskMutation.isPending}
                    onClick={() => deleteTaskMutation.mutate()}
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                    Delete Task
                  </Button>
                  <Button
                    variant="outline"
                    size="sm"
                    onClick={() => {
                      onOpenChange(false)
                      onEditRequested(task)
                    }}
                  >
                    <Edit3 className="h-3.5 w-3.5" />
                    Edit Full Details
                  </Button>
                </div>
              )}
            </div>
          </>
        )}
      </DialogContent>
    </Dialog>
  )
}
