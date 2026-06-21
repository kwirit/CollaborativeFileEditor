import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { createDocument } from '../api/documents'
import { useAuth } from '../context/AuthContext'

export default function DocumentNewPage() {
  const { token } = useAuth()
  const navigate = useNavigate()
  const [title, setTitle] = useState('Новый документ')
  const [content, setContent] = useState('')
  const [error, setError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    if (!token) return

    setError('')
    setSubmitting(true)

    try {
      const document = await createDocument({ title, content }, token)
      navigate(`/documents/${document.id}`, { replace: true })
    } catch {
      setError('Не удалось создать документ')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <main className="doc-new-shell">
      <form className="doc-new-card" onSubmit={handleSubmit}>
        <Link className="back-link" to="/documents">
          Назад к файлам
        </Link>
        <div>
          <p className="eyebrow">Создание файла</p>
          <h1>Новый документ</h1>
        </div>
        <label>
          Название
          <input value={title} onChange={event => setTitle(event.target.value)} required />
        </label>
        <label>
          Первый текст
          <textarea
            value={content}
            onChange={event => setContent(event.target.value)}
            placeholder="Начните писать здесь..."
            rows={10}
          />
        </label>
        {error && <p className="error">{error}</p>}
        <button type="submit" disabled={submitting}>
          {submitting ? 'Создаем...' : 'Создать и открыть'}
        </button>
      </form>
    </main>
  )
}
