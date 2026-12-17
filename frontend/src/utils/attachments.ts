/** Attachment rules, file validation and image compression shared by the question forms. */

export const MAX_ATTACHMENTS = 5
export const MAX_IMAGE_BYTES = 10 * 1024 * 1024
export const MAX_PDF_BYTES = 20 * 1024 * 1024
export const MAX_TOTAL_BYTES = 40 * 1024 * 1024

/** Images above this size are resized and re-encoded before upload. */
const COMPRESS_THRESHOLD_BYTES = 1.5 * 1024 * 1024
const MAX_IMAGE_DIMENSION = 1920
const JPEG_QUALITY = 0.82

export type AttachmentKind = 'image' | 'pdf'

const IMAGE_EXTENSIONS = ['jpg', 'jpeg', 'png', 'webp']

/** Returns the attachment kind from the file extension, or null when unsupported. */
export function getAttachmentKind(file: File): AttachmentKind | null {
  const name = file.name.toLowerCase()
  const dot = name.lastIndexOf('.')
  if (dot < 0) return null
  const ext = name.slice(dot + 1)
  if (IMAGE_EXTENSIONS.includes(ext)) return 'image'
  if (ext === 'pdf') return 'pdf'
  return null
}

/** Short human readable size, e.g. "2.4 MB". */
export function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  const kb = bytes / 1024
  if (kb < 1024) return `${Math.round(kb)} KB`
  const mb = kb / 1024
  return `${mb.toFixed(mb >= 10 ? 1 : 2)} MB`
}

export interface DraftAttachment {
  id: string
  file: File
  kind: AttachmentKind
  /** Object URL for image previews. Revoke it when the draft is removed. */
  previewUrl: string | null
  originalSize: number
}

/** Releases the object URLs of draft previews. */
export function releaseDrafts(items: DraftAttachment[]): void {
  for (const item of items) {
    if (item.previewUrl) URL.revokeObjectURL(item.previewUrl)
  }
}

export interface PreparedAttachment {
  file: File
  kind: AttachmentKind
  /** Size before compression, so the UI can show what changed. */
  originalSize: number
}

export interface PrepareResult {
  prepared: PreparedAttachment[]
  errors: string[]
}

/**
 * Checks type, per-file size, count and combined size.
 * Large images are compressed first. PDFs are never compressed.
 */
export async function prepareAttachmentFiles(
  files: File[],
  existingCount: number,
  existingBytes: number,
): Promise<PrepareResult> {
  const prepared: PreparedAttachment[] = []
  const errors: string[] = []

  let count = existingCount
  let total = existingBytes

  for (const file of files) {
    const kind = getAttachmentKind(file)
    if (!kind) {
      errors.push(`${file.name}: unsupported file type. Use JPG, JPEG, PNG, WEBP or PDF.`)
      continue
    }

    if (kind === 'pdf' && file.size > MAX_PDF_BYTES) {
      errors.push(`${file.name}: PDF files must be 20 MB or smaller.`)
      continue
    }
    if (kind === 'image' && file.size > MAX_IMAGE_BYTES) {
      errors.push(`${file.name}: images must be 10 MB or smaller.`)
      continue
    }

    if (count >= MAX_ATTACHMENTS) {
      errors.push(`${file.name}: a question can have at most ${MAX_ATTACHMENTS} attachments.`)
      continue
    }

    let finalFile = file
    if (kind === 'image') {
      finalFile = await compressImage(file)
      if (finalFile.size > MAX_IMAGE_BYTES) {
        errors.push(`${file.name}: images must be 10 MB or smaller after compression.`)
        continue
      }
    }

    if (total + finalFile.size > MAX_TOTAL_BYTES) {
      errors.push(`${file.name}: the combined size of all attachments must be 40 MB or less.`)
      continue
    }

    prepared.push({ file: finalFile, kind, originalSize: file.size })
    count += 1
    total += finalFile.size
  }

  return { prepared, errors }
}

/**
 * Resizes and re-encodes large images in the browser.
 * Small images and already small files are kept unchanged.
 * Returns the original file when compression is not possible or not useful.
 */
export async function compressImage(file: File): Promise<File> {
  if (file.size <= COMPRESS_THRESHOLD_BYTES) {
    return file
  }

  try {
    const image = await loadImage(file)
    const longest = Math.max(image.width, image.height)
    if (longest <= 0) return file

    const scale = Math.min(1, MAX_IMAGE_DIMENSION / longest)
    const width = Math.max(1, Math.round(image.width * scale))
    const height = Math.max(1, Math.round(image.height * scale))

    const canvas = document.createElement('canvas')
    canvas.width = width
    canvas.height = height
    const ctx = canvas.getContext('2d')
    if (!ctx) return file

    const outputType =
      file.type === 'image/png' ? 'image/png' : file.type === 'image/webp' ? 'image/webp' : 'image/jpeg'

    // JPEG has no transparency: fill the background so transparent areas stay white.
    if (outputType === 'image/jpeg') {
      ctx.fillStyle = '#ffffff'
      ctx.fillRect(0, 0, width, height)
    }
    ctx.imageSmoothingQuality = 'high'
    ctx.drawImage(image, 0, 0, width, height)

    const blob = await canvasToBlob(canvas, outputType, outputType === 'image/png' ? undefined : JPEG_QUALITY)
    if (!blob) return file
    // Some browsers fall back to PNG. Keep the original if the type changed.
    if (blob.type !== outputType) return file
    // Do not upload a larger file than the original.
    if (blob.size >= file.size) return file

    return new File([blob], file.name, { type: outputType, lastModified: Date.now() })
  } catch {
    return file
  }
}

function loadImage(file: File): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const url = URL.createObjectURL(file)
    const image = new Image()
    image.onload = () => {
      URL.revokeObjectURL(url)
      resolve(image)
    }
    image.onerror = () => {
      URL.revokeObjectURL(url)
      reject(new Error('Cannot read image'))
    }
    image.src = url
  })
}

function canvasToBlob(canvas: HTMLCanvasElement, type: string, quality?: number): Promise<Blob | null> {
  return new Promise((resolve) => {
    try {
      canvas.toBlob((blob) => resolve(blob), type, quality)
    } catch {
      resolve(null)
    }
  })
}
