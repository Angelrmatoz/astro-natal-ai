import { chromium, webkit, expect } from '@playwright/test'

const BASE_URL = process.env.LIVE_BASE_URL ?? 'http://localhost:5173'
const PASSWORD = 'secret12345678'
const stamp = Date.now()
const created = []

async function registerAndCalculate(browserType, name) {
  const browser = await browserType.launch()
  const page = await browser.newPage()
  const email = `live-e2e-${name}-${stamp}@example.com`
  created.push(email)

  try {
    await page.goto(`${BASE_URL}/register`)
    await page.getByLabel('Nombre').fill(`E2E ${name}`)
    await page.getByLabel('Correo').fill(email)
    await page.getByLabel('Contraseña').fill(PASSWORD)
    await page.getByLabel('Fecha de nacimiento').fill('1990-05-15')
    await page.getByLabel('No sé mi hora de nacimiento').check()
    await page.getByLabel('Ciudad de nacimiento').fill('Santo Domingo')

    const suggestion = page.getByRole('option').first()
    await suggestion.waitFor({ state: 'visible', timeout: 15000 })
    await suggestion.click()

    await page.getByRole('button', { name: 'Crear cuenta y calcular mi carta' }).click()

    await expect(page).toHaveURL(/\/chart$/)
    await expect(page.getByRole('heading', { name: 'Tu carta natal' })).toBeVisible()
    await expect(page.locator('.facts')).toContainText('Sol')
    await expect(page.locator('.facts')).toContainText('Luna')

    await page.getByRole('button', { name: 'Salir' }).click()
    await expect(page).toHaveURL(/\/login$/)

    await page.getByLabel('Correo').fill(email)
    await page.getByLabel('Contraseña').fill(PASSWORD)
    await page.getByRole('button', { name: 'Entrar' }).click()

    // Al cerrar sesión desde /chart, LoginPage vuelve al `from` protegido.
    await expect(page).toHaveURL(/\/chart$/)
    await expect(page.getByRole('heading', { name: 'Tu carta natal' })).toBeVisible()
    await expect(page.locator('.facts')).toContainText('Sol')

    console.log(`[live] ${name}: OK ${email}`)
  } finally {
    await browser.close()
  }
}

await registerAndCalculate(chromium, 'chromium')
await registerAndCalculate(webkit, 'webkit')

console.log(`[live] usuarios creados: ${created.join(', ')}`)
