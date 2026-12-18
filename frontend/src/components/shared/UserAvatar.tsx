import { cn } from '@/lib/utils'

interface UserAvatarProps {
  name?: string | null
  avatarUrl?: string | null
  size?: 'xs' | 'sm' | 'md'
  className?: string
}

function getInitials(name?: string | null): string {
  if (!name || !name.trim()) return '?'
  const parts = name.trim().split(/\s+/)
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase()
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase()
}

const SIZES = {
  xs: 'h-5 w-5 text-[10px]',
  sm: 'h-7 w-7 text-xs',
  md: 'h-9 w-9 text-sm',
}

export function UserAvatar({ name, avatarUrl, size = 'sm', className }: UserAvatarProps) {
  if (avatarUrl) {
    return (
      <img
        src={avatarUrl}
        alt={name || 'User avatar'}
        className={cn('shrink-0 rounded-full border object-cover', SIZES[size], className)}
      />
    )
  }

  return (
    <span
      title={name || 'Unassigned'}
      aria-label={name || 'Unassigned'}
      className={cn(
        'inline-flex shrink-0 items-center justify-center rounded-full border bg-primary/10 font-semibold text-primary',
        SIZES[size],
        className,
      )}
    >
      {getInitials(name)}
    </span>
  )
}
