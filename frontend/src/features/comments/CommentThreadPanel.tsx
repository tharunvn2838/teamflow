import { useMemo, useRef, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  ChevronLeft,
  ChevronRight,
  CornerDownRight,
  Edit3,
  Loader2,
  MessageSquare,
  Send,
  Trash2,
} from 'lucide-react'
import { formatDistanceToNow } from 'date-fns'
import { toast } from 'sonner'
import {
  createCommentApi,
  deleteCommentApi,
  listCommentsApi,
  updateCommentApi,
} from '@/lib/api/collaboration'
import { extractApiErrorMessage } from '@/lib/api/client'
import { useAuthStore } from '@/features/auth/authStore'
import { SafeMarkdown } from '@/features/comments/SafeMarkdown'
import { UserAvatar } from '@/components/shared/UserAvatar'
import { ConfirmDialog } from '@/components/shared/ConfirmDialog'
import { EmptyState } from '@/components/shared/EmptyState'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { Textarea } from '@/components/ui/textarea'
import type { TaskComment, WorkspaceMember, WorkspaceRole } from '@/types/api'

interface CommentThreadPanelProps {
  taskId: string
  members: WorkspaceMember[]
  canWrite: boolean
  userRole?: WorkspaceRole
}

interface MentionComposerProps {
  value: string
  onChange: (next: string) => void
  members: WorkspaceMember[]
  placeholder: string
  ariaLabel: string
  disabled?: boolean
  submitLabel: string
  submitting?: boolean
  onSubmit: () => void
  onCancel?: () => void
}

function MentionComposer({
  value,
  onChange,
  members,
  placeholder,
  ariaLabel,
  disabled,
  submitLabel,
  submitting,
  onSubmit,
  onCancel,
}: MentionComposerProps) {
  const textareaRef = useRef<HTMLTextAreaElement | null>(null)
  const [mentionStart, setMentionStart] = useState<number | null>(null)
  const [mentionFilter, setMentionFilter] = useState('')
  const [activeIndex, setActiveIndex] = useState(0)

  const suggestions = useMemo(() => {
    if (mentionStart === null) return []
    const q = mentionFilter.toLowerCase()
    return members
      .filter(
        (m) => !q || m.fullName.toLowerCase().includes(q) || m.email.toLowerCase().includes(q),
      )
      .slice(0, 6)
  }, [members, mentionFilter, mentionStart])

  const handleTextChange = (e: React.ChangeEvent<HTMLTextAreaElement>) => {
    const next = e.target.value
    onChange(next)
    const cursor = e.target.selectionStart ?? next.length
    const beforeCursor = next.slice(0, cursor)
    const atMatch = /(^|\s)@([a-zA-Z0-9._ -]{0,30})$/.exec(beforeCursor)
    if (atMatch) {
      const start = cursor - atMatch[2].length - 1
      setMentionStart(start)
      setMentionFilter(atMatch[2].trim())
      setActiveIndex(0)
    } else {
      setMentionStart(null)
      setMentionFilter('')
    }
  }

  const insertMention = (member: WorkspaceMember) => {
    if (mentionStart === null) return
    const cursor = textareaRef.current?.selectionStart ?? value.length
    const prefix = value.slice(0, mentionStart)
    const suffix = value.slice(cursor)
    const token = `@[${member.fullName}](${member.userId}) `
    const updated = `${prefix}${token}${suffix}`
    onChange(updated)
    setMentionStart(null)
    setMentionFilter('')
    window.setTimeout(() => {
      textareaRef.current?.focus()
    }, 0)
  }

  const handleKeyDown = (e: React.KeyboardEvent<HTMLTextAreaElement>) => {
    if (mentionStart !== null && suggestions.length > 0) {
      if (e.key === 'ArrowDown') {
        e.preventDefault()
        setActiveIndex((prev) => (prev + 1) % suggestions.length)
        return
      }
      if (e.key === 'ArrowUp') {
        e.preventDefault()
        setActiveIndex((prev) => (prev - 1 + suggestions.length) % suggestions.length)
        return
      }
      if (e.key === 'Enter' || e.key === 'Tab') {
        e.preventDefault()
        insertMention(suggestions[activeIndex] || suggestions[0])
        return
      }
      if (e.key === 'Escape') {
        e.preventDefault()
        setMentionStart(null)
        return
      }
    }
    if ((e.ctrlKey || e.metaKey) && e.key === 'Enter' && value.trim()) {
      e.preventDefault()
      onSubmit()
    }
  }

  return (
    <div className="relative space-y-2">
      <Textarea
        ref={textareaRef}
        rows={3}
        value={value}
        onChange={handleTextChange}
        onKeyDown={handleKeyDown}
        placeholder={placeholder}
        aria-label={ariaLabel}
        disabled={disabled || submitting}
      />

      {mentionStart !== null && suggestions.length > 0 && (
        <div
          role="listbox"
          aria-label="Mention workspace member"
          className="absolute bottom-full left-0 z-40 mb-1 w-full max-w-xs rounded-lg border bg-popover p-1 shadow-lg"
        >
          {suggestions.map((m, idx) => (
            <button
              key={m.userId}
              type="button"
              role="option"
              aria-selected={idx === activeIndex}
              onMouseDown={(e) => {
                e.preventDefault()
                insertMention(m)
              }}
              className={`flex w-full items-center gap-2 rounded-md px-2.5 py-1.5 text-left text-xs ${
                idx === activeIndex ? 'bg-accent text-accent-foreground' : 'hover:bg-muted'
              }`}
            >
              <UserAvatar name={m.fullName} avatarUrl={m.avatarUrl} size="xs" />
              <div className="min-w-0">
                <p className="truncate font-medium">{m.fullName}</p>
                <p className="truncate text-[10px] text-muted-foreground">{m.email}</p>
              </div>
            </button>
          ))}
        </div>
      )}

      <div className="flex items-center justify-between text-[11px] text-muted-foreground">
        <span>Supports Markdown and @mentions · Ctrl+Enter to send</span>
        <div className="flex items-center gap-1.5">
          {onCancel && (
            <Button type="button" size="sm" variant="ghost" onClick={onCancel}>
              Cancel
            </Button>
          )}
          <Button
            type="button"
            size="sm"
            disabled={!value.trim() || disabled || submitting}
            onClick={onSubmit}
          >
            {submitting ? (
              <Loader2 className="h-3.5 w-3.5 animate-spin" />
            ) : (
              <Send className="h-3.5 w-3.5" />
            )}
            {submitLabel}
          </Button>
        </div>
      </div>
    </div>
  )
}

