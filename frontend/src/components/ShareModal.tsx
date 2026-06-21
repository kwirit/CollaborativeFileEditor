import { useCallback, useEffect, useRef, useState } from 'react'
import { addCollaborator, listCollaborators, removeCollaborator, type Collaborator } from '../api/documents'
import { getUserById, searchUserByEmail } from '../api/auth'
import { useAuth } from '../context/AuthContext'

interface ShareModalProps {
  documentId: string
  ownerId: string
  onClose: () => void
}

export default function ShareModal({ documentId, ownerId, onClose }: ShareModalProps) {
  const { token, user } = useAuth()
  const [collaborators, setCollaborators] = useState<Collaborator[]>([])
  const [usernames, setUsernames] = useState<Record<string, string>>({})
  const [email, setEmail] = useState('')
  const [loading, setLoading] = useState(true)
  const [adding, setAdding] = useState(false)
  const [error, setError] = useState('')
  const [foundUser, setFoundUser] = useState<{ id: string; email: string; username: string } | null>(null)
  const cacheRef = useRef<Record<string, string>>({})

  const isOwner = user?.id === ownerId
  const [ownerName, setOwnerName] = useState('')

  const load = useCallback(() => {
    if (!token) return
    if (!cacheRef.current[ownerId]) {
      getUserById(ownerId, token).then(u => {
        cacheRef.current[ownerId] = u.username
        setOwnerName(u.username)
      }).catch(() => setOwnerName(ownerId))
    } else {
      setOwnerName(cacheRef.current[ownerId])
    }
    listCollaborators(documentId, token)
      .then(async (list) => {
        setCollaborators(list)
        const ids = list.map(c => c.userId).filter(id => !cacheRef.current[id])
        if (ids.length === 0) {
          setUsernames({ ...cacheRef.current })
        } else {
          const results = await Promise.allSettled(ids.map(id => getUserById(id, token)))
          results.forEach((r, i) => {
            if (r.status === 'fulfilled') cacheRef.current[ids[i]] = r.value.username
          })
          setUsernames({ ...cacheRef.current })
        }
      })
      .catch(() => setError('Не удалось загрузить список участников'))
      .finally(() => setLoading(false))
  }, [documentId, token])

  useEffect(() => { load() }, [load])

  useEffect(() => {
    if (!email.trim() || !token) {
      setFoundUser(null)
      return
    }
    const timer = setTimeout(() => {
      searchUserByEmail(email.trim(), token)
        .then(u => setFoundUser(u))
        .catch(() => setFoundUser(null))
    }, 400)
    return () => clearTimeout(timer)
  }, [email, token])

  async function handleAdd() {
    if (!token || !foundUser) return
    setAdding(true)
    setError('')
    try {
      await addCollaborator(documentId, { userId: foundUser.id, role: 'editor' }, token)
      setEmail('')
      setFoundUser(null)
      load()
    } catch {
      setError('Не удалось добавить участника')
    } finally {
      setAdding(false)
    }
  }

  async function handleRemove(userId: string) {
    if (!token) return
    try {
      await removeCollaborator(documentId, userId, token)
      setCollaborators(prev => prev.filter(c => c.userId !== userId))
    } catch {
      setError('Не удалось удалить участника')
    }
  }

  return (
    <div className="modal-overlay" onClick={onClose}>
      <div className="modal" onClick={e => e.stopPropagation()}>
        <div className="modal-header">
          <h2>Доступ к документу</h2>
          <button className="btn btn--ghost btn--small" onClick={onClose}>✕</button>
        </div>

        <div className="modal-body">
          <p className="eyebrow">Владелец</p>
          <p className="share-owner">{user?.id === ownerId ? 'Вы' : ownerName || ownerId}</p>

          <p className="eyebrow" style={{ marginTop: 16 }}>Участники</p>
          {loading && <p className="share-loading">Загрузка...</p>}
          {!loading && collaborators.length === 0 && (
            <p className="share-empty">Нет участников с доступом</p>
          )}
          {!loading && collaborators.length > 0 && (
            <ul className="share-list">
                  {collaborators.map(c => (
                <li key={c.id} className="share-list-item">
                  <div>
                    <span className="share-user-id">{usernames[c.userId] || c.userId}</span>
                    <span className="share-role">{c.role}</span>
                  </div>
                  {isOwner && (
                    <button
                      className="btn btn--ghost btn--small"
                      onClick={() => handleRemove(c.userId)}
                    >
                      Удалить
                    </button>
                  )}
                </li>
              ))}
            </ul>
          )}

          {isOwner && (
            <div className="share-add" style={{ marginTop: 16 }}>
              <p className="eyebrow">Добавить по email</p>
              <div className="share-add-row">
                <input
                  value={email}
                  onChange={e => setEmail(e.target.value)}
                  placeholder="Введите email пользователя"
                  className="share-input"
                />
                <button
                  className="btn btn--primary"
                  disabled={!foundUser || adding}
                  onClick={handleAdd}
                >
                  {adding ? '...' : 'Добавить'}
                </button>
              </div>
              {foundUser && (
                <p className="share-found">Найден: {foundUser.username} ({foundUser.email})</p>
              )}
              {error && <p className="inline-error">{error}</p>}
            </div>
          )}
        </div>
      </div>
    </div>
  )
}
