import { apiGet, apiPost, apiDelete } from './client'

export interface FileRef {
  key: string
  fileName: string
  fileSize: number
  mimeType: string
}

export function uploadFile(file: File, token: string): Promise<FileRef> {
  const formData = new FormData()
  formData.append('file', file)
  return fetch('/api/storage/upload', {
    method: 'POST',
    headers: { Authorization: `Bearer ${token}` },
    body: formData,
  }).then(res => {
    if (!res.ok) throw new Error('Upload failed')
    return res.json()
  })
}

export function getDownloadUrl(key: string, token: string): Promise<string> {
  return apiGet<{ url: string }>(`/storage/download-url?key=${encodeURIComponent(key)}`, token)
    .then(r => r.url)
}

export function deleteFile(key: string, token: string): Promise<void> {
  return apiDelete(`/storage?key=${encodeURIComponent(key)}`, token)
}
