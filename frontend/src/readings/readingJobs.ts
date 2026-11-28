import { generateReading } from '../api/astro'
import type { ReadingResponse } from '../api/types'

export type ReadingType = 'natal' | 'day' | 'week' | 'month'

const PENDING_PREFIX = 'astro:reading-pending:'
const jobs = new Map<string, Promise<ReadingResponse>>()

function jobKey(chartId: string, type: ReadingType) {
  return `${chartId}:${type}`
}

function markerKey(chartId: string, type: ReadingType) {
  return `${PENDING_PREFIX}${jobKey(chartId, type)}`
}

function readMarker(chartId: string, type: ReadingType) {
  try {
    return sessionStorage.getItem(markerKey(chartId, type)) === '1'
  } catch {
    return false
  }
}

function writeMarker(chartId: string, type: ReadingType) {
  try {
    sessionStorage.setItem(markerKey(chartId, type), '1')
  } catch {
    // sessionStorage puede estar bloqueado; el job en memoria sigue funcionando.
  }
}

export function hasPendingReading(chartId: string, type: ReadingType) {
  return jobs.has(jobKey(chartId, type)) || readMarker(chartId, type)
}

export function clearPendingReading(chartId: string, type: ReadingType) {
  try {
    sessionStorage.removeItem(markerKey(chartId, type))
  } catch {
    // Nada que limpiar.
  }
}

/**
 * Un solo POST por carta y periodo, aunque el componente que lo inició se desmonte.
 * El backend guarda la lectura; si el navegador recarga la página, el marcador de
 * sessionStorage permite reanudar con polling.
 */
export function generateReadingOnce(chartId: string, type: ReadingType) {
  const key = jobKey(chartId, type)
  const existing = jobs.get(key)
  if (existing) {
    return existing
  }

  writeMarker(chartId, type)
  const job = generateReading(chartId, type)
  jobs.set(key, job)
  job.then(
    () => {
      jobs.delete(key)
      clearPendingReading(chartId, type)
    },
    () => {
      jobs.delete(key)
      clearPendingReading(chartId, type)
    },
  )
  return job
}
