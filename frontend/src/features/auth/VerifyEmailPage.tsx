import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { AlertCircle, CheckCircle2, Loader2, ShieldCheck } from 'lucide-react'
import { AuthLayout } from '@/features/auth/AuthLayout'
import { useAuthStore } from '@/features/auth/authStore'
import { verifyEmailApi } from '@/lib/api/auth'
import { extractApiErrorMessage } from '@/lib/api/client'
import { verifyEmailSchema, type VerifyEmailFormValues } from '@/lib/validation/authSchemas'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'

export function VerifyEmailPage() {
  const [searchParams] = useSearchParams()
  const tokenParam = searchParams.get('token')
  const user = useAuthStore((s) => s.user)
  const setUser = useAuthStore((s) => s.setUser)

  const [status, setStatus] = useState<'idle' | 'verifying' | 'success' | 'error'>(
    tokenParam ? 'verifying' : 'idle',
  )
  const [message, setMessage] = useState<string>('')

  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<VerifyEmailFormValues>({
    resolver: zodResolver(verifyEmailSchema),
    defaultValues: { token: tokenParam || '' },
  })

  const submitToken = async (token: string) => {
    setStatus('verifying')
    setMessage('')
    try {
      await verifyEmailApi(token)
      if (user) {
        setUser({ ...user, emailVerified: true })
      }
      setStatus('success')
      setMessage('Your email address has been verified successfully.')
    } catch (err) {
      setStatus('error')
      setMessage(extractApiErrorMessage(err, 'Invalid or expired verification token'))
    }
  }

  useEffect(() => {
    if (tokenParam) {
      void submitToken(tokenParam)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tokenParam])

  return (
    <AuthLayout
      title="Email Verification"
      subtitle="Confirm your email address to complete account verification."
    >
      {status === 'verifying' && (
        <div className="flex flex-col items-center gap-3 py-6 text-center">
          <Loader2 className="h-8 w-8 animate-spin text-primary" />
          <p className="text-sm text-muted-foreground">Verifying your email token...</p>
        </div>
      )}

      {status === 'success' && (
        <div className="space-y-4">
          <div className="flex items-start gap-3 rounded-lg border border-emerald-500/30 bg-emerald-500/10 p-3 text-sm text-emerald-700 dark:text-emerald-300">
            <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0" />
            <p>{message}</p>
          </div>
          <Button asChild className="w-full">
            <Link to={user ? '/' : '/login'}>
              {user ? 'Go to Dashboard' : 'Continue to Sign In'}
            </Link>
          </Button>
        </div>
      )}

      {(status === 'idle' || status === 'error') && (
        <form
          onSubmit={handleSubmit((vals) => void submitToken(vals.token))}
          className="space-y-4"
          noValidate
        >
          {status === 'error' && (
            <div
              role="alert"
              className="flex items-start gap-2 rounded-md border border-destructive/40 bg-destructive/10 px-3 py-2 text-sm text-destructive"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
              <span>{message}</span>
            </div>
          )}

          <div className="space-y-1.5">
            <Label htmlFor="token">Verification Token</Label>
            <Input
              id="token"
              type="text"
              placeholder="Paste verification token"
              {...register('token')}
            />
            {errors.token && <p className="text-xs text-destructive">{errors.token.message}</p>}
          </div>

          <Button type="submit" className="w-full">
            <ShieldCheck className="h-4 w-4" />
            Verify Email
          </Button>

          <p className="text-center text-sm text-muted-foreground">
            <Link to="/login" className="font-medium text-primary hover:underline">
              Back to Sign In
            </Link>
          </p>
        </form>
      )}
    </AuthLayout>
  )
}
