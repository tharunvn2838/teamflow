import { useEffect, useRef, useState } from 'react'
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import {
  Activity,
  BarChart3,
  Bell,
  CalendarDays,
  CheckSquare,
  ChevronDown,
  ChevronRight,
  FolderKanban,
  Kanban,
  Layers,
  LayoutDashboard,
  LogOut,
  MailWarning,
  Menu,
  Moon,
  PanelLeftClose,
  PanelLeftOpen,
  Plus,
  Search,
  Settings,
  Sun,
  User as UserIcon,
  Users,
  X,
} from 'lucide-react'
import { toast } from 'sonner'
import { cn } from '@/lib/utils'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { UserAvatar } from '@/components/shared/UserAvatar'
import { useTheme } from '@/hooks/useTheme'
import { useRealtimeNotifications } from '@/hooks/useRealtimeNotifications'
import { useUiStore } from '@/stores/uiStore'
import { useAuthStore } from '@/features/auth/authStore'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import { WorkspaceSwitcher } from '@/features/workspaces/WorkspaceSwitcher'
import { CommandPalette } from '@/features/search/CommandPalette'
import { NotificationBell } from '@/features/notifications/NotificationBell'
import { QuickCreateTaskDialog } from '@/features/tasks/QuickCreateTaskDialog'
import { ProjectFormDialog } from '@/features/projects/ProjectFormDialog'
import { listProjectsApi } from '@/lib/api/projects'
import { getWorkspaceApi, listMembersApi } from '@/lib/api/workspaces'
import { logoutApi } from '@/lib/api/auth'

interface NavItem {
  to: string
  label: string
  icon: typeof LayoutDashboard
  reservedPhase?: string
}

const NAV_ITEMS: NavItem[] = [
  { to: '/', label: 'Dashboard', icon: LayoutDashboard },
  { to: '/my-tasks', label: 'My Tasks', icon: CheckSquare },
  { to: '/board', label: 'Kanban Board', icon: Kanban },
  { to: '/projects', label: 'Projects', icon: FolderKanban },
  { to: '/calendar', label: 'Calendar', icon: CalendarDays },
  { to: '/analytics', label: 'Analytics', icon: BarChart3 },
  { to: '/activity', label: 'Activity', icon: Activity },
  { to: '/notifications', label: 'Notifications', icon: Bell },
  { to: '/workspaces', label: 'Workspaces', icon: Layers },
  { to: '/members', label: 'Team Members', icon: Users },
  { to: '/settings', label: 'Settings', icon: Settings },
]

function buildBreadcrumb(pathname: string): Array<{ label: string; to?: string }> {
  if (pathname === '/') return [{ label: 'Dashboard' }]
  if (pathname.startsWith('/my-tasks')) return [{ label: 'My Tasks' }]
  if (pathname.startsWith('/board')) return [{ label: 'Kanban Board' }]
  if (pathname.startsWith('/calendar')) return [{ label: 'Calendar' }]
  if (pathname.startsWith('/analytics')) return [{ label: 'Analytics & Reports' }]
  if (pathname.startsWith('/activity')) return [{ label: 'Activity' }]
  if (pathname.startsWith('/notifications')) return [{ label: 'Notifications' }]
  if (pathname.startsWith('/projects/')) {
    return [{ label: 'Projects', to: '/projects' }, { label: 'Project Details' }]
  }
  if (pathname.startsWith('/projects')) return [{ label: 'Projects' }]
  if (pathname.startsWith('/tasks/')) {
    return [{ label: 'Projects', to: '/projects' }, { label: 'Task Details' }]
  }
  if (pathname.startsWith('/workspaces')) return [{ label: 'Workspaces' }]
  if (pathname.startsWith('/members')) return [{ label: 'Team Members' }]
  if (pathname.startsWith('/settings')) return [{ label: 'Settings' }]
  if (pathname.startsWith('/system-health')) return [{ label: 'System Health' }]
  return [{ label: 'Workspace' }]
}

