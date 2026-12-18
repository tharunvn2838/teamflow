import { useEffect, useMemo, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { FolderKanban, Kanban, Plus } from 'lucide-react'
import { listProjectsApi } from '@/lib/api/projects'
import { listWorkspaceLabelsApi } from '@/lib/api/tasks'
import { getWorkspaceApi, listMembersApi } from '@/lib/api/workspaces'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import { KanbanBoardView } from '@/features/kanban/KanbanBoardView'
import { TaskDetailDrawer } from '@/features/tasks/TaskDetailDrawer'
import { TaskFormDialog } from '@/features/tasks/TaskFormDialog'
import { EmptyState } from '@/components/shared/EmptyState'
import { PageHeader } from '@/components/shared/PageHeader'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Select } from '@/components/ui/select'
import { Skeleton } from '@/components/ui/skeleton'
import type { TaskStatus } from '@/types/api'

export function KanbanBoardPage() {
  const activeWorkspaceId = useWorkspaceStore((s) => s.activeWorkspaceId)
  const [searchParams, setSearchParams] = useSearchParams()
  const [selectedProjectId, setSelectedProjectId] = useState(searchParams.get('project') || '')
  const [quickCreateOpen, setQuickCreateOpen] = useState(false)
  const [quickStatus, setQuickStatus] = useState<TaskStatus>('TODO')

  const selectedTaskId = searchParams.get('task')

  const workspaceQuery = useQuery({
    queryKey: ['workspaces', activeWorkspaceId],
    queryFn: () => getWorkspaceApi(activeWorkspaceId!),
    enabled: Boolean(activeWorkspaceId),
  })

  const projectsQuery = useQuery({
    queryKey: ['projects', activeWorkspaceId, false],
    queryFn: () => listProjectsApi(activeWorkspaceId!, false),
    enabled: Boolean(activeWorkspaceId),
  })

  const membersQuery = useQuery({
    queryKey: ['workspaces', activeWorkspaceId, 'members'],
    queryFn: () => listMembersApi(activeWorkspaceId!),
    enabled: Boolean(activeWorkspaceId),
  })

  const labelsQuery = useQuery({
    queryKey: ['labels', activeWorkspaceId],
    queryFn: () => listWorkspaceLabelsApi(activeWorkspaceId!),
    enabled: Boolean(activeWorkspaceId),
  })

  const projects = useMemo(() => projectsQuery.data || [], [projectsQuery.data])

  useEffect(() => {
    if (projects.length === 0) {
      setSelectedProjectId('')
      return
    }
    const valid = projects.some((p) => p.id === selectedProjectId)
    if (!valid) {
      setSelectedProjectId(projects[0].id)
    }
  }, [projects, selectedProjectId])

  const myRole = workspaceQuery.data?.currentUserRole
  const canWrite = myRole === 'OWNER' || myRole === 'ADMIN' || myRole === 'MEMBER'

  const activeProject = projects.find((p) => p.id === selectedProjectId)

  if (!activeWorkspaceId) {
    return (
      <EmptyState
        icon={Kanban}
        title="No workspace selected"
        description="Select or create a workspace to use the Kanban board."
        action={
          <Button asChild>
            <Link to="/workspaces">Go to Workspaces</Link>
          </Button>
        }
      />
    )
  }

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      <PageHeader
        title="Kanban Board"
        description="Drag and drop cards across statuses or use keyboard arrows and card menus."
        badge={
          activeProject ? (
            <Badge variant="outline" className="font-mono">
              {activeProject.projectKey}
            </Badge>
          ) : undefined
        }
        actions={
          projects.length > 0 ? (
            <>
              <Select
                aria-label="Select project for Kanban board"
                value={selectedProjectId}
                onChange={(e) => setSelectedProjectId(e.target.value)}
                className="w-56"
              >
                {projects.map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.projectKey} · {p.name}
                  </option>
                ))}
              </Select>
              {canWrite && (
                <Button
                  onClick={() => {
                    setQuickStatus('TODO')
                    setQuickCreateOpen(true)
                  }}
                >
                  <Plus className="h-4 w-4" />
                  New Task
                </Button>
              )}
            </>
          ) : undefined
        }
      />

      {projectsQuery.isLoading ? (
        <Skeleton className="h-96 w-full rounded-xl" />
      ) : projects.length === 0 ? (
        <EmptyState
          icon={FolderKanban}
          title="No active projects"
          description="Create a project first to organize tasks on a Kanban board."
          action={
            <Button asChild>
              <Link to="/projects">Go to Projects</Link>
            </Button>
          }
        />
      ) : selectedProjectId ? (
        <KanbanBoardView
          projectId={selectedProjectId}
          canWrite={canWrite}
          members={membersQuery.data || []}
          labels={labelsQuery.data || []}
          onOpenTask={(taskId) => {
            const next = new URLSearchParams(searchParams)
            next.set('task', taskId)
            setSearchParams(next)
          }}
          onQuickAddInColumn={(status) => {
            setQuickStatus(status)
            setQuickCreateOpen(true)
          }}
        />
      ) : null}

      {selectedProjectId && (
        <TaskFormDialog
          open={quickCreateOpen}
          onOpenChange={setQuickCreateOpen}
          projectId={selectedProjectId}
          members={membersQuery.data || []}
          labels={labelsQuery.data || []}
          defaultStatus={quickStatus}
        />
      )}

      <TaskDetailDrawer
        taskId={selectedTaskId}
        onClose={() => {
          const next = new URLSearchParams(searchParams)
          next.delete('task')
          setSearchParams(next)
        }}
        canWrite={canWrite}
      />
    </div>
  )
}
