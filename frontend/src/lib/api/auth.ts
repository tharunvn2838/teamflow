import { apiClient } from '@/lib/api/client'
import type { ApiResponse, AuthResponse, SessionInfo, User } from '@/types/api'

export async function registerApi(payload: {
  fullName: string
  email: string
  password: string
}): Promise<ApiResponse<User>> {
  const response = await apiClient.post<ApiResponse<User>>('/auth/register', payload)
  return response.data
}

export async function loginApi(payload: {
  email: string
  password: string
}): Promise<ApiResponse<AuthResponse>> {
  const response = await apiClient.post<ApiResponse<AuthResponse>>('/auth/login', payload)
  return response.data
}

export async function logoutApi(): Promise<ApiResponse<null>> {
  const response = await apiClient.post<ApiResponse<null>>('/auth/logout')
  return response.data
}

export async function verifyEmailApi(token: string): Promise<ApiResponse<null>> {
  const response = await apiClient.post<ApiResponse<null>>('/auth/verify-email', { token })
  return response.data
}

export async function resendVerificationApi(email: string): Promise<ApiResponse<null>> {
  const response = await apiClient.post<ApiResponse<null>>('/auth/resend-verification', {
    email,
  })
  return response.data
}

export async function forgotPasswordApi(email: string): Promise<ApiResponse<null>> {
  const response = await apiClient.post<ApiResponse<null>>('/auth/forgot-password', { email })
  return response.data
}

export async function resetPasswordApi(payload: {
  token: string
  newPassword: string
}): Promise<ApiResponse<null>> {
  const response = await apiClient.post<ApiResponse<null>>('/auth/reset-password', payload)
  return response.data
}

export async function listSessionsApi(): Promise<ApiResponse<SessionInfo[]>> {
  const response = await apiClient.get<ApiResponse<SessionInfo[]>>('/auth/sessions')
  return response.data
}

export async function revokeSessionApi(sessionId: string): Promise<ApiResponse<null>> {
  const response = await apiClient.delete<ApiResponse<null>>(`/auth/sessions/${sessionId}`)
  return response.data
}

export async function getCurrentUserApi(): Promise<ApiResponse<User>> {
  const response = await apiClient.get<ApiResponse<User>>('/users/me')
  return response.data
}

export async function updateProfileApi(payload: {
  fullName: string
  avatarUrl?: string
  timezone?: string
}): Promise<ApiResponse<User>> {
  const response = await apiClient.patch<ApiResponse<User>>('/users/me', payload)
  return response.data
}

export async function changePasswordApi(payload: {
  currentPassword: string
  newPassword: string
}): Promise<ApiResponse<null>> {
  const response = await apiClient.post<ApiResponse<null>>('/users/me/change-password', payload)
  return response.data
}
