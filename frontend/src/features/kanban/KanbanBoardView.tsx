import { useMemo, useState } from 'react'
import {
  DndContext,
  DragOverlay,
  KeyboardSensor,
  PointerSensor,
  TouchSensor,
  closestCorners,
  useDroppable,
  useSensor,
  useSensors,
  type DragEndEvent,
  type DragStartEvent,
} from '@dnd-kit/core'
import {
  SortableContext,
  sortableKeyboardCoordinates,
  verticalListSortingStrategy,
} from '@dnd-kit/sortable'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Plus, Search } from 'lucide-react'
import { toast } from 'sonner'
import { deleteTaskApi, listProjectTasksApi, moveTaskApi } from '@/lib/api/tasks'
import { extractApiErrorMessage } from '@/lib/api/client'
import type {
  Label,
  PageResponse,
  TaskItem,
  TaskPriority,
  TaskStatus,
  WorkspaceMember,
} from '@/types/api'
import { KanbanTaskCard } from '@/features/kanban/KanbanTaskCard'
import { ConfirmDialog } from '@/components/shared/ConfirmDialog'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Select } from '@/components/ui/select'
import { Skeleton } from '@/components/ui/skeleton'

interface KanbanBoardViewProps {
  projectId: string
  canWrite: boolean
  members: WorkspaceMember[]
  labels: Label[]
  onOpenTask: (taskId: string) => void
  onQuickAddInColumn: (status: TaskStatus) => void
}

const COLUMNS: { status: TaskStatus; title: string; dotClass: string }[] = [
  { status: 'TODO', title: 'To Do', dotClass: 'bg-slate-400' },
  { status: 'IN_PROGRESS', title: 'In Progress', dotClass: 'bg-blue-500' },
  { status: 'IN_REVIEW', title: 'In Review', dotClass: 'bg-violet-500' },
  { status: 'DONE', title: 'Done', dotClass: 'bg-emerald-500' },
]

function DroppableColumn({
  status,
  title,
  dotClass,
  tasks,
  canWrite,
  onOpenTask,
  onMoveToStatus,
  onDeleteTask,
  onQuickAdd,
}: {
  status: TaskStatus
  title: string
  dotClass: string
  tasks: TaskItem[]
  canWrite: boolean
  onOpenTask: (taskId: string) => void
  onMoveToStatus: (task: TaskItem, targetStatus: TaskStatus) => void
  onDeleteTask: (task: TaskItem) => void
  onQuickAdd: (status: TaskStatus) => void
}) {
  const { setNodeRef, isOver } = useDroppable({
    id: `column-${status}`,
    data: { type: 'column', status },
  })

  return (
    <section
      ref={setNodeRef}
      aria-label={`${title} column`}
      data-testid={`kanban-column-${status}`}
      className={`flex min-w-[290px] flex-1 flex-col rounded-xl border bg-muted/40 p-3 transition-colors ${
        isOver ? 'ring-2 ring-primary/50 bg-accent/30' : ''
      }`}
    >
      <div className="mb-3 flex items-center justify-between">
        <div className="flex items-center gap-2">
          <span className={`h-2.5 w-2.5 rounded-full ${dotClass}`} />
          <h2 className="text-sm font-semibold">{title}</h2>
          <Badge variant="secondary" className="px-1.5 py-0 text-[11px]">
            {tasks.length}
          </Badge>
        </div>

        {canWrite && (
          <Button
            size="icon"
            variant="ghost"
            className="h-7 w-7"
            onClick={() => onQuickAdd(status)}
            aria-label={`Quick create task in ${title}`}
            title={`Add task to ${title}`}
          >
            <Plus className="h-4 w-4" />
          </Button>
        )}
      </div>

      <SortableContext items={tasks.map((t) => t.id)} strategy={verticalListSortingStrategy}>
        <div className="flex min-h-[160px] flex-1 flex-col gap-2.5">
          {tasks.length === 0 ? (
            <div className="flex flex-1 items-center justify-center rounded-lg border border-dashed p-4 text-center text-xs text-muted-foreground">
              No tasks in {title}
            </div>
          ) : (
            tasks.map((task) => (
              <KanbanTaskCard
                key={task.id}
                task={task}
                canWrite={canWrite}
                onOpen={onOpenTask}
                onMoveToStatus={onMoveToStatus}
                onDelete={onDeleteTask}
              />
            ))
          )}
        </div>
      </SortableContext>
    </section>
  )
}

