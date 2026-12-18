import { useEffect, useState } from 'react'
import { createPortal } from 'react-dom'
import type { Attachment } from '../services/attachments'
import { fetchAttachmentBlob } from '../services/attachments'
import { formatFileSize } from '../utils/attachments'
import Icon from './Icon'

interface AttachmentViewProps {
  questionId: number
  attachments: Attachment[]
}

/**
 * Shows the attachments of a question on the details page.
 * Images use authenticated blob URLs for thumbnails and a large preview.
 * PDFs show metadata and fetch the file only when opened or downloaded.
 */
function AttachmentView({ questionId, attachments }: AttachmentViewProps) {
  const images = attachments.filter((item) => item.contentType.startsWith('image/'))
  const pdfs = attachments.filter((item) => item.contentType === 'application/pdf')

  const [imageUrls, setImageUrls] = useState<Record<number, string>>({})
  const [failedImages, setFailedImages] = useState<Record<number, boolean>>({})
  const [preview, setPreview] = useState<Attachment | null>(null)
  const [pdfBusy, setPdfBusy] = useState<number | null>(null)
  const [pdfErrors, setPdfErrors] = useState<Record<number, boolean>>({})

  useEffect(() => {
    let cancelled = false
    const created: string[] = []

    setImageUrls({})
    setFailedImages({})

    const imageItems = attachments.filter((item) => item.contentType.startsWith('image/'))
    for (const image of imageItems) {
      fetchAttachmentBlob(questionId, image.id)
        .then((blob) => {
          if (cancelled) return
          const url = URL.createObjectURL(blob)
          created.push(url)
          setImageUrls((prev) => ({ ...prev, [image.id]: url }))
        })
        .catch(() => {
          if (!cancelled) {
            setFailedImages((prev) => ({ ...prev, [image.id]: true }))
          }
        })
    }

    return () => {
      cancelled = true
      for (const url of created) URL.revokeObjectURL(url)
    }
  }, [questionId, attachments])

  useEffect(() => {
    if (!preview) return

    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') setPreview(null)
    }

    const previousOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    window.addEventListener('keydown', handleKeyDown)
    return () => {
      window.removeEventListener('keydown', handleKeyDown)
      document.body.style.overflow = previousOverflow
    }
  }, [preview])

  async function handlePdf(attachment: Attachment, action: 'open' | 'download') {
    setPdfBusy(attachment.id)
    setPdfErrors((prev) => {
      const next = { ...prev }
      delete next[attachment.id]
      return next
    })
    try {
      const blob = await fetchAttachmentBlob(questionId, attachment.id)
      const url = URL.createObjectURL(blob)

      if (action === 'open') {
        window.open(url, '_blank', 'noopener,noreferrer')
        window.setTimeout(() => URL.revokeObjectURL(url), 60000)
      } else {
        const link = document.createElement('a')
        link.href = url
        link.download = attachment.originalFilename
        document.body.appendChild(link)
        link.click()
        link.remove()
        window.setTimeout(() => URL.revokeObjectURL(url), 10000)
      }
    } catch {
      setPdfErrors((prev) => ({ ...prev, [attachment.id]: true }))
    } finally {
      setPdfBusy(null)
    }
  }

  if (attachments.length === 0) return null

  return (
    <div className="att-view">
      {images.length > 0 && (
        <ul className="att-grid" aria-label="Attached images">
          {images.map((image) => (
            <li key={image.id}>
              {imageUrls[image.id] ? (
                <button
                  type="button"
                  className="att-thumb"
                  onClick={() => setPreview(image)}
                  aria-label={`Open larger preview of ${image.originalFilename}`}
                  title={image.originalFilename}
                >
                  <img src={imageUrls[image.id]} alt={image.originalFilename} />
                </button>
              ) : failedImages[image.id] ? (
                <div className="att-thumb att-thumb--error" role="alert">
                  <Icon name="alert" size={18} />
                  <span>Could not load image</span>
                </div>
              ) : (
                <div className="att-thumb att-thumb--loading" role="status">
                  <span className="spinner" aria-hidden="true" />
                </div>
              )}
            </li>
          ))}
        </ul>
      )}

      {pdfs.length > 0 && (
        <ul className="att-pdfs" aria-label="Attached PDF files">
          {pdfs.map((pdf) => (
            <li key={pdf.id} className="att-pdf">
              <span className="att-pdf__icon" aria-hidden="true">
                <Icon name="file-text" size={20} />
              </span>
              <span className="att-pdf__info">
                <span className="att-pdf__name" title={pdf.originalFilename}>
                  {pdf.originalFilename}
                </span>
                <span className="att-pdf__meta">PDF · {formatFileSize(pdf.fileSize)}</span>
                {pdfErrors[pdf.id] && (
                  <span className="att-pdf__error" role="alert">
                    Could not load the PDF. Try again.
                  </span>
                )}
              </span>
              <span className="att-pdf__actions">
                <button
                  type="button"
                  className="btn btn--secondary btn--sm"
                  onClick={() => void handlePdf(pdf, 'open')}
                  disabled={pdfBusy === pdf.id}
                >
                  <Icon name="external-link" size={15} />
                  Open
                </button>
                <button
                  type="button"
                  className="btn btn--secondary btn--sm"
                  onClick={() => void handlePdf(pdf, 'download')}
                  disabled={pdfBusy === pdf.id}
                >
                  <Icon name="download" size={15} />
                  Download
                </button>
              </span>
            </li>
          ))}
        </ul>
      )}

      {preview &&
        imageUrls[preview.id] &&
        createPortal(
          <div
            className="att-preview"
            role="dialog"
            aria-modal="true"
            aria-label={`Preview of ${preview.originalFilename}`}
            onClick={(event) => {
              if (event.target === event.currentTarget) setPreview(null)
            }}
          >
            <div className="att-preview__dialog">
              <div className="att-preview__bar">
                <span className="att-preview__name" title={preview.originalFilename}>
                  {preview.originalFilename}
                </span>
                <button
                  type="button"
                  className="att-preview__close"
                  onClick={() => setPreview(null)}
                  aria-label="Close preview"
                  title="Close preview"
                >
                  <Icon name="close" size={18} />
                </button>
              </div>
              <img
                className="att-preview__img"
                src={imageUrls[preview.id]}
                alt={preview.originalFilename}
              />
            </div>
          </div>,
          document.body,
        )}
    </div>
  )
}

export default AttachmentView
