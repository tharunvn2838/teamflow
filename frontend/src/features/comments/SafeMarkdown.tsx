import { Fragment } from 'react'
import type { CommentMention } from '@/types/api'

interface SafeMarkdownProps {
  content: string
  mentions?: CommentMention[]
}

const TOKEN_REGEX =
  /(@\[[^\]\r\n]{1,120}\]\([0-9a-fA-F-]{36}\)|\*\*[^*]+\*\*|\*[^*]+\*|`[^`]+`|\[[^\]\r\n]+\]\((https?:\/\/[^)\s]+|\/[^)\s]*)\))/g

/**
 * Pure React safe Markdown & @[Name](uuid) renderer without dangerouslySetInnerHTML.
 * Only renders whitelisted http/https/relative links and resolves mention display names
 * against current CommentMention metadata so renames stay up to date.
 */
export function SafeMarkdown({ content, mentions = [] }: SafeMarkdownProps) {
  const mentionLookup = new Map<string, CommentMention>()
  for (const m of mentions) {
    mentionLookup.set(m.userId.toLowerCase(), m)
  }

  const lines = content.split('\n')

  return (
    <div className="space-y-1 text-sm leading-relaxed break-words">
      {lines.map((line, lineIdx) => {
        const trimmed = line.trimStart()
        const isBullet = trimmed.startsWith('- ') || trimmed.startsWith('* ')
        const textToParse = isBullet ? trimmed.slice(2) : line
        const nodes = parseInline(textToParse, mentionLookup)

        if (isBullet) {
          return (
            <div key={lineIdx} className="flex items-start gap-2 pl-1">
              <span className="mt-1.5 h-1.5 w-1.5 shrink-0 rounded-full bg-muted-foreground" />
              <span>{nodes}</span>
            </div>
          )
        }
        return <p key={lineIdx}>{line === '' ? '\u00A0' : nodes}</p>
      })}
    </div>
  )
}

function parseInline(text: string, mentionLookup: Map<string, CommentMention>): React.ReactNode[] {
  const result: React.ReactNode[] = []
  let lastIndex = 0
  TOKEN_REGEX.lastIndex = 0
  let match: RegExpExecArray | null

  while ((match = TOKEN_REGEX.exec(text)) !== null) {
    if (match.index > lastIndex) {
      result.push(text.slice(lastIndex, match.index))
    }
    const token = match[0]
    const key = `${match.index}-${token.slice(0, 12)}`

    if (token.startsWith('@[')) {
      const m = /^@\[([^\]]+)\]\(([0-9a-fA-F-]{36})\)$/.exec(token)
      if (m) {
        const resolved = mentionLookup.get(m[2].toLowerCase())
        const label = resolved ? resolved.fullName : m[1]
        result.push(
          <span
            key={key}
            title={resolved?.email || undefined}
            className="inline-flex items-center rounded bg-primary/12 px-1.5 py-0.5 font-medium text-primary"
          >
            @{label}
          </span>,
        )
      } else {
        result.push(token)
      }
    } else if (token.startsWith('**') && token.endsWith('**')) {
      result.push(<strong key={key}>{token.slice(2, -2)}</strong>)
    } else if (token.startsWith('*') && token.endsWith('*')) {
      result.push(<em key={key}>{token.slice(1, -1)}</em>)
    } else if (token.startsWith('`') && token.endsWith('`')) {
      result.push(
        <code key={key} className="rounded bg-muted px-1 py-0.5 font-mono text-xs text-foreground">
          {token.slice(1, -1)}
        </code>,
      )
    } else if (token.startsWith('[')) {
      const lm = /^\[([^\]]+)\]\(([^)]+)\)$/.exec(token)
      if (lm) {
        result.push(
          <a
            key={key}
            href={lm[2]}
            target="_blank"
            rel="noopener noreferrer"
            className="text-primary underline underline-offset-2 hover:opacity-80"
          >
            {lm[1]}
          </a>,
        )
      } else {
        result.push(token)
      }
    } else {
      result.push(<Fragment key={key}>{token}</Fragment>)
    }

    lastIndex = TOKEN_REGEX.lastIndex
  }

  if (lastIndex < text.length) {
    result.push(text.slice(lastIndex))
  }

  return result
}
