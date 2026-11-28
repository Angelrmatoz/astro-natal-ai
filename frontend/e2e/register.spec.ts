import { expect, test } from '@playwright/test'
import { chart, session } from './fixtures'

test('saves birth data and calculates the chart on account creation', async ({ page }) => {
  let registerPayload: Record<string, unknown> | null = null
  let calculated = 0

  await page.route('**/api/auth/register', async (route) => {
    registerPayload = route.request().postDataJSON()
    await route.fulfill({
      status: 201,
      contentType: 'application/json',
      body: JSON.stringify({ ...session, tokenType: 'Bearer' }),
    })
  })
  await page.route('**/api/auth/csrf', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({ token: 'test-csrf-token' }),
    }),
  )
  await page.route('**/api/geocoding/search**', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify([
        {
          ciudad: 'Santo Domingo, Distrito Nacional, República Dominicana',
          latitud: 18.47186,
          longitud: -69.89232,
          timezone: 'America/Santo_Domingo',
        },
      ]),
    }),
  )
  await page.route('**/api/charts/me', (route) => {
    if (calculated > 0) {
      return route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(chart) })
    }
    return route.fulfill({
      status: 404,
      contentType: 'application/problem+json',
      body: JSON.stringify({
        detail: 'No hay una carta natal guardada para este usuario',
        status: 404,
        title: 'Carta natal no encontrada',
      }),
    })
  })
  await page.route('**/api/charts/calculate', async (route) => {
    calculated += 1
    await route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(chart) })
  })

  await page.goto('/register')
  await page.getByLabel('Nombre').fill('Ana')
  await page.getByLabel('Correo').fill('ana@example.com')
  await page.getByLabel('Contraseña').fill('secret12345678')
  await page.getByLabel('Fecha de nacimiento').fill('1990-05-15')
  await page.getByLabel('No sé mi hora de nacimiento').check()
  await page.getByLabel('Ciudad de nacimiento').fill('Santo')
  await page.getByRole('option', { name: /Santo Domingo/ }).click()
  await page.getByRole('button', { name: 'Crear cuenta y calcular mi carta' }).click()

  await expect(page).toHaveURL(/\/chart$/)
  await expect(page.getByRole('heading', { name: 'Tu carta natal' })).toBeVisible()
  expect(registerPayload?.birthData).toMatchObject({
    fechaNac: '1990-05-15',
    horaNac: null,
    timeKnown: false,
    latitud: 18.47186,
    longitud: -69.89232,
    timezone: 'America/Santo_Domingo',
  })
  expect(calculated).toBe(1)
})

test('shows the duplicate email message and does not continue', async ({ page }) => {
  await page.route('**/api/auth/register', (route) =>
    route.fulfill({
      status: 409,
      contentType: 'application/problem+json',
      body: JSON.stringify({
        title: 'Email ya registrado',
        status: 409,
        detail: 'El email ya está registrado',
      }),
    }),
  )
  await page.route('**/api/auth/csrf', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({ token: 'test-csrf-token' }),
    }),
  )

  await page.goto('/register')
  await page.getByLabel('Nombre').fill('Ana')
  await page.getByLabel('Correo').fill('ana@example.com')
  await page.getByLabel('Contraseña').fill('secret12345678')
  await page.getByLabel('Fecha de nacimiento').fill('1990-05-15')
  await page.getByLabel('No sé mi hora de nacimiento').check()
  await page.getByLabel('Ciudad de nacimiento').fill('Santo Domingo')
  await page.getByRole('button', { name: 'Crear cuenta y calcular mi carta' }).click()

  await expect(page.getByRole('alert')).toHaveText('El email ya está registrado')
  await expect(page).toHaveURL(/\/register$/)
})
