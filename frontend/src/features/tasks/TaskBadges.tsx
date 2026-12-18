import {
  AlertOctagon,
  ArrowDown,
  ArrowUp,
  CheckCircle2,
  Circle,
  Clock,
  Eye,
  Minus,
} from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import type { ProjectStatus, TaskPriority, TaskStatus } from '@/types/api'

const TASK_STATUS_META: Record<
  TaskStatus,
  { label: string; variant: 'secondary' | 'default' | 'success'; icon: typeof Circle }
> = {
  TODO: { label: 'To Do', variant: 'secondary', icon: Circle },
  IN_PROGRESS: { label: 'In Progress', variant: 'default', icon: Clock },
  IN_REVIEW: { label: 'In Review', variant: 'default', icon: Eye },
  DONE: { label: 'Done', variant: 'success', icon: CheckCircle2 },
}

const PRIORITY_META: Record<
  TaskPriority,
  { label: string; className: string; icon: typeof Minus }
> = {
  URGENT: {
    label: 'Urgent',
    className: 'border-red-500/30 bg-red-500/10 text-red-700 dark:text-red-300',
    icon: AlertOctagon,
  },
  HIGH: {
    label: 'High',
    className: 'border-amber-500/30 bg-amber-500/10 text-amber-700 dark:text-amber-300',
    icon: ArrowUp,
  },
  MEDIUM: {
    label: 'Medium',
    className: 'border-indigo-500/30 bg-indigo-500/10 text-indigo-700 dark:text-indigo-300',
    icon: Minus,
  },
  LOW: {
    label: 'Low',
    className: 'border-border bg-muted text-muted-foreground',
    icon: ArrowDown,
  },
}

export function TaskStatusBadge({ status }: { status: TaskStatus }) {
  const meta = TASK_STATUS_META[status]
  const Icon = meta.icon
  return (
    <Badge variant={meta.variant} className="gap-1">
      <Icon className="h-3 w-3 shrink-0" aria-hidden="true" />
      <span>{meta.label}</span>
    </Badge>
  )
}

export function PriorityBadge({ priority }: { priority: TaskPriority }) {
  const meta = PRIORITY_META[priority]
  const Icon = meta.icon
  return (
    <Badge className={`gap-1 ${meta.className}`}>
      <Icon className="h-3 w-3 shrink-0" aria-hidden="true" />
      <span>{meta.label}</span>
    </Badge>
  )
}

export function ProjectStatusBadge({ status }: { status: ProjectStatus }) {
  const variant = status === 'ACTIVE' ? 'default' : status === 'COMPLETED' ? 'success' : 'secondary'
  return <Badge variant={variant}>{status.replace('_', ' ')}</Badge>
}
