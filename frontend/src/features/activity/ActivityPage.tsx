import { Link } from 'react-router-dom'
import { Activity } from 'lucide-react'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import { ActivityTimeline } from '@/features/activity/ActivityTimeline'
import { PageHeader } from '@/components/shared/PageHeader'
import { EmptyState } from '@/components/shared/EmptyState'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'

export function ActivityPage() {
  const activeWorkspaceId = useWorkspaceStore((s) => s.activeWorkspaceId)

  if (!activeWorkspaceId) {
    return (
      <EmptyState
        icon={Activity}
        title="No workspace selected"
        description="Select a workspace to inspect team activity."
        action={
          <Button asChild>
            <Link to="/workspaces">Go to Workspaces</Link>
          </Button>
        }
      />
    )
  }

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      <PageHeader
        title="Workspace Activity"
        description="Chronological audit of project, task, milestone, comment, and collaboration changes."
      />
      <Card>
        <CardContent className="pt-6">
          <ActivityTimeline scope="workspace" resourceId={activeWorkspaceId} />
        </CardContent>
      </Card>
    </div>
  )
}
