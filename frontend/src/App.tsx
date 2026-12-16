import { useEffect, useState } from 'react'
import Login from './pages/Login'
import Questions from './pages/Questions'
import Register from './pages/Register'
import './pages/Auth.css'
import { clearToken, getToken } from './services/api'
import { fetchProfile } from './services/auth'
import type { UserProfile } from './services/auth'

type Screen = 'login' | 'register'

/**
 * No router: login, register, or the questions screen.
 * No token means login. A token means the questions screen.
 */
function App() {
  const [screen, setScreen] = useState<Screen>('login')
  const [user, setUser] = useState<UserProfile | null>(null)
  const [notice, setNotice] = useState('')
  const [restoring, setRestoring] = useState(() => getToken() !== null)

  // On a page reload, a stored token is checked against GET /api/users/me.
  useEffect(() => {
    if (!getToken()) return

    let active = true
    fetchProfile()
      .then((profile) => {
        if (active) setUser(profile)
      })
      .catch(() => {
        if (active) clearToken()
      })
      .finally(() => {
        if (active) setRestoring(false)
      })

    return () => {
      active = false
    }
  }, [])

  function handleRegistered(email: string) {
    setNotice(`Account created for ${email}. Please log in.`)
    setScreen('login')
  }

  function handleLoggedIn(profile: UserProfile) {
    setNotice('')
    setUser(profile)
  }

  function handleLogout() {
    clearToken()
    setNotice('')
    setUser(null)
    setScreen('login')
  }

  if (restoring) {
    return (
      <div className="auth-page">
        <p>Loading...</p>
      </div>
    )
  }

  if (user) {
    return <Questions user={user} onLogout={handleLogout} />
  }

  if (screen === 'register') {
    return (
      <Register onRegistered={handleRegistered} onGoToLogin={() => setScreen('login')} />
    )
  }

  return (
    <Login
      notice={notice}
      onLoggedIn={handleLoggedIn}
      onGoToRegister={() => {
        setNotice('')
        setScreen('register')
      }}
    />
  )
}

export default App
