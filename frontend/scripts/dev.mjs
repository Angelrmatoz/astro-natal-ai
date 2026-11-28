import { spawn } from 'node:child_process'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const frontendDir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const engineDir = path.resolve(frontendDir, '..', 'astro-engine')
const engineEntry = path.join(engineDir, 'src', 'server.mjs')

async function engineIsUp() {
  try {
    const response = await fetch('http://127.0.0.1:3001/health', {
      signal: AbortSignal.timeout(500),
    })
    return response.ok
  } catch {
    return false
  }
}

let engine = null
let vite = null

function stop() {
  for (const child of [engine, vite]) {
    if (child && child.exitCode === null) {
      child.kill()
    }
  }
}

process.on('SIGINT', () => {
  stop()
  process.exit(0)
})
process.on('SIGTERM', () => {
  stop()
  process.exit(0)
})

if (!(await engineIsUp())) {
  console.log('[dev] astro-engine no está activo; iniciando en http://127.0.0.1:3001')
  engine = spawn(process.execPath, [engineEntry], { cwd: engineDir, stdio: 'inherit' })
  engine.on('exit', (code) => {
    if (code !== 0) {
      console.error(`[dev] astro-engine terminó con código ${code}`)
    }
  })
  for (let attempt = 0; attempt < 50 && !(await engineIsUp()); attempt += 1) {
    await new Promise((resolve) => setTimeout(resolve, 100))
  }
}

vite = spawn('pnpm', ['exec', 'vite'], {
  cwd: frontendDir,
  stdio: 'inherit',
  shell: process.platform === 'win32',
})

vite.on('exit', (code) => {
  stop()
  process.exit(code ?? 0)
})
