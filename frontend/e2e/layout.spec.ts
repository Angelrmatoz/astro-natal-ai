import { expect, test } from '@playwright/test'
import { chart, mockSessionApi, seedSession } from './fixtures'

test.describe('mobile navigation', () => {
  test.use({ viewport: { width: 390, height: 844 } })

  test('groups navigation, profile and logout in the menu', async ({ page }) => {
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

    const openButton = page.getByRole('button', { name: 'Abrir menú' })
    await expect(openButton).toBeVisible()
    await expect(page.getByRole('navigation', { name: 'Secciones móvil' })).toBeHidden()

    await openButton.click()

    await expect(page.getByRole('button', { name: 'Cerrar menú' })).toBeVisible()
    await expect(page.getByRole('navigation', { name: 'Secciones móvil' })).toBeVisible()
    await expect(page.getByRole('link', { name: 'Tránsitos' })).toBeVisible()
    await expect(page.getByRole('link', { name: 'Ana' })).toBeVisible()
    await expect(page.getByRole('button', { name: 'Salir' })).toBeVisible()

    await page.keyboard.press('Escape')

    await expect(page.getByRole('navigation', { name: 'Secciones móvil' })).toBeHidden()
    await expect(page.getByRole('button', { name: 'Abrir menú' })).toBeFocused()
  })
})

test('reserves a stable scrollbar gutter and themes the scrollbar', async ({
  page,
  browserName,
}) => {
  test.skip(browserName !== 'chromium', 'scrollbar-color is only asserted in Chromium')

  await page.route('**/api/auth/csrf', (route) =>
    route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({ token: 'test-csrf-token' }),
    }),
  )
  await page.goto('/login')

  const styles = await page.evaluate(() => {
    const root = getComputedStyle(document.documentElement)
    return {
      gutter: root.getPropertyValue('scrollbar-gutter').trim(),
      color: root.getPropertyValue('scrollbar-color').trim(),
    }
  })

  expect(styles.gutter).toContain('stable')
  expect(styles.color).not.toBe('auto')
})
