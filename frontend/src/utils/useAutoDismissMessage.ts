import { useCallback, useEffect, useRef, useState } from 'react'

const DISMISS_DELAY_MS = 3500
const FADE_DURATION_MS = 300

/**
 * Message state that fades out and clears itself after a short delay.
 * A new message replaces the old one and restarts the timer.
 * Timers are always cleared on unmount.
 */
export function useAutoDismissMessage(
  delay = DISMISS_DELAY_MS,
): [string, (next: string) => void, boolean] {
  const [message, setMessageState] = useState('')
  const [isLeaving, setIsLeaving] = useState(false)
  const dismissTimer = useRef<number | null>(null)
  const fadeTimer = useRef<number | null>(null)

  const clearTimers = useCallback(() => {
    if (dismissTimer.current !== null) {
      window.clearTimeout(dismissTimer.current)
      dismissTimer.current = null
    }
    if (fadeTimer.current !== null) {
      window.clearTimeout(fadeTimer.current)
      fadeTimer.current = null
    }
  }, [])

  const setMessage = useCallback(
    (next: string) => {
      clearTimers()
      setIsLeaving(false)
      if (!next) {
        setMessageState('')
        return
      }

      setMessageState(next)
      dismissTimer.current = window.setTimeout(() => {
        dismissTimer.current = null
        setIsLeaving(true)
        fadeTimer.current = window.setTimeout(() => {
          fadeTimer.current = null
          setMessageState('')
          setIsLeaving(false)
        }, FADE_DURATION_MS)
      }, delay)
    },
    [clearTimers, delay],
  )

  useEffect(() => clearTimers, [clearTimers])

  return [message, setMessage, isLeaving]
}
