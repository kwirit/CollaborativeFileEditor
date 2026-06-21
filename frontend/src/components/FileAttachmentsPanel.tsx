import { useCallback, useEffect, useRef, useState } from 'react'
import { listFiles, attachFile, detachFile, type FileAttachment } from '../api/documents'
import { uploadFile, getDownloadUrl, deleteFile as deleteStorageFile } from '../api/storage'
import { useAuth } from '../context/AuthContext'

interface FileAttachmentsPanelProps {
  documentId: string
  onFileContent?: (text: string, fileName: string) => void
}

function formatSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

export default function FileAttachmentsPanel({ documentId, onFileContent }: FileAttachmentsPanelProps) {
  const { token } = useAuth()
  const [files, setFiles] = useState<FileAttachment[]>([])
  const [loading, setLoading] = useState(true)
  const [uploading, setUploading] = useState(false)
  const inputRef = useRef<HTMLInputElement>(null)

  const load = useCallback(() => {
    if (!token) return
    listFiles(documentId, token)
      .then(setFiles)
      .catch(() => {})
      .finally(() => setLoading(false))
  }, [documentId, token])

  useEffect(() => { load() }, [load])

  async function handleUpload(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    if (!file || !token) return
    setUploading(true)
    try {
      const fileRef = await uploadFile(file, token)
      await attachFile(documentId, {
        fileKey: fileRef.key,
        fileName: fileRef.fileName,
        fileSize: fileRef.fileSize,
        mimeType: fileRef.mimeType,
      }, token)
      load()
      if (onFileContent && file.type.startsWith('text/')) {
        const text = await file.text()
        onFileContent(text, file.name)
      }
    } catch {
      alert('Ошибка загрузки файла')
    } finally {
      setUploading(false)
      if (inputRef.current) inputRef.current.value = ''
    }
  }

  async function handleDownload(file: FileAttachment) {
    if (!token) return
    try {
      const url = await getDownloadUrl(file.fileKey, token)
      window.open(url, '_blank')
    } catch {
      alert('Не удалось скачать файл')
    }
  }

  async function handleDelete(file: FileAttachment) {
    if (!token) return
    try {
      await detachFile(documentId, file.id, token)
      deleteStorageFile(file.fileKey, token).catch(() => {})
      setFiles(prev => prev.filter(f => f.id !== file.id))
    } catch {
      alert('Не удалось удалить файл')
    }
  }

  return (
    <div className="files-panel">
      <div className="files-panel-header">
        <p className="eyebrow">Файлы</p>
        <label className="btn btn--primary btn--small files-upload-btn">
          {uploading ? '...' : '+ Файл'}
          <input
            ref={inputRef}
            type="file"
            hidden
            onChange={handleUpload}
            disabled={uploading}
          />
        </label>
      </div>
      {loading && <p className="files-empty">Загрузка...</p>}
      {!loading && files.length === 0 && (
        <p className="files-empty">Нет прикреплённых файлов</p>
      )}
      {!loading && files.length > 0 && (
        <ul className="files-list">
          {files.map(f => (
            <li key={f.id} className="files-list-item">
              <div className="files-item-icon">
                {f.mimeType.startsWith('image/') ? '🖼' : '📄'}
              </div>
              <div className="files-item-info">
                <span className="files-item-name">{f.fileName}</span>
                <span className="files-item-meta">{formatSize(f.fileSize)}</span>
              </div>
              <div className="files-item-actions">
                <button className="btn btn--ghost btn--small" onClick={() => handleDownload(f)} title="Скачать">
                  ⬇
                </button>
                <button className="btn btn--ghost btn--small" onClick={() => handleDelete(f)} title="Удалить">
                  ✕
                </button>
              </div>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
