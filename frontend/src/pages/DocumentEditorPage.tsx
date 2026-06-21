import { useCallback, useEffect, useRef, useState } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import { getDocument, updateDocument } from '../api/documents'
import { useAuth } from '../context/AuthContext'
import ShareModal from '../components/ShareModal'
import FileAttachmentsPanel from '../components/FileAttachmentsPanel'

interface EditOp {
  type: 'INSERT' | 'DELETE'
  position: number
  text?: string
  length?: number
}

interface RemoteCursor {
  userId: string
  position: number
  color: string
}

function diff(oldStr: string, newStr: string): EditOp[] {
  let start = 0
  while (
    start < oldStr.length && start < newStr.length &&
    oldStr[start] === newStr[start]
  ) start++

  let oldEnd = oldStr.length
  let newEnd = newStr.length
  while (
    oldEnd > start && newEnd > start &&
    oldStr[oldEnd - 1] === newStr[newEnd - 1]
  ) { oldEnd--; newEnd-- }

  const oldMid = oldStr.substring(start, oldEnd)
  const newMid = newStr.substring(start, newEnd)

  const ops: EditOp[] = []
  if (oldMid.length > 0) ops.push({ type: 'DELETE', position: start, length: oldMid.length })
  if (newMid.length > 0) ops.push({ type: 'INSERT', position: start, text: newMid })
  return ops
}

function getTextOffset(el: HTMLElement): number {
  const sel = window.getSelection()
  if (!sel || !sel.rangeCount) return 0
  const range = sel.getRangeAt(0)
  const pre = document.createRange()
  pre.selectNodeContents(el)
  pre.setEnd(range.startContainer, range.startOffset)
  return pre.toString().length
}

function setTextOffset(el: HTMLElement, offset: number) {
  const sel = window.getSelection()
  if (!sel) return
  const walker = document.createTreeWalker(el, NodeFilter.SHOW_TEXT)
  let charCount = 0
  while (walker.nextNode()) {
    const len = walker.currentNode.textContent?.length ?? 0
    if (charCount + len >= offset) {
      const range = document.createRange()
      range.setStart(walker.currentNode, offset - charCount)
      range.collapse(true)
      sel.removeAllRanges()
      sel.addRange(range)
      return
    }
    charCount += len
  }
}

function execFormat(command: string, val?: string) {
  document.execCommand(command, false, val)
  document.getElementById('editor-content')?.focus()
}

function normalizeHtml(html: string): string {
  if (!html) return '<br>'
  const s = html
    .replace(/<\/?(?:p|div)>/gi, '')
    .replace(/(?:<br\s*\/?>\s*){3,}/gi, '<br><br>')
    .trim()
  return s || '<br>'
}

