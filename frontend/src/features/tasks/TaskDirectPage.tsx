import { useNavigate, useParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { ArrowLeft } from 'lucide-react'
import { getTaskApi } from '@/lib/api/tasks'
import { getWorkspaceApi } from '@/lib/api/workspaces'
import { TaskDetailDrawer } from '@/features/tasks/TaskDetailDrawer'
import { Button } from '@/components/ui/button'
import { Card, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'

export function TaskDirectPage() {
  const { taskId } = useParams()
  const navigate = useNavigate()

  const taskQuery = useQuery({
    queryKey: ['tasks', 'detail', taskId],
    queryFn: () => getTaskApi(taskId!),
    enabled: Boolean(taskId),
  })

  const task = taskQuery.data

  const workspaceQuery = useQuery({
    queryKey: ['workspaces', task?.workspaceId],
    queryFn: () => getWorkspaceApi(task!.workspaceId),
    enabled: Boolean(task?.workspaceId),
  })

  const myRole = workspaceQuery.data?.currentUserRole
  const canWrite = myRole === 'OWNER' || myRole === 'ADMIN' || myRole === 'MEMBER'

  const handleClose = () => {
    if (task) {
      navigate(`/projects/${task.projectId}`)
    } else {
      navigate('/')
    }
  }

  return (
    <div className="mx-auto max-w-4xl space-y-4">
      <Button variant="ghost" size="sm" onClick={handleClose}>
        <ArrowLeft className="h-4 w-4" />
        {task ? `Back to ${task.projectName}` : 'Back to Dashboard'}
      </Button>

      {taskQuery.isError ? (
        <Card>
          <CardHeader>
            <CardTitle>Task Not Found</CardTitle>
            <CardDescription>
              This task does not exist or you do not have permission to view it.
            </CardDescription>
          </CardHeader>
        </Card>
      ) : (
        <TaskDetailDrawer taskId={taskId || null} onClose={handleClose} canWrite={canWrite} />
      )}
    </div>
  )
}
