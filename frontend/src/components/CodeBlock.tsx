import { useEffect, useRef, useState } from 'react'
import Prism from 'prismjs/components/prism-core'
import 'prismjs/components/prism-markup'
import 'prismjs/components/prism-css'
import 'prismjs/components/prism-clike'
import 'prismjs/components/prism-javascript'
import 'prismjs/components/prism-typescript'
import 'prismjs/components/prism-java'
import 'prismjs/components/prism-python'
import 'prismjs/components/prism-c'
import 'prismjs/components/prism-cpp'
import 'prismjs/components/prism-sql'
import 'prismjs/components/prism-json'
import { CODE_LANGUAGES } from '../utils/codeBlocks'
import type { CodeLanguageId } from '../utils/codeBlocks'
import Icon from './Icon'
import './CodeBlock.css'

interface CodeBlockProps {
  code: string
  language?: CodeLanguageId | null
  /** Display label. Defaults to the language name, or "Code" for unknown languages. */
  label?: string
}

const PRISM_GRAMMAR: Record<CodeLanguageId, string> = {
  java: 'java',
  javascript: 'javascript',
  typescript: 'typescript',
  python: 'python',
  c: 'c',
  cpp: 'cpp',
  sql: 'sql',
  html: 'markup',
  css: 'css',
  json: 'json',
}

const COPIED_RESET_MS = 2000
const COPY_ERROR_RESET_MS = 2500

/**
 * Code block with syntax highlighting, language label, copy button
 * and horizontal scrolling. Code is always shown as text, never executed.
 */
function CodeBlock({ code, language = null, label }: CodeBlockProps) {
  const codeRef = useRef<HTMLElement>(null)
  const timerRef = useRef<number | null>(null)
  const [copyStatus, setCopyStatus] = useState<'idle' | 'copied' | 'error'>('idle')

  const resolvedLabel =
    label ??
    CODE_LANGUAGES.find((item) => item.id === language)?.label ??
    'Code'

  // Highlight the React-owned element. Prism only escapes and wraps text tokens.
  useEffect(() => {
    const element = codeRef.current
    if (!element) return

    element.textContent = code
    element.className = ''

    const grammarName = language ? PRISM_GRAMMAR[language] : ''
    const grammar = grammarName ? Prism.languages[grammarName] : undefined
    if (grammar) {
      element.className = `language-${grammarName}`
      Prism.highlightElement(element)
    }
    return () => {
      // Clear old highlight markup before the next render.
      element.textContent = ''
    }
  }, [code, language])

  useEffect(() => {
    return () => {
      if (timerRef.current !== null) window.clearTimeout(timerRef.current)
    }
  }, [])

  function resetStatusLater(status: 'copied' | 'error') {
    if (timerRef.current !== null) window.clearTimeout(timerRef.current)
    timerRef.current = window.setTimeout(
      () => {
        setCopyStatus('idle')
        timerRef.current = null
      },
      status === 'copied' ? COPIED_RESET_MS : COPY_ERROR_RESET_MS,
    )
  }

  async function handleCopy() {
    try {
      if (!navigator.clipboard?.writeText) {
        throw new Error('Clipboard API is not available.')
      }
      await navigator.clipboard.writeText(code)
      setCopyStatus('copied')
      resetStatusLater('copied')
    } catch {
      setCopyStatus('error')
      resetStatusLater('error')
    }
  }

  return (
    <div className="codeblock">
      <div className="codeblock__bar">
        <span className="codeblock__lang">{resolvedLabel}</span>
        <button
          type="button"
          className={`codeblock__copy${copyStatus === 'copied' ? ' codeblock__copy--done' : ''}`}
          onClick={() => void handleCopy()}
          aria-label={copyStatus === 'copied' ? 'Code copied' : 'Copy code'}
        >
          <Icon name={copyStatus === 'copied' ? 'check' : 'file-text'} size={14} />
          {copyStatus === 'copied' ? 'Copied!' : copyStatus === 'error' ? 'Copy failed' : 'Copy Code'}
        </button>
      </div>
      <pre className="codeblock__pre" tabIndex={0}>
        <code ref={codeRef} className="codeblock__code" />
      </pre>
      {copyStatus === 'error' && (
        <p className="codeblock__note" role="alert">
          Could not copy to the clipboard. Select the code and copy it manually.
        </p>
      )}
    </div>
  )
}

export default CodeBlock
