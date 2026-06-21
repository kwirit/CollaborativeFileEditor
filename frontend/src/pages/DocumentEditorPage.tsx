import { useEffect, useMemo, useRef, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { getDocument, updateDocument, type DocumentDetail } from '../api/documents'
import { useAuth } from '../context/AuthContext'

type SaveStatus = 'idle' | 'dirty' | 'saving' | 'saved' | 'error'

function statusText(status: SaveStatus) {
  if (status === 'saving') return 'Сохраняем...'
  if (status === 'saved') return 'Сохранено'
  if (status === 'error') return 'Ошибка сохранения'
  if (status === 'dirty') return 'Есть изменения'
  return 'Готово'
}

function formatTimestamp(value?: string) {
  if (!value) return 'только что'
  return new Intl.DateTimeFormat('ru', {
    day: '2-digit',
    month: 'short',
    hour: '2-digit',
    minute: '2-digit',
  }).format(new Date(value))
}

export default function DocumentEditorPage() {
  const { id } = useParams()
  const { token, user } = useAuth()
  const navigate = useNavigate()
  const editorRef = useRef<HTMLDivElement>(null)
  const [document, setDocument] = useState<DocumentDetail | null>(null)
  const [title, setTitle] = useState('')
  const [content, setContent] = useState('')
  const [status, setStatus] = useState<SaveStatus>('idle')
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

  useEffect(() => {
    if (!document || !id || !token || status !== 'dirty') return

    const timeoutId = window.setTimeout(() => {
      setStatus('saving')
      updateDocument(id, { title, content }, token)
        .then(updated => {
          setDocument(updated)
          setStatus('saved')
        })
        .catch(() => setStatus('error'))
    }, 650)

    return () => window.clearTimeout(timeoutId)
  }, [content, document, id, status, title, token])

  const outline = useMemo(() => {
    const lines = content
      .split('\n')
      .map(line => line.trim())
      .filter(Boolean)
    return [title, ...lines.slice(0, 4)].filter(Boolean)
  }, [content, title])

  function handleContentInput() {
    const nextContent = editorRef.current?.innerText ?? ''
    setContent(nextContent)
    setStatus('dirty')
  }

  function handleTitleChange(nextTitle: string) {
    setTitle(nextTitle)
    setStatus('dirty')
  }

  function applyFormat(command: string, value?: string) {
    editorRef.current?.focus()
    window.document.execCommand(command, false, value)
    handleContentInput()
  }

  if (loading) {
    return <div className="editor-loading">Открываем документ...</div>
  }

  if (error || !document) {
    return (
      <main className="editor-error-page">
        <h1>Не удалось открыть файл</h1>
        <p>{error}</p>
        <Link className="btn btn--primary" to="/documents">
          Вернуться к документам
        </Link>
      </main>
    )
  }

  return (
    <main className="editor-app">
      <header className="editor-appbar">
        <Link className="btn btn--secondary" to="/documents">
          Файлы
        </Link>
        <div className="editor-title-area">
          <input
            aria-label="Название документа"
            className="editor-title-input"
            value={title}
            onChange={event => handleTitleChange(event.target.value)}
          />
          <span className={`save-state save-state--${status}`}>
            {statusText(status)} · {formatTimestamp(document.updatedAt)}
          </span>
        </div>
        <button className="btn btn--primary" onClick={() => navigate('/documents')}>
          Готово
        </button>
        <div className="avatar">{user?.username?.slice(0, 2).toUpperCase() ?? 'U'}</div>
      </header>

      <div className="format-toolbar">
        <button type="button" onClick={() => applyFormat('undo')} title="Отменить">
          Undo
        </button>
        <button type="button" onClick={() => applyFormat('redo')} title="Повторить">
          Redo
        </button>
        <select onChange={event => applyFormat('fontName', event.target.value)} defaultValue="Inter">
          <option value="Inter">Inter</option>
          <option value="Georgia">Georgia</option>
          <option value="Arial">Arial</option>
          <option value="Courier New">Mono</option>
        </select>
        <button type="button" onClick={() => applyFormat('bold')} title="Жирный">
          B
        </button>
        <button type="button" onClick={() => applyFormat('italic')} title="Курсив">
          I
        </button>
        <button type="button" onClick={() => applyFormat('underline')} title="Подчеркнутый">
          U
        </button>
        <button type="button" onClick={() => applyFormat('insertUnorderedList')}>
          Список
        </button>
        <button type="button" onClick={() => applyFormat('justifyLeft')}>
          Влево
        </button>
      </div>

      <section className="editor-workspace">
        <aside className="outline-panel">
          <h2>Структура</h2>
          {outline.map((item, index) => (
            <button className={index === 0 ? 'outline-item active' : 'outline-item'} key={`${item}-${index}`}>
              <span>{index === 0 ? 'H1' : 'T'}</span>
              {item}
            </button>
          ))}
          <div className="backend-card">
            <strong>Backend</strong>
            <p>Реальные запросы идут в `/api/documents`. Если сервиса нет, включается localStorage mock.</p>
          </div>
        </aside>

        <section className="document-stage">
          <div className="ruler">
            <span>0</span>
            <span>2</span>
            <span>4</span>
            <span>6</span>
            <span>8</span>
            <span>10</span>
            <span>12</span>
          </div>
          <article className="document-sheet">
            <div
              ref={editorRef}
              className="rich-editor"
              contentEditable
              suppressContentEditableWarning
              onInput={handleContentInput}
            >
              {content}
            </div>
          </article>
        </section>

        <aside className="inspector-panel">
          <h2>Свойства текста</h2>
          <dl>
            <div>
              <dt>Шрифт</dt>
              <dd>Inter</dd>
            </div>
            <div>
              <dt>Размер</dt>
              <dd>16 px</dd>
            </div>
            <div>
              <dt>Статус</dt>
              <dd>{statusText(status)}</dd>
            </div>
          </dl>
          <div className="code-card">
            <span>GET /api/documents/:id</span>
            <span>PUT /api/documents/:id</span>
            <span>POST /api/documents</span>
          </div>
        </aside>
      </section>
    </main>
  )
}
