import { useEffect, useState } from 'react'
import { checkHealth } from '../services/api'
import './Home.css'

type ConnectionStatus = 'checking' | 'connected' | 'disconnected'

const STATUS_TEXT: Record<ConnectionStatus, string> = {
  checking: 'Checking...',
  connected: 'Backend Connected',
  disconnected: 'Backend Disconnected',
}

/**
 * Homepage of Knowledge Circle.
 * Phase 1: shows the project name and the backend connection status.
 */
function Home() {
  const [status, setStatus] = useState<ConnectionStatus>('checking')
  const [message, setMessage] = useState('')

  useEffect(() => {
    let active = true

    checkHealth()
      .then((data) => {
        if (!active) return
        setStatus('connected')
        setMessage(data.message)
      })
      .catch((error: unknown) => {
        if (!active) return
        console.error('Backend health check failed:', error)
        setStatus('disconnected')
        setMessage('')
      })

    // Stops state updates if the page closes before the call ends.
    return () => {
      active = false
    }
  }, [])

  return (
    <main className="home">
      <h1 className="home-title">Knowledge Circle</h1>
      <p className="home-subtitle">Collaborative Knowledge Sharing Platform</p>

      <p className={`home-status home-status--${status}`}>{STATUS_TEXT[status]}</p>

      {status === 'connected' && message && <p className="home-message">{message}</p>}
    </main>
  )
}

export default Home