export function AppShell() {
  const { theme, toggleTheme } = useTheme()
  const realtimeConnectionState = useRealtimeNotifications()
  const { user, clearAuth } = useAuthStore()
  const { activeWorkspaceId, setActiveWorkspaceId } = useWorkspaceStore()
  const {
    sidebarCollapsed,
    toggleSidebar,
    quickCreateTaskOpen,
    setQuickCreateTaskOpen,
    setCommandPaletteOpen,
  } = useUiStore()
  const navigate = useNavigate()
  const location = useLocation()

  const [mobileNavOpen, setMobileNavOpen] = useState(false)
  const [projectsExpanded, setProjectsExpanded] = useState(true)
  const [profileMenuOpen, setProfileMenuOpen] = useState(false)
  const [createProjectOpen, setCreateProjectOpen] = useState(false)
  const profileMenuRef = useRef<HTMLDivElement | null>(null)

  const workspaceQuery = useQuery({
    queryKey: ['workspaces', activeWorkspaceId],
    queryFn: () => getWorkspaceApi(activeWorkspaceId!),
    enabled: Boolean(activeWorkspaceId),
  })

  const projectsQuery = useQuery({
    queryKey: ['projects', activeWorkspaceId, false],
    queryFn: () => listProjectsApi(activeWorkspaceId!, false),
    enabled: Boolean(activeWorkspaceId),
  })

  const membersQuery = useQuery({
    queryKey: ['workspaces', activeWorkspaceId, 'members'],
    queryFn: () => listMembersApi(activeWorkspaceId!),
    enabled: Boolean(activeWorkspaceId && createProjectOpen),
  })

  useEffect(() => {
    const onOutsideClick = (e: MouseEvent) => {
      if (profileMenuRef.current && !profileMenuRef.current.contains(e.target as Node)) {
        setProfileMenuOpen(false)
      }
    }
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setProfileMenuOpen(false)
        setMobileNavOpen(false)
      }
    }
    document.addEventListener('mousedown', onOutsideClick)
    window.addEventListener('keydown', onKeyDown)
    return () => {
      document.removeEventListener('mousedown', onOutsideClick)
      window.removeEventListener('keydown', onKeyDown)
    }
  }, [])

  const handleLogout = async () => {
    setProfileMenuOpen(false)
    try {
      await logoutApi()
    } catch {
      // Clear local session state even if network logout fails.
    } finally {
      clearAuth()
      setActiveWorkspaceId(null)
      toast.success('Signed out')
      navigate('/login', { replace: true })
    }
  }

  const myRole = workspaceQuery.data?.currentUserRole
  const canWriteTasks = myRole === 'OWNER' || myRole === 'ADMIN' || myRole === 'MEMBER'
  const projects = (projectsQuery.data || []).slice(0, 6)
  const breadcrumbs = buildBreadcrumb(location.pathname)

  const renderSidebar = (collapsed: boolean) => (
    <div className="flex h-full flex-col">
      <div
        className={cn(
          'flex h-14 items-center border-b px-3',
          collapsed ? 'justify-center' : 'justify-between',
        )}
      >
        <Link
          to="/"
          onClick={() => setMobileNavOpen(false)}
          className="flex items-center gap-2.5 overflow-hidden"
        >
          <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-lg bg-primary text-sm font-bold text-primary-foreground shadow-sm">
            TF
          </div>
          {!collapsed && (
            <div className="truncate">
              <span className="text-sm font-semibold tracking-tight">TeamFlow</span>
              <p className="text-[11px] text-muted-foreground">SaaS Platform</p>
            </div>
          )}
        </Link>

        {!collapsed && (
          <Button
            variant="ghost"
            size="icon"
            className="hidden h-7 w-7 lg:inline-flex"
            onClick={toggleSidebar}
            aria-label="Collapse sidebar"
            title="Collapse sidebar"
          >
            <PanelLeftClose className="h-4 w-4" />
          </Button>
        )}

        <Button
          variant="ghost"
          size="icon"
          className="lg:hidden"
          onClick={() => setMobileNavOpen(false)}
          aria-label="Close navigation menu"
        >
          <X className="h-4 w-4" />
        </Button>
      </div>

      {collapsed && (
        <div className="hidden justify-center border-b py-2 lg:flex">
          <Button
            variant="ghost"
            size="icon"
            className="h-8 w-8"
            onClick={toggleSidebar}
            aria-label="Expand sidebar"
            title="Expand sidebar"
          >
            <PanelLeftOpen className="h-4 w-4" />
          </Button>
        </div>
      )}

      <nav className="flex-1 space-y-1 overflow-y-auto p-2.5" aria-label="Main Navigation">
        {NAV_ITEMS.map((item) => {
          const Icon = item.icon
          if (item.reservedPhase) {
            return (
              <div
                key={item.to}
                aria-disabled="true"
                title={
                  collapsed
                    ? `${item.label} (${item.reservedPhase})`
                    : `${item.label} arrives in ${item.reservedPhase}`
                }
                className={cn(
                  'flex cursor-not-allowed items-center rounded-lg px-2.5 py-2 text-sm text-muted-foreground/60',
                  collapsed ? 'justify-center' : 'justify-between',
                )}
              >
                <span className="flex items-center gap-2.5">
                  <Icon className="h-4 w-4 shrink-0" />
                  {!collapsed && <span>{item.label}</span>}
                </span>
                {!collapsed && (
                  <span className="rounded border px-1.5 py-0.5 text-[10px]">
                    {item.reservedPhase}
                  </span>
                )}
              </div>
            )
          }

          return (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.to === '/'}
              title={collapsed ? item.label : undefined}
              onClick={() => setMobileNavOpen(false)}
              className={({ isActive }) =>
                cn(
                  'flex items-center rounded-lg px-2.5 py-2 text-sm font-medium transition-colors',
                  collapsed ? 'justify-center' : 'gap-2.5',
                  isActive
                    ? 'bg-accent text-accent-foreground'
                    : 'text-muted-foreground hover:bg-muted hover:text-foreground',
                )
              }
            >
              <Icon className="h-4 w-4 shrink-0" />
              {!collapsed && <span className="truncate">{item.label}</span>}
            </NavLink>
          )
        })}

        {/* Collapsible Active-Workspace Projects */}
        {!collapsed && activeWorkspaceId && projects.length > 0 && (
          <div className="pt-4">
            <button
              type="button"
              onClick={() => setProjectsExpanded((v) => !v)}
              className="flex w-full items-center justify-between px-2.5 py-1 text-[11px] font-semibold uppercase tracking-wider text-muted-foreground hover:text-foreground"
            >
              <span>Workspace Projects</span>
              {projectsExpanded ? (
                <ChevronDown className="h-3.5 w-3.5" />
              ) : (
                <ChevronRight className="h-3.5 w-3.5" />
              )}
            </button>
            {projectsExpanded && (
              <div className="mt-1 space-y-0.5">
                {projects.map((p) => (
                  <NavLink
                    key={p.id}
                    to={`/projects/${p.id}`}
                    onClick={() => setMobileNavOpen(false)}
                    className={({ isActive }) =>
                      cn(
                        'flex items-center justify-between rounded-md px-2.5 py-1.5 text-xs transition-colors',
                        isActive
                          ? 'bg-accent text-accent-foreground font-medium'
                          : 'text-muted-foreground hover:bg-muted hover:text-foreground',
                      )
                    }
                  >
                    <span className="truncate">{p.name}</span>
                    <span className="ml-2 shrink-0 font-mono text-[10px] opacity-70">
                      {p.projectKey}
                    </span>
                  </NavLink>
                ))}
              </div>
            )}
          </div>
        )}
      </nav>

      {/* User Footer */}
      {user && (
        <div className="border-t p-2.5">
          <Link
            to="/settings"
            onClick={() => setMobileNavOpen(false)}
            className={cn(
              'flex items-center rounded-lg p-2 transition-colors hover:bg-muted',
              collapsed ? 'justify-center' : 'gap-2.5',
            )}
            title={collapsed ? user.fullName : undefined}
          >
            <UserAvatar name={user.fullName} avatarUrl={user.avatarUrl} size="sm" />
            {!collapsed && (
              <div className="min-w-0 flex-1">
                <p className="truncate text-xs font-medium">{user.fullName}</p>
                <p className="truncate text-[11px] text-muted-foreground">{myRole || user.email}</p>
              </div>
            )}
          </Link>
        </div>
      )}
    </div>
  )

  return (
    <div className="flex min-h-screen bg-background text-foreground">
      {/* Desktop Sidebar */}
      <aside
        className={cn(
          'hidden shrink-0 border-r bg-card transition-[width] duration-200 lg:block',
          sidebarCollapsed ? 'w-16' : 'w-64',
        )}
      >
        {renderSidebar(sidebarCollapsed)}
      </aside>

      {/* Mobile Sidebar Drawer */}
      {mobileNavOpen && (
        <div
          className="fixed inset-0 z-50 flex lg:hidden"
          role="dialog"
          aria-modal="true"
          aria-label="Mobile navigation"
        >
          <div
            className="fixed inset-0 bg-black/50 backdrop-blur-[1px]"
            onClick={() => setMobileNavOpen(false)}
            aria-hidden="true"
          />
          <aside className="relative z-10 w-64 border-r bg-card shadow-xl">
            {renderSidebar(false)}
          </aside>
        </div>
      )}

      {/* Main Content Area */}
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-30 flex h-14 items-center justify-between gap-3 border-b bg-card/85 px-4 backdrop-blur-sm lg:px-6">
          <div className="flex min-w-0 items-center gap-2.5">
            <Button
              variant="ghost"
              size="icon"
              className="lg:hidden"
              onClick={() => setMobileNavOpen(true)}
              aria-label="Open navigation menu"
            >
              <Menu className="h-5 w-5" />
            </Button>
            <WorkspaceSwitcher />
            <nav
              aria-label="Breadcrumb"
              className="hidden items-center gap-1.5 text-xs text-muted-foreground xl:flex"
            >
              <ChevronRight className="h-3.5 w-3.5 shrink-0" />
              {breadcrumbs.map((crumb, idx) => (
                <span key={crumb.label} className="flex items-center gap-1.5">
                  {idx > 0 && <ChevronRight className="h-3 w-3" />}
                  {crumb.to ? (
                    <Link to={crumb.to} className="hover:text-foreground hover:underline">
                      {crumb.label}
                    </Link>
                  ) : (
                    <span className="font-medium text-foreground">{crumb.label}</span>
                  )}
                </span>
              ))}
            </nav>
          </div>

          <div className="flex shrink-0 items-center gap-2">
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => setCommandPaletteOpen(true)}
              aria-label="Open global search and command palette"
              className="h-8 gap-2 px-2.5 text-xs text-muted-foreground"
            >
              <Search className="h-3.5 w-3.5" />
              <span className="hidden md:inline">Search...</span>
              <kbd className="hidden rounded border bg-muted px-1.5 py-0.5 font-mono text-[10px] lg:inline">
                Ctrl K
              </kbd>
            </Button>

            {canWriteTasks && (
              <Button
                type="button"
                size="sm"
                onClick={() => setQuickCreateTaskOpen(true)}
                className="h-8 gap-1 px-2.5 text-xs"
              >
                <Plus className="h-3.5 w-3.5" />
                <span className="hidden sm:inline">New Task</span>
              </Button>
            )}

            <NotificationBell connectionState={realtimeConnectionState} />

            <Button
              variant="ghost"
              size="icon"
              onClick={toggleTheme}
              aria-label={`Switch to ${theme === 'light' ? 'dark' : 'light'} mode`}
              title={`Switch to ${theme === 'light' ? 'dark' : 'light'} mode`}
            >
              {theme === 'light' ? <Moon className="h-4 w-4" /> : <Sun className="h-4 w-4" />}
            </Button>

            {user && (
              <div className="relative border-l pl-2" ref={profileMenuRef}>
                <button
                  type="button"
                  onClick={() => setProfileMenuOpen((v) => !v)}
                  aria-expanded={profileMenuOpen}
                  aria-haspopup="menu"
                  aria-label="Open account menu"
                  className="flex items-center gap-2 rounded-md px-1.5 py-1 text-left transition-colors hover:bg-muted"
                >
                  <UserAvatar name={user.fullName} avatarUrl={user.avatarUrl} size="sm" />
                  <div className="hidden text-xs lg:block">
                    <p className="font-medium leading-none">{user.fullName}</p>
                    <p className="mt-0.5 text-[11px] text-muted-foreground">{user.email}</p>
                  </div>
                  <ChevronDown className="hidden h-3.5 w-3.5 text-muted-foreground lg:block" />
                </button>

                {profileMenuOpen && (
                  <div
                    role="menu"
                    aria-label="Account menu"
                    className="absolute right-0 mt-1.5 w-56 rounded-lg border bg-popover p-1.5 text-popover-foreground shadow-lg"
                  >
                    <div className="border-b px-2.5 py-2 text-xs">
                      <p className="font-medium">{user.fullName}</p>
                      <p className="truncate text-muted-foreground">{user.email}</p>
                      {myRole && (
                        <Badge variant="outline" className="mt-1.5 text-[10px]">
                          Role: {myRole}
                        </Badge>
                      )}
                    </div>
                    <div className="mt-1 space-y-0.5">
                      <Link
                        to="/settings"
                        role="menuitem"
                        onClick={() => setProfileMenuOpen(false)}
                        className="flex items-center gap-2 rounded-md px-2.5 py-1.5 text-xs hover:bg-muted"
                      >
                        <UserIcon className="h-3.5 w-3.5" />
                        Profile & Settings
                      </Link>
                      <Link
                        to="/workspaces"
                        role="menuitem"
                        onClick={() => setProfileMenuOpen(false)}
                        className="flex items-center gap-2 rounded-md px-2.5 py-1.5 text-xs hover:bg-muted"
                      >
                        <Layers className="h-3.5 w-3.5" />
                        Manage Workspaces
                      </Link>
                      <button
                        type="button"
                        role="menuitem"
                        onClick={() => void handleLogout()}
                        className="flex w-full items-center gap-2 rounded-md px-2.5 py-1.5 text-left text-xs text-destructive hover:bg-destructive/10"
                      >
                        <LogOut className="h-3.5 w-3.5" />
                        Sign Out
                      </button>
                    </div>
                  </div>
                )}
              </div>
            )}
          </div>
        </header>

        {user && !user.emailVerified && (
          <div className="flex flex-wrap items-center justify-between gap-2 border-b bg-amber-500/10 px-4 py-2 text-xs text-amber-800 dark:text-amber-300 lg:px-6">
            <span className="flex items-center gap-1.5">
              <MailWarning className="h-3.5 w-3.5 shrink-0" />
              Your email address ({user.email}) is not verified yet.
            </span>
            <Link to="/settings" className="font-medium underline">
              Verify in Settings
            </Link>
          </div>
        )}

        <main className="flex-1 p-4 lg:p-6">
          <Outlet />
        </main>
      </div>

      <CommandPalette
        onCreateProject={() => {
          if (!activeWorkspaceId) {
            toast.info('Select or create a workspace first')
            navigate('/workspaces')
            return
          }
          setCreateProjectOpen(true)
        }}
      />

      <QuickCreateTaskDialog open={quickCreateTaskOpen} onOpenChange={setQuickCreateTaskOpen} />

      {activeWorkspaceId && (
        <ProjectFormDialog
          open={createProjectOpen}
          onOpenChange={setCreateProjectOpen}
          workspaceId={activeWorkspaceId}
          members={membersQuery.data || []}
        />
      )}
    </div>
  )
}
