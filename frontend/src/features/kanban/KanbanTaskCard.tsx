import { useState } from 'react'
import { useSortable } from '@dnd-kit/sortable'
import { CSS } from '@dnd-kit/utilities'
import { Calendar, CheckSquare, GripVertical, MoreHorizontal, Trash2 } from 'lucide-react'
import type { TaskItem, TaskStatus } from '@/types/api'
import { PriorityBadge } from '@/features/tasks/TaskBadges'
import { UserAvatar } from '@/components/shared/UserAvatar'
import { Badge } from '@/components/ui/badge'

interface KanbanTaskCardProps {
  task: TaskItem
  canWrite: boolean
  onOpen: (taskId: string) => void
  onMoveToStatus: (task: TaskItem, targetStatus: TaskStatus) => void
  onDelete: (task: TaskItem) => void
}

const MOVE_TARGETS: { status: TaskStatus; label: string }[] = [
  { status: 'TODO', label: 'To Do' },
  { status: 'IN_PROGRESS', label: 'In Progress' },
  { status: 'IN_REVIEW', label: 'In Review' },
  { status: 'DONE', label: 'Done' },
]

function isDueSoon(dueDate: string | null, status: TaskStatus): boolean {
  if (!dueDate || status === 'DONE') return false
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const target = new Date(dueDate + 'T00:00:00')
  const diffDays = (target.getTime() - today.getTime()) / (1000 * 60 * 60 * 24)
  return diffDays >= 0 && diffDays <= 2
}

export function KanbanTaskCard({
  task,
  canWrite,
  onOpen,
  onMoveToStatus,
  onDelete,
}: KanbanTaskCardProps) {
  const [menuOpen, setMenuOpen] = useState(false)

  const { attributes, listeners, setNodeRef, transform, transition, isDragging } = useSortable({
    id: task.id,
    disabled: !canWrite,
    data: {
      type: 'task',
      task,
    },
  })

  const style: React.CSSProperties = {
    transform: CSS.Transform.toString(transform),
    transition,
    opacity: isDragging ? 0.5 : 1,
  }

  const dueSoon = isDueSoon(task.dueDate, task.status)

  return (
    <div
      ref={setNodeRef}
      style={style}
      data-testid={`kanban-card-${task.taskKey}`}
      className={`group relative rounded-lg border bg-card p-3 shadow-sm transition-shadow hover:shadow-md ${
        task.priority === 'URGENT' ? 'border-l-4 border-l-red-500' : ''
      } ${task.status === 'DONE' ? 'opacity-85' : ''}`}
    >
      <div className="flex items-start justify-between gap-2">
        <div className="flex items-center gap-1.5">
          {canWrite && (
            <button
              type="button"
              {...attributes}
              {...listeners}
              aria-label={`Drag ${task.taskKey}`}
              className="cursor-grab rounded p-0.5 text-muted-foreground hover:bg-muted active:cursor-grabbing"
            >
              <GripVertical className="h-3.5 w-3.5" />
            </button>
          )}
          <span className="font-mono text-[11px] font-medium text-muted-foreground">
            {task.taskKey}
          </span>
        </div>

        <div className="relative flex items-center gap-1">
          <PriorityBadge priority={task.priority} />
          {canWrite && (
            <button
              type="button"
              aria-label={`Actions for ${task.taskKey}`}
              onClick={() => setMenuOpen((prev) => !prev)}
              className="rounded p-1 text-muted-foreground hover:bg-muted hover:text-foreground"
            >
              <MoreHorizontal className="h-3.5 w-3.5" />
            </button>
          )}

          {menuOpen && (
            <>
              <div
                className="fixed inset-0 z-20"
                onClick={() => setMenuOpen(false)}
                aria-hidden="true"
              />
              <div className="absolute right-0 top-7 z-30 w-44 rounded-lg border bg-card p-1 shadow-lg">
                <button
                  type="button"
                  onClick={() => {
                    setMenuOpen(false)
                    onOpen(task.id)
                  }}
                  className="w-full rounded px-2.5 py-1.5 text-left text-xs hover:bg-muted"
                >
                  Open Details
                </button>
                <div className="my-1 border-t" />
                <p className="px-2.5 py-1 text-[10px] font-medium uppercase text-muted-foreground">
                  Move to
                </p>
                {MOVE_TARGETS.filter((m) => m.status !== task.status).map((target) => (
                  <button
                    key={target.status}
                    type="button"
                    onClick={() => {
                      setMenuOpen(false)
                      onMoveToStatus(task, target.status)
                    }}
                    className="w-full rounded px-2.5 py-1.5 text-left text-xs hover:bg-muted"
                  >
                    {target.label}
                  </button>
                ))}
                <div className="my-1 border-t" />
                <button
                  type="button"
                  onClick={() => {
                    setMenuOpen(false)
                    onDelete(task)
                  }}
                  className="flex w-full items-center gap-1.5 rounded px-2.5 py-1.5 text-left text-xs text-destructive hover:bg-destructive/10"
                >
                  <Trash2 className="h-3 w-3" />
                  Delete Task
                </button>
              </div>
            </>
          )}
        </div>
      </div>

      <button
        type="button"
        onClick={() => onOpen(task.id)}
        className={`mt-2 block w-full text-left text-sm font-medium leading-snug hover:text-primary hover:underline ${
          task.status === 'DONE' ? 'line-through text-muted-foreground' : ''
        }`}
      >
        {task.title}
      </button>

      {task.labels.length > 0 && (
        <div className="mt-2 flex flex-wrap gap-1">
          {task.labels.slice(0, 3).map((lbl) => (
            <span
              key={lbl.id}
              className="inline-flex items-center gap-1 rounded-full border px-2 py-0 text-[10px]"
            >
              <span className="h-1.5 w-1.5 rounded-full" style={{ backgroundColor: lbl.color }} />
              {lbl.name}
            </span>
          ))}
        </div>
      )}

      <div className="mt-3 flex items-center justify-between gap-2 text-[11px] text-muted-foreground">
        <div className="flex items-center gap-2">
          {task.dueDate && (
            <span
              className={`inline-flex items-center gap-1 ${
                task.overdue
                  ? 'font-medium text-destructive'
                  : dueSoon
                    ? 'font-medium text-amber-600 dark:text-amber-400'
                    : ''
              }`}
            >
              <Calendar className="h-3 w-3" />
              {task.dueDate}
            </span>
          )}
          {task.overdue && (
            <Badge variant="destructive" className="px-1.5 py-0 text-[9px]">
              Overdue
            </Badge>
          )}
          {!task.overdue && dueSoon && (
            <Badge
              variant="outline"
              className="border-amber-500/40 px-1.5 py-0 text-[9px] text-amber-600 dark:text-amber-400"
            >
              Due Soon
            </Badge>
          )}
          {task.subtaskCount > 0 && (
            <span className="inline-flex items-center gap-1">
              <CheckSquare className="h-3 w-3" />
              {task.completedSubtaskCount}/{task.subtaskCount}
            </span>
          )}
        </div>

        {task.assigneeName ? (
          <UserAvatar name={task.assigneeName} size="xs" />
        ) : (
          <span className="rounded border px-1.5 py-0 text-[10px]">Unassigned</span>
        )}
      </div>
    </div>
  )
}
