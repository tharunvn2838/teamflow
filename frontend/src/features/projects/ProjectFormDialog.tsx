import { useEffect } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Loader2, Plus, Save } from 'lucide-react'
import { toast } from 'sonner'
import { createProjectApi, updateProjectApi } from '@/lib/api/projects'
import { extractApiErrorMessage } from '@/lib/api/client'
import {
  createProjectSchema,
  type CreateProjectFormValues,
  updateProjectSchema,
} from '@/lib/validation/projectTaskSchemas'
import type { Project, WorkspaceMember } from '@/types/api'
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

interface ProjectFormDialogProps {
  open: boolean
  onOpenChange: (open: boolean) => void
  workspaceId: string
  members: WorkspaceMember[]
  project?: Project | null
}

export function ProjectFormDialog({
  open,
  onOpenChange,
  workspaceId,
  members,
  project,
}: ProjectFormDialogProps) {
  const queryClient = useQueryClient()
  const isEdit = Boolean(project)

  const form = useForm<CreateProjectFormValues>({
    resolver: zodResolver(
      isEdit
        ? updateProjectSchema.extend({
            projectKey: createProjectSchema.shape.projectKey.optional().default('KEY'),
          })
        : createProjectSchema,
    ) as never,
    defaultValues: {
      name: '',
      projectKey: '',
      description: '',
      status: 'ACTIVE',
      priority: 'MEDIUM',
      leadId: '',
      startDate: '',
      dueDate: '',
    },
  })

  useEffect(() => {
    if (!open) return
    if (project) {
      form.reset({
        name: project.name,
        projectKey: project.projectKey,
        description: project.description || '',
        status: project.status,
        priority: project.priority,
        leadId: project.leadId || '',
        startDate: project.startDate || '',
        dueDate: project.dueDate || '',
      })
    } else {
      form.reset({
        name: '',
        projectKey: '',
        description: '',
        status: 'ACTIVE',
        priority: 'MEDIUM',
        leadId: '',
        startDate: '',
        dueDate: '',
      })
    }
  }, [open, project, form])

  const mutation = useMutation({
    mutationFn: async (vals: CreateProjectFormValues) => {
      if (project) {
        return updateProjectApi(workspaceId, project.id, {
          name: vals.name,
          description: vals.description,
          status: vals.status,
          priority: vals.priority,
          leadId: vals.leadId ? vals.leadId : null,
          startDate: vals.startDate ? vals.startDate : null,
          dueDate: vals.dueDate ? vals.dueDate : null,
        })
      }
      return createProjectApi(workspaceId, {
        name: vals.name,
        projectKey: vals.projectKey,
        description: vals.description,
        status: vals.status,
        priority: vals.priority,
        leadId: vals.leadId ? vals.leadId : null,
        startDate: vals.startDate ? vals.startDate : null,
        dueDate: vals.dueDate ? vals.dueDate : null,
      })
    },
    onSuccess: (saved) => {
      toast.success(
        isEdit ? `Project ${saved.projectKey} updated` : `Project ${saved.projectKey} created`,
      )
      void queryClient.invalidateQueries({ queryKey: ['projects'] })
      onOpenChange(false)
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, 'Failed to save project'))
    },
  })

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-w-lg">
        <DialogHeader>
          <DialogTitle>{isEdit ? `Edit ${project?.name}` : 'Create Project'}</DialogTitle>
          <DialogDescription>
            Projects organize tasks with sequential keys, leads, and target dates.
          </DialogDescription>
        </DialogHeader>

        <form
          onSubmit={form.handleSubmit((vals) => mutation.mutate(vals))}
          className="space-y-4"
          noValidate
        >
          <div className="grid gap-3 sm:grid-cols-3">
            <div className="space-y-1.5 sm:col-span-2">
              <Label htmlFor="proj-name">Project Name</Label>
              <Input id="proj-name" placeholder="Core Platform" {...form.register('name')} />
              {form.formState.errors.name && (
                <p className="text-xs text-destructive">{form.formState.errors.name.message}</p>
              )}
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="proj-key">Key</Label>
              <Input
                id="proj-key"
                placeholder="CORE"
                disabled={isEdit}
                className="uppercase"
                {...form.register('projectKey')}
              />
              {form.formState.errors.projectKey && (
                <p className="text-xs text-destructive">
                  {form.formState.errors.projectKey.message}
                </p>
              )}
            </div>
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="proj-desc">Description</Label>
            <Textarea
              id="proj-desc"
              placeholder="Project goals and scope..."
              {...form.register('description')}
            />
          </div>

          <div className="grid gap-3 sm:grid-cols-3">
            <div className="space-y-1.5">
              <Label htmlFor="proj-status">Status</Label>
              <Select id="proj-status" {...form.register('status')}>
                <option value="PLANNED">PLANNED</option>
                <option value="ACTIVE">ACTIVE</option>
                <option value="ON_HOLD">ON HOLD</option>
                <option value="COMPLETED">COMPLETED</option>
                <option value="ARCHIVED">ARCHIVED</option>
              </Select>
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="proj-priority">Priority</Label>
              <Select id="proj-priority" {...form.register('priority')}>
                <option value="LOW">LOW</option>
                <option value="MEDIUM">MEDIUM</option>
                <option value="HIGH">HIGH</option>
                <option value="URGENT">URGENT</option>
              </Select>
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="proj-lead">Lead</Label>
              <Select id="proj-lead" {...form.register('leadId')}>
                <option value="">Default (Me)</option>
                {members.map((m) => (
                  <option key={m.userId} value={m.userId}>
                    {m.fullName}
                  </option>
                ))}
              </Select>
            </div>
          </div>

          <div className="grid gap-3 sm:grid-cols-2">
            <div className="space-y-1.5">
              <Label htmlFor="proj-start">Start Date</Label>
              <Input id="proj-start" type="date" {...form.register('startDate')} />
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="proj-due">Target Completion</Label>
              <Input id="proj-due" type="date" {...form.register('dueDate')} />
            </div>
          </div>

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
              {isEdit ? 'Save Project' : 'Create Project'}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  )
}
