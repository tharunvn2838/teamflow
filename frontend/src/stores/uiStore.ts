import { create } from 'zustand'

export type ProjectViewMode = 'board' | 'list' | 'overview'

const SIDEBAR_KEY = 'teamflow-sidebar-collapsed'
const PROJECT_VIEW_KEY = 'teamflow-project-view'

interface UiState {
  sidebarCollapsed: boolean
  projectViewMode: ProjectViewMode
  commandPaletteOpen: boolean
  quickCreateTaskOpen: boolean
  toggleSidebar: () => void
  setSidebarCollapsed: (collapsed: boolean) => void
  setProjectViewMode: (mode: ProjectViewMode) => void
  setCommandPaletteOpen: (open: boolean) => void
  setQuickCreateTaskOpen: (open: boolean) => void
}

function readBoolean(key: string, fallback: boolean): boolean {
  if (typeof window === 'undefined') return fallback
  const val = window.localStorage.getItem(key)
  return val === null ? fallback : val === 'true'
}

function readViewMode(): ProjectViewMode {
  if (typeof window === 'undefined') return 'board'
  const val = window.localStorage.getItem(PROJECT_VIEW_KEY)
  if (val === 'board' || val === 'list' || val === 'overview') return val
  return 'board'
}

export const useUiStore = create<UiState>((set) => ({
  sidebarCollapsed: readBoolean(SIDEBAR_KEY, false),
  projectViewMode: readViewMode(),
  commandPaletteOpen: false,
  quickCreateTaskOpen: false,
  toggleSidebar: () =>
    set((state) => {
      const next = !state.sidebarCollapsed
      if (typeof window !== 'undefined') {
        window.localStorage.setItem(SIDEBAR_KEY, String(next))
      }
      return { sidebarCollapsed: next }
    }),
  setSidebarCollapsed: (collapsed) => {
    if (typeof window !== 'undefined') {
      window.localStorage.setItem(SIDEBAR_KEY, String(collapsed))
    }
    set({ sidebarCollapsed: collapsed })
  },
  setProjectViewMode: (mode) => {
    if (typeof window !== 'undefined') {
      window.localStorage.setItem(PROJECT_VIEW_KEY, mode)
    }
    set({ projectViewMode: mode })
  },
  setCommandPaletteOpen: (open) => set({ commandPaletteOpen: open }),
  setQuickCreateTaskOpen: (open) => set({ quickCreateTaskOpen: open }),
}))
