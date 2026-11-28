import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { calculateChart, getChartDraft } from '../api/astro'
import type { ChartResponse } from '../api/types'
import { useAuth } from '../auth/useAuth'
import { useMyChart } from '../chart/useMyChart'

export function DashboardPage() {
  const { session } = useAuth()
  const { chart, status, error } = useMyChart()
  const navigate = useNavigate()
  const [draft, setDraft] = useState<ChartResponse | null>(null)
  const [calculating, setCalculating] = useState(false)
  const [calcError, setCalcError] = useState<string | null>(null)

  useEffect(() => {
    if (status !== 'missing') {
      return
    }
    const controller = new AbortController()
    getChartDraft(controller.signal)
      .then(setDraft)
      .catch(() => {
        if (!controller.signal.aborted) {
          setDraft(null)
        }
      })
    return () => controller.abort()
  }, [status])

  async function handleCalculate() {
    setCalcError(null)
    setCalculating(true)
    try {
      await calculateChart()
      navigate('/chart', { replace: true, viewTransition: true })
    } catch (cause) {
      setCalcError(cause instanceof Error ? cause.message : 'No se pudo calcular tu carta')
    } finally {
      setCalculating(false)
    }
  }

  return (
    <div className="stack">
      <header className="page__header">
        <h1 className="display">Hola, {session?.user.nombre}</h1>
        {status === 'loading' ? (
          <p className="lede">Buscando tu carta natal…</p>
        ) : chart ? (
          <p className="lede">
            Tu carta está calculada para el {chart.fechaNac} en {chart.ciudad}.
          </p>
        ) : draft ? (
          <p className="lede">Tus datos están guardados. Calcula tu carta cuando quieras.</p>
        ) : (
          <p className="lede">
            Falta el dato que abre todo: la fecha, la hora y el lugar en que naciste.
          </p>
        )}
      </header>

      {error ? (
        <p className="alert" role="alert">
          {error}
        </p>
      ) : null}

      <div>
        {chart ? (
          <Link className="button" to="/chart" viewTransition>
            Ver mi carta natal
          </Link>
        ) : draft ? (
          <button className="button" type="button" disabled={calculating} onClick={handleCalculate}>
            {calculating ? 'Calculando…' : 'Calcular mi carta'}
          </button>
        ) : (
          <Link className="button" to="/onboarding" viewTransition>
            Completar mis datos de nacimiento
          </Link>
        )}
      </div>

      {calcError ? (
        <p className="alert" role="alert">
          {calcError}
        </p>
      ) : null}

      <section aria-labelledby="journey-title">
        <h2 id="journey-title" className="section-title">
          Lo que se desbloquea
        </h2>
        <ul className="journey">
          <li>
            <h3>Carta natal</h3>
            <p>Posiciones planetarias, ascendente y casas calculadas con tus datos de nacimiento.</p>
            <span className="journey__status">{chart ? 'Listo' : 'Pendiente'}</span>
          </li>
          <li>
            <h3>Tránsitos</h3>
            <p>Los planetas de hoy y los aspectos que forman con tu carta.</p>
            <span className="journey__status">{chart ? 'Disponible' : 'Pendiente'}</span>
          </li>
          <li>
            <h3>Lecturas</h3>
            <p>Interpretación de tu carta y, más adelante, lectura diaria, semanal y mensual.</p>
            <span className="journey__status">{chart ? 'Disponible' : 'Pendiente'}</span>
          </li>
        </ul>
      </section>
    </div>
  )
}
