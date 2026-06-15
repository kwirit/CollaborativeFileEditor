import { useAuth } from '../context/AuthContext'
import { useNavigate } from 'react-router-dom'

export default function ProfilePage() {
  const { user, logout } = useAuth()
  const navigate = useNavigate()

  function handleLogout() {
    logout()
    navigate('/login', { replace: true })
  }

  if (!user) return <div className="page"><p>Пользователь не загружен</p></div>
  // if (!user) return <div className="page"><p>Loading...</p></div>

  return (
    <div className="page">
      <div className="card">
        <h1>Profile</h1>
        <div className="info">
          <p><strong>ID:</strong> {user.id}</p>
          <p><strong>Username:</strong> {user.username}</p>
          <p><strong>Email:</strong> {user.email}</p>
          <p><strong>Registered:</strong> {new Date(user.createdAt).toLocaleString()}</p>
        </div>
        <button onClick={handleLogout} className="logout">Sign Out</button>
      </div>
    </div>
  )
}
