import { useEffect, useState } from 'react'
import Home from './pages/Home'
import Login from './pages/Login'
import Questions from './pages/Questions'
import Register from './pages/Register'
import './pages/Auth.css'
import { clearToken, getToken } from './services/api'
import { fetchProfile } from './services/auth'
import type { UserProfile } from './services/auth'

type Screen = 'home' | 'login' | 'register'

/**
 * No router: home, login, register, or the questions screen.
 * No token means the public screens. A token means the questions screen.
 */
function App() {
  const [screen, setScreen] = useState<Screen>('home')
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
    setScreen('home')
  }

  if (restoring) {
    return (
      <div className="auth-loading" role="status">
        <span className="auth-loading__mark" aria-hidden="true">
          <svg width="22" height="22" viewBox="0 0 24 24" fill="none">
            <circle cx="12" cy="12" r="8.4" stroke="currentColor" strokeWidth="1.7" />
            <circle cx="12" cy="12" r="3.1" fill="var(--accent-500)" />
          </svg>
        </span>
        <p>Loading your workspace...</p>
      </div>
    )
  }

  if (user) {
    return <Questions user={user} onLogout={handleLogout} />
  }

  if (screen === 'home') {
    return (
      <Home
        onLogin={() => {
          setNotice('')
          setScreen('login')
        }}
        onRegister={() => {
          setNotice('')
          setScreen('register')
        }}
      />
    )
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
