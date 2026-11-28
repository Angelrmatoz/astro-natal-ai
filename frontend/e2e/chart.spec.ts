import { expect, test } from '@playwright/test'
import { chart, mockSessionApi, seedSession } from './fixtures'

test('shows the chart without houses when the hour is unknown', async ({ page }) => {
  await seedSession(page)
  await mockSessionApi(page)
  await page.route('**/api/charts/me', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify(chart),
    }),
  )
  await page.route('**/api/readings/current**', (route) =>
    route.fulfill({
      status: 404,
      contentType: 'application/json',
      body: JSON.stringify({ title: 'Lectura no encontrada', status: 404 }),
    }),
  )

  await page.goto('/chart')

  await expect(page.getByRole('heading', { name: 'Tu carta natal' })).toBeVisible()
  await expect(page.getByRole('rowheader', { name: 'Sol' })).toBeVisible()
  await expect(page.getByRole('cell', { name: '24° 30′ Tauro' })).toBeVisible()
  await expect(page.getByText('Sin hora', { exact: true })).toBeVisible()
  await expect(page.getByText(/no tiene hora de nacimiento/)).toBeVisible()
  await expect(page.getByRole('heading', { name: 'Casas' })).toHaveCount(0)
  await expect(page.getByRole('listitem').filter({ hasText: 'Sol trígono Luna' })).toBeVisible()
})

test('keeps generating after leaving the chart before the reading is ready', async ({ page }) => {
  const natalReading = {
    id: 'r-pending',
    chartId: chart.id,
    tipo: 'natal',
    rangoInicio: chart.fechaNac,
    rangoFin: chart.fechaNac,
    contenidoTexto: 'Tu Sol en Tauro sigue trabajando mientras esperas.',
    modelo: 'gemini-flash-lite-latest',
    creadoEn: '2026-11-28T01:43:17Z',
  }
  let stored = false
  let generateCalls = 0
  let release!: () => void
  const gate = new Promise<void>((resolve) => {
    release = resolve
  })

  await seedSession(page)
  await mockSessionApi(page)
  await page.route('**/api/charts/me', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify(chart),
    }),
  )
  await page.route('**/api/readings/current**', (route) => {
    if (!stored) {
      return route.fulfill({
        status: 404,
        contentType: 'application/json',
        body: JSON.stringify({ title: 'Lectura no encontrada', status: 404 }),
      })
    }
    return route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify(natalReading),
    })
  })
  await page.route('**/api/readings', async (route) => {
    generateCalls += 1
    await gate
    stored = true
    return route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify(natalReading),
    })
  })

  await page.goto('/chart')
  await page.getByRole('button', { name: 'Analizar mi carta' }).click()
  await expect(page.getByText(/La lectura se está generando en segundo plano/)).toBeVisible()

  await page.getByRole('link', { name: 'Lecturas' }).first().click()
  await expect(page.getByRole('heading', { name: 'Tus lecturas' })).toBeVisible()
  await page.getByRole('link', { name: 'Carta', exact: true }).first().click()

  await expect(page.getByRole('heading', { name: 'Tu carta natal' })).toBeVisible()
  await expect(page.getByText(/La lectura se está generando en segundo plano/)).toBeVisible()

  release()
  await expect(page.getByText(/Tu Sol en Tauro sigue trabajando/)).toBeVisible({ timeout: 15000 })
  expect(generateCalls).toBe(1)
})

test('keeps the natal reading after leaving and returning to the chart', async ({ page }) => {
  const natalReading = {
    id: 'r-natal',
    chartId: chart.id,
    tipo: 'natal',
    rangoInicio: chart.fechaNac,
    rangoFin: chart.fechaNac,
    contenidoTexto:
      'Tu Sol en Tauro organiza la vida cotidiana.\n\nLa Luna en Libra busca equilibrio.',
    modelo: 'gemini-flash-lite-latest',
    creadoEn: '2026-11-28T01:43:17Z',
  }
  let stored = false
  let generateCalls = 0

  await seedSession(page)
  await mockSessionApi(page)
  await page.route('**/api/charts/me', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify(chart),
    }),
  )
  await page.route('**/api/readings/current**', (route) => {
    if (!stored) {
      return route.fulfill({
        status: 404,
        contentType: 'application/json',
        body: JSON.stringify({ title: 'Lectura no encontrada', status: 404 }),
      })
    }
    return route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify(natalReading),
    })
  })
  await page.route('**/api/readings', (route) => {
    generateCalls += 1
    stored = true
    return route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify(natalReading),
    })
  })

  await page.goto('/chart')
  await page.getByRole('button', { name: 'Analizar mi carta' }).click()
  await expect(page.getByText(/Tu Sol en Tauro/)).toBeVisible()

  await page.goto('/chart')

  await expect(page.getByText(/Tu Sol en Tauro/)).toBeVisible()
  await expect(page.getByText(/La Luna en Libra/)).toBeVisible()
  await expect(page.getByRole('button', { name: 'Analizar mi carta' })).toHaveCount(0)
  expect(generateCalls).toBe(1)
})
