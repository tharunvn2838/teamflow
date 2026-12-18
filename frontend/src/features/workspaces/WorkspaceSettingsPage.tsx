import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { AlertTriangle, ArrowLeft, History, Loader2, LogOut, Save, Trash2 } from 'lucide-react'
import { toast } from 'sonner'
import {
  deleteWorkspaceApi,
  getWorkspaceApi,
  leaveWorkspaceApi,
  listWorkspaceAuditLogsApi,
  updateWorkspaceApi,
} from '@/lib/api/workspaces'
import { extractApiErrorMessage } from '@/lib/api/client'
import {
  updateWorkspaceSchema,
  type UpdateWorkspaceFormValues,
} from '@/lib/validation/workspaceSchemas'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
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
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Select } from '@/components/ui/select'
import { Textarea } from '@/components/ui/textarea'

export function WorkspaceSettingsPage() {
  const { workspaceId: paramWorkspaceId } = useParams()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { activeWorkspaceId, setActiveWorkspaceId } = useWorkspaceStore()

  const workspaceId = paramWorkspaceId || activeWorkspaceId
  const [leaveOpen, setLeaveOpen] = useState(false)
  const [deleteOpen, setDeleteOpen] = useState(false)
  const [deleteConfirmName, setDeleteConfirmName] = useState('')

  const workspaceQuery = useQuery({
    queryKey: ['workspaces', workspaceId],
    queryFn: () => getWorkspaceApi(workspaceId!),
    enabled: Boolean(workspaceId),
  })

  const workspace = workspaceQuery.data
  const canEdit = workspace?.currentUserRole === 'OWNER' || workspace?.currentUserRole === 'ADMIN'
  const isOwner = workspace?.currentUserRole === 'OWNER'

  const auditQuery = useQuery({
    queryKey: ['workspaces', workspaceId, 'audit-logs'],
    queryFn: () => listWorkspaceAuditLogsApi(workspaceId!),
    enabled: Boolean(workspaceId && canEdit),
  })

  const form = useForm<UpdateWorkspaceFormValues>({
    resolver: zodResolver(updateWorkspaceSchema),
    values: {
      name: workspace?.name || '',
      description: workspace?.description || '',
      defaultMemberRole: workspace?.defaultMemberRole === 'VIEWER' ? 'VIEWER' : 'MEMBER',
      allowMemberInvites: workspace?.allowMemberInvites ?? false,
    },
  })

  const updateMutation = useMutation({
    mutationFn: (vals: UpdateWorkspaceFormValues) => updateWorkspaceApi(workspaceId!, vals),
    onSuccess: (updated) => {
      toast.success('Workspace settings updated')
      void queryClient.invalidateQueries({ queryKey: ['workspaces'] })
      queryClient.setQueryData(['workspaces', workspaceId], updated)
      void queryClient.invalidateQueries({
        queryKey: ['workspaces', workspaceId, 'audit-logs'],
      })
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, 'Failed to update workspace'))
    },
  })

  const leaveMutation = useMutation({
    mutationFn: () => leaveWorkspaceApi(workspaceId!),
    onSuccess: () => {
      toast.success('You have left the workspace')
      setLeaveOpen(false)
      setActiveWorkspaceId(null)
      void queryClient.invalidateQueries({ queryKey: ['workspaces'] })
      navigate('/workspaces', { replace: true })
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, 'Unable to leave workspace'))
    },
  })

  const deleteMutation = useMutation({
    mutationFn: () => deleteWorkspaceApi(workspaceId!),
    onSuccess: () => {
      toast.success('Workspace deleted permanently')
      setDeleteOpen(false)
      setActiveWorkspaceId(null)
      void queryClient.invalidateQueries({ queryKey: ['workspaces'] })
      navigate('/workspaces', { replace: true })
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, 'Unable to delete workspace'))
    },
  })

  if (!workspaceId) {
    return (
      <Card className="mx-auto max-w-2xl">
        <CardHeader>
          <CardTitle>No Workspace Selected</CardTitle>
          <CardDescription>Select or create a workspace to manage its settings.</CardDescription>
        </CardHeader>
        <CardContent>
          <Button asChild>
            <Link to="/workspaces">Go to Workspaces</Link>
          </Button>
        </CardContent>
      </Card>
    )
  }

  if (workspaceQuery.isLoading) {
    return <p className="text-sm text-muted-foreground">Loading workspace settings...</p>
  }

  if (!workspace) {
    return (
      <Card className="mx-auto max-w-2xl">
        <CardHeader>
          <CardTitle>Workspace Unavailable</CardTitle>
          <CardDescription>
            This workspace does not exist or you no longer have access.
          </CardDescription>
        </CardHeader>
        <CardContent>
          <Button asChild variant="outline">
            <Link to="/workspaces">Back to Workspaces</Link>
          </Button>
        </CardContent>
      </Card>
    )
  }

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <div className="flex items-center gap-2">
            <h1 className="text-2xl font-semibold tracking-tight">{workspace.name}</h1>
            <Badge variant="secondary">{workspace.currentUserRole}</Badge>
          </div>
          <p className="mt-1 text-sm text-muted-foreground">
            Manage workspace identity, invitation defaults, and lifecycle controls.
          </p>
        </div>

        <Button asChild variant="outline" size="sm">
          <Link to="/workspaces">
            <ArrowLeft className="h-4 w-4" />
            All Workspaces
          </Link>
        </Button>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>General Settings</CardTitle>
          <CardDescription>
            {canEdit
              ? 'Update workspace details and collaboration defaults.'
              : 'Read-only view. Only workspace ADMIN or OWNER roles can modify settings.'}
          </CardDescription>
        </CardHeader>
        <CardContent>
          <form
            onSubmit={form.handleSubmit((vals) => updateMutation.mutate(vals))}
            className="space-y-4"
            noValidate
          >
            <div className="space-y-1.5">
              <Label htmlFor="settings-ws-name">Workspace Name</Label>
              <Input id="settings-ws-name" disabled={!canEdit} {...form.register('name')} />
              {form.formState.errors.name && (
                <p className="text-xs text-destructive">{form.formState.errors.name.message}</p>
              )}
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="settings-ws-desc">Description</Label>
              <Textarea
                id="settings-ws-desc"
                disabled={!canEdit}
                {...form.register('description')}
              />
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              <div className="space-y-1.5">
                <Label htmlFor="settings-default-role">Default Member Role</Label>
                <Select
                  id="settings-default-role"
                  disabled={!canEdit}
                  {...form.register('defaultMemberRole')}
                >
                  <option value="MEMBER">MEMBER</option>
                  <option value="VIEWER">VIEWER</option>
                </Select>
              </div>

              <div className="flex items-center gap-2.5 pt-6">
                <input
                  id="settings-allow-invites"
                  type="checkbox"
                  disabled={!canEdit}
                  className="h-4 w-4 rounded border-input accent-primary"
                  {...form.register('allowMemberInvites')}
                />
                <Label htmlFor="settings-allow-invites">
                  Allow MEMBER role to send invitations
                </Label>
              </div>
            </div>

            {canEdit && (
              <Button type="submit" disabled={updateMutation.isPending}>
                {updateMutation.isPending ? (
                  <Loader2 className="h-4 w-4 animate-spin" />
                ) : (
                  <Save className="h-4 w-4" />
                )}
                Save Workspace Settings
              </Button>
            )}
          </form>
        </CardContent>
      </Card>

      {canEdit && (
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <History className="h-4 w-4 text-primary" />
              Workspace Audit Trail
            </CardTitle>
            <CardDescription>
              Recent membership, role, invitation, and configuration events.
            </CardDescription>
          </CardHeader>
          <CardContent>
            {auditQuery.isLoading ? (
              <p className="text-sm text-muted-foreground">Loading audit logs...</p>
            ) : !auditQuery.data || auditQuery.data.length === 0 ? (
              <p className="text-sm text-muted-foreground">No audit events recorded yet.</p>
            ) : (
              <div className="space-y-2">
                {auditQuery.data.map((entry) => (
                  <div
                    key={entry.id}
                    className="flex flex-wrap items-center justify-between gap-2 rounded-lg border px-3 py-2 text-xs"
                  >
                    <div>
                      <Badge variant="outline" className="mr-2 font-mono text-[10px]">
                        {entry.action}
                      </Badge>
                      <span>{entry.details}</span>
                    </div>
                    <span className="text-muted-foreground">
                      {entry.actorName} · {new Date(entry.createdAt).toLocaleString()}
                    </span>
                  </div>
                ))}
              </div>
            )}
          </CardContent>
        </Card>
      )}

      <Card className="border-destructive/40">
        <CardHeader>
          <CardTitle className="flex items-center gap-2 text-destructive">
            <AlertTriangle className="h-4 w-4" />
            Danger Zone
          </CardTitle>
          <CardDescription>
            Leave this workspace or permanently delete it and all associated memberships.
          </CardDescription>
        </CardHeader>
        <CardContent className="flex flex-wrap items-center justify-between gap-3">
          <Button variant="outline" onClick={() => setLeaveOpen(true)}>
            <LogOut className="h-4 w-4" />
            Leave Workspace
          </Button>

          {isOwner && (
            <Button
              variant="destructive"
              onClick={() => {
                setDeleteConfirmName('')
                setDeleteOpen(true)
              }}
            >
              <Trash2 className="h-4 w-4" />
              Delete Workspace
            </Button>
          )}
        </CardContent>
      </Card>

      {/* Leave Confirmation Dialog */}
      <Dialog open={leaveOpen} onOpenChange={setLeaveOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Leave "{workspace.name}"?</DialogTitle>
            <DialogDescription>
              You will lose access to this workspace unless re-invited. Sole owners must transfer
              ownership before leaving.
            </DialogDescription>
          </DialogHeader>
          <DialogFooter>
            <Button variant="outline" onClick={() => setLeaveOpen(false)}>
              Cancel
            </Button>
            <Button
              variant="destructive"
              disabled={leaveMutation.isPending}
              onClick={() => leaveMutation.mutate()}
            >
              {leaveMutation.isPending ? 'Leaving...' : 'Confirm Leave'}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {/* Delete Confirmation Dialog */}
      <Dialog open={deleteOpen} onOpenChange={setDeleteOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Delete "{workspace.name}"?</DialogTitle>
            <DialogDescription>
              This action is irreversible and removes all workspace memberships and invitations.
              Type <strong>{workspace.name}</strong> to confirm.
            </DialogDescription>
          </DialogHeader>
          <Input
            value={deleteConfirmName}
            onChange={(e) => setDeleteConfirmName(e.target.value)}
            placeholder={workspace.name}
          />
          <DialogFooter>
            <Button variant="outline" onClick={() => setDeleteOpen(false)}>
              Cancel
            </Button>
            <Button
              variant="destructive"
              disabled={deleteMutation.isPending || deleteConfirmName.trim() !== workspace.name}
              onClick={() => deleteMutation.mutate()}
            >
              {deleteMutation.isPending ? 'Deleting...' : 'Delete Permanently'}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  )
}
