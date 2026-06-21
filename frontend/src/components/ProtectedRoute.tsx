import { type ReactNode } from 'react'
import { useAuth } from '../context/AuthContext'

export default function ProtectedRoute({ children }: { children: ReactNode }) {
  const { loading } = useAuth()

  if (loading) return <div className="page"><p>Loading...</p></div>

  return <>{children}</>
}
