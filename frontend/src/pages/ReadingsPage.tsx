import { useState } from 'react'
import { Link, Navigate } from 'react-router-dom'
import type { ChartResponse, ReadingResponse } from '../api/types'
import { useMyChart } from '../chart/useMyChart'
import { formatDate } from '../lib/format'
import { useReading } from '../readings/useReading'

type Period = 'day' | 'week' | 'month'

const PERIODS: { value: Period; label: string; phrase: string }[] = [
  { value: 'day', label: 'Día', phrase: 'del día' },
  { value: 'week', label: 'Semana', phrase: 'de la semana' },
  { value: 'month', label: 'Mes', phrase: 'del mes' },
]

function nextAvailableDate(reading: ReadingResponse) {
  const next = new Date(`${reading.rangoFin}T00:00:00Z`)
  next.setUTCDate(next.getUTCDate() + 1)
  return formatDate(next.toISOString().slice(0, 10))
}

function ReadingsDetail({ chart }: { chart: ChartResponse }) {
  const [period, setPeriod] = useState<Period>('day')
  const { reading, checking, pending, error, generate } = useReading(chart.id, period)

  const phrase = PERIODS.find((option) => option.value === period)?.phrase ?? 'del día'

  return (
    <div className="stack">
      <header className="page__header">
        <h1 className="display">Tus lecturas</h1>
        <p className="lede">
          Una interpretación de los tránsitos de hoy sobre tu carta. Se guarda: la misma fecha no se
          vuelve a generar.
        </p>
        <p>
          <Link className="text-link" to="/chart" viewTransition>
            Volver a mi carta
          </Link>
        </p>
      </header>

      <div className="segmented" role="group" aria-label="Periodo de la lectura">
        {PERIODS.map((option) => (
          <button
            key={option.value}
            type="button"
            className="segmented__option"
            aria-pressed={period === option.value}
            onClick={() => setPeriod(option.value)}
          >
            {option.label}
          </button>
        ))}
      </div>

      {checking && !reading ? <p className="muted">Buscando tu lectura…</p> : null}

      {reading ? (
        <>
          <article className="reading" aria-label={`Lectura ${phrase}`}>
            {reading.contenidoTexto
              .split(/\n{2,}/)
              .map((paragraph) => paragraph.replace(/^#{1,6}\s*/gm, '').replace(/\*/g, '').trim())
              .filter((paragraph) => paragraph !== '')
              .map((paragraph, index) => (
                <p key={index}>{paragraph}</p>
              ))}
          </article>
          <p className="notice">
            Ya tienes tu lectura {phrase}. Podrás generar otra el{' '}
            <strong>{nextAvailableDate(reading)}</strong> a las 00:00 de la zona horaria de tu
            carta. Hasta entonces se muestra esta misma lectura.
          </p>
        </>
      ) : null}

      {pending ? (
        <p className="notice">
          La lectura se está generando en segundo plano. Puedes cambiar de pestaña o salir de esta
          página; al volver, seguirá aquí.
        </p>
      ) : null}

      {error ? (
        <p className="alert" role="alert">
          {error}
        </p>
      ) : null}

      <div className="reading__actions">
        {!reading && !checking ? (
          <button type="button" className="button" onClick={generate} disabled={pending}>
            {pending ? 'Generando… puede tardar unos minutos' : `Generar lectura ${phrase}`}
          </button>
        ) : null}
        <span className="muted">
          Interpretación astrológica, no consejo médico ni legal. Tus datos de nacimiento se envían
          a Google AI para generar la lectura.
        </span>
      </div>
    </div>
  )
}

export function ReadingsPage() {
  const { chart, status, error } = useMyChart()

  if (status === 'loading') {
    return <p className="muted">Cargando tu carta…</p>
  }
  if (status === 'missing') {
    return <Navigate to="/onboarding" replace />
  }
  if (!chart) {
    return (
      <p className="alert" role="alert">
        {error ?? 'No se pudo cargar tu carta.'}
      </p>
    )
  }
  return <ReadingsDetail chart={chart} />
}
