import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Archive, ArchiveRestore, Edit3, FolderKanban, Plus, Trash2 } from 'lucide-react'
import { toast } from 'sonner'
import {
  archiveProjectApi,
  deleteProjectApi,
  listProjectsApi,
  restoreProjectApi,
} from '@/lib/api/projects'
import { getWorkspaceApi, listMembersApi } from '@/lib/api/workspaces'
import { extractApiErrorMessage } from '@/lib/api/client'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import { ProjectFormDialog } from '@/features/projects/ProjectFormDialog'
import { PriorityBadge, ProjectStatusBadge } from '@/features/tasks/TaskBadges'
import type { Project } from '@/types/api'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog'

export function ProjectsPage() {
  const queryClient = useQueryClient()
  const activeWorkspaceId = useWorkspaceStore((s) => s.activeWorkspaceId)
  const [includeArchived, setIncludeArchived] = useState(false)
  const [formOpen, setFormOpen] = useState(false)
  const [editingProject, setEditingProject] = useState<Project | null>(null)
  const [projectToDelete, setProjectToDelete] = useState<Project | null>(null)

  const workspaceQuery = useQuery({
    queryKey: ['workspaces', activeWorkspaceId],
    queryFn: () => getWorkspaceApi(activeWorkspaceId!),
    enabled: Boolean(activeWorkspaceId),
  })

  const projectsQuery = useQuery({
    queryKey: ['projects', activeWorkspaceId, includeArchived],
    queryFn: () => listProjectsApi(activeWorkspaceId!, includeArchived),
    enabled: Boolean(activeWorkspaceId),
  })

  const membersQuery = useQuery({
    queryKey: ['workspaces', activeWorkspaceId, 'members'],
    queryFn: () => listMembersApi(activeWorkspaceId!),
    enabled: Boolean(activeWorkspaceId),
  })

  const archiveMutation = useMutation({
    mutationFn: (projectId: string) => archiveProjectApi(activeWorkspaceId!, projectId),
    onSuccess: () => {
      toast.success('Project archived')
      void queryClient.invalidateQueries({ queryKey: ['projects'] })
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const restoreMutation = useMutation({
    mutationFn: (projectId: string) => restoreProjectApi(activeWorkspaceId!, projectId),
    onSuccess: () => {
      toast.success('Project restored')
      void queryClient.invalidateQueries({ queryKey: ['projects'] })
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const deleteMutation = useMutation({
    mutationFn: (projectId: string) => deleteProjectApi(activeWorkspaceId!, projectId),
    onSuccess: () => {
      toast.success('Project deleted')
      setProjectToDelete(null)
      void queryClient.invalidateQueries({ queryKey: ['projects'] })
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  if (!activeWorkspaceId) {
    return (
      <Card className="mx-auto max-w-2xl">
        <CardHeader>
          <CardTitle>No Active Workspace</CardTitle>
          <CardDescription>
            Select or create a workspace first to manage projects and tasks.
          </CardDescription>
        </CardHeader>
        <CardContent>
          <Button asChild>
            <Link to="/workspaces">Go to Workspaces</Link>
          </Button>
        </CardContent>
      </Card>
    )
  }

  const workspace = workspaceQuery.data
  const canManage = workspace?.currentUserRole === 'OWNER' || workspace?.currentUserRole === 'ADMIN'
  const projects = projectsQuery.data || []
  const members = membersQuery.data || []

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <div className="flex items-center gap-2">
            <h1 className="text-2xl font-semibold tracking-tight">Projects</h1>
            {workspace && <Badge variant="secondary">{workspace.name}</Badge>}
          </div>
          <p className="mt-1 text-sm text-muted-foreground">
            Organize team initiatives, leads, timelines, and task delivery.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <label className="flex items-center gap-2 rounded-md border bg-card px-3 py-1.5 text-xs">
            <input
              type="checkbox"
              checked={includeArchived}
              onChange={(e) => setIncludeArchived(e.target.checked)}
              className="h-3.5 w-3.5 accent-primary"
            />
            Show archived
          </label>
          {canManage && (
            <Button
              onClick={() => {
                setEditingProject(null)
                setFormOpen(true)
              }}
            >
              <Plus className="h-4 w-4" />
              New Project
            </Button>
          )}
        </div>
      </div>

      {projectsQuery.isLoading ? (
        <div className="grid gap-4 md:grid-cols-2">
          {[1, 2].map((i) => (
            <Card key={i} className="animate-pulse">
              <CardHeader>
                <div className="h-5 w-36 rounded bg-muted" />
                <div className="mt-2 h-4 w-52 rounded bg-muted" />
              </CardHeader>
              <CardContent>
                <div className="h-8 w-full rounded bg-muted" />
              </CardContent>
            </Card>
          ))}
        </div>
      ) : projects.length === 0 ? (
        <Card>
          <CardContent className="flex flex-col items-center justify-center py-12 text-center">
            <FolderKanban className="mb-3 h-10 w-10 text-muted-foreground" />
            <h2 className="text-lg font-semibold">No projects yet</h2>
            <p className="mt-1 max-w-md text-sm text-muted-foreground">
              {canManage
                ? 'Create your first project to begin tracking tasks, labels, and subtasks.'
                : 'No projects have been created in this workspace yet.'}
            </p>
            {canManage && (
              <Button
                className="mt-4"
                onClick={() => {
                  setEditingProject(null)
                  setFormOpen(true)
                }}
              >
                <Plus className="h-4 w-4" />
                Create Project
              </Button>
            )}
          </CardContent>
        </Card>
      ) : (
        <div className="grid gap-4 md:grid-cols-2">
          {projects.map((p) => {
            const pct = p.totalTasks > 0 ? Math.round((p.completedTasks / p.totalTasks) * 100) : 0
            return (
              <Card key={p.id}>
                <CardHeader>
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <div className="flex items-center gap-2">
                        <Badge variant="outline" className="font-mono text-[11px]">
                          {p.projectKey}
                        </Badge>
                        <ProjectStatusBadge status={p.status} />
                        <PriorityBadge priority={p.priority} />
                      </div>
                      <CardTitle className="mt-2 truncate text-lg">
                        <Link
                          to={`/projects/${p.id}`}
                          className="hover:text-primary hover:underline"
                        >
                          {p.name}
                        </Link>
                      </CardTitle>
                    </div>
                  </div>
                </CardHeader>
                <CardContent className="space-y-4">
                  <p className="line-clamp-2 text-sm text-muted-foreground">
                    {p.description || 'No description provided.'}
                  </p>

                  <div className="space-y-1.5">
                    <div className="flex justify-between text-xs text-muted-foreground">
                      <span>
                        {p.completedTasks}/{p.totalTasks} tasks done
                      </span>
                      <span>{pct}%</span>
                    </div>
                    <div className="h-1.5 w-full overflow-hidden rounded-full bg-muted">
                      <div
                        className="h-full bg-primary transition-all"
                        style={{ width: `${pct}%` }}
                      />
                    </div>
                  </div>

                  <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-muted-foreground">
                    <span>Lead: {p.leadName || 'Unassigned'}</span>
                    <span>Due: {p.dueDate || 'No target date'}</span>
                  </div>

                  <div className="flex flex-wrap items-center gap-2 border-t pt-3">
                    <Button asChild size="sm">
                      <Link to={`/projects/${p.id}`}>Open Tasks</Link>
                    </Button>
                    {canManage && (
                      <>
                        <Button
                          size="sm"
                          variant="outline"
                          onClick={() => {
                            setEditingProject(p)
                            setFormOpen(true)
                          }}
                        >
                          <Edit3 className="h-3.5 w-3.5" />
                          Edit
                        </Button>
                        {p.status === 'ARCHIVED' ? (
                          <Button
                            size="sm"
                            variant="outline"
                            onClick={() => restoreMutation.mutate(p.id)}
                          >
                            <ArchiveRestore className="h-3.5 w-3.5" />
                            Restore
                          </Button>
                        ) : (
                          <Button
                            size="sm"
                            variant="outline"
                            onClick={() => archiveMutation.mutate(p.id)}
                          >
                            <Archive className="h-3.5 w-3.5" />
                            Archive
                          </Button>
                        )}
                        <Button
                          size="sm"
                          variant="outline"
                          onClick={() => setProjectToDelete(p)}
                          aria-label={`Delete ${p.name}`}
                        >
                          <Trash2 className="h-3.5 w-3.5 text-destructive" />
                        </Button>
                      </>
                    )}
                  </div>
                </CardContent>
              </Card>
            )
          })}
        </div>
      )}

      <ProjectFormDialog
        open={formOpen}
        onOpenChange={setFormOpen}
        workspaceId={activeWorkspaceId}
        members={members}
        project={editingProject}
      />

      <Dialog
        open={Boolean(projectToDelete)}
        onOpenChange={(open) => !open && setProjectToDelete(null)}
      >
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Delete "{projectToDelete?.name}"?</DialogTitle>
            <DialogDescription>
              This permanently deletes the project and all tasks inside it.
            </DialogDescription>
          </DialogHeader>
          <DialogFooter>
            <Button variant="outline" onClick={() => setProjectToDelete(null)}>
              Cancel
            </Button>
            <Button
              variant="destructive"
              disabled={deleteMutation.isPending}
              onClick={() => projectToDelete && deleteMutation.mutate(projectToDelete.id)}
            >
              {deleteMutation.isPending ? 'Deleting...' : 'Delete Project'}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  )
}