export default function DocumentEditorPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const { token, user } = useAuth()
  const wsRef = useRef<WebSocket | null>(null)
  const editorRef = useRef<HTMLDivElement>(null)
  const versionRef = useRef(0)
  const contentRef = useRef('')
  const prevRef = useRef('')
  const applyingRef = useRef(false)
  const [connected, setConnected] = useState(false)
  const [cursors, setCursors] = useState<RemoteCursor[]>([])
  const [displayVersion, setDisplayVersion] = useState(0)
  const [ownerId, setOwnerId] = useState<string | null>(null)
  const [showShare, setShowShare] = useState(false)
  const [docTitle, setDocTitle] = useState('')
  const [saveState, setSaveState] = useState<'saved' | 'saving' | 'error'>('saved')

  const loadContent = useCallback((html: string) => {
    const normalized = normalizeHtml(html)
    contentRef.current = normalized
    prevRef.current = normalized
    if (editorRef.current) {
      applyingRef.current = true
      editorRef.current.innerHTML = normalized
      applyingRef.current = false
    }
  }, [])

  useEffect(() => {
    if (!id || !token) return
    getDocument(id, token).then(doc => {
      loadContent(doc.content)
      setDocTitle(doc.title)
      if (doc.ownerId) setOwnerId(doc.ownerId)
    }).catch(() => navigate('/documents', { replace: true }))
  }, [id, token, loadContent, navigate])

  useEffect(() => {
    if (!id || !token) return
    const protocol = location.protocol === 'https:' ? 'wss:' : 'ws:'
    const uri = `${protocol}//${location.host}/ws/document/${id}?token=${encodeURIComponent(token)}`
    const ws = new WebSocket(uri)
    wsRef.current = ws

    ws.onopen = () => setConnected(true)

    ws.onmessage = (event) => {
      try {
        const msg = JSON.parse(event.data)
        switch (msg.type) {
          case 'DOC_STATE': {
            const c = msg.content || ''
            const v = msg.version || 0
            versionRef.current = v
            setDisplayVersion(v)
            loadContent(c)
            break
          }
          case 'DOC_UPDATE': {
            const sc = msg.content
            const sv = msg.version
            if (sv != null && sv > versionRef.current) {
              versionRef.current = sv
              setDisplayVersion(sv)
            }
            if (sc != null && sc !== contentRef.current) {
              const pos = editorRef.current ? getTextOffset(editorRef.current) : 0
              loadContent(sc)
              if (editorRef.current) setTextOffset(editorRef.current, pos)
            }
            break
          }
          case 'ACK': {
            if (msg.version != null && msg.version > versionRef.current) {
              versionRef.current = msg.version
              setDisplayVersion(msg.version)
            }
            break
          }
          case 'CURSOR_SYNC': {
            const cs: RemoteCursor[] = (msg.cursors || []).filter(
              (c: RemoteCursor) => c.userId !== (user?.id ?? '')
            )
            setCursors(cs)
            break
          }
        }
      } catch {}
    }

    ws.onclose = () => { setConnected(false); wsRef.current = null }

    return () => { ws.close(); wsRef.current = null }
  }, [id, token, user?.id, loadContent])

  const handleInput = useCallback(() => {
    if (applyingRef.current || !wsRef.current || !editorRef.current) return
    const raw = editorRef.current.innerHTML
    const ops = diff(prevRef.current, raw)
    if (ops.length > 0) {
      wsRef.current.send(JSON.stringify({ type: 'EDIT', version: versionRef.current, ops }))
      prevRef.current = raw
      contentRef.current = raw
      setSaveState('saving')
    }
  }, [])

  const handleCursorMove = useCallback(() => {
    if (!wsRef.current || !editorRef.current) return
    wsRef.current.send(JSON.stringify({ type: 'CURSOR', position: getTextOffset(editorRef.current) }))
  }, [])

  const handleKeyDown = useCallback((e: React.KeyboardEvent) => {
    if (e.key === 'Enter' && !e.shiftKey) {
      const sel = window.getSelection()
      if (sel?.rangeCount) {
        let node = sel.getRangeAt(0).startContainer as Node | null
        while (node && node !== editorRef.current) {
          if ((node as HTMLElement).tagName === 'LI') return
          node = node.parentNode as Node | null
        }
      }
      e.preventDefault()
      if (sel && sel.rangeCount) {
        const range = sel.getRangeAt(0)
        range.deleteContents()
        const br = document.createElement('br')
        range.insertNode(br)
        range.setStartAfter(br)
        range.collapse(true)
        sel.removeAllRanges()
        sel.addRange(range)
      }
      e.preventDefault()
      document.execCommand('insertLineBreak', false)
    }
  }, [])

  const handleFormat = useCallback((cmd: string, val?: string) => {
    editorRef.current?.focus()
    execFormat(cmd, val)
    handleInput()
  }, [handleInput])

  const handleSave = useCallback(async () => {
    if (!id || !token) return
    setSaveState('saving')
    try {
      await updateDocument(id, { title: docTitle, content: contentRef.current }, token)
      setSaveState('saved')
    } catch {
      setSaveState('error')
    }
  }, [id, token, docTitle])

  useEffect(() => {
    if (saveState === 'saving') {
      const timer = setTimeout(handleSave, 1500)
      return () => clearTimeout(timer)
    }
  }, [saveState, handleSave])


  const cursorBadges = cursors.map(c => (
    <span key={c.userId} className="remote-cursor-badge" style={{ color: c.color }}>
      ● {c.userId.slice(0, 6)}
    </span>
  ))

  const saveLabel = saveState === 'saving' ? 'Сохранение...'
    : saveState === 'error' ? 'Ошибка'
    : 'Сохранено'

  return (
    <div className="editor-app">
      <div className="editor-appbar">
        <div className="editor-title-area">
          <p className="eyebrow">Редактор документов</p>
          <input
            className="editor-title-input"
            value={docTitle}
            onChange={e => setDocTitle(e.target.value)}
            onBlur={handleSave}
            placeholder="Название документа"
          />
        </div>
        <div className="editor-status">
          <span className={`save-state save-state--${saveState}`}>{saveLabel}</span>
          <span className="status-divider">|</span>
          <span className={`status-dot ${connected ? 'status-dot--online' : 'status-dot--offline'}`} />
          <span className="version-badge">v{displayVersion}</span>
          {cursorBadges}
        </div>
        <div className="editor-actions">
          <button className="btn btn--secondary btn--small" onClick={() => setShowShare(true)}>
            Поделиться
          </button>
          <button className="btn btn--ghost btn--small" onClick={() => navigate('/documents')}>
            Назад
          </button>
        </div>
      </div>

      <div className="format-toolbar">
        <button className="fmt-btn" onClick={() => handleFormat('bold')} title="Жирный (Ctrl+B)">
          <strong>B</strong>
        </button>
        <span className="fmt-sep" />
        <button className="fmt-btn" onClick={() => handleFormat('italic')} title="Курсив (Ctrl+I)">
          <em>I</em>
        </button>
        <span className="fmt-sep" />
        <button className="fmt-btn" onClick={() => handleFormat('underline')} title="Подчеркнутый (Ctrl+U)">
          <u>U</u>
        </button>
        <span className="fmt-sep" />
        <button className="fmt-btn" onClick={() => handleFormat('strikeThrough')} title="Зачеркнутый">
          <s>S</s>
        </button>
        <span className="fmt-sep" />
        <button className="fmt-btn" onClick={() => handleFormat('formatBlock', '<h2>')} title="Заголовок">
          H
        </button>
        <span className="fmt-sep" />
        <button className="fmt-btn" onClick={() => handleFormat('formatBlock', '<p>')} title="Обычный текст">
          ¶
        </button>
        <span className="fmt-sep" />
        <button className="fmt-btn" onClick={() => handleFormat('insertUnorderedList')} title="Список">
          • list
        </button>
        <span className="fmt-sep" />
        <button className="fmt-btn" onClick={() => handleFormat('insertOrderedList')} title="Нумерованный список">
          1. list
        </button>
        <div className="fmt-right">
          <button className="fmt-btn" onClick={() => {
            const blob = new Blob([contentRef.current], { type: 'text/plain' })
            const a = document.createElement('a')
            a.href = URL.createObjectURL(blob)
            a.download = docTitle ? `${docTitle}.txt` : 'document.txt'
            a.click()
            URL.revokeObjectURL(a.href)
          }} title="Скачать файл">
            ⬇
          </button>
          <button className="fmt-btn" onClick={handleSave} title="Сохранить">
            💾
          </button>
        </div>
      </div>

      {showShare && id && ownerId && (
        <ShareModal documentId={id} ownerId={ownerId} onClose={() => setShowShare(false)} />
      )}

      <div className="editor-workspace">
        <div className="editor-stage">
          <div
            id="editor-content"
            ref={editorRef}
            className="editor-content"
            contentEditable
            suppressContentEditableWarning
            onInput={handleInput}
            onKeyDown={handleKeyDown}
            onMouseUp={handleCursorMove}
            onKeyUp={handleCursorMove}
            onClick={handleCursorMove}
          />
        </div>
        <aside className="editor-sidebar">
          {id && <FileAttachmentsPanel documentId={id} onFileContent={(text, _name) => {
            const html = `<p>${text.replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/\n/g, '<br>')}</p>`
            loadContent(html)
            handleSave()
          }} />}
        </aside>
      </div>
    </div>
  )
}
