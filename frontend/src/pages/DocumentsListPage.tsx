import { useEffect, useMemo, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { deleteDocument, listDocuments, type DocumentSummary } from '../api/documents'
import { useAuth } from '../context/AuthContext'

function formatDate(value: string) {
  return new Intl.DateTimeFormat('ru', {
    day: '2-digit',
    month: 'short',
    hour: '2-digit',
    minute: '2-digit',
  }).format(new Date(value))
}

export default function DocumentsListPage() {
  const { token, user, logout } = useAuth()
  const navigate = useNavigate()
  const [documents, setDocuments] = useState<DocumentSummary[]>([])
  const [query, setQuery] = useState('')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    if (!token) return

    listDocuments(token)
      .then(setDocuments)
      .catch(() => setError('Не удалось загрузить документы'))
      .finally(() => setLoading(false))
  }, [token])

  const filteredDocuments = useMemo(() => {
    const normalizedQuery = query.trim().toLowerCase()
    if (!normalizedQuery) return documents

    return documents.filter(
      document =>
        document.title.toLowerCase().includes(normalizedQuery) ||
        document.excerpt.toLowerCase().includes(normalizedQuery),
    )
  }, [documents, query])

  async function handleDelete(id: string) {
    if (!token) return
    const previousDocuments = documents
    setDocuments(items => items.filter(item => item.id !== id))

    try {
      await deleteDocument(id, token)
    } catch {
      setDocuments(previousDocuments)
      setError('Не удалось удалить документ')
    }
  }

  function handleLogout() {
    logout()
    navigate('/login', { replace: true })
  }

  return (
    <main className="docs-shell">
      <header className="docs-topbar">
        <div>
          <p className="eyebrow">Легкий редактор файлов</p>
          <h1>Документы</h1>
        </div>
        <div className="docs-user">
          <span>{user?.username ?? 'User'}</span>
          <button className="btn btn--secondary" onClick={handleLogout}>
            Выйти
          </button>
        </div>
      </header>

      <section className="docs-hero">
        <div className="docs-hero-copy">
          <p className="eyebrow">Workspace</p>
          <h2>Выберите файл или создайте новый документ</h2>
          <p>
            Быстрый список документов с поиском, статусами синхронизации и mock fallback
            для backend-эндпоинтов.
          </p>
        </div>
        <Link className="btn btn--primary" to="/documents/new">
          Новый документ
        </Link>
      </section>

      <section className="docs-panel">
        <div className="docs-panel-header">
          <label className="search-field">
            <span>Поиск</span>
            <input
              value={query}
              onChange={event => setQuery(event.target.value)}
              placeholder="Название или текст документа"
            />
          </label>
          <div className="sync-pill">
            <span className="status-dot" />
            mock /api/documents
          </div>
        </div>

        {error && <p className="inline-error">{error}</p>}
        {loading && <div className="docs-empty">Загружаем документы...</div>}

        {!loading && filteredDocuments.length === 0 && (
          <div className="docs-empty">
            <h3>Документы не найдены</h3>
            <p>Создайте первый файл или измените поисковый запрос.</p>
            <Link className="btn btn--primary" to="/documents/new">
              Создать документ
            </Link>
          </div>
        )}

        {!loading && filteredDocuments.length > 0 && (
          <div className="docs-grid">
            {filteredDocuments.map(document => (
              <article className="doc-card" key={document.id}>
                <Link className="doc-card-main" to={`/documents/${document.id}`}>
                  <span className="doc-icon">DOC</span>
                  <div>
                    <h3>{document.title}</h3>
                    <p>{document.excerpt}</p>
                  </div>
                </Link>
                <div className="doc-card-footer">
                  <span>
                    {document.ownerId && document.ownerId !== user?.id
                      ? `Владелец: ${document.ownerId.slice(0, 8)}...`
                      : `Изменен ${formatDate(document.updatedAt)}`}
                  </span>
                  <button
                    className="btn btn--ghost btn--small"
                    onClick={() => handleDelete(document.id)}
                  >
                    Удалить
                  </button>
                </div>
              </article>
            ))}
          </div>
        )}
      </section>
    </main>
  )
}
