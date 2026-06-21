import { useEffect, useRef, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { getDocument, updateDocument, type DocumentDetail } from '../api/documents'
import { useAuth } from '../context/AuthContext'

export default function DocumentEditorPage() {
  const { id } = useParams()
  const { token } = useAuth()
  const navigate = useNavigate()
  const textareaRef = useRef<HTMLTextAreaElement>(null)
  const [document, setDocument] = useState<DocumentDetail | null>(null)
  const [title, setTitle] = useState('')
  const [content, setContent] = useState('')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    if (!id || !token) return

    getDocument(id, token)
      .then(result => {
        setDocument(result)
        setTitle(result.title)
        setContent(result.content)
      })
      .catch(() => setError('Документ не найден или backend недоступен'))
      .finally(() => setLoading(false))
  }, [id, token])

  async function handleSave() {
    if (!id || !token || !document) return
    try {
      const updated = await updateDocument(id, { title, content }, token)
      setDocument(updated)
    } catch {
      setError('Ошибка сохранения')
    }
  }

  if (loading) {
    return <div className="page"><p>Открываем документ...</p></div>
  }

  if (error || !document) {
    return (
      <main className="page">
        <div className="card">
          <h1>Не удалось открыть файл</h1>
          <p>{error}</p>
          <button className="btn btn--primary" onClick={() => navigate('/documents')}>
            Вернуться к документам
          </button>
        </div>
      </main>
    )
  }

  return (
    <main className="page page--wide">
      <div className="card" style={{ maxWidth: 800 }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 16 }}>
          <button className="btn btn--secondary" onClick={() => navigate('/documents')}>
            Назад
          </button>
          <button className="btn btn--primary" onClick={handleSave}>
            Сохранить
          </button>
        </div>
        <label>
          Название
          <input value={title} onChange={e => setTitle(e.target.value)} />
        </label>
        <label style={{ marginTop: 16 }}>
          Содержимое
          <textarea
            ref={textareaRef}
            value={content}
            onChange={e => setContent(e.target.value)}
            rows={20}
            className="document-textarea"
          />
        </label>
      </div>
    </main>
  )
}
