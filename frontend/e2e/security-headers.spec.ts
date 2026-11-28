import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { expect, test } from '@playwright/test'

type Header = { key: string; value: string }
type VercelConfig = { headers: { source: string; headers: Header[] }[] }

test('configures the production security headers', () => {
  const config = JSON.parse(
    readFileSync(join(process.cwd(), 'vercel.json'), 'utf8'),
  ) as VercelConfig
  const headers = new Map(
    config.headers.flatMap((entry) => entry.headers.map((header) => [header.key, header.value])),
  )

  expect(headers.get('Content-Security-Policy')).toContain("frame-ancestors 'none'")
  expect(headers.get('X-Frame-Options')).toBe('DENY')
  expect(headers.get('X-Content-Type-Options')).toBe('nosniff')
  expect(headers.get('Strict-Transport-Security')).toContain('max-age=')
})
