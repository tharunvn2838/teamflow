import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { CheckCircle2, Circle, Flag, Plus, Trash2 } from 'lucide-react'
import { toast } from 'sonner'
import {
  createMilestoneApi,
  deleteMilestoneApi,
  listProjectMilestonesApi,
  updateMilestoneApi,
} from '@/lib/api/collaboration'
import { extractApiErrorMessage } from '@/lib/api/client'
import { ConfirmDialog } from '@/components/shared/ConfirmDialog'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'
import type { MilestoneItem } from '@/types/api'

interface ProjectMilestonesPanelProps {
  projectId: string
  canManage: boolean
}

export function ProjectMilestonesPanel({ projectId, canManage }: ProjectMilestonesPanelProps) {
  const queryClient = useQueryClient()
  const [title, setTitle] = useState('')
  const [targetDate, setTargetDate] = useState('')
  const [deleteTarget, setDeleteTarget] = useState<MilestoneItem | null>(null)

  const milestonesQuery = useQuery({
    queryKey: ['projects', 'milestones', projectId],
    queryFn: () => listProjectMilestonesApi(projectId),
    enabled: Boolean(projectId),
  })

  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: ['projects', 'milestones', projectId] })
    void queryClient.invalidateQueries({ queryKey: ['calendar'] })
    void queryClient.invalidateQueries({ queryKey: ['activity'] })
    void queryClient.invalidateQueries({ queryKey: ['analytics'] })
  }

  const createMutation = useMutation({
    mutationFn: () =>
      createMilestoneApi(projectId, {
        title: title.trim(),
        targetDate,
      }),
    onSuccess: () => {
      setTitle('')
      setTargetDate('')
      toast.success('Milestone created')
      refresh()
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const toggleMutation = useMutation({
    mutationFn: (m: MilestoneItem) => updateMilestoneApi(m.id, { completed: !m.completed }),
    onSuccess: () => {
      toast.success('Milestone updated')
      refresh()
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const deleteMutation = useMutation({
    mutationFn: (id: string) => deleteMilestoneApi(id),
    onSuccess: () => {
      setDeleteTarget(null)
      toast.success('Milestone deleted')
      refresh()
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const milestones = milestonesQuery.data || []

  return (
    <Card>
      <CardHeader>
        <CardTitle className="flex items-center gap-2 text-base">
          <Flag className="h-4 w-4 text-primary" />
          Project Milestones ({milestones.length})
        </CardTitle>
        <CardDescription>
          Key delivery dates visible on both Project Overview and Calendar.
        </CardDescription>
      </CardHeader>
      <CardContent className="space-y-3">
        {milestonesQuery.isLoading ? (
          <div className="space-y-2">
            <Skeleton className="h-10 w-full" />
            <Skeleton className="h-10 w-full" />
          </div>
        ) : milestones.length === 0 ? (
          <p className="text-xs text-muted-foreground">No milestones defined yet.</p>
        ) : (
          <div className="space-y-2">
            {milestones.map((m) => (
              <div
                key={m.id}
                className="flex items-center justify-between gap-2 rounded-md border px-3 py-2 text-xs"
              >
                <div className="flex min-w-0 items-center gap-2">
                  <button
                    type="button"
                    disabled={!canManage || toggleMutation.isPending}
                    onClick={() => toggleMutation.mutate(m)}
                    aria-label={`Toggle milestone ${m.title}`}
                    className="shrink-0 text-primary disabled:cursor-default disabled:opacity-70"
                  >
                    {m.completed ? (
                      <CheckCircle2 className="h-4 w-4 text-emerald-600" />
                    ) : (
                      <Circle className="h-4 w-4 text-muted-foreground" />
                    )}
                  </button>
                  <div className="min-w-0">
                    <p
                      className={`truncate font-medium ${
                        m.completed ? 'line-through text-muted-foreground' : ''
                      }`}
                    >
                      {m.title}
                    </p>
                    <p className="text-[11px] text-muted-foreground">Target: {m.targetDate}</p>
                  </div>
                </div>
                <div className="flex items-center gap-1.5">
                  <Badge variant={m.completed ? 'success' : 'secondary'}>
                    {m.completed ? 'Completed' : 'Planned'}
                  </Badge>
                  {canManage && (
                    <Button
                      size="icon"
                      variant="ghost"
                      className="h-7 w-7"
                      onClick={() => setDeleteTarget(m)}
                      aria-label={`Delete milestone ${m.title}`}
                    >
                      <Trash2 className="h-3.5 w-3.5 text-destructive" />
                    </Button>
                  )}
                </div>
              </div>
            ))}
          </div>
        )}

        {canManage && (
          <form
            onSubmit={(e) => {
              e.preventDefault()
              if (title.trim() && targetDate) {
                createMutation.mutate()
              }
            }}
            className="flex flex-wrap gap-2 border-t pt-3"
          >
            <Input
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder="New milestone title"
              className="flex-1 min-w-[160px]"
            />
            <Input
              type="date"
              aria-label="Milestone target date"
              value={targetDate}
              onChange={(e) => setTargetDate(e.target.value)}
              className="w-40"
            />
            <Button
              type="submit"
              size="sm"
              variant="outline"
              disabled={!title.trim() || !targetDate || createMutation.isPending}
            >
              <Plus className="h-3.5 w-3.5" />
              Add
            </Button>
          </form>
        )}
      </CardContent>

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        onOpenChange={(open) => !open && setDeleteTarget(null)}
        title="Delete Milestone"
        description={`Remove milestone "${deleteTarget?.title || ''}"?`}
        confirmLabel="Delete"
        destructive
        isPending={deleteMutation.isPending}
        onConfirm={() => deleteTarget && deleteMutation.mutate(deleteTarget.id)}
      />
    </Card>
  )
}
