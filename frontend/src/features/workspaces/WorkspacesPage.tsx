import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Check, Layers, Mail, Plus, Settings, Users, X } from 'lucide-react'
import { toast } from 'sonner'
import {
  acceptInvitationByIdApi,
  declineInvitationByIdApi,
  listMyInvitationsApi,
  listWorkspacesApi,
} from '@/lib/api/workspaces'
import { extractApiErrorMessage } from '@/lib/api/client'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import { CreateWorkspaceDialog } from '@/features/workspaces/CreateWorkspaceDialog'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'

export function WorkspacesPage() {
  const queryClient = useQueryClient()
  const { activeWorkspaceId, setActiveWorkspaceId } = useWorkspaceStore()
  const [createOpen, setCreateOpen] = useState(false)

  const workspacesQuery = useQuery({
    queryKey: ['workspaces'],
    queryFn: listWorkspacesApi,
  })

  const invitationsQuery = useQuery({
    queryKey: ['invitations', 'me'],
    queryFn: listMyInvitationsApi,
  })

  const acceptMutation = useMutation({
    mutationFn: acceptInvitationByIdApi,
    onSuccess: (joined) => {
      toast.success(`Joined workspace "${joined.name}"`)
      setActiveWorkspaceId(joined.id)
      void queryClient.invalidateQueries({ queryKey: ['workspaces'] })
      void queryClient.invalidateQueries({ queryKey: ['invitations', 'me'] })
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, 'Unable to accept invitation'))
    },
  })

  const declineMutation = useMutation({
    mutationFn: declineInvitationByIdApi,
    onSuccess: () => {
      toast.success('Invitation declined')
      void queryClient.invalidateQueries({ queryKey: ['invitations', 'me'] })
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, 'Unable to decline invitation'))
    },
  })

  const workspaces = workspacesQuery.data || []
  const myInvitations = invitationsQuery.data || []

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight">Workspaces</h1>
          <p className="mt-1 text-sm text-muted-foreground">
            Create, switch, and configure isolated multi-tenant team workspaces.
          </p>
        </div>

        <Button onClick={() => setCreateOpen(true)}>
          <Plus className="h-4 w-4" />
          New Workspace
        </Button>
      </div>

      {myInvitations.length > 0 && (
        <Card className="border-primary/30 bg-primary/5">
          <CardHeader>
            <CardTitle className="flex items-center gap-2 text-base">
              <Mail className="h-4 w-4 text-primary" />
              Pending Invitations ({myInvitations.length})
            </CardTitle>
            <CardDescription>
              You have been invited to join the following workspaces.
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-3">
            {myInvitations.map((inv) => (
              <div
                key={inv.id}
                className="flex flex-wrap items-center justify-between gap-3 rounded-lg border bg-card p-3"
              >
                <div>
                  <div className="flex items-center gap-2">
                    <span className="font-medium">{inv.workspaceName}</span>
                    <Badge variant="default">{inv.role}</Badge>
                  </div>
                  <p className="mt-0.5 text-xs text-muted-foreground">
                    Invited by {inv.invitedByName} ({inv.invitedByEmail}) · Expires{' '}
                    {new Date(inv.expiresAt).toLocaleDateString()}
                  </p>
                </div>
                <div className="flex items-center gap-2">
                  <Button
                    size="sm"
                    onClick={() => acceptMutation.mutate(inv.id)}
                    disabled={acceptMutation.isPending || declineMutation.isPending}
                  >
                    <Check className="h-3.5 w-3.5" />
                    Accept
                  </Button>
                  <Button
                    size="sm"
                    variant="outline"
                    onClick={() => declineMutation.mutate(inv.id)}
                    disabled={acceptMutation.isPending || declineMutation.isPending}
                  >
                    <X className="h-3.5 w-3.5" />
                    Decline
                  </Button>
                </div>
              </div>
            ))}
          </CardContent>
        </Card>
      )}

      {workspacesQuery.isLoading ? (
        <div className="grid gap-4 md:grid-cols-2">
          {[1, 2].map((i) => (
            <Card key={i} className="animate-pulse">
              <CardHeader>
                <div className="h-5 w-40 rounded bg-muted" />
                <div className="mt-2 h-4 w-56 rounded bg-muted" />
              </CardHeader>
              <CardContent>
                <div className="h-8 w-32 rounded bg-muted" />
              </CardContent>
            </Card>
          ))}
        </div>
      ) : workspaces.length === 0 ? (
        <Card>
          <CardContent className="flex flex-col items-center justify-center py-12 text-center">
            <Layers className="mb-3 h-10 w-10 text-muted-foreground" />
            <h2 className="text-lg font-semibold">Create your first workspace</h2>
            <p className="mt-1 max-w-md text-sm text-muted-foreground">
              Workspaces isolate your team members, projects, and tasks into dedicated collaborative
              environments.
            </p>
            <Button className="mt-4" onClick={() => setCreateOpen(true)}>
              <Plus className="h-4 w-4" />
              Create Workspace
            </Button>
          </CardContent>
        </Card>
      ) : (
        <div className="grid gap-4 md:grid-cols-2">
          {workspaces.map((ws) => {
            const isActive = ws.id === activeWorkspaceId
            return (
              <Card
                key={ws.id}
                className={isActive ? 'border-primary/50 ring-1 ring-primary/20' : undefined}
              >
                <CardHeader>
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <CardTitle className="truncate text-lg">{ws.name}</CardTitle>
                      <CardDescription className="mt-0.5 font-mono text-xs">
                        /{ws.slug}
                      </CardDescription>
                    </div>
                    <div className="flex items-center gap-1.5">
                      {isActive && <Badge variant="success">Active</Badge>}
                      <Badge variant="secondary">{ws.currentUserRole}</Badge>
                    </div>
                  </div>
                </CardHeader>
                <CardContent className="space-y-4">
                  <p className="line-clamp-2 text-sm text-muted-foreground">
                    {ws.description || 'No workspace description provided.'}
                  </p>

                  <div className="flex items-center justify-between text-xs text-muted-foreground">
                    <span>Owner: {ws.ownerName}</span>
                    <span>
                      {ws.memberCount} {ws.memberCount === 1 ? 'member' : 'members'}
                    </span>
                  </div>

                  <div className="flex flex-wrap items-center gap-2 border-t pt-3">
                    {!isActive && (
                      <Button
                        size="sm"
                        onClick={() => {
                          setActiveWorkspaceId(ws.id)
                          toast.success(`Switched to "${ws.name}"`)
                        }}
                      >
                        Switch Workspace
                      </Button>
                    )}
                    <Button asChild size="sm" variant="outline">
                      <Link to="/members" onClick={() => setActiveWorkspaceId(ws.id)}>
                        <Users className="h-3.5 w-3.5" />
                        Members
                      </Link>
                    </Button>
                    <Button asChild size="sm" variant="outline">
                      <Link
                        to={`/workspaces/${ws.id}/settings`}
                        onClick={() => setActiveWorkspaceId(ws.id)}
                      >
                        <Settings className="h-3.5 w-3.5" />
                        Settings
                      </Link>
                    </Button>
                  </div>
                </CardContent>
              </Card>
            )
          })}
        </div>
      )}

      <CreateWorkspaceDialog open={createOpen} onOpenChange={setCreateOpen} />
    </div>
  )
}
