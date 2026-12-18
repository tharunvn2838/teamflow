import { useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import {
  Activity,
  BarChart3,
  Bell,
  CalendarDays,
  CheckSquare,
  FolderKanban,
  Kanban,
  Layers,
  LayoutDashboard,
  Plus,
  Search,
  Settings,
  Users,
} from 'lucide-react'
import { useUiStore } from '@/stores/uiStore'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import { listProjectsApi } from '@/lib/api/projects'
import { listWorkspaceTasksApi } from '@/lib/api/tasks'
import { getWorkspaceApi, listWorkspacesApi } from '@/lib/api/workspaces'
import { Badge } from '@/components/ui/badge'
import { Dialog, DialogContent, DialogTitle } from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'

interface CommandPaletteProps {
  onCreateProject: () => void
}

interface CommandItem {
  id: string
  group: string
  label: string
  hint?: string
  icon: typeof Search
  onSelect: () => void
}

export function CommandPalette({ onCreateProject }: CommandPaletteProps) {
  const navigate = useNavigate()
  const { commandPaletteOpen, setCommandPaletteOpen, setQuickCreateTaskOpen } = useUiStore()
  const { activeWorkspaceId, setActiveWorkspaceId } = useWorkspaceStore()

  const [query, setQuery] = useState('')
  const [debouncedQuery, setDebouncedQuery] = useState('')
  const [selectedIndex, setSelectedIndex] = useState(0)

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault()
        setCommandPaletteOpen(!commandPaletteOpen)
      }
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [commandPaletteOpen, setCommandPaletteOpen])

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedQuery(query.trim())
    }, 250)
    return () => window.clearTimeout(timer)
  }, [query])

  useEffect(() => {
    if (!commandPaletteOpen) {
      setQuery('')
      setDebouncedQuery('')
      setSelectedIndex(0)
    }
  }, [commandPaletteOpen])

  const workspaceQuery = useQuery({
    queryKey: ['workspaces', activeWorkspaceId],
    queryFn: () => getWorkspaceApi(activeWorkspaceId!),
    enabled: Boolean(commandPaletteOpen && activeWorkspaceId),
  })

  const workspacesQuery = useQuery({
    queryKey: ['workspaces'],
    queryFn: listWorkspacesApi,
    enabled: commandPaletteOpen,
  })

  const projectsQuery = useQuery({
    queryKey: ['projects', activeWorkspaceId, false],
    queryFn: () => listProjectsApi(activeWorkspaceId!, false),
    enabled: Boolean(commandPaletteOpen && activeWorkspaceId),
  })

  const tasksQuery = useQuery({
    queryKey: ['search', 'palette-tasks', activeWorkspaceId, debouncedQuery],
    queryFn: () =>
      listWorkspaceTasksApi(activeWorkspaceId!, {
        search: debouncedQuery,
        size: 6,
        page: 0,
      }),
    enabled: Boolean(commandPaletteOpen && activeWorkspaceId && debouncedQuery.length >= 1),
  })

  const myRole = workspaceQuery.data?.currentUserRole
  const canCreateTask = myRole === 'OWNER' || myRole === 'ADMIN' || myRole === 'MEMBER'
  const canCreateProject = myRole === 'OWNER' || myRole === 'ADMIN'

  const items = useMemo<CommandItem[]>(() => {
    const q = query.trim().toLowerCase()
    const list: CommandItem[] = []

    const tasks = tasksQuery.data?.items || []
    for (const t of tasks) {
      list.push({
        id: `task-${t.id}`,
        group: 'Tasks',
        label: `${t.taskKey} · ${t.title}`,
        hint: t.projectName,
        icon: CheckSquare,
        onSelect: () => {
          setCommandPaletteOpen(false)
          navigate(`/tasks/${t.id}`)
        },
      })
    }

    const projects = (projectsQuery.data || []).filter(
      (p) => !q || p.name.toLowerCase().includes(q) || p.projectKey.toLowerCase().includes(q),
    )
    for (const p of projects.slice(0, 5)) {
      list.push({
        id: `proj-${p.id}`,
        group: 'Projects',
        label: `${p.projectKey} · ${p.name}`,
        hint: p.status,
        icon: FolderKanban,
        onSelect: () => {
          setCommandPaletteOpen(false)
          navigate(`/projects/${p.id}`)
        },
      })
    }

    const navActions: CommandItem[] = [
      {
        id: 'nav-dashboard',
        group: 'Navigation',
        label: 'Go to Dashboard',
        icon: LayoutDashboard,
        onSelect: () => {
          setCommandPaletteOpen(false)
          navigate('/')
        },
      },
      {
        id: 'nav-my-tasks',
        group: 'Navigation',
        label: 'Go to My Tasks',
        icon: CheckSquare,
        onSelect: () => {
          setCommandPaletteOpen(false)
          navigate('/my-tasks')
        },
      },
      {
        id: 'nav-projects',
        group: 'Navigation',
        label: 'Go to Projects',
        icon: FolderKanban,
        onSelect: () => {
          setCommandPaletteOpen(false)
          navigate('/projects')
        },
      },
      {
        id: 'nav-board',
        group: 'Navigation',
        label: 'Go to Kanban Board',
        icon: Kanban,
        onSelect: () => {
          setCommandPaletteOpen(false)
          navigate('/board')
        },
      },
      {
        id: 'nav-calendar',
        group: 'Navigation',
        label: 'Go to Calendar',
        icon: CalendarDays,
        onSelect: () => {
          setCommandPaletteOpen(false)
          navigate('/calendar')
        },
      },
      {
        id: 'nav-analytics',
        group: 'Navigation',
        label: 'Go to Analytics & Reports',
        icon: BarChart3,
        onSelect: () => {
          setCommandPaletteOpen(false)
          navigate('/analytics')
        },
      },
      {
        id: 'nav-notifications',
        group: 'Navigation',
        label: 'Go to Notifications',
        icon: Bell,
        onSelect: () => {
          setCommandPaletteOpen(false)
          navigate('/notifications')
        },
      },
      {
        id: 'nav-activity',
        group: 'Navigation',
        label: 'Go to Workspace Activity',
        icon: Activity,
        onSelect: () => {
          setCommandPaletteOpen(false)
          navigate('/activity')
        },
      },
      {
        id: 'nav-members',
        group: 'Navigation',
        label: 'Go to Team Members',
        icon: Users,
        onSelect: () => {
          setCommandPaletteOpen(false)
          navigate('/members')
        },
      },
      {
        id: 'nav-settings',
        group: 'Navigation',
        label: 'Go to Settings',
        icon: Settings,
        onSelect: () => {
          setCommandPaletteOpen(false)
          navigate('/settings')
        },
      },
    ]

    if (canCreateTask && activeWorkspaceId) {
      navActions.unshift({
        id: 'action-create-task',
        group: 'Quick Actions',
        label: 'Create New Task',
        hint: 'Shortcut',
        icon: Plus,
        onSelect: () => {
          setCommandPaletteOpen(false)
          setQuickCreateTaskOpen(true)
        },
      })
    }
    if (canCreateProject && activeWorkspaceId) {
      navActions.unshift({
        id: 'action-create-project',
        group: 'Quick Actions',
        label: 'Create New Project',
        hint: 'Shortcut',
        icon: Plus,
        onSelect: () => {
          setCommandPaletteOpen(false)
          onCreateProject()
        },
      })
    }

    for (const item of navActions) {
      if (!q || item.label.toLowerCase().includes(q)) {
        list.push(item)
      }
    }

    const otherWorkspaces = (workspacesQuery.data || []).filter(
      (ws) => ws.id !== activeWorkspaceId && (!q || ws.name.toLowerCase().includes(q)),
    )
    for (const ws of otherWorkspaces.slice(0, 4)) {
      list.push({
        id: `ws-${ws.id}`,
        group: 'Switch Workspace',
        label: `Switch to ${ws.name}`,
        hint: ws.currentUserRole,
        icon: Layers,
        onSelect: () => {
          setActiveWorkspaceId(ws.id)
          setCommandPaletteOpen(false)
        },
      })
    }

    return list
  }, [
    query,
    tasksQuery.data,
    projectsQuery.data,
    workspacesQuery.data,
    activeWorkspaceId,
    canCreateTask,
    canCreateProject,
    navigate,
    onCreateProject,
    setActiveWorkspaceId,
    setCommandPaletteOpen,
    setQuickCreateTaskOpen,
  ])

  useEffect(() => {
    setSelectedIndex(0)
  }, [items.length])

  const handleKeyDown = (e: React.KeyboardEvent) => {
    if (e.key === 'ArrowDown') {
      e.preventDefault()
      setSelectedIndex((prev) => (items.length ? (prev + 1) % items.length : 0))
    } else if (e.key === 'ArrowUp') {
      e.preventDefault()
      setSelectedIndex((prev) => (items.length ? (prev - 1 + items.length) % items.length : 0))
    } else if (e.key === 'Enter' && items[selectedIndex]) {
      e.preventDefault()
      items[selectedIndex].onSelect()
    }
  }

  return (
    <Dialog open={commandPaletteOpen} onOpenChange={setCommandPaletteOpen}>
      <DialogContent className="max-w-xl gap-0 overflow-hidden p-0">
        <DialogTitle className="sr-only">Global Search and Command Palette</DialogTitle>
        <div className="flex items-center border-b px-3 py-2">
          <Search className="mr-2 h-4 w-4 shrink-0 text-muted-foreground" />
          <Input
            autoFocus
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            onKeyDown={handleKeyDown}
            placeholder="Search tasks, projects, workspaces, or type a command..."
            className="border-0 shadow-none focus-visible:ring-0"
            aria-label="Command palette search"
          />
          <kbd className="hidden rounded border bg-muted px-1.5 py-0.5 text-[10px] text-muted-foreground sm:inline">
            ESC
          </kbd>
        </div>

        <div className="max-h-80 overflow-y-auto p-2" role="listbox">
          {tasksQuery.isFetching && debouncedQuery && (
            <p className="px-2 py-1.5 text-xs text-muted-foreground">
              Searching workspace tasks...
            </p>
          )}
          {items.length === 0 ? (
            <p className="py-8 text-center text-sm text-muted-foreground">
              No matching commands, projects, or tasks.
            </p>
          ) : (
            items.map((item, index) => {
              const Icon = item.icon
              const active = index === selectedIndex
              return (
                <button
                  key={item.id}
                  type="button"
                  role="option"
                  aria-selected={active}
                  onMouseEnter={() => setSelectedIndex(index)}
                  onClick={item.onSelect}
                  className={`flex w-full items-center justify-between rounded-lg px-3 py-2 text-left text-sm transition-colors ${
                    active ? 'bg-accent text-accent-foreground' : 'hover:bg-muted'
                  }`}
                >
                  <span className="flex min-w-0 items-center gap-2.5">
                    <Icon className="h-4 w-4 shrink-0 opacity-75" />
                    <span className="truncate">{item.label}</span>
                  </span>
                  <span className="ml-2 flex shrink-0 items-center gap-1.5">
                    {item.hint && (
                      <Badge variant="outline" className="text-[10px]">
                        {item.hint}
                      </Badge>
                    )}
                    <span className="text-[10px] text-muted-foreground">{item.group}</span>
                  </span>
                </button>
              )
            })
          )}
        </div>
      </DialogContent>
    </Dialog>
  )
}
