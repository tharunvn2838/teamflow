import { useEffect, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useNavigate } from 'react-router-dom'
import {
  Bell,
  CheckCircle2,
  KeyRound,
  Laptop,
  Loader2,
  MailWarning,
  Monitor,
  Moon,
  Save,
  Shield,
  Sun,
  Trash2,
} from 'lucide-react'
import { toast } from 'sonner'
import { useTheme, type ThemePreference } from '@/hooks/useTheme'
import { useAuthStore } from '@/features/auth/authStore'
import {
  changePasswordApi,
  getCurrentUserApi,
  listSessionsApi,
  resendVerificationApi,
  revokeSessionApi,
  updateProfileApi,
} from '@/lib/api/auth'
import {
  getNotificationPreferencesApi,
  updateNotificationPreferencesApi,
} from '@/lib/api/collaboration'
import { extractApiErrorMessage } from '@/lib/api/client'
import { Select } from '@/components/ui/select'
import {
  changePasswordSchema,
  type ChangePasswordFormValues,
  updateProfileSchema,
  type UpdateProfileFormValues,
} from '@/lib/validation/authSchemas'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'

export function SettingsPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { preference, setTheme } = useTheme()
  const { user, setUser, clearAuth } = useAuthStore()
  const [resending, setResending] = useState(false)
  const [timezone, setTimezone] = useState(user?.timezone || 'UTC')

  const meQuery = useQuery({
    queryKey: ['users', 'me'],
    queryFn: async () => {
      const res = await getCurrentUserApi()
      setUser(res.data)
      return res.data
    },
    initialData: user ?? undefined,
  })

  useEffect(() => {
    if (meQuery.data?.timezone) {
      setTimezone(meQuery.data.timezone)
    }
  }, [meQuery.data?.timezone])

  const notifPrefsQuery = useQuery({
    queryKey: ['users', 'me', 'notification-preferences'],
    queryFn: getNotificationPreferencesApi,
  })

  const updateNotifPrefsMutation = useMutation({
    mutationFn: updateNotificationPreferencesApi,
    onSuccess: (updated) => {
      queryClient.setQueryData(['users', 'me', 'notification-preferences'], updated)
      toast.success('Notification preferences saved')
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, 'Failed to save preferences'))
    },
  })

  const sessionsQuery = useQuery({
    queryKey: ['auth', 'sessions'],
    queryFn: async () => (await listSessionsApi()).data,
  })

  const currentUser = meQuery.data || user

  const profileForm = useForm<UpdateProfileFormValues>({
    resolver: zodResolver(updateProfileSchema),
    values: {
      fullName: currentUser?.fullName || '',
      avatarUrl: currentUser?.avatarUrl || '',
    },
  })

  const passwordForm = useForm<ChangePasswordFormValues>({
    resolver: zodResolver(changePasswordSchema),
    defaultValues: { currentPassword: '', newPassword: '', confirmPassword: '' },
  })

  const updateProfileMutation = useMutation({
    mutationFn: updateProfileApi,
    onSuccess: (res) => {
      setUser(res.data)
      queryClient.setQueryData(['users', 'me'], res.data)
      toast.success('Profile updated')
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, 'Failed to update profile'))
    },
  })

  const changePasswordMutation = useMutation({
    mutationFn: changePasswordApi,
    onSuccess: () => {
      toast.success('Password updated. Please sign in again.')
      clearAuth()
      navigate('/login', { replace: true })
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, 'Failed to change password'))
    },
  })

  const revokeSessionMutation = useMutation({
    mutationFn: revokeSessionApi,
    onSuccess: () => {
      toast.success('Session revoked')
      void queryClient.invalidateQueries({ queryKey: ['auth', 'sessions'] })
    },
    onError: (err) => {
      toast.error(extractApiErrorMessage(err, 'Failed to revoke session'))
    },
  })

  const handleResendVerification = async () => {
    if (!currentUser) return
    setResending(true)
    try {
      await resendVerificationApi(currentUser.email)
      toast.success('Verification email sent (check console logs in local dev).')
    } catch (err) {
      toast.error(extractApiErrorMessage(err, 'Could not resend verification email'))
    } finally {
      setResending(false)
    }
  }

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <div>
        <h1 className="text-2xl font-semibold tracking-tight">Account Settings</h1>
        <p className="mt-1 text-sm text-muted-foreground">
          Manage your profile, appearance, email verification, password, and active login sessions.
        </p>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>Appearance & Theme</CardTitle>
          <CardDescription>
            Choose light, dark, or match your operating system preference.
          </CardDescription>
        </CardHeader>
        <CardContent className="flex flex-wrap gap-2">
          {(
            [
              { id: 'light', label: 'Light', icon: Sun },
              { id: 'dark', label: 'Dark', icon: Moon },
              { id: 'system', label: 'System', icon: Monitor },
            ] as { id: ThemePreference; label: string; icon: typeof Sun }[]
          ).map((option) => {
            const Icon = option.icon
            const active = preference === option.id
            return (
              <Button
                key={option.id}
                type="button"
                variant={active ? 'default' : 'outline'}
                size="sm"
                onClick={() => setTheme(option.id)}
              >
                <Icon className="h-4 w-4" />
                {option.label}
              </Button>
            )
          })}
        </CardContent>
      </Card>

      {currentUser && (
        <Card>
          <CardHeader className="flex flex-row items-center justify-between space-y-0">
            <div>
              <CardTitle>Verification Status</CardTitle>
              <CardDescription>{currentUser.email}</CardDescription>
            </div>
            {currentUser.emailVerified ? (
              <Badge variant="success">
                <CheckCircle2 className="mr-1 h-3.5 w-3.5" />
                Verified
              </Badge>
            ) : (
              <Badge variant="destructive">
                <MailWarning className="mr-1 h-3.5 w-3.5" />
                Unverified
              </Badge>
            )}
          </CardHeader>
          {!currentUser.emailVerified && (
            <CardContent className="flex flex-wrap items-center justify-between gap-3 border-t pt-4">
              <p className="text-sm text-muted-foreground">
                Verify your email address using the link sent on registration.
              </p>
              <Button
                size="sm"
                variant="outline"
                onClick={() => void handleResendVerification()}
                disabled={resending}
              >
                {resending ? 'Sending...' : 'Resend Verification Email'}
              </Button>
            </CardContent>
          )}
        </Card>
      )}

      <div className="grid gap-6 md:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <Shield className="h-4 w-4 text-primary" />
              Profile Information
            </CardTitle>
            <CardDescription>Update your display name and avatar URL.</CardDescription>
          </CardHeader>
          <CardContent>
            <form
              onSubmit={profileForm.handleSubmit((vals) =>
                updateProfileMutation.mutate({
                  fullName: vals.fullName,
                  avatarUrl: vals.avatarUrl || undefined,
                  timezone,
                }),
              )}
              className="space-y-4"
              noValidate
            >
              <div className="space-y-1.5">
                <Label htmlFor="profile-fullName">Full Name</Label>
                <Input id="profile-fullName" {...profileForm.register('fullName')} />
                {profileForm.formState.errors.fullName && (
                  <p className="text-xs text-destructive">
                    {profileForm.formState.errors.fullName.message}
                  </p>
                )}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="profile-avatarUrl">Avatar URL (optional)</Label>
                <Input
                  id="profile-avatarUrl"
                  placeholder="https://example.com/avatar.png"
                  {...profileForm.register('avatarUrl')}
                />
                {profileForm.formState.errors.avatarUrl && (
                  <p className="text-xs text-destructive">
                    {profileForm.formState.errors.avatarUrl.message}
                  </p>
                )}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="profile-timezone">Timezone</Label>
                <Select
                  id="profile-timezone"
                  value={timezone}
                  onChange={(e) => setTimezone(e.target.value)}
                >
                  {[
                    'UTC',
                    'America/New_York',
                    'America/Chicago',
                    'America/Denver',
                    'America/Los_Angeles',
                    'Europe/London',
                    'Europe/Berlin',
                    'Asia/Kolkata',
                    'Asia/Singapore',
                    'Asia/Tokyo',
                    'Australia/Sydney',
                  ].map((tz) => (
                    <option key={tz} value={tz}>
                      {tz}
                    </option>
                  ))}
                </Select>
              </div>

              <Button type="submit" disabled={updateProfileMutation.isPending}>
                {updateProfileMutation.isPending ? (
                  <Loader2 className="h-4 w-4 animate-spin" />
                ) : (
                  <Save className="h-4 w-4" />
                )}
                Save Profile
              </Button>
            </form>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <KeyRound className="h-4 w-4 text-primary" />
              Change Password
            </CardTitle>
            <CardDescription>Changing your password revokes all active sessions.</CardDescription>
          </CardHeader>
          <CardContent>
            <form
              onSubmit={passwordForm.handleSubmit((vals) =>
                changePasswordMutation.mutate({
                  currentPassword: vals.currentPassword,
                  newPassword: vals.newPassword,
                }),
              )}
              className="space-y-4"
              noValidate
            >
              <div className="space-y-1.5">
                <Label htmlFor="currentPassword">Current Password</Label>
                <Input
                  id="currentPassword"
                  type="password"
                  {...passwordForm.register('currentPassword')}
                />
                {passwordForm.formState.errors.currentPassword && (
                  <p className="text-xs text-destructive">
                    {passwordForm.formState.errors.currentPassword.message}
                  </p>
                )}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="change-newPassword">New Password</Label>
                <Input
                  id="change-newPassword"
                  type="password"
                  {...passwordForm.register('newPassword')}
                />
                {passwordForm.formState.errors.newPassword && (
                  <p className="text-xs text-destructive">
                    {passwordForm.formState.errors.newPassword.message}
                  </p>
                )}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="change-confirmPassword">Confirm New Password</Label>
                <Input
                  id="change-confirmPassword"
                  type="password"
                  {...passwordForm.register('confirmPassword')}
                />
                {passwordForm.formState.errors.confirmPassword && (
                  <p className="text-xs text-destructive">
                    {passwordForm.formState.errors.confirmPassword.message}
                  </p>
                )}
              </div>

              <Button type="submit" disabled={changePasswordMutation.isPending}>
                {changePasswordMutation.isPending ? (
                  <Loader2 className="h-4 w-4 animate-spin" />
                ) : (
                  <KeyRound className="h-4 w-4" />
                )}
                Update Password
              </Button>
            </form>
          </CardContent>
        </Card>
      </div>

      <Card>
        <CardHeader>
          <CardTitle className="flex items-center gap-2">
            <Laptop className="h-4 w-4 text-primary" />
            Active Sessions
          </CardTitle>
          <CardDescription>
            Devices currently holding a valid refresh-token session.
          </CardDescription>
        </CardHeader>
        <CardContent>
          {sessionsQuery.isLoading ? (
            <p className="text-sm text-muted-foreground">Loading active sessions...</p>
          ) : !sessionsQuery.data || sessionsQuery.data.length === 0 ? (
            <p className="text-sm text-muted-foreground">No active sessions found.</p>
          ) : (
            <div className="space-y-3">
              {sessionsQuery.data.map((session) => (
                <div
                  key={session.id}
                  className="flex flex-wrap items-center justify-between gap-3 rounded-lg border p-3 text-sm"
                >
                  <div className="min-w-0">
                    <div className="flex items-center gap-2">
                      <span className="truncate font-medium">
                        {session.userAgent || 'Browser / API Client'}
                      </span>
                      {session.current && <Badge variant="success">Current</Badge>}
                    </div>
                    <p className="mt-0.5 text-xs text-muted-foreground">
                      IP: {session.ipAddress || 'unknown'} · Created{' '}
                      {new Date(session.createdAt).toLocaleString()}
                    </p>
                  </div>
                  <Button
                    size="sm"
                    variant="outline"
                    disabled={revokeSessionMutation.isPending}
                    onClick={() => revokeSessionMutation.mutate(session.id)}
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                    Revoke
                  </Button>
                </div>
              ))}
            </div>
          )}
        </CardContent>
      </Card>

      {/* Notification Preferences */}
      <Card>
        <CardHeader>
          <CardTitle className="flex items-center gap-2">
            <Bell className="h-4 w-4 text-primary" />
            Notification Preferences
          </CardTitle>
          <CardDescription>
            Choose which workspace events trigger in-app or email alerts. Security role
            notifications always remain active.
          </CardDescription>
        </CardHeader>
        <CardContent>
          {notifPrefsQuery.data ? (
            <div className="space-y-4">
              <div className="grid gap-3 sm:grid-cols-2">
                {(
                  [
                    { key: 'taskAssigned', label: 'Task assignments & reassignments' },
                    { key: 'mentions', label: '@Mentions in comments' },
                    { key: 'commentsAndReplies', label: 'Comments & thread replies' },
                    { key: 'taskUpdates', label: 'Status, priority & due-date changes' },
                    { key: 'deadlineReminders', label: 'Deadline & overdue reminders' },
                    { key: 'workspaceInvitations', label: 'Workspace invitations' },
                    { key: 'inAppEnabled', label: 'Enable in-app & real-time alerts' },
                    {
                      key: 'emailEnabled',
                      label: 'Enable email notifications (when SMTP configured)',
                    },
                  ] as const
                ).map((item) => (
                  <label
                    key={item.key}
                    className="flex cursor-pointer items-center justify-between rounded-lg border px-3 py-2.5 text-sm hover:bg-muted/40"
                  >
                    <span>{item.label}</span>
                    <input
                      type="checkbox"
                      checked={Boolean(notifPrefsQuery.data[item.key])}
                      onChange={(e) =>
                        updateNotifPrefsMutation.mutate({ [item.key]: e.target.checked })
                      }
                      className="h-4 w-4 accent-primary"
                    />
                  </label>
                ))}
              </div>

              <div className="flex flex-wrap items-center gap-3 border-t pt-3 text-sm">
                <Label htmlFor="reminder-hours">Upcoming deadline window:</Label>
                <Select
                  id="reminder-hours"
                  value={String(notifPrefsQuery.data.reminderHoursBefore)}
                  onChange={(e) =>
                    updateNotifPrefsMutation.mutate({
                      reminderHoursBefore: Number(e.target.value),
                    })
                  }
                  className="w-40"
                >
                  <option value="24">24 hours before</option>
                  <option value="48">48 hours before</option>
                  <option value="72">72 hours before</option>
                  <option value="168">7 days before</option>
                </Select>
              </div>
            </div>
          ) : (
            <p className="text-sm text-muted-foreground">Loading preferences...</p>
          )}
        </CardContent>
      </Card>
    </div>
  )
}
