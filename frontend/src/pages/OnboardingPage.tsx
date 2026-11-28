import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { Navigate, useLocation, useNavigate } from 'react-router-dom'
import { calculateChart, getChartDraft, saveChart } from '../api/astro'
import type { ChartRequest, ChartResponse } from '../api/types'
import { useAuth } from '../auth/useAuth'
import { useMyChart } from '../chart/useMyChart'
import { BirthDataFields } from '../components/BirthDataFields'
import { chartErrorMessage } from '../forms/chartErrorMessage'
import { chartRequestFromFormData } from '../forms/chartRequestFromFormData'
import { useUserInvalidSync } from '../forms/useUserInvalidSync'

function todayLocal() {
  const today = new Date()
  const month = String(today.getMonth() + 1).padStart(2, '0')
  const day = String(today.getDate()).padStart(2, '0')
  return `${today.getFullYear()}-${month}-${day}`
}

type OnboardingState = {
  draft?: ChartRequest
  error?: string
}

export function OnboardingPage() {
  const { session } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const { status } = useMyChart()
  const formRef = useUserInvalidSync<HTMLFormElement>()
  const state = (location.state as OnboardingState | null) ?? {}
  const [error, setError] = useState<string | null>(state.error ?? null)
  const [pending, setPending] = useState(false)
  const [draft, setDraft] = useState<ChartResponse | null>(null)
  const [loaded, setLoaded] = useState(false)
  const [editing, setEditing] = useState(false)
  const [calculating, setCalculating] = useState(false)

  useEffect(() => {
    if (status !== 'missing') {
      return
    }
    const controller = new AbortController()
    getChartDraft(controller.signal)
      .then((result) => {
        setDraft(result)
        setLoaded(true)
      })
      .catch(() => {
        if (!controller.signal.aborted) {
          setLoaded(true)
        }
      })
    return () => controller.abort()
  }, [status])

  if (status === 'ready') {
    return <Navigate to="/chart" replace />
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!session) {
      return
    }
    setError(null)
    setPending(true)
    try {
      await saveChart(chartRequestFromFormData(new FormData(event.currentTarget)))
      navigate('/chart', { replace: true, viewTransition: true })
    } catch (cause) {
      setError(chartErrorMessage(cause))
    } finally {
      setPending(false)
    }
  }

  async function handleCalculate() {
    setError(null)
    setCalculating(true)
    try {
      await calculateChart()
      navigate('/chart', { replace: true, viewTransition: true })
    } catch (cause) {
      setError(chartErrorMessage(cause))
    } finally {
      setCalculating(false)
    }
  }

  const initial = state.draft ?? draft ?? undefined
  const showSummary = draft !== null && !editing && !state.draft

  return (
    <div className="stack">
      <header className="page__header">
        <h1 className="display">Tus datos de nacimiento</h1>
        <p className="lede">
          {showSummary
            ? 'Ya tenemos tus datos guardados. Calcula tu carta cuando quieras.'
            : 'Con la fecha, la hora y el lugar calculamos tu carta natal. La hora es opcional: sin ella perdemos el ascendente y las casas, pero no los planetas ni los aspectos.'}
        </p>
      </header>

      {status === 'missing' && !loaded ? (
        <p className="notice">Buscando tus datos guardados…</p>
      ) : showSummary ? (
        <div className="stack">
          <p className="notice">
            {draft.fechaNac} · {draft.timeKnown ? draft.horaNac?.slice(0, 5) : 'sin hora'} ·{' '}
            {draft.ciudad}
          </p>
          <div className="form__actions">
            <button
              className="button"
              type="button"
              disabled={calculating}
              onClick={handleCalculate}
            >
              {calculating ? 'Calculando…' : 'Calcular mi carta'}
            </button>
            <button className="text-button" type="button" onClick={() => setEditing(true)}>
              Editar datos
            </button>
          </div>
        </div>
      ) : (
        <form className="form form--wide" ref={formRef} onSubmit={handleSubmit} aria-busy={pending}>
          <BirthDataFields initial={initial} fechaMax={todayLocal()} />

          {error ? (
            <p className="alert" role="alert">
              {error}
            </p>
          ) : null}

          <button type="submit" className="button" disabled={pending}>
            {pending ? 'Calculando tu carta…' : 'Calcular mi carta'}
          </button>
        </form>
      )}

      {showSummary && error ? (
        <p className="alert" role="alert">
          {error}
        </p>
      ) : null}
    </div>
  )
}
