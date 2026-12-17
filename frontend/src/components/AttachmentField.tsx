import { useRef, useState } from 'react'
import type { ChangeEvent, DragEvent } from 'react'
import type { DraftAttachment } from '../utils/attachments'
import {
  MAX_ATTACHMENTS,
  formatFileSize,
  prepareAttachmentFiles,
  releaseDrafts,
} from '../utils/attachments'
import Icon from './Icon'

interface AttachmentFieldProps {
  items: DraftAttachment[]
  onChange: (items: DraftAttachment[]) => void
  /** Attachments already saved on the server (edit mode). */
  existingCount?: number
  existingBytes?: number
  disabled?: boolean
  uploading?: boolean
  progress?: number | null
}

function newId(): string {
  if (typeof crypto !== 'undefined' && 'randomUUID' in crypto) {
    return crypto.randomUUID()
  }
  return `${Date.now()}-${Math.random().toString(16).slice(2)}`
}

/**
 * Compact attachment picker for the ask and edit forms.
 * Handles picking, drag and drop, image compression, previews and validation messages.
 */
function AttachmentField({
  items,
  onChange,
  existingCount = 0,
  existingBytes = 0,
  disabled = false,
  uploading = false,
  progress = null,
}: AttachmentFieldProps) {
  const inputRef = useRef<HTMLInputElement>(null)
  const [dragActive, setDragActive] = useState(false)
  const [preparing, setPreparing] = useState(false)
  const [errors, setErrors] = useState<string[]>([])

  const totalCount = existingCount + items.length
  const full = totalCount >= MAX_ATTACHMENTS
  const busy = disabled || uploading || preparing

  async function handleFiles(fileList: FileList | File[]) {
    const files = Array.from(fileList)
    if (files.length === 0 || busy) return

    setPreparing(true)
    setErrors([])
    try {
      const stagedBytes = items.reduce((sum, item) => sum + item.file.size, 0)
      const result = await prepareAttachmentFiles(
        files,
        existingCount + items.length,
        existingBytes + stagedBytes,
      )

      const drafts: DraftAttachment[] = result.prepared.map((prepared) => ({
        id: newId(),
        file: prepared.file,
        kind: prepared.kind,
        originalSize: prepared.originalSize,
        previewUrl: prepared.kind === 'image' ? URL.createObjectURL(prepared.file) : null,
      }))

      if (drafts.length > 0) {
        onChange([...items, ...drafts])
      }
      if (result.errors.length > 0) {
        setErrors(result.errors)
      }
    } finally {
      setPreparing(false)
    }
  }

  function handleInputChange(event: ChangeEvent<HTMLInputElement>) {
    const files = event.target.files
    if (files) void handleFiles(files)
    event.target.value = ''
  }

  function handleDragOver(event: DragEvent<HTMLDivElement>) {
    event.preventDefault()
    if (!busy && !full) setDragActive(true)
  }

  function handleDragLeave(event: DragEvent<HTMLDivElement>) {
    event.preventDefault()
    setDragActive(false)
  }

  function handleDrop(event: DragEvent<HTMLDivElement>) {
    event.preventDefault()
    setDragActive(false)
    if (busy || full) return
    if (event.dataTransfer.files && event.dataTransfer.files.length > 0) {
      void handleFiles(event.dataTransfer.files)
    }
  }

  function removeDraft(id: string) {
    const target = items.find((item) => item.id === id)
    if (target) releaseDrafts([target])
    onChange(items.filter((item) => item.id !== id))
  }

  return (
    <div className="att-field">
      <div
        className={`att-drop${dragActive ? ' att-drop--active' : ''}${busy ? ' att-drop--busy' : ''}`}
        onDragOver={handleDragOver}
        onDragLeave={handleDragLeave}
        onDrop={handleDrop}
      >
        <input
          ref={inputRef}
          className="att-input"
          type="file"
          multiple
          accept=".jpg,.jpeg,.png,.webp,.pdf,image/jpeg,image/png,image/webp,application/pdf"
          onChange={handleInputChange}
          disabled={busy}
          tabIndex={-1}
          aria-hidden="true"
        />
        <button
          type="button"
          className="btn btn--secondary btn--sm att-attach-btn"
          onClick={() => inputRef.current?.click()}
          disabled={busy || full}
        >
          <Icon name="paperclip" size={15} />
          {preparing ? 'Preparing files...' : 'Attach files'}
        </button>
        <p className="att-drop__hint">
          {full
            ? `Maximum of ${MAX_ATTACHMENTS} attachments reached.`
            : `Drag and drop images or PDFs here. JPG, PNG, WEBP up to 10 MB; PDF up to 20 MB. Up to ${MAX_ATTACHMENTS} files, 40 MB total.`}
        </p>
      </div>

      {errors.length > 0 && (
        <div className="banner banner--error att-errors" role="alert">
          <Icon name="alert" size={16} />
          <ul className="att-errors__list">
            {errors.map((message) => (
              <li key={message}>{message}</li>
            ))}
          </ul>
        </div>
      )}

      {items.length > 0 && (
        <ul className="att-drafts" aria-label="Selected attachments">
          {items.map((item) => (
            <li key={item.id} className="att-draft">
              {item.kind === 'image' && item.previewUrl ? (
                <img className="att-draft__thumb" src={item.previewUrl} alt="" />
              ) : (
                <span className="att-draft__icon" aria-hidden="true">
                  <Icon name="file-text" size={20} />
                </span>
              )}
              <span className="att-draft__info">
                <span className="att-draft__name" title={item.file.name}>
                  {item.file.name}
                </span>
                <span className="att-draft__meta">
                  {item.kind === 'image' ? 'Image' : 'PDF'} · {formatFileSize(item.file.size)}
                  {item.originalSize > item.file.size
                    ? ` · compressed from ${formatFileSize(item.originalSize)}`
                    : ''}
                </span>
              </span>
              <button
                type="button"
                className="att-draft__remove"
                onClick={() => removeDraft(item.id)}
                disabled={busy}
                aria-label={`Remove ${item.file.name}`}
                title="Remove attachment"
              >
                <Icon name="close" size={16} />
              </button>
            </li>
          ))}
        </ul>
      )}

      {uploading && (
        <div className="att-progress" role="status" aria-live="polite">
          <div className="att-progress__head">
            <span>Uploading attachments...</span>
            <span>{progress ?? 0}%</span>
          </div>
          <div className="att-progress__track">
            <span className="att-progress__bar" style={{ width: `${progress ?? 0}%` }} />
          </div>
        </div>
      )}
    </div>
  )
}

export default AttachmentField
