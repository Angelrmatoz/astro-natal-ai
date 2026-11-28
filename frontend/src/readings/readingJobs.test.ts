import { generateReading } from '../api/astro'
import type { ReadingResponse } from '../api/types'
import { generateReadingOnce, hasPendingReading } from './readingJobs'

jest.mock('../api/astro', () => ({
  generateReading: jest.fn(),
}))

const mockedGenerate = generateReading as jest.MockedFunction<typeof generateReading>

const reading: ReadingResponse = {
  id: 'r1',
  chartId: 'chart-1',
  tipo: 'natal',
  rangoInicio: '1990-05-15',
  rangoFin: '1990-05-15',
  contenidoTexto: 'Lectura de prueba.',
  modelo: 'gemini-flash-lite-latest',
  creadoEn: '2026-11-28T00:00:00Z',
}

beforeEach(() => {
  jest.clearAllMocks()
  sessionStorage.clear()
})

test('reuses the in-flight generation and clears the pending marker', async () => {
  let resolve!: (value: ReadingResponse) => void
  mockedGenerate.mockReturnValue(
    new Promise((resolvePromise) => {
      resolve = resolvePromise
    }),
  )

  const first = generateReadingOnce('chart-1', 'natal')
  const second = generateReadingOnce('chart-1', 'natal')

  expect(mockedGenerate).toHaveBeenCalledTimes(1)
  expect(hasPendingReading('chart-1', 'natal')).toBe(true)

  resolve(reading)
  await expect(first).resolves.toEqual(reading)
  await expect(second).resolves.toEqual(reading)
  await Promise.resolve()

  expect(hasPendingReading('chart-1', 'natal')).toBe(false)
})

test('starts a new generation after the previous one finishes', async () => {
  mockedGenerate.mockResolvedValue(reading)

  await generateReadingOnce('chart-2', 'day')
  await generateReadingOnce('chart-2', 'day')

  expect(mockedGenerate).toHaveBeenCalledTimes(2)
})