export function KanbanBoardView({
  projectId,
  canWrite,
  members,
  labels,
  onOpenTask,
  onQuickAddInColumn,
}: KanbanBoardViewProps) {
  const queryClient = useQueryClient()
  const [search, setSearch] = useState('')
  const [priorityFilter, setPriorityFilter] = useState<TaskPriority | ''>('')
  const [assigneeFilter, setAssigneeFilter] = useState('')
  const [labelFilter, setLabelFilter] = useState('')
  const [activeTask, setActiveTask] = useState<TaskItem | null>(null)
  const [announcement, setAnnouncement] = useState('')
  const [taskToDelete, setTaskToDelete] = useState<TaskItem | null>(null)

  const queryKey = useMemo(
    () => ['tasks', 'kanban', projectId, search, priorityFilter, assigneeFilter, labelFilter],
    [projectId, search, priorityFilter, assigneeFilter, labelFilter],
  )

  const boardQuery = useQuery({
    queryKey,
    queryFn: () =>
      listProjectTasksApi(projectId, {
        search,
        priority: priorityFilter,
        unassignedOnly: assigneeFilter === 'UNASSIGNED',
        assigneeId: assigneeFilter && assigneeFilter !== 'UNASSIGNED' ? assigneeFilter : undefined,
        labelIds: labelFilter ? [labelFilter] : undefined,
        page: 0,
        size: 100,
        sortBy: 'position',
        sortDir: 'asc',
      }),
    enabled: Boolean(projectId),
  })

  const sensors = useSensors(
    useSensor(PointerSensor, { activationConstraint: { distance: 5 } }),
    useSensor(TouchSensor, { activationConstraint: { delay: 180, tolerance: 5 } }),
    useSensor(KeyboardSensor, { coordinateGetter: sortableKeyboardCoordinates }),
  )

  const moveMutation = useMutation({
    mutationFn: ({
      taskId,
      targetStatus,
      targetIndex,
      version,
    }: {
      taskId: string
      targetStatus: TaskStatus
      targetIndex: number
      version: number
    }) => moveTaskApi(taskId, { targetStatus, targetIndex, version }),
    onMutate: async (variables) => {
      await queryClient.cancelQueries({ queryKey })
      const previous = queryClient.getQueryData<PageResponse<TaskItem>>(queryKey)

      if (previous) {
        const items = [...previous.items]
        const currentIdx = items.findIndex((t) => t.id === variables.taskId)
        if (currentIdx !== -1) {
          const moving = { ...items[currentIdx], status: variables.targetStatus }
          items.splice(currentIdx, 1)

          const targetSiblings = items.filter((t) => t.status === variables.targetStatus)
          const clampedIdx = Math.max(0, Math.min(variables.targetIndex, targetSiblings.length))
          const updatedPos =
            targetSiblings.length === 0
              ? 1000
              : clampedIdx === 0
                ? targetSiblings[0].position / 2
                : clampedIdx >= targetSiblings.length
                  ? targetSiblings[targetSiblings.length - 1].position + 1000
                  : (targetSiblings[clampedIdx - 1].position +
                      targetSiblings[clampedIdx].position) /
                    2

          moving.position = updatedPos
          items.push(moving)
          items.sort((a, b) => a.position - b.position)

          queryClient.setQueryData<PageResponse<TaskItem>>(queryKey, {
            ...previous,
            items,
          })
        }
      }

      return { previous }
    },
    onError: (err, _variables, context) => {
      if (context?.previous) {
        queryClient.setQueryData(queryKey, context.previous)
      }
      toast.error(extractApiErrorMessage(err, 'Failed to move task — reverted board change'))
    },
    onSuccess: (updated) => {
      setAnnouncement(`Moved ${updated.taskKey} to ${updated.status.replace('_', ' ')}`)
    },
    onSettled: () => {
      void queryClient.invalidateQueries({ queryKey: ['tasks'] })
      void queryClient.invalidateQueries({ queryKey: ['projects'] })
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] })
    },
  })

  const deleteMutation = useMutation({
    mutationFn: (taskId: string) => deleteTaskApi(taskId),
    onSuccess: () => {
      toast.success('Task deleted')
      setTaskToDelete(null)
      void queryClient.invalidateQueries({ queryKey: ['tasks'] })
      void queryClient.invalidateQueries({ queryKey: ['projects'] })
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] })
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const tasksByStatus = useMemo(() => {
    const grouped: Record<TaskStatus, TaskItem[]> = {
      TODO: [],
      IN_PROGRESS: [],
      IN_REVIEW: [],
      DONE: [],
    }
    for (const item of boardQuery.data?.items || []) {
      grouped[item.status].push(item)
    }
    for (const status of Object.keys(grouped) as TaskStatus[]) {
      grouped[status].sort((a, b) => a.position - b.position)
    }
    return grouped
  }, [boardQuery.data])

  const handleDragStart = (event: DragStartEvent) => {
    const task = event.active.data.current?.task as TaskItem | undefined
    if (task) {
      setActiveTask(task)
      setAnnouncement(`Picked up ${task.taskKey}`)
    }
  }

  const handleDragEnd = (event: DragEndEvent) => {
    setActiveTask(null)
    const { active, over } = event
    if (!over || !canWrite) return

    const draggedTask = (boardQuery.data?.items || []).find((t) => t.id === String(active.id))
    if (!draggedTask) return

    const overId = String(over.id)
    let targetStatus: TaskStatus = draggedTask.status
    let targetIndex = 0

    if (overId.startsWith('column-')) {
      targetStatus = overId.replace('column-', '') as TaskStatus
      targetIndex = tasksByStatus[targetStatus].filter((t) => t.id !== draggedTask.id).length
    } else {
      const overTask = (boardQuery.data?.items || []).find((t) => t.id === overId)
      if (!overTask) return
      targetStatus = overTask.status
      const columnTasks = tasksByStatus[targetStatus].filter((t) => t.id !== draggedTask.id)
      const overIndex = columnTasks.findIndex((t) => t.id === overTask.id)
      targetIndex = overIndex >= 0 ? overIndex : columnTasks.length
    }

    const currentSiblings = tasksByStatus[draggedTask.status]
    const currentIndex = currentSiblings.findIndex((t) => t.id === draggedTask.id)
    if (draggedTask.status === targetStatus && currentIndex === targetIndex) {
      return
    }

    moveMutation.mutate({
      taskId: draggedTask.id,
      targetStatus,
      targetIndex,
      version: draggedTask.version,
    })
  }

  const handleMoveToStatus = (task: TaskItem, targetStatus: TaskStatus) => {
    const targetIndex = tasksByStatus[targetStatus].length
    moveMutation.mutate({
      taskId: task.id,
      targetStatus,
      targetIndex,
      version: task.version,
    })
  }

  return (
    <div className="space-y-4">
      <div className="sr-only" aria-live="polite">
        {announcement}
      </div>

      {/* Board Filter Toolbar */}
      <div className="grid gap-3 rounded-xl border bg-card p-3 sm:grid-cols-2 lg:grid-cols-4">
        <div className="relative">
          <Search className="absolute left-3 top-2.5 h-4 w-4 text-muted-foreground" />
          <Input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Filter board tasks..."
            className="pl-9"
          />
        </div>

        <Select
          aria-label="Filter board by priority"
          value={priorityFilter}
          onChange={(e) => setPriorityFilter(e.target.value as TaskPriority | '')}
        >
          <option value="">All Priorities</option>
          <option value="URGENT">Urgent</option>
          <option value="HIGH">High</option>
          <option value="MEDIUM">Medium</option>
          <option value="LOW">Low</option>
        </Select>

        <Select
          aria-label="Filter board by assignee"
          value={assigneeFilter}
          onChange={(e) => setAssigneeFilter(e.target.value)}
        >
          <option value="">All Assignees</option>
          <option value="UNASSIGNED">Unassigned</option>
          {members.map((m) => (
            <option key={m.userId} value={m.userId}>
              {m.fullName}
            </option>
          ))}
        </Select>

        <Select
          aria-label="Filter board by label"
          value={labelFilter}
          onChange={(e) => setLabelFilter(e.target.value)}
        >
          <option value="">All Labels</option>
          {labels.map((l) => (
            <option key={l.id} value={l.id}>
              {l.name}
            </option>
          ))}
        </Select>
      </div>

      {boardQuery.isLoading ? (
        <div className="grid gap-4 md:grid-cols-4">
          {[1, 2, 3, 4].map((col) => (
            <Skeleton key={col} className="h-96 w-full rounded-xl" />
          ))}
        </div>
      ) : (
        <DndContext
          sensors={sensors}
          collisionDetection={closestCorners}
          onDragStart={handleDragStart}
          onDragEnd={handleDragEnd}
        >
          <div className="flex gap-4 overflow-x-auto pb-4">
            {COLUMNS.map((col) => (
              <DroppableColumn
                key={col.status}
                status={col.status}
                title={col.title}
                dotClass={col.dotClass}
                tasks={tasksByStatus[col.status]}
                canWrite={canWrite}
                onOpenTask={onOpenTask}
                onMoveToStatus={handleMoveToStatus}
                onDeleteTask={setTaskToDelete}
                onQuickAdd={onQuickAddInColumn}
              />
            ))}
          </div>

          <DragOverlay>
            {activeTask ? (
              <div className="w-[280px] rotate-1 opacity-95">
                <KanbanTaskCard
                  task={activeTask}
                  canWrite={canWrite}
                  onOpen={() => {}}
                  onMoveToStatus={() => {}}
                  onDelete={() => {}}
                />
              </div>
            ) : null}
          </DragOverlay>
        </DndContext>
      )}

      <ConfirmDialog
        open={Boolean(taskToDelete)}
        onOpenChange={(open) => !open && setTaskToDelete(null)}
        title={`Delete ${taskToDelete?.taskKey || 'task'}?`}
        description="This action permanently deletes the task and all subtasks."
        confirmLabel="Delete Task"
        isPending={deleteMutation.isPending}
        onConfirm={() => taskToDelete && deleteMutation.mutate(taskToDelete.id)}
      />
    </div>
  )
}
