import { create } from 'zustand'

const ACTIVE_WS_STORAGE_KEY = 'teamflow-active-workspace-id'

interface WorkspaceState {
  activeWorkspaceId: string | null
  setActiveWorkspaceId: (id: string | null) => void
}

function readStoredWorkspaceId(): string | null {
  if (typeof window === 'undefined') return null
  return window.localStorage.getItem(ACTIVE_WS_STORAGE_KEY)
}

export const useWorkspaceStore = create<WorkspaceState>((set) => ({
  activeWorkspaceId: readStoredWorkspaceId(),
  setActiveWorkspaceId: (id) => {
    if (typeof window !== 'undefined') {
      if (id) {
        window.localStorage.setItem(ACTIVE_WS_STORAGE_KEY, id)
      } else {
        window.localStorage.removeItem(ACTIVE_WS_STORAGE_KEY)
      }
    }
    set({ activeWorkspaceId: id })
  },
}))
