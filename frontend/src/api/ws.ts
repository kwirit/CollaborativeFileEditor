export type OperationType = 'INSERT' | 'DELETE'

export interface EditOperation {
  type: OperationType
  position: number
  text?: string
  length?: number
}

export interface CursorPosition {
  userId: string
  position: number
  color?: string
}

export interface CollaborationMessage {
  type: string
  version?: number | null
  ops?: EditOperation[] | null
  position?: number | null
  cursors?: CursorPosition[] | null
  byUser?: string | null
  content?: string | null
}

type Handlers = {
  onMessage?: (msg: CollaborationMessage) => void
  onOpen?: () => void
  onClose?: () => void
  onError?: (err: Event) => void
}

export function connectDocumentWS(docId: string, token: string, handlers: Handlers) {
  const protocol = window.location.protocol === 'https:' ? 'wss' : 'ws'
  const host = window.location.host
  const url = `${protocol}://${host}/ws/document/${docId}?token=${encodeURIComponent(token)}`

  let ws: WebSocket | null = null
  let reconnectTimeout = 3000
  let closedByUser = false

  function create() {
    ws = new WebSocket(url)
    ws.onopen = () => {
      handlers.onOpen?.()
    }
    ws.onmessage = evt => {
      try {
        const data = JSON.parse(evt.data) as CollaborationMessage
        handlers.onMessage?.(data)
      } catch (e) {
        // ignore parse errors
      }
    }
    ws.onclose = () => {
      handlers.onClose?.()
      if (!closedByUser) {
        setTimeout(() => create(), reconnectTimeout)
      }
    }
    ws.onerror = e => {
      handlers.onError?.(e)
      // let onclose handle reconnect
    }
  }

  create()

  function send(msg: CollaborationMessage) {
    if (!ws || ws.readyState !== WebSocket.OPEN) return false
    try {
      ws.send(JSON.stringify(msg))
      return true
    } catch {
      return false
    }
  }

  function sendEdit(version: number | null, ops: EditOperation[]) {
    return send({ type: 'EDIT', version: version ?? null, ops })
  }

  function sendCursor(position: number) {
    return send({ type: 'CURSOR', position })
  }

  function ping() {
    return send({ type: 'PING' })
  }

  function close() {
    closedByUser = true
    ws?.close()
  }

  return { send, sendEdit, sendCursor, ping, close }
}

export default connectDocumentWS
