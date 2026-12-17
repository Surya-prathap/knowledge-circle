import api from './api'

/** Metadata of one attachment returned by the backend. */
export interface Attachment {
  id: number
  originalFilename: string
  contentType: string
  fileSize: number
  url: string
}

/** POST /api/questions/{id}/attachments with multipart form data. Throws on 400, 403, 404. */
export async function uploadAttachments(
  questionId: number,
  files: File[],
  onProgress?: (percent: number) => void,
): Promise<Attachment[]> {
  const form = new FormData()
  for (const file of files) {
    form.append('files', file, file.name)
  }

  const { data } = await api.post<Attachment[]>(`/questions/${questionId}/attachments`, form, {
    timeout: 180000,
    onUploadProgress: (event) => {
      if (onProgress && event.total) {
        onProgress(Math.min(100, Math.round((event.loaded / event.total) * 100)))
      }
    },
  })
  return data
}

/** DELETE /api/questions/{questionId}/attachments/{attachmentId}. Throws on 403 and 404. */
export async function deleteAttachment(questionId: number, attachmentId: number): Promise<void> {
  await api.delete(`/questions/${questionId}/attachments/${attachmentId}`)
}

/** GET the file with the Bearer token and return it as a Blob. */
export async function fetchAttachmentBlob(questionId: number, attachmentId: number): Promise<Blob> {
  const { data } = await api.get<Blob>(`/questions/${questionId}/attachments/${attachmentId}`, {
    responseType: 'blob',
    timeout: 120000,
  })
  return data
}
