import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { LoginPage } from '@/features/auth/LoginPage'
import { RegisterPage } from '@/features/auth/RegisterPage'
import { ForgotPasswordPage } from '@/features/auth/ForgotPasswordPage'
import { ResetPasswordPage } from '@/features/auth/ResetPasswordPage'
import { useAuthStore } from '@/features/auth/authStore'
import * as authApi from '@/lib/api/auth'

describe('Authentication Forms Validation & Submission', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    useAuthStore.setState({
      accessToken: null,
      user: null,
      isInitialized: true,
    })
  })

  it('shows validation errors on LoginPage for invalid email and empty password', async () => {
    render(
      <MemoryRouter>
        <LoginPage />
      </MemoryRouter>,
    )

    fireEvent.input(screen.getByLabelText('Work Email'), {
      target: { value: 'invalid-email' },
    })
    fireEvent.click(screen.getByRole('button', { name: /Sign In/i }))

    await waitFor(() => {
      expect(screen.getByText('Please enter a valid email address')).toBeInTheDocument()
      expect(screen.getByText('Password is required')).toBeInTheDocument()
    })
  })

  it('submits LoginPage and stores JWT strictly in memory store', async () => {
    vi.spyOn(authApi, 'loginApi').mockResolvedValue({
      success: true,
      message: 'Login successful',
      timestamp: '2026-12-14T16:30:00Z',
      data: {
        accessToken: 'fresh-jwt-token',
        tokenType: 'Bearer',
        expiresInSeconds: 900,
        user: {
          id: 'user-123',
          email: 'alice@teamflow.dev',
          fullName: 'Alice Mercer',
          emailVerified: true,
          active: true,
          createdAt: '2026-12-14T16:30:00Z',
          updatedAt: '2026-12-14T16:30:00Z',
        },
      },
    })

    render(
      <MemoryRouter>
        <LoginPage />
      </MemoryRouter>,
    )

    fireEvent.input(screen.getByLabelText('Work Email'), {
      target: { value: 'alice@teamflow.dev' },
    })
    fireEvent.input(screen.getByLabelText('Password'), {
      target: { value: 'StrongPass1' },
    })
    fireEvent.click(screen.getByRole('button', { name: /Sign In/i }))

    await waitFor(() => {
      expect(useAuthStore.getState().accessToken).toBe('fresh-jwt-token')
      expect(useAuthStore.getState().user?.email).toBe('alice@teamflow.dev')
    })
  })

  it('validates password complexity and confirmation on RegisterPage', async () => {
    render(
      <MemoryRouter>
        <RegisterPage />
      </MemoryRouter>,
    )

    fireEvent.input(screen.getByLabelText('Full Name'), {
      target: { value: 'A' },
    })
    fireEvent.input(screen.getByLabelText('Work Email'), {
      target: { value: 'alex@teamflow.dev' },
    })
    fireEvent.input(screen.getByLabelText('Password'), {
      target: { value: 'weakpass' },
    })
    fireEvent.input(screen.getByLabelText('Confirm Password'), {
      target: { value: 'different' },
    })
    fireEvent.click(screen.getByRole('button', { name: /Create Account/i }))

    await waitFor(() => {
      expect(screen.getByText('Full name must be at least 2 characters')).toBeInTheDocument()
      expect(
        screen.getByText('Password must include uppercase, lowercase, and a number'),
      ).toBeInTheDocument()
      expect(screen.getByText('Passwords do not match')).toBeInTheDocument()
    })
  })

  it('submits ForgotPasswordPage and displays enumeration-safe confirmation', async () => {
    vi.spyOn(authApi, 'forgotPasswordApi').mockResolvedValue({
      success: true,
      message: 'Sent',
      timestamp: '2026-12-14T16:30:00Z',
      data: null,
    })

    render(
      <MemoryRouter>
        <ForgotPasswordPage />
      </MemoryRouter>,
    )

    fireEvent.input(screen.getByLabelText('Account Email'), {
      target: { value: 'user@teamflow.dev' },
    })
    fireEvent.click(screen.getByRole('button', { name: /Send Reset Link/i }))

    await waitFor(() => {
      expect(screen.getByText(/If an account with that email exists/i)).toBeInTheDocument()
    })
  })

  it('validates mismatched passwords on ResetPasswordPage', async () => {
    render(
      <MemoryRouter initialEntries={['/reset-password?token=abc']}>
        <ResetPasswordPage />
      </MemoryRouter>,
    )

    fireEvent.input(screen.getByLabelText('New Password'), {
      target: { value: 'StrongPass1' },
    })
    fireEvent.input(screen.getByLabelText('Confirm New Password'), {
      target: { value: 'MismatchPass1' },
    })
    fireEvent.click(screen.getByRole('button', { name: /Reset Password/i }))

    await waitFor(() => {
      expect(screen.getByText('Passwords do not match')).toBeInTheDocument()
    })
  })
})
