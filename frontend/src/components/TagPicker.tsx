import { useEffect, useMemo, useRef, useState } from 'react'
import type { KeyboardEvent } from 'react'
import Icon from './Icon'
import type { Tag } from '../services/tags'
import './TagPicker.css'

export const MAX_TAGS = 5
const MAX_TAG_LENGTH = 30
const ALLOWED_NAME = /^[\p{L}\p{N}.+#][\p{L}\p{N} .+#&_/-]*$/u
const MAX_SUGGESTIONS = 8

/** Trims the name and turns repeated inner spaces into one space. */
export function normalizeTagName(raw: string): string {
  return raw.trim().replace(/\s+/g, ' ')
}

/** Case-insensitive key used to prevent duplicate selections. */
export function tagKey(name: string): string {
  return normalizeTagName(name).toLowerCase()
}

interface TagPickerProps {
  id: string
  selected: string[]
  available: Tag[]
  onChange: (next: string[]) => void
  disabled?: boolean
}

/**
 * Searchable multi-select tag input.
 * Selected tags show as removable chips. Typing filters existing tags.
 * A new tag can be added when no existing tag has the same name.
 */
function TagPicker({ id, selected, available, onChange, disabled = false }: TagPickerProps) {
  const [query, setQuery] = useState('')
  const [open, setOpen] = useState(false)
  const [error, setError] = useState('')
  const containerRef = useRef<HTMLDivElement>(null)
  const inputRef = useRef<HTMLInputElement>(null)

  const selectedKeys = useMemo(() => new Set(selected.map(tagKey)), [selected])
  const normalizedQuery = normalizeTagName(query)
  const queryKey = normalizedQuery.toLowerCase()

  const suggestions = useMemo(() => {
    const pool = available.filter((tag) => !selectedKeys.has(tagKey(tag.name)))
    const filtered = queryKey
      ? pool.filter((tag) => tagKey(tag.name).includes(queryKey))
      : pool
    return filtered.slice(0, MAX_SUGGESTIONS)
  }, [available, selectedKeys, queryKey])

  const exactExisting = useMemo(() => {
    if (!queryKey) return null
    return (
      available.find((tag) => tagKey(tag.name) === queryKey) ??
      (selectedKeys.has(queryKey) ? { id: -1, name: normalizedQuery, questionCount: 0 } : null)
    )
  }, [available, queryKey, normalizedQuery, selectedKeys])

  const canCreate =
    queryKey.length > 0 && exactExisting === null && !selectedKeys.has(queryKey)

  useEffect(() => {
    if (!open) return
    function handlePointerDown(event: MouseEvent) {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setOpen(false)
      }
    }
    document.addEventListener('mousedown', handlePointerDown)
    return () => document.removeEventListener('mousedown', handlePointerDown)
  }, [open])

  function addTag(name: string) {
    const normalized = normalizeTagName(name)
    if (!normalized) {
      setError('Enter a tag name.')
      return false
    }
    if (normalized.length > MAX_TAG_LENGTH) {
      setError(`Each tag can be at most ${MAX_TAG_LENGTH} characters.`)
      return false
    }
    if (!ALLOWED_NAME.test(normalized)) {
      setError('Tags can use letters, numbers, spaces and . + # & _ / - only.')
      return false
    }
    const key = tagKey(normalized)
    if (selectedKeys.has(key)) {
      setError('That tag is already selected.')
      return false
    }
    if (selected.length >= MAX_TAGS) {
      setError(`You can select up to ${MAX_TAGS} tags.`)
      return false
    }
    const existing = available.find((tag) => tagKey(tag.name) === key)
    onChange([...selected, existing ? existing.name : normalized])
    setQuery('')
    setError('')
    return true
  }

  function removeTag(name: string) {
    onChange(selected.filter((tag) => tagKey(tag) !== tagKey(name)))
    setError('')
  }

  function handleKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === 'Enter') {
      event.preventDefault()
      if (!open) {
        setOpen(true)
        return
      }
      if (queryKey) {
        if (exactExisting && !selectedKeys.has(queryKey)) {
          addTag(exactExisting.name)
        } else if (canCreate) {
          addTag(normalizedQuery)
        } else if (suggestions.length > 0) {
          addTag(suggestions[0].name)
        }
      }
    } else if (event.key === 'Backspace' && query === '' && selected.length > 0) {
      onChange(selected.slice(0, -1))
      setError('')
    } else if (event.key === 'Escape') {
      setOpen(false)
    }
  }

  return (
    <div className="tag-picker" ref={containerRef}>
      <div
        className={`tag-picker__control${open ? ' tag-picker__control--open' : ''}${disabled ? ' tag-picker__control--disabled' : ''}`}
        onClick={() => {
          if (!disabled) {
            setOpen(true)
            inputRef.current?.focus()
          }
        }}
      >
        {selected.map((name) => (
          <span key={tagKey(name)} className="q-tag q-tag--chip">
            <span className="q-tag__text">{name}</span>
            <button
              type="button"
              className="q-tag__remove"
              disabled={disabled}
              aria-label={`Remove ${name}`}
              title={`Remove ${name}`}
              onClick={(event) => {
                event.stopPropagation()
                removeTag(name)
              }}
            >
              <Icon name="close" size={12} />
            </button>
          </span>
        ))}
        <input
          ref={inputRef}
          id={id}
          className="tag-picker__input"
          value={query}
          disabled={disabled || selected.length >= MAX_TAGS}
          autoComplete="off"
          placeholder={
            selected.length >= MAX_TAGS
              ? 'Tag limit reached'
              : selected.length === 0
                ? 'Search or add tags, for example Java'
                : 'Add another tag'
          }
          onFocus={() => setOpen(true)}
          onChange={(event) => {
            setQuery(event.target.value)
            setError('')
            setOpen(true)
          }}
          onKeyDown={handleKeyDown}
        />
      </div>

      {open && !disabled && (
        <ul className="tag-picker__menu" role="listbox" aria-label="Tag options">
          {suggestions.map((tag) => (
            <li key={tag.id}>
              <button
                type="button"
                className="tag-picker__option"
                role="option"
                aria-selected="false"
                onMouseDown={(event) => event.preventDefault()}
                onClick={() => {
                  addTag(tag.name)
                  inputRef.current?.focus()
                }}
              >
                <span className="tag-picker__option-name">{tag.name}</span>
                <span className="tag-picker__option-count">
                  {tag.questionCount} question{tag.questionCount === 1 ? '' : 's'}
                </span>
              </button>
            </li>
          ))}
          {canCreate && (
            <li>
              <button
                type="button"
                className="tag-picker__option tag-picker__option--create"
                role="option"
                aria-selected="false"
                onMouseDown={(event) => event.preventDefault()}
                onClick={() => {
                  addTag(normalizedQuery)
                  inputRef.current?.focus()
                }}
              >
                <Icon name="plus" size={14} />
                <span className="tag-picker__option-name">
                  Create tag &ldquo;{normalizedQuery}&rdquo;
                </span>
              </button>
            </li>
          )}
          {!canCreate && suggestions.length === 0 && (
            <li className="tag-picker__empty">
              {queryKey ? 'No matching tags.' : 'No tags yet. Type a name to create one.'}
            </li>
          )}
        </ul>
      )}

      <div className="tag-picker__meta">
        <span>
          {selected.length} of {MAX_TAGS} tags selected
        </span>
        {error && (
          <span className="tag-picker__error" role="alert">
            {error}
          </span>
        )}
      </div>
    </div>
  )
}

export default TagPicker
