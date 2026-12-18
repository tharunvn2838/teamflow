import { useEffect, useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Loader2, Plus, Save } from 'lucide-react'
import { toast } from 'sonner'
import { createTaskApi, updateTaskApi } from '@/lib/api/tasks'
import { extractApiErrorMessage } from '@/lib/api/client'
import { taskFormSchema, type TaskFormValues } from '@/lib/validation/projectTaskSchemas'
import type { Label as LabelType, TaskItem, TaskStatus, WorkspaceMember } from '@/types/api'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Select } from '@/components/ui/select'
import { Textarea } from '@/components/ui/textarea'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'

interface TaskFormDialogProps {
  open: boolean
  onOpenChange: (open: boolean) => void
  projectId: string
  members: WorkspaceMember[]
  labels: LabelType[]
  task?: TaskItem | null
  defaultStatus?: TaskStatus
}

export function TaskFormDialog({
  open,
  onOpenChange,
  projectId,
  members,
  labels,
  task,
  defaultStatus = 'TODO',
}: TaskFormDialogProps) {
  const queryClient = useQueryClient()
  const isEdit = Boolean(task)
  const [selectedLabelIds, setSelectedLabelIds] = useState<string[]>([])

  const form = useForm<TaskFormValues>({
    resolver: zodResolver(taskFormSchema),
    defaultValues: {
      title: '',
      description: '',
      status: 'TODO',
      priority: 'MEDIUM',
      assigneeId: '',
      dueDate: '',
      estimatedMinutes: '',
    },
  })

  useEffect(() => {
    if (!open) return
    if (task) {
      form.reset({
        title: task.title,
        description: task.description || '',
        status: task.status,
        priority: task.priority,
        assigneeId: task.assigneeId || '',
        dueDate: task.dueDate || '',
        estimatedMinutes:
          task.estimatedMinutes !== null && task.estimatedMinutes !== undefined
            ? String(task.estimatedMinutes)
            : '',
      })
      setSelectedLabelIds(task.labels.map((l) => l.id))
    } else {
      form.reset({
        title: '',
        description: '',
        status: defaultStatus,
        priority: 'MEDIUM',
        assigneeId: '',
        dueDate: '',
        estimatedMinutes: '',
      })
      setSelectedLabelIds([])
    }
  }, [open, task, defaultStatus, form])

  const mutation = useMutation({
    mutationFn: async (vals: TaskFormValues) => {
      const estimated =
        vals.estimatedMinutes && vals.estimatedMinutes.trim() !== ''
          ? Number(vals.estimatedMinutes)
          : null
      if (task) {
        return updateTaskApi(task.id, {
          title: vals.title,
          description: vals.description,
          status: vals.status,
          priority: vals.priority,
          assigneeId: vals.assigneeId ? vals.assigneeId : null,
          dueDate: vals.dueDate ? vals.dueDate : null,
          estimatedMinutes: estimated,
          labelIds: selectedLabelIds,
          version: task.version,
        })
      }
      return createTaskApi(projectId, {
        title: vals.title,
        description: vals.description,
        status: vals.status,
        priority: vals.priority,
        assigneeId: vals.assigneeId ? vals.assigneeId : null,
        dueDate: vals.dueDate ? vals.dueDate : null,
        estimatedMinutes: estimated,
        labelIds: selectedLabelIds,
      })
    },
    onSuccess: (saved) => {
      toast.success(isEdit ? `Updated ${saved.taskKey}` : `Created ${saved.taskKey}`)
      void queryClient.invalidateQueries({ queryKey: ['tasks'] })
      void queryClient.invalidateQueries({ queryKey: ['projects'] })
      onOpenChange(false)
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, 'Failed to save task'))
    },
  })

  const toggleLabel = (id: string) => {
    setSelectedLabelIds((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id],
    )
  }

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-xl">
        <DialogHeader>
          <DialogTitle>{isEdit ? `Edit ${task?.taskKey}` : 'Create Task'}</DialogTitle>
          <DialogDescription>
            {isEdit
              ? 'Update task properties, assignment, and labels.'
              : 'Create a tracked task inside this project.'}
          </DialogDescription>
        </DialogHeader>

        <form
          onSubmit={form.handleSubmit((vals) => mutation.mutate(vals))}
          className="space-y-4"
          noValidate
        >
          <div className="space-y-1.5">
            <Label htmlFor="task-title">Title</Label>
            <Input
              id="task-title"
              placeholder="Implement server-side pagination"
              {...form.register('title')}
            />
            {form.formState.errors.title && (
              <p className="text-xs text-destructive">{form.formState.errors.title.message}</p>
            )}
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="task-desc">Description</Label>
            <Textarea
              id="task-desc"
              placeholder="Acceptance criteria and implementation notes..."
              {...form.register('description')}
            />
          </div>

          <div className="grid gap-3 sm:grid-cols-2">
            <div className="space-y-1.5">
              <Label htmlFor="task-status">Status</Label>
              <Select id="task-status" {...form.register('status')}>
                <option value="TODO">To Do</option>
                <option value="IN_PROGRESS">In Progress</option>
                <option value="IN_REVIEW">In Review</option>
                <option value="DONE">Done</option>
              </Select>
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="task-priority">Priority</Label>
              <Select id="task-priority" {...form.register('priority')}>
                <option value="LOW">LOW</option>
                <option value="MEDIUM">MEDIUM</option>
                <option value="HIGH">HIGH</option>
                <option value="URGENT">URGENT</option>
              </Select>
            </div>
          </div>

          <div className="grid gap-3 sm:grid-cols-3">
            <div className="space-y-1.5">
              <Label htmlFor="task-assignee">Assignee</Label>
              <Select id="task-assignee" {...form.register('assigneeId')}>
                <option value="">Unassigned</option>
                {members.map((m) => (
                  <option key={m.userId} value={m.userId}>
                    {m.fullName}
                  </option>
                ))}
              </Select>
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="task-due">Due Date</Label>
              <Input id="task-due" type="date" {...form.register('dueDate')} />
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="task-est">Estimate (mins)</Label>
              <Input
                id="task-est"
                type="number"
                min={0}
                placeholder="60"
                {...form.register('estimatedMinutes')}
              />
              {form.formState.errors.estimatedMinutes && (
                <p className="text-xs text-destructive">
                  {form.formState.errors.estimatedMinutes.message}
                </p>
              )}
            </div>
          </div>

          {labels.length > 0 && (
            <div className="space-y-1.5">
              <Label>Labels</Label>
              <div className="flex flex-wrap gap-2">
                {labels.map((lbl) => {
                  const active = selectedLabelIds.includes(lbl.id)
                  return (
                    <button
                      key={lbl.id}
                      type="button"
                      onClick={() => toggleLabel(lbl.id)}
                      className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-medium transition-colors ${
                        active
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
            </div>
          )}

          <DialogFooter>
            <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={mutation.isPending}>
              {mutation.isPending ? (
                <Loader2 className="h-4 w-4 animate-spin" />
              ) : isEdit ? (
                <Save className="h-4 w-4" />
              ) : (
                <Plus className="h-4 w-4" />
              )}
              {isEdit ? 'Save Changes' : 'Create Task'}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  )
}
