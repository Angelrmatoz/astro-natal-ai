# AGENTS.md — Astro Natal AI

Contrato operativo para agentes que trabajen en este repositorio.

## Proyecto

Aplicación full-stack de astrología personalizada:

- Backend: Spring Boot + PostgreSQL.
- Frontend: SPA Vite + React + TypeScript.
- Motor astrológico: `astro-engine` (sidecar Node con `astronomy-engine`).
- IA: Gemma 4 con cadena de fallbacks a Gemini Flash Lite.

El backend se construye primero; el frontend consume contratos estables.

## Estado

- Implementado: autenticación JWT, carta natal, tránsitos, lecturas IA, CORS, health del engine, `astro-engine` y persistencia.
- Frontend F1–F6 completos: registro con nacimiento, onboarding, carta, tránsitos, lecturas, perfil, navegación móvil, scrollbar temática y transiciones entre rutas.
- Backend desplegado en Oracle Cloud con PostgreSQL de producción en Supabase.
- Imágenes de backend y motor publicadas de forma privada en GHCR; el deploy se ejecuta al mergear a `main`.
- Frontend desplegado en Vercel con auto-deploy desde `main`; proyecto en `frontend/`.
- Pendiente: endurecimiento post-MVP y dominio propio para frontend/API.

## Estructura

```text
astro-natal-ai/
├── backend/      Spring Boot, PostgreSQL, tests
├── astro-engine/ cálculo astrológico (Node, puerto 3001)
├── frontend/     Vite + React + TypeScript
├── deploy/       Configuración de Oracle y Nginx
├── .github/      CI, GHCR y deploy
├── .run/         Run configuration compartida de IntelliJ
├── README.md
└── AGENTS.md
```

## Comandos

Windows / PowerShell:

```powershell
# Base de datos (POSTGRES_PASSWORD obligatoria en backend/.env)
docker compose -f backend/docker-compose.db.yml up -d

# Backend con secretos de Infisical
backend\run-dev.cmd

# Backend con Maven
cd backend
infisical run --env=dev -- .\mvnw.cmd spring-boot:run

# Tests del backend
cd backend
.\mvnw.cmd test

# Frontend
cd frontend
pnpm install
pnpm dev
pnpm build
pnpm test
pnpm test:e2e

# Motor astrológico
cd astro-engine
pnpm install
pnpm test
pnpm start
```

El proyecto usa `pnpm` en todos los paquetes Node. No usar `npm` para instalar o ejecutar scripts.

## Motor astrológico

- `astro-engine/` es un servidor Node sin framework (`node:http`), puerto `3001`.
- Escucha en `127.0.0.1` por defecto (`ASTRO_ENGINE_HOST`); si se despliega aparte, usar red privada y `ASTRO_ENGINE_TOKEN`.
- Librería: `astronomy-engine` (MIT). No usar Swiss Ephemeris: licencia AGPL.
- Contrato en `astro-engine/README.md`: `GET /health`, `POST /natal-chart`, `POST /transits`.
- `/transits` acepta como máximo 20 planetas y valida `name`, `longitude` y timezone.
- Casas de signo completo; sin hora de nacimiento no devuelve ascendente ni casas.
- El golden test compara contra fixtures de JPL Horizons con tolerancia de `0.01°` (`astro-engine/test/fixtures/`).
- Antes de cerrar un cambio del motor: `cd astro-engine && pnpm test`.
- El backend no calcula posiciones: solo orquesta y persiste el JSON del motor.

## Arquitectura del backend

```text
controller → service → repository → entity/PostgreSQL
                │
                ├─ client  (Open-Meteo, astro-engine)
                └─ dto
```

- `controller/`: HTTP, validación de entrada, autenticación.
- `service/`: reglas de negocio y orquestación.
- `repository/`: Spring Data JPA.
- `entity/`: mapeo de tablas.
- `dto/`: requests, responses y comandos internos.
- `client/`: integraciones HTTP externas.
- `config/`, `security/`, `exception/`: infraestructura transversal.

No poner lógica de negocio en controllers ni acceso a datos en services.

## Configuración y secretos

- `backend/src/main/resources/application.properties` es el archivo central.
- `application-dev.properties` y `application-prod.properties` solo contienen overrides; no hardcodear valores.
- `server.port=8080` está fijado en el central.
- Los valores vienen de `.env`, Infisical o variables de entorno de IntelliJ.
- Variables: ver `backend/.env.example`.
- `JWT_SECRET` es obligatorio y debe tener al menos 32 bytes.
- `POSTGRES_PASSWORD` es obligatoria; el compose no tiene default.
- `dev` usa `DB_HOST`, `DB_PORT`, `POSTGRES_DB`, `POSTGRES_USER` y `POSTGRES_PASSWORD`.
- `prod` usa `PROD_DB_URL`, `PROD_DB_USERNAME` y `PROD_DB_PASSWORD`; la URL incluye `sslmode=require` para Supabase.
- Límites: `AUTH_REGISTRATION_LIMIT` (20/hora por IP) y `AI_DAILY_LIMIT` (10 por usuario/día).
- Motor: `ASTRO_ENGINE_URL`, `ASTRO_ENGINE_TOKEN` y `ASTRO_ENGINE_HOST`.
- Spring no lee `.env` automáticamente; Infisical inyecta variables de entorno.
- No commitear `.env`, `.infisical.yaml` ni secretos reales.
- No agregar secretos a variables `VITE_*`; terminan en el bundle público.
- Las imágenes se publican en GHCR privado; el workflow hace login en Oracle con el `GITHUB_TOKEN` antes del pull. Un PAT con `read:packages` queda solo para pruebas manuales.

