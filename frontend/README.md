# Frontend — Astro Natal AI

SPA de astrología construida con Vite, React y TypeScript.

## Stack

- Vite 8
- React 19
- TypeScript 7
- React Router
- Jest + React Testing Library
- Playwright (Chromium y WebKit)
- pnpm

## Requisitos

- Node.js 24+
- pnpm

```powershell
npm.cmd install -g pnpm
```

## Instalación

```powershell
cd frontend
pnpm install
```

## Variables de entorno

Copia el ejemplo:

```powershell
Copy-Item .env.example .env
```

```properties
VITE_API_URL=http://localhost:8080
```

Vite solo expone variables con prefijo `VITE_`. No pongas secretos en variables `VITE_`: terminan en el bundle público.

`.env` está ignorado por git; `.env.example` sí se versiona.

## Sesión

- El backend entrega el JWT en una cookie `HttpOnly`; el frontend nunca guarda el token.
- `apiRequest` usa `credentials: 'include'` y añade `X-XSRF-TOKEN` en mutaciones con el token de `/api/auth/csrf` o, si no está en memoria, con la cookie `XSRF-TOKEN`.
- Al montar, `AuthProvider` pide `/api/auth/csrf` y valida la sesión con `/api/auth/me`.
- Logout llama a `POST /api/auth/logout`, que revoca la sesión en el servidor.
- Contraseñas de mínimo 12 caracteres.

## Lecturas en segundo plano

- `readings/readingJobs.ts` deduplica el `POST /api/readings` por carta y periodo y mantiene el job en memoria aunque el componente se desmonte.
- `useReading` guarda un marcador en `sessionStorage`. Si el usuario cambia de ruta, de pestaña o recarga, al volver consulta `/api/readings/current` cada 3 s hasta recuperar la lectura guardada.
- El POST no se aborta al salir de la página. El backend termina la generación y la persiste; `ReadingGenerationGate` evita llamadas duplicadas a la IA.
- El polling se detiene a los 5 minutos y muestra un error accionable si la lectura no aparece.

## Scripts

```powershell
pnpm dev       # motor + servidor de desarrollo
pnpm build     # build de producción
pnpm preview   # previsualizar build
pnpm lint      # oxlint
pnpm test      # Jest + Testing Library
pnpm test:e2e  # Playwright (Chromium y WebKit)
pnpm test:live # flujo real contra backend, motor y PostgreSQL locales
```

## Pruebas

- **Unitarias** (`pnpm test`): Jest con transform de SWC sobre jsdom. **16 tests**; cubren formato de posiciones y hora, guard de sesión, login con error, formulario de nacimiento y reutilización de jobs de lectura.
- **E2E** (`pnpm test:e2e`): Playwright con Chromium y WebKit. **26 tests** (25 pasan y uno solo en Chromium por `scrollbar-color`); interceptan `/api/**`, así que no necesitan backend ni base de datos. Incluyen la cabecera CSRF en la generación de lectura, la persistencia de la lectura natal al volver a la carta, la generación que continúa al cambiar de ruta, la navegación móvil, las cabeceras de Vercel y el rewrite de rutas del SPA.
- **Flujo real** (`pnpm test:live`): Playwright con Chromium y WebKit contra el backend en `8080`, el motor en `3001` y PostgreSQL local. Registra una cuenta con datos reales, calcula la carta, cierra sesión y vuelve a entrar. Crea usuarios `live-e2e-*`; bórralos después en desarrollo.
- La primera vez, instala los navegadores:

```powershell
pnpm exec playwright install chromium webkit
```

Los artefactos de Playwright (`test-results/`, `playwright-report/`) están ignorados por git.

## Estructura

```text
frontend/
├── e2e/              pruebas Playwright
├── public/
├── src/
│   ├── api/          cliente fetch y tipos de la API
│   ├── assets/fonts/ Instrument Serif (OFL)
│   ├── auth/         sesión, contexto y guard de rutas
│   ├── chart/        hook de la carta del usuario
│   ├── components/   layout, shell de autenticación y dial
│   ├── forms/        utilidades de formularios y validación
│   ├── lib/          formato de fechas, horas y posiciones
│   ├── pages/        login, registro, onboarding, carta, tránsitos, lecturas y perfil
│   ├── readings/     job compartido y polling de lecturas IA
│   ├── App.tsx
│   ├── main.tsx
│   └── index.css
├── .env.example
├── index.html
├── jest.config.cjs
├── package.json
├── playwright.config.ts
├── pnpm-lock.yaml
└── vite.config.ts
```

## Diseño

- Modo de producto: **Operate**. Prioriza legibilidad, jerarquía y estados reales sobre decoración.
- Tipografía: Instrument Serif (autoalojada, licencia OFL en `src/assets/fonts/OFL.txt`) para títulos; pila del sistema para texto.
- Paleta en `src/index.css`: tinta fría de fondo, latón como único acento, tema claro y oscuro por `prefers-color-scheme`.
- Sin librería de UI ni CSS. Tokens semánticos, bordes de 1 px y sombras solo en interacción.
- Formularios con validación nativa y `:user-invalid`: el error no aparece hasta que el usuario interactúa. `aria-invalid` se sincroniza desde `AuthShell`.
- Movimiento: transiciones de ruta con View Transitions, entrada escalonada del menú móvil y microinteracciones en botones, tablas y lecturas. Todo el movimiento espacial se desactiva con `prefers-reduced-motion`.

## Estado

F1–F6 completados: rutas y guard de sesión, registro con datos de nacimiento, carta natal con lectura integral, tránsitos, lecturas diaria/semanal/mensual, perfil editable, navegación móvil, animaciones y pruebas unitarias/E2E.

- Desplegado en Vercel con auto-deploy desde `main`.
- `VITE_API_URL` se configura en el proyecto de Vercel para Production y Preview.
- `CORS_ALLOWED_ORIGINS` del backend debe contener el origen exacto del frontend.
- Las lecturas de IA se generan en segundo plano y se recuperan con polling; no se reinician al cambiar de ruta o pestaña.
- En producción, frontend y API comparten dominio registrable mediante subdominios para que Safari no bloquee la cookie como third-party. Login validado con Playwright WebKit móvil.
- `vercel.json` define el rewrite del SPA, CSP, `X-Frame-Options`, HSTS, `Referrer-Policy` y `nosniff`.

El frontend consume la API del backend en `/api`; los contratos están estables desde F1.

## Despliegue

Vercel usa la carpeta `frontend` como Root Directory y ejecuta `pnpm build`. Cada push a `main` crea un deployment de producción; las ramas y PRs generan previews.

- `VITE_API_URL` es una variable de build: cambiarla exige un nuevo deployment.
- El rewrite `/(.*)` hacia `/index.html` permite entrar directo a rutas como `/perfil`.
- Las previews usan la misma API, pero CORS solo autoriza el origen de producción; para probar login en una preview hay que agregar su origen exacto.

## Backend local

```powershell
cd ..\backend
docker compose -f docker-compose.db.yml up -d
.\run-dev.cmd
```

API: `http://localhost:8080`
