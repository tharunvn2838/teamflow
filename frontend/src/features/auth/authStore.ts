import { create } from 'zustand'
import type { User } from '@/types/api'

interface AuthState {
  accessToken: string | null
  user: User | null
  isInitialized: boolean
  setAuth: (accessToken: string, user: User) => void
  setUser: (user: User) => void
  clearAuth: () => void
  setInitialized: (initialized: boolean) => void
}

/**
 * Stores JWT access token strictly in memory (never in localStorage/sessionStorage).
 */
export const useAuthStore = create<AuthState>((set) => ({
  accessToken: null,
  user: null,
  isInitialized: false,
  setAuth: (accessToken, user) => set({ accessToken, user, isInitialized: true }),
  setUser: (user) => set({ user }),
  clearAuth: () => set({ accessToken: null, user: null, isInitialized: true }),
  setInitialized: (isInitialized) => set({ isInitialized }),
}))
