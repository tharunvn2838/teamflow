import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AlertCircle, Check, Layers, Loader2, X } from 'lucide-react'
import { toast } from 'sonner'
import { AuthLayout } from '@/features/auth/AuthLayout'
import { useAuthStore } from '@/features/auth/authStore'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import {
  acceptInvitationByTokenApi,
  declineInvitationByTokenApi,
  previewInvitationApi,
} from '@/lib/api/workspaces'
import { extractApiErrorMessage } from '@/lib/api/client'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'

export function AcceptInvitationPage() {
  const [searchParams] = useSearchParams()
  const location = useLocation()
  const navigate = useNavigate()
  const queryClient = useQueryClient()

  const token = searchParams.get('token') || ''
  const { accessToken, user, isInitialized } = useAuthStore()
  const setActiveWorkspaceId = useWorkspaceStore((s) => s.setActiveWorkspaceId)

  const previewQuery = useQuery({
    queryKey: ['invitations', 'preview', token],
    queryFn: () => previewInvitationApi(token),
    enabled: Boolean(token && accessToken && user),
    retry: false,
  })

  const acceptMutation = useMutation({
    mutationFn: () => acceptInvitationByTokenApi(token),
    onSuccess: (joined) => {
      toast.success(`Welcome to ${joined.name}!`)
      setActiveWorkspaceId(joined.id)
      void queryClient.invalidateQueries({ queryKey: ['workspaces'] })
      navigate('/workspaces', { replace: true })
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, 'Unable to accept invitation'))
    },
  })

  const declineMutation = useMutation({
    mutationFn: () => declineInvitationByTokenApi(token),
    onSuccess: () => {
      toast.success('Invitation declined')
      navigate('/workspaces', { replace: true })
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, 'Unable to decline invitation'))
    },
  })

  if (!token) {
    return (
      <AuthLayout title="Invalid Invitation" subtitle="No invitation token was provided.">
        <Button asChild className="w-full">
          <Link to="/">Return Home</Link>
        </Button>
      </AuthLayout>
    )
  }

  if (!isInitialized) {
    return (
      <AuthLayout title="Workspace Invitation" subtitle="Restoring your session...">
        <div className="flex justify-center py-6">
          <Loader2 className="h-6 w-6 animate-spin text-primary" />
        </div>
      </AuthLayout>
    )
  }

  if (!accessToken || !user) {
    return (
      <AuthLayout
        title="Sign in to respond to invitation"
        subtitle="You must be signed in with the invited email address to accept or decline."
      >
        <div className="space-y-3">
          <Button asChild className="w-full">
            <Link to="/login" state={{ from: location }}>
              Sign In
            </Link>
          </Button>
          <Button asChild variant="outline" className="w-full">
            <Link to="/register">Create an Account</Link>
          </Button>
        </div>
      </AuthLayout>
    )
  }

  const preview = previewQuery.data

  return (
    <AuthLayout
      title="Workspace Invitation"
      subtitle="Review the workspace invitation details below."
    >
      {previewQuery.isLoading ? (
        <div className="flex items-center justify-center gap-2 py-6 text-sm text-muted-foreground">
          <Loader2 className="h-4 w-4 animate-spin text-primary" />
          Loading invitation details...
        </div>
      ) : previewQuery.isError || !preview ? (
        <div className="space-y-4">
          <div className="flex items-start gap-2 rounded-md border border-destructive/40 bg-destructive/10 p-3 text-sm text-destructive">
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
            <span>
              {extractApiErrorMessage(previewQuery.error, 'This invitation could not be found.')}
            </span>
          </div>
          <Button asChild variant="outline" className="w-full">
            <Link to="/workspaces">Go to Workspaces</Link>
          </Button>
        </div>
      ) : (
        <div className="space-y-4 text-sm">
          <div className="rounded-lg border bg-muted/40 p-4">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2 font-medium">
                <Layers className="h-4 w-4 text-primary" />
                {preview.workspaceName}
              </div>
              <Badge variant="default">{preview.role}</Badge>
            </div>
            <p className="mt-2 text-xs text-muted-foreground">
              Invited by {preview.invitedByName} for <strong>{preview.email}</strong>
            </p>
            <p className="mt-1 text-xs text-muted-foreground">
              Status: {preview.status} · Expires {new Date(preview.expiresAt).toLocaleString()}
            </p>
          </div>

          {!preview.emailMatchesCurrentUser && (
            <div className="rounded-md border border-destructive/40 bg-destructive/10 p-3 text-xs text-destructive">
              You are signed in as <strong>{user.email}</strong>, which does not match{' '}
              <strong>{preview.email}</strong>. Sign in with the invited account to accept.
            </div>
          )}

          {preview.status === 'PENDING' && preview.emailMatchesCurrentUser ? (
            <div className="flex gap-2">
              <Button
                className="flex-1"
                disabled={acceptMutation.isPending || declineMutation.isPending}
                onClick={() => acceptMutation.mutate()}
              >
                <Check className="h-4 w-4" />
                Accept Invitation
              </Button>
              <Button
                variant="outline"
                className="flex-1"
                disabled={acceptMutation.isPending || declineMutation.isPending}
                onClick={() => declineMutation.mutate()}
              >
                <X className="h-4 w-4" />
                Decline
              </Button>
            </div>
          ) : (
            <Button asChild variant="outline" className="w-full">
              <Link to="/workspaces">Go to Workspaces</Link>
            </Button>
          )}
        </div>
      )}
    </AuthLayout>
  )
}
