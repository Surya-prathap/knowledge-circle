/**
 * Utilities for code blocks stored inside plain question and answer text.
 * A block is a fenced code block:
 *
 *   ```java
 *   System.out.println("hi");
 *   ```
 *
 * The text uses no HTML. Renderers must show code as text.
 */

export type CodeLanguageId =
  | 'java'
  | 'javascript'
  | 'typescript'
  | 'python'
  | 'c'
  | 'cpp'
  | 'sql'
  | 'html'
  | 'css'
  | 'json'

export interface CodeLanguage {
  id: CodeLanguageId
  label: string
}

export const CODE_LANGUAGES: readonly CodeLanguage[] = [
  { id: 'java', label: 'Java' },
  { id: 'javascript', label: 'JavaScript' },
  { id: 'typescript', label: 'TypeScript' },
  { id: 'python', label: 'Python' },
  { id: 'c', label: 'C' },
  { id: 'cpp', label: 'C++' },
  { id: 'sql', label: 'SQL' },
  { id: 'html', label: 'HTML' },
  { id: 'css', label: 'CSS' },
  { id: 'json', label: 'JSON' },
]

export type ContentSegment =
  | { type: 'text'; value: string }
  | { type: 'code'; language: CodeLanguageId | null; label: string; code: string }

const FENCE_OPEN = /^ {0,3}(`{3,})([^`]*)$/
const FENCE_CLOSE = /^ {0,3}(`{3,})[ \t]*$/

function languageById(value: string): CodeLanguage | undefined {
  const id = value.trim().toLowerCase()
  return CODE_LANGUAGES.find((language) => language.id === id)
}

function normalizeNewlines(text: string): string {
  return text.replace(/\r\n?/g, '\n')
}

/**
 * Splits stored content into text and code segments.
 * An opening fence without a valid closing fence is kept as plain text,
 * so malformed content never disappears or breaks the page.
 */
export function parseContent(content: string): ContentSegment[] {
  const normalized = normalizeNewlines(content ?? '')
  if (normalized === '') return []

  const lines = normalized.split('\n')
  const segments: ContentSegment[] = []
  let textLines: string[] = []

  function flushText() {
    if (textLines.length === 0) return
    const value = textLines.join('\n')
    if (value !== '') segments.push({ type: 'text', value })
    textLines = []
  }

  let index = 0
  while (index < lines.length) {
    const openMatch = FENCE_OPEN.exec(lines[index])
    if (!openMatch) {
      textLines.push(lines[index])
      index += 1
      continue
    }

    const fence = openMatch[1]
    const info = openMatch[2]

    // Find a closing fence with at least the same length.
    let closeIndex = -1
    for (let i = index + 1; i < lines.length; i += 1) {
      const closeMatch = FENCE_CLOSE.exec(lines[i])
      if (closeMatch && closeMatch[1].length >= fence.length) {
        closeIndex = i
        break
      }
    }

    if (closeIndex === -1) {
      // Incomplete fence: keep the remaining content as plain text.
      textLines.push(lines[index])
      index += 1
      continue
    }

    flushText()
    const languageToken = info.trim().split(/\s+/)[0] ?? ''
    const language = languageById(languageToken)
    const code = lines.slice(index + 1, closeIndex).join('\n')
    segments.push({
      type: 'code',
      language: language?.id ?? null,
      label: language?.label ?? 'Code',
      code,
    })
    index = closeIndex + 1
  }

  flushText()
  return segments
}

/**
 * Builds a fenced code block. If the code contains its own fence lines,
 * a longer fence is used so the block stays valid.
 */
export function buildCodeFence(language: CodeLanguageId | null, code: string): string {
  const normalized = normalizeNewlines(code)
  let longestRun = 2
  for (const line of normalized.split('\n')) {
    const match = /^ {0,3}(`+)/.exec(line)
    if (match) longestRun = Math.max(longestRun, match[1].length)
  }
  const fence = '`'.repeat(longestRun + 1)
  const body = normalized.replace(/\n+$/, '')
  const tag = language ?? ''
  return body === ''
    ? `${fence}${tag}\n${fence}`
    : `${fence}${tag}\n${body}\n${fence}`
}
