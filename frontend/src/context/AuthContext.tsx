import {
  createContext,
  useContext,
  useState,
  useEffect,
  useCallback,
  type ReactNode,
} from 'react'
import type { UserResponse } from '../api/auth'
import { getMe } from '../api/auth'

const TOKEN_KEY = 'auth_token'

// ─── Test / dev mode: мок-сессия без бэкенда ───────────────────────────────
const MOCK_TOKEN = 'mock-token-for-testing'
const MOCK_USER: UserResponse = {
  id: 'guest-001',
  username: 'Гость',
  email: 'guest@example.com',
  createdAt: new Date().toISOString(),
}
// ─────────────────────────────────────────────────────────────────────────────

interface AuthContextValue {
  token: string | null
  user: UserResponse | null
  loading: boolean
  setToken: (token: string) => void
  logout: () => void
}

const AuthContext = createContext<AuthContextValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  // const [token, setTokenState] = useState<string | null>(() =>
  //   localStorage.getItem(TOKEN_KEY),
  // )
  const [token, setTokenState] = useState<string | null>(() =>
    localStorage.getItem(TOKEN_KEY) ?? MOCK_TOKEN,
  )
  const [user, setUser] = useState<UserResponse | null>(null)
  const [loading, setLoading] = useState(true)

  const setToken = useCallback((newToken: string) => {
    localStorage.setItem(TOKEN_KEY, newToken)
    setTokenState(newToken)
  }, [])

  const logout = useCallback(() => {
    localStorage.removeItem(TOKEN_KEY)
    setTokenState(null)
    setUser(null)
  }, [])

  useEffect(() => {
    if (!token) {
      setUser(MOCK_USER)
      setLoading(false)
      return
    }

    if (token === MOCK_TOKEN) {
      setUser(MOCK_USER)
      setLoading(false)
      return
    }

    getMe(token)
      .then(setUser)
      // .catch(() => {
      //   localStorage.removeItem(TOKEN_KEY)
      //   setTokenState(null)
      // })
      .catch(() => {
        setUser(MOCK_USER)
      })
      .finally(() => setLoading(false))
  }, [token])

  return (
    <AuthContext.Provider value={{ token, user, loading, setToken, logout }}>
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used within AuthProvider')
  return ctx
}
