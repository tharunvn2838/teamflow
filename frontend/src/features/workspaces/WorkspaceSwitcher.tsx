import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { Check, ChevronsUpDown, Layers, Plus, Settings2 } from 'lucide-react'
import { listWorkspacesApi } from '@/lib/api/workspaces'
import { useWorkspaceStore } from '@/features/workspaces/workspaceStore'
import { CreateWorkspaceDialog } from '@/features/workspaces/CreateWorkspaceDialog'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'

export function WorkspaceSwitcher() {
  const { activeWorkspaceId, setActiveWorkspaceId } = useWorkspaceStore()
  const [menuOpen, setMenuOpen] = useState(false)
  const [createOpen, setCreateOpen] = useState(false)

  const { data: workspaces = [], isLoading } = useQuery({
    queryKey: ['workspaces'],
    queryFn: listWorkspacesApi,
  })

  useEffect(() => {
    if (isLoading) return
    if (workspaces.length === 0) {
      if (activeWorkspaceId !== null) {
        setActiveWorkspaceId(null)
      }
      return
    }
    const stillMember = workspaces.some((ws) => ws.id === activeWorkspaceId)
    if (!stillMember) {
      setActiveWorkspaceId(workspaces[0].id)
    }
  }, [workspaces, activeWorkspaceId, isLoading, setActiveWorkspaceId])

  const activeWorkspace = workspaces.find((ws) => ws.id === activeWorkspaceId) || null

  return (
    <div className="relative min-w-0">
      <Button
        variant="outline"
        size="sm"
        onClick={() => setMenuOpen((prev) => !prev)}
        aria-expanded={menuOpen}
        aria-haspopup="listbox"
        className="flex max-w-[155px] items-center gap-2 sm:max-w-[195px] lg:max-w-[240px]"
      >
        <Layers className="h-3.5 w-3.5 shrink-0 text-primary" />
        <span className="truncate">
          {isLoading ? 'Loading...' : activeWorkspace ? activeWorkspace.name : 'No Workspace'}
        </span>
        {activeWorkspace && (
          <Badge variant="secondary" className="hidden px-1.5 py-0 text-[10px] sm:inline-flex">
            {activeWorkspace.currentUserRole}
          </Badge>
        )}
        <ChevronsUpDown className="h-3.5 w-3.5 shrink-0 opacity-60" />
      </Button>

      {menuOpen && (
        <>
          <div
            className="fixed inset-0 z-40"
            onClick={() => setMenuOpen(false)}
            aria-hidden="true"
          />
          <div
            role="listbox"
            aria-label="Switch workspace"
            className="absolute left-0 z-50 mt-2 w-72 rounded-xl border bg-card p-2 shadow-lg"
          >
            <p className="px-2 py-1 text-[11px] font-medium uppercase tracking-wider text-muted-foreground">
              Your Workspaces
            </p>
            <div className="mt-1 max-h-60 space-y-1 overflow-y-auto">
              {workspaces.length === 0 ? (
                <p className="px-2 py-3 text-xs text-muted-foreground">
                  You do not belong to any workspace yet.
                </p>
              ) : (
                workspaces.map((ws) => {
                  const selected = ws.id === activeWorkspace?.id
                  return (
                    <button
                      key={ws.id}
                      type="button"
                      onClick={() => {
                        setActiveWorkspaceId(ws.id)
                        setMenuOpen(false)
                      }}
                      className="flex w-full items-center justify-between rounded-lg px-2.5 py-2 text-left text-sm transition-colors hover:bg-muted"
                    >
                      <div className="min-w-0">
                        <p className="truncate font-medium">{ws.name}</p>
                        <p className="text-[11px] text-muted-foreground">
                          {ws.currentUserRole} · {ws.memberCount}{' '}
                          {ws.memberCount === 1 ? 'member' : 'members'}
                        </p>
                      </div>
                      {selected && <Check className="h-4 w-4 shrink-0 text-primary" />}
                    </button>
                  )
                })
              )}
            </div>

            <div className="mt-2 space-y-1 border-t pt-2">
              <button
                type="button"
                onClick={() => {
                  setMenuOpen(false)
                  setCreateOpen(true)
                }}
                className="flex w-full items-center gap-2 rounded-lg px-2.5 py-1.5 text-sm font-medium text-primary hover:bg-accent"
              >
                <Plus className="h-4 w-4" />
                Create Workspace
              </button>
              <Link
                to="/workspaces"
                onClick={() => setMenuOpen(false)}
                className="flex w-full items-center gap-2 rounded-lg px-2.5 py-1.5 text-sm text-muted-foreground hover:bg-muted hover:text-foreground"
              >
                <Settings2 className="h-4 w-4" />
                Manage All Workspaces
              </Link>
            </div>
          </div>
        </>
      )}

      <CreateWorkspaceDialog open={createOpen} onOpenChange={setCreateOpen} />
    </div>
  )
}
