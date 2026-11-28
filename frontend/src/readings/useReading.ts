import { useCallback, useEffect, useState } from 'react'
import { getCurrentReading } from '../api/astro'
import { ApiError } from '../api/client'
import type { ReadingResponse } from '../api/types'
import {
  clearPendingReading,
  generateReadingOnce,
  hasPendingReading,
  type ReadingType,
} from './readingJobs'

const POLL_INTERVAL_MS = 3000
const MAX_WAIT_MS = 5 * 60 * 1000

function readingErrorMessage(cause: unknown) {
  if (cause instanceof ApiError && cause.status === 503) {
    return 'La IA no está disponible ahora. Intenta de nuevo en unos minutos.'
  }
  return cause instanceof Error ? cause.message : 'No se pudo generar la lectura.'
}

export function useReading(chartId: string, type: ReadingType) {
  const [reading, setReading] = useState<ReadingResponse | null>(null)
  const [checking, setChecking] = useState(true)
  const [pending, setPending] = useState(() => hasPendingReading(chartId, type))
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let stopped = false
    let timer: number | undefined
    const controller = new AbortController()
    const deadline = Date.now() + MAX_WAIT_MS

    setReading(null)
    setError(null)
    setChecking(true)
    setPending(hasPendingReading(chartId, type))

    const schedule = () => {
      if (stopped) return
      if (timer !== undefined) {
        window.clearTimeout(timer)
      }
      if (Date.now() >= deadline) {
        clearPendingReading(chartId, type)
        setPending(false)
        setError('La lectura está tardando más de lo esperado. Inténtalo de nuevo en unos minutos.')
        return
      }
      timer = window.setTimeout(() => void check(), POLL_INTERVAL_MS)
    }

    async function check() {
      try {
        const current = await getCurrentReading(chartId, type, controller.signal)
        if (stopped) return
        clearPendingReading(chartId, type)
        setReading(current)
        setChecking(false)
        setPending(false)
      } catch (cause) {
        if (stopped || controller.signal.aborted) return
        if (cause instanceof ApiError && cause.status === 404) {
          setChecking(false)
          if (hasPendingReading(chartId, type)) {
            setPending(true)
            schedule()
          } else {
            setPending(false)
          }
          return
        }
        clearPendingReading(chartId, type)
        setChecking(false)
        setPending(false)
        setError(readingErrorMessage(cause))
      }
    }

    void check()

    const onVisibility = () => {
      if (document.visibilityState !== 'visible') return
      if (timer !== undefined) {
        window.clearTimeout(timer)
        timer = undefined
      }
      void check()
    }
    document.addEventListener('visibilitychange', onVisibility)

    return () => {
      stopped = true
      controller.abort()
      if (timer !== undefined) {
        window.clearTimeout(timer)
      }
      document.removeEventListener('visibilitychange', onVisibility)
    }
  }, [chartId, type])

  const generate = useCallback(async () => {
    setError(null)
    setPending(true)
    try {
      const result = await generateReadingOnce(chartId, type)
      setReading(result)
      setChecking(false)
    } catch (cause) {
      setError(readingErrorMessage(cause))
    } finally {
      setPending(false)
    }
  }, [chartId, type])

  return { reading, checking, pending, error, generate }
}