export function CommentThreadPanel({
  taskId,
  members,
  canWrite,
  userRole,
}: CommentThreadPanelProps) {
  const queryClient = useQueryClient()
  const currentUserId = useAuthStore((s) => s.user?.id)
  const [page, setPage] = useState(0)
  const [newCommentBody, setNewCommentBody] = useState('')
  const [replyTargetId, setReplyTargetId] = useState<string | null>(null)
  const [replyBody, setReplyBody] = useState('')
  const [editingId, setEditingId] = useState<string | null>(null)
  const [editBody, setEditBody] = useState('')
  const [deleteTarget, setDeleteTarget] = useState<TaskComment | null>(null)

  const canModerate = userRole === 'OWNER' || userRole === 'ADMIN'

  const commentsQuery = useQuery({
    queryKey: ['tasks', 'comments', taskId, page],
    queryFn: () => listCommentsApi(taskId, page, 10),
    enabled: Boolean(taskId),
  })

  const refreshDiscussion = () => {
    void queryClient.invalidateQueries({ queryKey: ['tasks', 'comments', taskId] })
    void queryClient.invalidateQueries({ queryKey: ['activity'] })
  }

  const createMutation = useMutation({
    mutationFn: (payload: { body: string; parentCommentId?: string | null }) =>
      createCommentApi(taskId, payload),
    onSuccess: (_, vars) => {
      if (vars.parentCommentId) {
        setReplyTargetId(null)
        setReplyBody('')
      } else {
        setNewCommentBody('')
      }
      toast.success('Comment posted')
      refreshDiscussion()
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const updateMutation = useMutation({
    mutationFn: ({ commentId, body }: { commentId: string; body: string }) =>
      updateCommentApi(commentId, { body }),
    onSuccess: () => {
      setEditingId(null)
      setEditBody('')
      toast.success('Comment updated')
      refreshDiscussion()
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const deleteMutation = useMutation({
    mutationFn: (commentId: string) => deleteCommentApi(commentId),
    onSuccess: () => {
      setDeleteTarget(null)
      toast.success('Comment removed')
      refreshDiscussion()
    },
    onError: (err) => toast.error(extractApiErrorMessage(err)),
  })

  const renderComment = (comment: TaskComment, isReply = false) => {
    const isAuthor = comment.authorId === currentUserId
    const canEdit = isAuthor && canWrite
    const canDelete = (isAuthor && canWrite) || canModerate
    const isEditing = editingId === comment.id

    return (
      <div
        key={comment.id}
        className={`rounded-lg border p-3 ${isReply ? 'ml-6 bg-muted/25' : 'bg-card'}`}
      >
        <div className="flex items-start justify-between gap-2">
          <div className="flex items-center gap-2">
            <UserAvatar name={comment.authorName} avatarUrl={comment.authorAvatarUrl} size="xs" />
            <div>
              <div className="flex flex-wrap items-center gap-1.5 text-xs">
                <span className="font-medium">{comment.authorName}</span>
                <span
                  className="text-muted-foreground"
                  title={new Date(comment.createdAt).toLocaleString()}
                >
                  {formatDistanceToNow(new Date(comment.createdAt), { addSuffix: true })}
                </span>
                {comment.edited && (
                  <span
                    className="rounded bg-muted px-1.5 py-0.2 text-[10px] text-muted-foreground"
                    title={
                      comment.editedAt
                        ? `Edited ${new Date(comment.editedAt).toLocaleString()}`
                        : undefined
                    }
                  >
                    edited
                  </span>
                )}
              </div>
            </div>
          </div>

          <div className="flex items-center gap-1">
            {!isReply && canWrite && (
              <Button
                type="button"
                variant="ghost"
                size="sm"
                className="h-6 px-2 text-[11px]"
                onClick={() => {
                  setReplyTargetId(replyTargetId === comment.id ? null : comment.id)
                  setReplyBody('')
                }}
              >
                <CornerDownRight className="h-3 w-3" />
                Reply
              </Button>
            )}
            {canEdit && (
              <Button
                type="button"
                variant="ghost"
                size="icon"
                className="h-6 w-6"
                aria-label="Edit comment"
                onClick={() => {
                  setEditingId(comment.id)
                  setEditBody(comment.body)
                }}
              >
                <Edit3 className="h-3 w-3" />
              </Button>
            )}
            {canDelete && (
              <Button
                type="button"
                variant="ghost"
                size="icon"
                className="h-6 w-6 text-destructive"
                aria-label="Delete comment"
                onClick={() => setDeleteTarget(comment)}
              >
                <Trash2 className="h-3 w-3" />
              </Button>
            )}
          </div>
        </div>

        <div className="mt-2">
          {isEditing ? (
            <MentionComposer
              value={editBody}
              onChange={setEditBody}
              members={members}
              placeholder="Update comment..."
              ariaLabel="Edit comment body"
              submitLabel="Save"
              submitting={updateMutation.isPending}
              onSubmit={() => updateMutation.mutate({ commentId: comment.id, body: editBody })}
              onCancel={() => {
                setEditingId(null)
                setEditBody('')
              }}
            />
          ) : (
            <SafeMarkdown content={comment.body} mentions={comment.mentions} />
          )}
        </div>

        {comment.replies.length > 0 && (
          <div className="mt-3 space-y-2 border-t pt-2.5">
            {comment.replies.map((reply) => renderComment(reply, true))}
          </div>
        )}

        {!isReply && replyTargetId === comment.id && (
          <div className="mt-3 border-t pt-3 pl-4">
            <MentionComposer
              value={replyBody}
              onChange={setReplyBody}
              members={members}
              placeholder={`Reply to ${comment.authorName}... Type @ to mention`}
              ariaLabel="Write a reply"
              submitLabel="Reply"
              submitting={createMutation.isPending}
              onSubmit={() =>
                createMutation.mutate({
                  body: replyBody,
                  parentCommentId: comment.id,
                })
              }
              onCancel={() => {
                setReplyTargetId(null)
                setReplyBody('')
              }}
            />
          </div>
        )}
      </div>
    )
  }

  const pageData = commentsQuery.data

  return (
    <div className="space-y-4">
      {canWrite ? (
        <MentionComposer
          value={newCommentBody}
          onChange={setNewCommentBody}
          members={members}
          placeholder="Write a comment... Use Markdown or type @ to mention a teammate"
          ariaLabel="New comment"
          submitLabel="Comment"
          submitting={createMutation.isPending}
          onSubmit={() => createMutation.mutate({ body: newCommentBody })}
        />
      ) : (
        <p className="rounded-md border bg-muted/30 px-3 py-2 text-xs text-muted-foreground">
          Read-only access: only workspace members and admins can post comments.
        </p>
      )}

      {commentsQuery.isLoading ? (
        <div className="space-y-2">
          <Skeleton className="h-20 w-full rounded-lg" />
          <Skeleton className="h-20 w-full rounded-lg" />
        </div>
      ) : commentsQuery.isError ? (
        <p className="rounded-md border border-destructive/30 bg-destructive/5 p-3 text-xs text-destructive">
          Unable to load comments right now.
        </p>
      ) : !pageData || pageData.items.length === 0 ? (
        <EmptyState
          icon={MessageSquare}
          title="No comments yet"
          description="Start the discussion or type @ to loop in a teammate."
        />
      ) : (
        <div className="space-y-3">
          {pageData.items.map((comment) => renderComment(comment, false))}

          {pageData.totalPages > 1 && (
            <div className="flex items-center justify-between pt-1 text-xs text-muted-foreground">
              <span>
                Page {pageData.page + 1} of {pageData.totalPages} ({pageData.totalElements} threads)
              </span>
              <div className="flex items-center gap-1.5">
                <Button
                  size="sm"
                  variant="outline"
                  disabled={pageData.first}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                >
                  <ChevronLeft className="h-3.5 w-3.5" />
                  Prev
                </Button>
                <Button
                  size="sm"
                  variant="outline"
                  disabled={pageData.last}
                  onClick={() => setPage((p) => p + 1)}
                >
                  Next
                  <ChevronRight className="h-3.5 w-3.5" />
                </Button>
              </div>
            </div>
          )}
        </div>
      )}

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        onOpenChange={(open) => !open && setDeleteTarget(null)}
        title="Delete Comment"
        description="Delete this comment permanently? Any replies under this comment will also be removed."
        confirmLabel="Delete Comment"
        destructive
        isPending={deleteMutation.isPending}
        onConfirm={() => deleteTarget && deleteMutation.mutate(deleteTarget.id)}
      />
    </div>
  )
}
