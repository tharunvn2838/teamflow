import { useEffect, useMemo, useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Loader2, Plus } from 'lucide-react'
import { toast } from 'sonner'
import { listProjectsApi } from '@/lib/api/projects'
import { createTaskApi, listWorkspaceLabelsApi } from '@/lib/api/tasks'
import { listMembersApi } from '@/lib/api/workspaces'
import { extractApiErrorMessage } from '@/lib/api/client'
import { taskFormSchema, type TaskFormValues } from '@/lib/validation/projectTaskSchemas'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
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

interface QuickCreateTaskDialogProps {
  open: boolean
  onOpenChange: (open: boolean) => void
  defaultProjectId?: string
  defaultDueDate?: string
}

export function QuickCreateTaskDialog({
  open,
  onOpenChange,
  defaultProjectId,
  defaultDueDate = '',
}: QuickCreateTaskDialogProps) {
  const queryClient = useQueryClient()
  const activeWorkspaceId = useWorkspaceStore((s) => s.activeWorkspaceId)
  const [selectedProjectId, setSelectedProjectId] = useState(defaultProjectId || '')

  const projectsQuery = useQuery({
    queryKey: ['projects', activeWorkspaceId, false],
    queryFn: () => listProjectsApi(activeWorkspaceId!, false),
    enabled: Boolean(open && activeWorkspaceId),
  })

  const membersQuery = useQuery({
    queryKey: ['workspaces', activeWorkspaceId, 'members'],
    queryFn: () => listMembersApi(activeWorkspaceId!),
    enabled: Boolean(open && activeWorkspaceId),
  })

  const labelsQuery = useQuery({
    queryKey: ['labels', activeWorkspaceId],
    queryFn: () => listWorkspaceLabelsApi(activeWorkspaceId!),
    enabled: Boolean(open && activeWorkspaceId),
  })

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

  const projects = useMemo(() => projectsQuery.data || [], [projectsQuery.data])

  useEffect(() => {
    if (!open) return
    form.reset({
      title: '',
      description: '',
      status: 'TODO',
      priority: 'MEDIUM',
      assigneeId: '',
      dueDate: defaultDueDate,
      estimatedMinutes: '',
    })
    setSelectedLabelIds([])
    if (defaultProjectId) {
      setSelectedProjectId(defaultProjectId)
    } else if (projects.length > 0 && !selectedProjectId) {
      setSelectedProjectId(projects[0].id)
    }
  }, [open, defaultProjectId, defaultDueDate, projects, selectedProjectId, form])

  const mutation = useMutation({
    mutationFn: async (vals: TaskFormValues) => {
      if (!selectedProjectId) {
        throw new Error('Please select a project')
      }
      return createTaskApi(selectedProjectId, {
        title: vals.title,
        description: vals.description,
        status: vals.status,
        priority: vals.priority,
        assigneeId: vals.assigneeId ? vals.assigneeId : null,
        dueDate: vals.dueDate ? vals.dueDate : null,
        estimatedMinutes:
          vals.estimatedMinutes && vals.estimatedMinutes.trim() !== ''
            ? Number(vals.estimatedMinutes)
            : null,
        labelIds: selectedLabelIds,
      })
    },
    onSuccess: (created) => {
      toast.success(`Created ${created.taskKey}`)
      void queryClient.invalidateQueries({ queryKey: ['tasks'] })
      void queryClient.invalidateQueries({ queryKey: ['projects'] })
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] })
      onOpenChange(false)
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, 'Failed to create task'))
    },
  })

  const members = membersQuery.data || []
  const labels = labelsQuery.data || []

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-lg">
        <DialogHeader>
          <DialogTitle>Quick Create Task</DialogTitle>
          <DialogDescription>
            Create a task in any active project inside your current workspace.
          </DialogDescription>
        </DialogHeader>

        {projects.length === 0 ? (
          <p className="py-4 text-sm text-muted-foreground">
            Create a project first before adding tasks.
          </p>
        ) : (
          <form
            onSubmit={form.handleSubmit((vals) => mutation.mutate(vals))}
            className="space-y-4"
            noValidate
          >
            <div className="space-y-1.5">
              <Label htmlFor="quick-project">Project</Label>
              <Select
                id="quick-project"
                value={selectedProjectId}
                onChange={(e) => setSelectedProjectId(e.target.value)}
              >
                {projects.map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.projectKey} · {p.name}
                  </option>
                ))}
              </Select>
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="quick-title">Title</Label>
              <Input
                id="quick-title"
                placeholder="What needs to get done?"
                {...form.register('title')}
              />
              {form.formState.errors.title && (
                <p className="text-xs text-destructive">{form.formState.errors.title.message}</p>
              )}
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="quick-desc">Description</Label>
              <Textarea
                id="quick-desc"
                placeholder="Optional details..."
                {...form.register('description')}
              />
            </div>

            <div className="grid gap-3 sm:grid-cols-2">
              <div className="space-y-1.5">
                <Label htmlFor="quick-status">Status</Label>
                <Select id="quick-status" {...form.register('status')}>
                  <option value="TODO">To Do</option>
                  <option value="IN_PROGRESS">In Progress</option>
                  <option value="IN_REVIEW">In Review</option>
                  <option value="DONE">Done</option>
                </Select>
              </div>
              <div className="space-y-1.5">
                <Label htmlFor="quick-priority">Priority</Label>
                <Select id="quick-priority" {...form.register('priority')}>
                  <option value="LOW">Low</option>
                  <option value="MEDIUM">Medium</option>
                  <option value="HIGH">High</option>
                  <option value="URGENT">Urgent</option>
                </Select>
              </div>
            </div>

            <div className="grid gap-3 sm:grid-cols-2">
              <div className="space-y-1.5">
                <Label htmlFor="quick-assignee">Assignee</Label>
                <Select id="quick-assignee" {...form.register('assigneeId')}>
                  <option value="">Unassigned</option>
                  {members.map((m) => (
                    <option key={m.userId} value={m.userId}>
                      {m.fullName}
                    </option>
                  ))}
                </Select>
              </div>
              <div className="space-y-1.5">
                <Label htmlFor="quick-due">Due Date</Label>
                <Input id="quick-due" type="date" {...form.register('dueDate')} />
              </div>
            </div>

            {labels.length > 0 && (
              <div className="flex flex-wrap gap-1.5">
                {labels.map((lbl) => {
                  const selected = selectedLabelIds.includes(lbl.id)
                  return (
                    <button
                      key={lbl.id}
                      type="button"
                      onClick={() =>
                        setSelectedLabelIds((prev) =>
                          prev.includes(lbl.id)
                            ? prev.filter((id) => id !== lbl.id)
                            : [...prev, lbl.id],
                        )
                      }
                      className={`inline-flex items-center gap-1 rounded-full border px-2 py-0.5 text-xs ${
                        selected
                          ? 'border-primary bg-primary/15 text-primary'
                          : 'border-border text-muted-foreground'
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

            <DialogFooter>
              <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>
                Cancel
              </Button>
              <Button type="submit" disabled={mutation.isPending}>
                {mutation.isPending ? (
                  <Loader2 className="h-4 w-4 animate-spin" />
                ) : (
                  <Plus className="h-4 w-4" />
                )}
                Create Task
              </Button>
            </DialogFooter>
          </form>
        )}
      </DialogContent>
    </Dialog>
  )
}