## Seguridad

- Contraseñas con BCrypt; mínimo 12 caracteres y máximo 72 (límite de BCrypt).
- El JWT viaja en cookie `HttpOnly` `AUTH_TOKEN`; el SPA no lo guarda en `localStorage`. El campo `token` de login/registro queda para clientes API.
- Toda mutación autenticada por cookie debe enviar `X-XSRF-TOKEN`; el backend valida contra la cookie `XSRF-TOKEN`. `GET /api/auth/csrf` devuelve el token en el cuerpo para el SPA entre dominios.
- `POST /api/auth/logout` revoca la fila de `auth_sessions`; no confiar solo en borrar la cookie.
- Login limitado con `LoginRateLimiter` (5 intentos / 15 min por correo e IP); registro con `RegistrationRateLimiter`.
- Las lecturas de IA tienen cuota diaria (`ReadingQuotaService`); la generación no retiene una conexión de base de datos.
- El prompt de lectura exige honestidad y empatía: debe nombrar oportunidades y también dificultades, riesgos o áreas de cuidado, sin crueldad, alarmismo ni optimismo vacío.
- La generación de una lectura es idempotente por carta y periodo. El frontend no aborta el POST al desmontar: guarda un marcador en `sessionStorage`, reutiliza el job en memoria y consulta `/api/readings/current` hasta recuperar el resultado. El `ReadingGenerationGate` evita duplicar la llamada a la IA.
- En producción, `app.auth.secure=true` y `app.auth.same-site=Lax`; el frontend y el backend están en dominios distintos pero comparten sitio. El backend usa `server.forward-headers-strategy=framework` detrás del proxy.
- Para Safari/iOS, frontend y API deben compartir el mismo dominio registrable mediante subdominios; si no, la cookie de sesión es third-party y Safari la bloquea.
- Nginx debe sobrescribir `X-Forwarded-For` con `$remote_addr`; no usar `$proxy_add_x_forwarded_for`, porque el cliente puede falsificar la IP y evadir los límites por IP.
- El perfil `prod` usa `CORS_ALLOWED_ORIGINS` con el origen exacto del frontend. No usar comodines con `allowCredentials=true`.
- Producción no devuelve stack traces (`spring.web.error.* = never`) y DevTools está desactivado.
- PostgreSQL de desarrollo escucha solo en `127.0.0.1`; no publicar el motor ni la base en redes no confiables.

## Tests y CI

- Antes de cerrar un cambio de backend: `cd backend && .\mvnw.cmd test`.
- Tests de integración usan Testcontainers; Docker Desktop debe estar corriendo.
- Los tests usan el perfil `dev` y un secreto exclusivo de test.
- No mockear PostgreSQL en tests de integración; usar Testcontainers.
- Antes de cerrar un cambio de frontend: `cd frontend && pnpm test && pnpm test:e2e`.
- Playwright usa Chromium y WebKit; instalar con `pnpm exec playwright install chromium webkit`.
- Cobertura actual: backend **116 tests**, motor **15 tests**, frontend **16 tests** y **26 E2E** (25 pasan y 1 skip de `scrollbar-color` fuera de Chromium).
- CI: `.github/workflows/backend-ci.yml`, jobs `backend-tests`, `engine-tests` y `frontend-tests`.
- `backend-ci.yml` corre en PRs hacia `main`.
- `.github/workflows/publish-images.yml` corre al mergear a `main`: publica backend y motor en GHCR privado y despliega en Oracle.
- Vercel despliega el frontend al mergear a `main`; el proyecto usa Root Directory `frontend` y `VITE_API_URL` como variable de build.
- El deploy de Oracle autentica GHCR con `GITHUB_TOKEN`, usa swap en la instancia de 1 GB y espera `/actuator/health` con timeouts acotados.
- `main` requiere PR y los checks `backend-tests`, `engine-tests` y `frontend-tests`; reviews requeridos: `0`.
- No hacer force-push ni borrar `main`.
- Rama de trabajo: `dev`.

## Convenciones

- Mantener el estilo existente y la arquitectura por capas.
- Cambios pequeños; no agregar dependencias sin necesidad.
- Errores HTTP con `ProblemDetail` (`application/problem+json`).
- DTOs como `record`; entidades JPA sin setters públicos innecesarios.
- No exponer entidades directamente en controllers.
- No imprimir secretos en logs, tests ni respuestas.
- Documentación humana en los `README.md`; este archivo es para agentes.
- `CONTEXT.md` es local y está ignorado por git.
- `AGENTS.md` sí se versiona: es el contrato operativo del repositorio.
- No incluir datos personales, IPs, dominios, correos, credenciales ni identificadores de infraestructura en la documentación versionada.

## Pendientes

1. Mantener DNS/TLS de los subdominios propios y retirar el dominio temporal cuando ya no se use.
2. Si el motor va en otro host: `ASTRO_ENGINE_HOST=0.0.0.0` y `ASTRO_ENGINE_TOKEN`; mantenerlo en red privada.
3. No desplegar ni crear recursos en la nube sin confirmación explícita.
4. Si el host de 1 GB vuelve a saturarse, evaluar una forma con más CPU/RAM o una imagen nativa; GraalVM no resuelve por sí solo el pull ni el CPU steal.
5. Hardening opcional post-MVP: verificación de correo, recuperación de contraseña, MFA, borrado/retención de datos y pinning de CI.
