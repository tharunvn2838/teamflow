import { useQuery } from '@tanstack/react-query'
import { AlertCircle, CheckCircle2, Database, RefreshCw, Server, ShieldCheck } from 'lucide-react'
import { fetchSystemHealth } from '@/lib/api/health'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'

export function SystemFoundationPage() {
  const {
    data: healthResponse,
    isLoading,
    isFetching,
    isError,
    error,
    refetch,
  } = useQuery({
    queryKey: ['system-health'],
    queryFn: fetchSystemHealth,
    retry: 1,
  })

  const health = healthResponse?.data

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
        <div>
          <div className="flex items-center gap-2">
            <h1 className="text-2xl font-semibold tracking-tight">TeamFlow Platform Foundation</h1>
            <Badge variant="default">Phase 1</Badge>
          </div>
          <p className="mt-1 text-sm text-muted-foreground">
            Live verification of the Spring Boot REST API, PostgreSQL database connection, and
            Flyway migration state.
          </p>
        </div>

        <Button onClick={() => void refetch()} disabled={isFetching} variant="outline">
          <RefreshCw className={`h-4 w-4 ${isFetching ? 'animate-spin' : ''}`} />
          Re-check Connectivity
        </Button>
      </div>

      {isLoading && (
        <div className="grid gap-4 md:grid-cols-3">
          {[1, 2, 3].map((item) => (
            <Card key={item} className="animate-pulse">
              <CardHeader>
                <div className="h-4 w-28 rounded bg-muted" />
                <div className="mt-2 h-3 w-40 rounded bg-muted" />
              </CardHeader>
              <CardContent>
                <div className="h-6 w-20 rounded bg-muted" />
              </CardContent>
            </Card>
          ))}
        </div>
      )}

      {isError && (
        <Card className="border-destructive/40 bg-destructive/5">
          <CardHeader>
            <CardTitle className="flex items-center gap-2 text-destructive">
              <AlertCircle className="h-5 w-5" />
              Backend Connectivity Error
            </CardTitle>
            <CardDescription>
              Unable to reach <code>/api/v1/health</code>. Verify the Spring Boot backend and
              PostgreSQL service are running.
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-3">
            <p className="rounded-md border bg-background p-3 font-mono text-xs text-destructive">
              {error instanceof Error ? error.message : 'Unknown connection error'}
            </p>
            <Button size="sm" onClick={() => void refetch()}>
              Retry Connection
            </Button>
          </CardContent>
        </Card>
      )}

      {health && (
        <>
          <div className="grid gap-4 md:grid-cols-3">
            <Card>
              <CardHeader className="pb-3">
                <CardDescription className="flex items-center gap-1.5">
                  <Server className="h-4 w-4 text-primary" />
                  Backend API
                </CardDescription>
                <CardTitle className="text-xl">{health.service}</CardTitle>
              </CardHeader>
              <CardContent className="flex items-center justify-between">
                <Badge variant={health.status === 'UP' ? 'success' : 'destructive'}>
                  <CheckCircle2 className="mr-1 h-3 w-3" />
                  {health.status}
                </Badge>
                <span className="text-xs text-muted-foreground">
                  v{health.version} ({health.activeProfile})
                </span>
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="pb-3">
                <CardDescription className="flex items-center gap-1.5">
                  <Database className="h-4 w-4 text-primary" />
                  PostgreSQL Database
                </CardDescription>
                <CardTitle className="text-xl">{health.database.product}</CardTitle>
              </CardHeader>
              <CardContent className="flex items-center justify-between">
                <Badge variant={health.database.status === 'UP' ? 'success' : 'destructive'}>
                  {health.database.status}
                </Badge>
                <span className="text-xs text-muted-foreground">
                  {health.database.version || 'N/A'}
                </span>
              </CardContent>
            </Card>

            <Card>
              <CardHeader className="pb-3">
                <CardDescription className="flex items-center gap-1.5">
                  <ShieldCheck className="h-4 w-4 text-primary" />
                  Flyway Schema
                </CardDescription>
                <CardTitle className="text-xl">
                  Version {health.database.flywaySchemaVersion || 'N/A'}
                </CardTitle>
              </CardHeader>
              <CardContent className="flex items-center justify-between">
                <Badge variant="success">Verified</Badge>
                <span className="truncate font-mono text-[11px] text-muted-foreground">
                  {healthResponse?.correlationId || 'no-correlation-id'}
                </span>
              </CardContent>
            </Card>
          </div>

          <Card>
            <CardHeader>
              <CardTitle>Phase 1 Architecture & Roadmap Status</CardTitle>
              <CardDescription>
                Core foundation verified. Feature modules unlock sequentially across Phases 2–7.
              </CardDescription>
            </CardHeader>
            <CardContent>
              <div className="grid gap-3 text-sm sm:grid-cols-2">
                <div className="rounded-lg border p-3">
                  <p className="font-medium">Phase 2 — Authentication & Security</p>
                  <p className="mt-1 text-xs text-muted-foreground">
                    JWT access tokens, HttpOnly refresh token rotation, BCrypt, email verification,
                    password reset.
                  </p>
                </div>
                <div className="rounded-lg border p-3">
                  <p className="font-medium">Phase 3 — Workspaces & RBAC</p>
                  <p className="mt-1 text-xs text-muted-foreground">
                    Multi-tenant workspaces, invitations, OWNER/ADMIN/MEMBER/VIEWER role isolation.
                  </p>
                </div>
                <div className="rounded-lg border p-3">
                  <p className="font-medium">Phase 4 & 5 — Projects, Tasks & Kanban</p>
                  <p className="mt-1 text-xs text-muted-foreground">
                    Task CRUD, subtasks, labels, server-side search/pagination, drag-and-drop
                    dnd-kit board.
                  </p>
                </div>
                <div className="rounded-lg border p-3">
                  <p className="font-medium">Phase 6 & 7 — Collaboration, Analytics & CI/CD</p>
                  <p className="mt-1 text-xs text-muted-foreground">
                    Comments, mentions, notifications, PostgreSQL analytics charts, E2E tests &
                    production pipeline.
                  </p>
                </div>
              </div>
            </CardContent>
          </Card>
        </>
      )}
    </div>
  )
}
