import { useEffect, useId, useRef, useState } from 'react'
import type { ChangeEvent, TextareaHTMLAttributes } from 'react'
import { CODE_LANGUAGES, buildCodeFence } from '../utils/codeBlocks'
import type { CodeLanguageId } from '../utils/codeBlocks'
import './CodeTextarea.css'

interface CodeTextareaProps
  extends Omit<TextareaHTMLAttributes<HTMLTextAreaElement>, 'value' | 'onChange'> {
  value: string
  onChange: (event: ChangeEvent<HTMLTextAreaElement>) => void
}

interface SelectionRange {
  start: number
  end: number
}

function clampRange(value: string, selection: SelectionRange): SelectionRange {
  const max = value.length
  const start = Math.min(Math.max(selection.start, 0), max)
  const end = Math.min(Math.max(selection.end, start), max)
  return { start, end }
}

/**
 * Wraps a controlled textarea and adds an Insert Code button.
 * The textarea keeps all normal props and behaviour. Code blocks are
 * inserted as plain fenced text at the saved cursor position.
 */
function CodeTextarea({
  value,
  onChange,
  className = '',
  disabled = false,
  rows = 4,
  ...rest
}: CodeTextareaProps) {
  const textareaRef = useRef<HTMLTextAreaElement>(null)
  const pendingCursorRef = useRef<number | null>(null)
  const panelId = useId()
  const languageId = `${panelId}-language`
  const codeId = `${panelId}-code`

  const [open, setOpen] = useState(false)
  const [language, setLanguage] = useState<CodeLanguageId>(CODE_LANGUAGES[0].id)
  const [code, setCode] = useState('')
  const [error, setError] = useState('')
  const [savedSelection, setSavedSelection] = useState<SelectionRange>({
    start: 0,
    end: 0,
  })

  // Move the cursor after React applies the new controlled value.
  useEffect(() => {
    const pending = pendingCursorRef.current
    const element = textareaRef.current
    if (pending === null || !element) return
    pendingCursorRef.current = null
    const position = Math.min(pending, element.value.length)
    element.focus()
    element.setSelectionRange(position, position)
  }, [value])

  function readSelection(): SelectionRange {
    const element = textareaRef.current
    if (!element) {
      return { start: value.length, end: value.length }
    }
    return clampRange(value, {
      start: element.selectionStart ?? value.length,
      end: element.selectionEnd ?? value.length,
    })
  }

  function handleTogglePanel() {
    if (disabled) return
    if (open) {
      closePanel()
      return
    }
    setSavedSelection(readSelection())
    setCode('')
    setError('')
    setOpen(true)
  }

  function closePanel() {
    setOpen(false)
    setError('')
    const element = textareaRef.current
    if (element) {
      const { start, end } = savedSelection
      element.focus()
      element.setSelectionRange(start, end)
    }
  }

  function emitChange(nextValue: string) {
    const synthetic = {
      target: {
        value: nextValue,
        name: rest.name ?? '',
        id: rest.id ?? '',
      },
      currentTarget: {
        value: nextValue,
        name: rest.name ?? '',
        id: rest.id ?? '',
      },
    }
    onChange(synthetic as unknown as ChangeEvent<HTMLTextAreaElement>)
  }

  function handleInsert() {
    if (code.trim() === '') {
      setError('Enter code to insert.')
      return
    }

    const { start, end } = clampRange(value, savedSelection)
    const before = value.slice(0, start)
    const after = value.slice(end)
    const fence = buildCodeFence(language, code)

    // Keep the fence on its own lines without removing existing text.
    const prefix =
      before === '' ? '' : before.endsWith('\n\n') ? '' : before.endsWith('\n') ? '\n' : '\n\n'
    const suffix =
      after === '' ? '' : after.startsWith('\n\n') ? '' : after.startsWith('\n') ? '\n' : '\n\n'

    const inserted = `${prefix}${fence}${suffix}`
    const nextValue = `${before}${inserted}${after}`
    const cursor = before.length + prefix.length + fence.length

    pendingCursorRef.current = cursor
    emitChange(nextValue)
    setOpen(false)
    setCode('')
    setError('')
  }

  return (
    <div className="code-textarea">
      <textarea
        {...rest}
        ref={textareaRef}
        rows={rows}
        value={value}
        onChange={onChange}
        disabled={disabled}
        className={`code-textarea__input${className ? ` ${className}` : ''}`}
      />

      <div className="code-textarea__toolbar">
        <button
          type="button"
          className="btn btn--secondary btn--sm code-textarea__toggle"
          onClick={handleTogglePanel}
          disabled={disabled}
          aria-expanded={open}
          aria-controls={panelId}
        >
          {open ? 'Close code panel' : 'Insert Code'}
        </button>
      </div>

      {open && (
        <div className="code-textarea__panel" id={panelId}>
          <div className="code-textarea__row">
            <label className="field-label code-textarea__label" htmlFor={languageId}>
              Language
            </label>
            <select
              id={languageId}
              className="field-input code-textarea__select"
              value={language}
              onChange={(event) => setLanguage(event.target.value as CodeLanguageId)}
              disabled={disabled}
            >
              {CODE_LANGUAGES.map((item) => (
                <option key={item.id} value={item.id}>
                  {item.label}
                </option>
              ))}
            </select>
          </div>

          <div className="code-textarea__row">
            <label className="field-label code-textarea__label" htmlFor={codeId}>
              Code
            </label>
            <textarea
              id={codeId}
              className="field-input code-textarea__code"
              rows={5}
              placeholder="Paste or type code here"
              value={code}
              onChange={(event) => {
                setCode(event.target.value)
                if (error) setError('')
              }}
              disabled={disabled}
              spellCheck={false}
            />
          </div>

          {error && (
            <p className="field-error code-textarea__error" role="alert">
              {error}
            </p>
          )}

          <div className="code-textarea__actions">
            <button
              type="button"
              className="btn btn--primary btn--sm"
              onClick={handleInsert}
              disabled={disabled}
            >
              Insert
            </button>
            <button
              type="button"
              className="btn btn--secondary btn--sm"
              onClick={closePanel}
              disabled={disabled}
            >
              Cancel
            </button>
          </div>
        </div>
      )}
    </div>
  )
}

export default CodeTextarea
