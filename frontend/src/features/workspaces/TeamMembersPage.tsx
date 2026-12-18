import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { ArrowRightLeft, Loader2, Mail, RefreshCw, Trash2, UserPlus, Users } from 'lucide-react'
import { toast } from 'sonner'
import {
  getWorkspaceApi,
  inviteMemberApi,
  listMembersApi,
  listWorkspaceInvitationsApi,
  removeMemberApi,
  resendInvitationApi,
  revokeInvitationApi,
  transferOwnershipApi,
  updateMemberRoleApi,
} from '@/lib/api/workspaces'
import { extractApiErrorMessage } from '@/lib/api/client'
import { inviteMemberSchema, type InviteMemberFormValues } from '@/lib/validation/workspaceSchemas'
import { useAuthStore } from '@/features/auth/authStore'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import type { WorkspaceMember, WorkspaceRole } from '@/types/api'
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

export function TeamMembersPage() {
  const queryClient = useQueryClient()
  const currentUser = useAuthStore((s) => s.user)
  const activeWorkspaceId = useWorkspaceStore((s) => s.activeWorkspaceId)

  const [inviteOpen, setInviteOpen] = useState(false)
  const [memberToRemove, setMemberToRemove] = useState<WorkspaceMember | null>(null)
  const [transferTarget, setTransferTarget] = useState<WorkspaceMember | null>(null)

  const workspaceQuery = useQuery({
    queryKey: ['workspaces', activeWorkspaceId],
    queryFn: () => getWorkspaceApi(activeWorkspaceId!),
    enabled: Boolean(activeWorkspaceId),
  })

  const membersQuery = useQuery({
    queryKey: ['workspaces', activeWorkspaceId, 'members'],
    queryFn: () => listMembersApi(activeWorkspaceId!),
    enabled: Boolean(activeWorkspaceId),
  })

  const workspace = workspaceQuery.data
  const myRole = workspace?.currentUserRole
  const canInvite =
    myRole === 'OWNER' ||
    myRole === 'ADMIN' ||
    (myRole === 'MEMBER' && Boolean(workspace?.allowMemberInvites))
  const canManageInvites = myRole === 'OWNER' || myRole === 'ADMIN'

  const invitationsQuery = useQuery({
    queryKey: ['workspaces', activeWorkspaceId, 'invitations'],
    queryFn: () => listWorkspaceInvitationsApi(activeWorkspaceId!),
    enabled: Boolean(activeWorkspaceId && canInvite),
  })

  const inviteForm = useForm<InviteMemberFormValues>({
    resolver: zodResolver(inviteMemberSchema),
    defaultValues: { email: '', role: 'MEMBER' },
  })

  const inviteMutation = useMutation({
    mutationFn: (vals: InviteMemberFormValues) => inviteMemberApi(activeWorkspaceId!, vals),
    onSuccess: (created) => {
      toast.success(`Invitation sent to ${created.email}`)
      inviteForm.reset({ email: '', role: 'MEMBER' })
      setInviteOpen(false)
      void queryClient.invalidateQueries({
        queryKey: ['workspaces', activeWorkspaceId, 'invitations'],
      })
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, 'Failed to send invitation'))
    },
  })

  const roleMutation = useMutation({
    mutationFn: ({ memberId, role }: { memberId: string; role: WorkspaceRole }) =>
      updateMemberRoleApi(activeWorkspaceId!, memberId, role),
    onSuccess: (updated) => {
      toast.success(`Updated ${updated.fullName}'s role to ${updated.role}`)
      void queryClient.invalidateQueries({
        queryKey: ['workspaces', activeWorkspaceId, 'members'],
      })
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, 'Failed to change role'))
    },
  })

  const removeMutation = useMutation({
    mutationFn: (memberId: string) => removeMemberApi(activeWorkspaceId!, memberId),
    onSuccess: () => {
      toast.success('Member removed from workspace')
      setMemberToRemove(null)
      void queryClient.invalidateQueries({
        queryKey: ['workspaces', activeWorkspaceId, 'members'],
      })
      void queryClient.invalidateQueries({ queryKey: ['workspaces'] })
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, 'Failed to remove member'))
    },
  })

  const transferMutation = useMutation({
    mutationFn: (targetMemberId: string) =>
      transferOwnershipApi(activeWorkspaceId!, targetMemberId),
    onSuccess: () => {
      toast.success('Workspace ownership transferred')
      setTransferTarget(null)
      void queryClient.invalidateQueries({ queryKey: ['workspaces'] })
      void queryClient.invalidateQueries({
        queryKey: ['workspaces', activeWorkspaceId],
      })
      void queryClient.invalidateQueries({
        queryKey: ['workspaces', activeWorkspaceId, 'members'],
      })
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, 'Ownership transfer failed'))
    },
  })

  const resendMutation = useMutation({
    mutationFn: (invitationId: string) => resendInvitationApi(activeWorkspaceId!, invitationId),
    onSuccess: (inv) => {
      toast.success(`Resent invitation to ${inv.email}`)
      void queryClient.invalidateQueries({
        queryKey: ['workspaces', activeWorkspaceId, 'invitations'],
      })
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, 'Failed to resend invitation'))
    },
  })

  const revokeMutation = useMutation({
    mutationFn: (invitationId: string) => revokeInvitationApi(activeWorkspaceId!, invitationId),
    onSuccess: () => {
      toast.success('Invitation revoked')
      void queryClient.invalidateQueries({
        queryKey: ['workspaces', activeWorkspaceId, 'invitations'],
      })
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, 'Failed to revoke invitation'))
    },
  })

  if (!activeWorkspaceId) {
    return (
      <Card className="mx-auto max-w-2xl">
        <CardHeader>
          <CardTitle>No Active Workspace</CardTitle>
          <CardDescription>
            Create or switch to a workspace first to manage team members and invitations.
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

  const members = membersQuery.data || []
  const invitations = invitationsQuery.data || []

  const canModifyMemberRole = (target: WorkspaceMember) => {
    if (!myRole || target.userId === currentUser?.id) return false
    if (target.role === 'OWNER') return false
    if (myRole === 'OWNER') return true
    if (myRole === 'ADMIN') {
      return target.role === 'MEMBER' || target.role === 'VIEWER'
    }
    return false
  }

  const canRemoveMember = (target: WorkspaceMember) => canModifyMemberRole(target)

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <div className="flex items-center gap-2">
            <h1 className="text-2xl font-semibold tracking-tight">Team Members</h1>
            {workspace && <Badge variant="secondary">{workspace.name}</Badge>}
          </div>
          <p className="mt-1 text-sm text-muted-foreground">
            Manage workspace members, RBAC permissions, ownership, and invitations.
          </p>
        </div>

        {canInvite && (
          <Button onClick={() => setInviteOpen(true)}>
            <UserPlus className="h-4 w-4" />
            Invite Member
          </Button>
        )}
      </div>

      <Card>
        <CardHeader>
          <CardTitle className="flex items-center gap-2">
            <Users className="h-4 w-4 text-primary" />
            Members ({members.length})
          </CardTitle>
          <CardDescription>
            Roles enforced server-side: OWNER, ADMIN, MEMBER, and VIEWER.
          </CardDescription>
        </CardHeader>
        <CardContent>
          {membersQuery.isLoading ? (
            <p className="text-sm text-muted-foreground">Loading members...</p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead>
                  <tr className="border-b text-xs uppercase text-muted-foreground">
                    <th className="py-2.5 pr-4">Member</th>
                    <th className="py-2.5 pr-4">Role</th>
                    <th className="py-2.5 pr-4">Joined</th>
                    <th className="py-2.5 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y">
                  {members.map((member) => {
                    const isSelf = member.userId === currentUser?.id
                    const editable = canModifyMemberRole(member)
                    const removable = canRemoveMember(member)
                    const canTransfer = myRole === 'OWNER' && !isSelf && member.role !== 'OWNER'

                    return (
                      <tr key={member.id}>
                        <td className="py-3 pr-4">
                          <div className="font-medium">
                            {member.fullName}{' '}
                            {isSelf && <span className="text-xs text-muted-foreground">(You)</span>}
                          </div>
                          <div className="text-xs text-muted-foreground">{member.email}</div>
                        </td>
                        <td className="py-3 pr-4">
                          {editable ? (
                            <Select
                              aria-label={`Role for ${member.fullName}`}
                              value={member.role}
                              disabled={roleMutation.isPending}
                              onChange={(e) =>
                                roleMutation.mutate({
                                  memberId: member.id,
                                  role: e.target.value as WorkspaceRole,
                                })
                              }
                              className="w-32"
                            >
                              {myRole === 'OWNER' && <option value="ADMIN">ADMIN</option>}
                              <option value="MEMBER">MEMBER</option>
                              <option value="VIEWER">VIEWER</option>
                            </Select>
                          ) : (
                            <Badge variant={member.role === 'OWNER' ? 'default' : 'secondary'}>
                              {member.role}
                            </Badge>
                          )}
                        </td>
                        <td className="py-3 pr-4 text-xs text-muted-foreground">
                          {new Date(member.joinedAt).toLocaleDateString()}
                        </td>
                        <td className="py-3 text-right">
                          <div className="flex justify-end gap-2">
                            {canTransfer && (
                              <Button
                                size="sm"
                                variant="outline"
                                onClick={() => setTransferTarget(member)}
                              >
                                <ArrowRightLeft className="h-3.5 w-3.5" />
                                Transfer Owner
                              </Button>
                            )}
                            {removable && (
                              <Button
                                size="sm"
                                variant="outline"
                                onClick={() => setMemberToRemove(member)}
                                aria-label={`Remove ${member.fullName}`}
                              >
                                <Trash2 className="h-3.5 w-3.5 text-destructive" />
                              </Button>
                            )}
                          </div>
                        </td>
                      </tr>
                    )
                  })}
                </tbody>
              </table>
            </div>
          )}
        </CardContent>
      </Card>

      {canManageInvites && (
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <Mail className="h-4 w-4 text-primary" />
              Pending Invitations ({invitations.length})
            </CardTitle>
            <CardDescription>Invitations expire automatically after 7 days.</CardDescription>
          </CardHeader>
          <CardContent>
            {invitationsQuery.isLoading ? (
              <p className="text-sm text-muted-foreground">Loading invitations...</p>
            ) : invitations.length === 0 ? (
              <p className="text-sm text-muted-foreground">
                No pending invitations for this workspace.
              </p>
            ) : (
              <div className="space-y-3">
                {invitations.map((inv) => (
                  <div
                    key={inv.id}
                    className="flex flex-wrap items-center justify-between gap-3 rounded-lg border p-3 text-sm"
                  >
                    <div>
                      <div className="flex items-center gap-2">
                        <span className="font-medium">{inv.email}</span>
                        <Badge variant="secondary">{inv.role}</Badge>
                      </div>
                      <p className="mt-0.5 text-xs text-muted-foreground">
                        Invited by {inv.invitedByName} · Expires{' '}
                        {new Date(inv.expiresAt).toLocaleDateString()}
                      </p>
                    </div>
                    <div className="flex items-center gap-2">
                      <Button
                        size="sm"
                        variant="outline"
                        disabled={resendMutation.isPending}
                        onClick={() => resendMutation.mutate(inv.id)}
                      >
                        <RefreshCw className="h-3.5 w-3.5" />
                        Resend
                      </Button>
                      <Button
                        size="sm"
                        variant="outline"
                        disabled={revokeMutation.isPending}
                        onClick={() => revokeMutation.mutate(inv.id)}
                      >
                        <Trash2 className="h-3.5 w-3.5 text-destructive" />
                        Revoke
                      </Button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </CardContent>
        </Card>
      )}

      {/* Invite Member Modal */}
      <Dialog open={inviteOpen} onOpenChange={setInviteOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Invite Team Member</DialogTitle>
            <DialogDescription>
              Send an email invitation to join <strong>{workspace?.name}</strong>.
            </DialogDescription>
          </DialogHeader>
          <form
            onSubmit={inviteForm.handleSubmit((vals) => inviteMutation.mutate(vals))}
            className="space-y-4"
            noValidate
          >
            <div className="space-y-1.5">
              <Label htmlFor="invite-email">Email Address</Label>
              <Input
                id="invite-email"
                type="email"
                placeholder="teammate@company.com"
                {...inviteForm.register('email')}
              />
              {inviteForm.formState.errors.email && (
                <p className="text-xs text-destructive">
                  {inviteForm.formState.errors.email.message}
                </p>
              )}
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="invite-role">Workspace Role</Label>
              <Select id="invite-role" {...inviteForm.register('role')}>
                {myRole === 'OWNER' && <option value="ADMIN">ADMIN</option>}
                <option value="MEMBER">MEMBER</option>
                <option value="VIEWER">VIEWER</option>
              </Select>
            </div>

            <DialogFooter>
              <Button type="button" variant="outline" onClick={() => setInviteOpen(false)}>
                Cancel
              </Button>
              <Button type="submit" disabled={inviteMutation.isPending}>
                {inviteMutation.isPending ? (
                  <Loader2 className="h-4 w-4 animate-spin" />
                ) : (
                  <UserPlus className="h-4 w-4" />
                )}
                Send Invitation
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      {/* Remove Member Confirmation */}
      <Dialog
        open={Boolean(memberToRemove)}
        onOpenChange={(open) => !open && setMemberToRemove(null)}
      >
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Remove Member?</DialogTitle>
            <DialogDescription>
              Remove <strong>{memberToRemove?.fullName}</strong> ({memberToRemove?.email}) from this
              workspace?
            </DialogDescription>
          </DialogHeader>
          <DialogFooter>
            <Button variant="outline" onClick={() => setMemberToRemove(null)}>
              Cancel
            </Button>
            <Button
              variant="destructive"
              disabled={removeMutation.isPending}
              onClick={() => memberToRemove && removeMutation.mutate(memberToRemove.id)}
            >
              {removeMutation.isPending ? 'Removing...' : 'Confirm Remove'}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>

      {/* Transfer Ownership Confirmation */}
      <Dialog
        open={Boolean(transferTarget)}
        onOpenChange={(open) => !open && setTransferTarget(null)}
      >
        <DialogContent>
          <DialogHeader>
            <DialogTitle>Transfer Workspace Ownership?</DialogTitle>
            <DialogDescription>
              <strong>{transferTarget?.fullName}</strong> will become the workspace OWNER and your
              role will become ADMIN. This action takes effect immediately.
            </DialogDescription>
          </DialogHeader>
          <DialogFooter>
            <Button variant="outline" onClick={() => setTransferTarget(null)}>
              Cancel
            </Button>
            <Button
              disabled={transferMutation.isPending}
              onClick={() => transferTarget && transferMutation.mutate(transferTarget.id)}
            >
              {transferMutation.isPending ? 'Transferring...' : 'Confirm Transfer'}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </div>
  )
}
