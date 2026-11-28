# Astro Natal AI

Aplicación full-stack de astrología personalizada: el usuario registra sus datos de nacimiento, obtiene su carta natal y recibe lecturas diarias, semanales y mensuales cruzando la carta con los tránsitos actuales.

El proyecto se construye primero el backend, con contratos estables y tests, y después el frontend.

## Estado

- Backend: autenticación JWT, carta natal, tránsitos, lecturas IA (diaria, semanal, mensual e integral de carta) y persistencia en PostgreSQL.
- `astro-engine`: sidecar de cálculo astrológico con `astronomy-engine`; posiciones verificadas contra JPL Horizons con error menor a `0.01°`.
- Frontend: SPA con registro, onboarding, carta natal, tránsitos, lecturas, perfil, navegación móvil y transiciones entre rutas.
- Despliegue: backend y motor containerizados, imágenes privadas en GHCR; backend en Oracle Cloud y PostgreSQL de producción en Supabase.
- Frontend desplegado en Vercel con auto-deploy desde `main`; el backend acepta su origen por CORS.
- Las lecturas IA son honestas y empáticas: nombran oportunidades y también dificultades o áreas de cuidado, sin fatalismo ni optimismo vacío.

## Stack

- Backend: Java 25, Spring Boot 4.1, Spring Security, JWT HS256, JPA, Flyway, PostgreSQL 18.
- Motor: Node.js 24 con `astronomy-engine` (MIT).
- Frontend: Vite 8, React 19, TypeScript 7, React Router, pnpm.
- Infraestructura: Docker Compose, GHCR, Nginx/TLS y Testcontainers.
- Base de producción: Supabase PostgreSQL.
- Secretos: Infisical y variables de entorno.
- IA: Gemma 4 con fallbacks a Gemini Flash Lite vía Google GenAI SDK.

## Estructura

```text
astro-natal-ai/
├── backend/          Spring Boot + PostgreSQL + tests
├── astro-engine/     sidecar Node de cálculo astrológico
├── frontend/         SPA Vite + React
├── deploy/           Configuración de despliegue en Oracle
├── .github/          CI y publicación de imágenes
├── .run/             Run configuration compartida de IntelliJ
└── README.md
```

## Requisitos

- Java 25
- Docker Desktop
- Node.js 24+ y pnpm
- Infisical CLI (recomendado para desarrollo)
- IntelliJ IDEA (opcional)

## Configuración

No hay secretos en el repositorio. Cada app tiene su propio `.env.example`:

- `backend/.env.example`
- `frontend/.env.example`

Los `.env` reales están ignorados por git.

### Variables del backend

| Variable | Uso |
|---|---|
| `DB_HOST` | Host de PostgreSQL |
| `DB_PORT` | Puerto de PostgreSQL |
| `POSTGRES_DB` | Nombre de la base |
| `POSTGRES_USER` | Usuario de la base |
| `POSTGRES_PASSWORD` | Contraseña de la base; obligatoria, sin default en Compose |
| `PROD_DB_URL` | URL JDBC completa de Supabase/pooler para el perfil `prod` |
| `PROD_DB_USERNAME` | Usuario de Supabase/pooler para `prod` |
| `PROD_DB_PASSWORD` | Contraseña de Supabase/pooler para `prod` |
| `JWT_SECRET` | Firma de tokens; mínimo 32 bytes |
| `JWT_TTL` | Duración del token, por ejemplo `PT24H` |
| `JWT_ISSUER` | Emisor del token |
| `GEOCODING_URL` | Base de Open-Meteo Geocoding |
| `ASTRO_ENGINE_URL` | URL interna del motor astrológico |
| `ASTRO_ENGINE_TOKEN` | Token compartido con el motor; obligatorio si no es loopback |
| `GOOGLE_AI_API_KEY` | API key de Google AI Studio |
| `GOOGLE_AI_MODEL` | Modelo principal, `gemma-4-31b-it` |
| `GOOGLE_AI_FALLBACK_MODEL` | Fallback 1, `gemma-4-26b-a4b-it` |
| `GOOGLE_AI_FALLBACK_MODEL_2` | Fallback 2, `gemini-flash-lite-latest` |
| `GOOGLE_AI_FALLBACK_MODEL_3` | Fallback 3, `gemini-3.1-flash-lite` |
| `GOOGLE_AI_TIMEOUT_SECONDS` | Timeout por modelo, en segundos (100) |
| `GOOGLE_AI_TOTAL_TIMEOUT_SECONDS` | Presupuesto total de la cadena de IA, en segundos (240) |
| `AI_DAILY_LIMIT` | Lecturas de IA por usuario y día (10) |
| `AUTH_REGISTRATION_LIMIT` | Registros por IP y hora (20) |
| `CORS_ALLOWED_ORIGINS` | Origen permitido del frontend, separado por comas |

`application.properties` es el archivo central. Los perfiles `dev` y `prod` solo contienen overrides; los valores vienen de `.env`, Infisical o variables de IntelliJ. `server.port=8080` está fijado en el central.

### Infisical

```powershell
infisical login
cd <ruta-del-repositorio>
infisical init          # una vez por equipo; seleccionar astro-natal-ai
infisical run --env=dev -- .\mvnw.cmd spring-boot:run
```

También puedes usar el wrapper:

```powershell
backend\run-dev.cmd
```

En IntelliJ hay una Run Configuration compartida: **Backend (Infisical)**. Si usas el play de `BackendApplication`, asigna el perfil `dev` y las variables de entorno manualmente en **Edit Configurations**.

## Arranque rápido

1. Levantar PostgreSQL:

```powershell
docker compose -f backend/docker-compose.db.yml up -d
```

2. Motor astrológico:

```powershell
cd astro-engine
pnpm install
pnpm start
```

3. Backend:

```powershell
cd backend
infisical run --env=dev -- .\mvnw.cmd spring-boot:run
```

4. Frontend:

```powershell
cd frontend
pnpm install
pnpm dev
```

Backend: `http://localhost:8080` · Motor: `http://localhost:3001` · Frontend: `http://localhost:5173`

## Tests

```powershell
cd backend
.\mvnw.cmd test

cd astro-engine
pnpm test

cd frontend
pnpm test
pnpm exec playwright install chromium webkit   # una vez
pnpm test:e2e
```

El backend usa JUnit 5, Mockito y Testcontainers. El motor valida sus posiciones contra fixtures de JPL Horizons con tolerancia de `0.01°`. El frontend usa Jest y React Testing Library para componentes, y Playwright con Chromium y WebKit para flujos.

Estado actual: backend **116 tests**, motor **15 tests**, frontend **16 tests** y **26 E2E** (25 pasan y 1 se omite fuera de Chromium).

## Despliegue

- `backend/Dockerfile` usa Maven/JDK solo en build y un JRE Alpine en runtime.
- `astro-engine/Dockerfile` construye el sidecar Node.
- `.github/workflows/publish-images.yml` publica ambas imágenes privadas en GHCR al mergear a `main`.
- El job de deploy autentica GHCR con el `GITHUB_TOKEN` del workflow, actualiza los contenedores en Oracle y espera `/actuator/health` con `up --wait`.
- El backend usa el perfil `prod` y lee `PROD_DB_URL`, `PROD_DB_USERNAME` y `PROD_DB_PASSWORD`.
- Nginx termina TLS y publica solo `/api/` y `/actuator/health`; sobrescribe `X-Forwarded-For` con la IP real del cliente.
- La instancia de 1 GB usa swap para amortiguar pulls y arranques de la JVM; el workflow limita el pull y el arranque para no quedar colgado.
- El frontend se publica en Vercel desde la carpeta `frontend` del repositorio. Vercel construye y despliega en cada push a `main`; `VITE_API_URL` se define en el proyecto y `CORS_ALLOWED_ORIGINS` en el backend debe coincidir con el origen de producción.
- La generación de lecturas IA continúa en segundo plano si el usuario cambia de ruta o de pestaña; al volver, el SPA consulta `/api/readings/current` hasta recuperar el resultado guardado.
- `frontend/vercel.json` reescribe las rutas del SPA a `index.html` y define las cabeceras de seguridad.
- La configuración de referencia está en `deploy/oracle/README.md`.

Las credenciales, dominios, IPs y claves se configuran fuera del repositorio.

## API

| Método | Ruta | Descripción |
|---|---|---|
| `POST` | `/api/auth/register` | Registro y cookie de sesión |
| `POST` | `/api/auth/login` | Login y cookie de sesión |
| `POST` | `/api/auth/logout` | Revoca la sesión |
| `GET` | `/api/auth/me` | Usuario de la sesión |
| `GET` | `/api/auth/csrf` | Cookie CSRF y token en el cuerpo |
| `PATCH` | `/api/users/me` | Nombre y zona horaria del perfil |
| `GET` | `/api/geocoding/search?q=` | Sugerencias de ciudades con coordenadas |
| `POST` | `/api/charts` | Crear/actualizar carta natal |
| `GET` | `/api/charts/me` | Carta calculada del usuario |
| `GET` | `/api/charts/draft` | Borrador guardado sin calcular |
| `POST` | `/api/charts/calculate` | Calcula y guarda la carta |
| `GET` | `/api/transits/current` | Tránsitos actuales |
| `POST` | `/api/readings` | Lectura IA: `day`, `week`, `month` o `natal` |
| `GET` | `/api/readings/current` | Lectura vigente del periodo |
| `GET` | `/actuator/health` | Healthcheck |

## CI y ramas

- `dev` es la rama de trabajo.
- `main` está protegida: requiere PR y los checks `backend-tests`, `engine-tests` y `frontend-tests`.
- `backend-ci.yml` corre en pull requests hacia `main`.
- `publish-images.yml` corre al mergear a `main`: publica GHCR privado y despliega en Oracle.
- Vercel despliega el frontend de forma independiente al mergear a `main`, sin consumir minutos de GitHub Actions.
- También se puede ejecutar manualmente con `workflow_dispatch`.
- Reviews requeridos: `0`.
- No se permiten force-push ni borrado de `main`.

## Notas de seguridad

- Nunca commitear `.env`, `.infisical.yaml` ni secretos reales.
- `.env.example` solo contiene nombres y valores de ejemplo.
- `JWT_SECRET` es obligatorio; si falta, el backend falla al arrancar.
- Contraseñas con BCrypt; mínimo 12 caracteres.
- La sesión viaja en cookie `HttpOnly` (`AUTH_TOKEN`); el JWT no se guarda en `localStorage`.
- Mutaciones con cookie exigen CSRF de doble envío (`XSRF-TOKEN` + `X-XSRF-TOKEN`). El SPA obtiene el token del cuerpo de `/api/auth/csrf` para funcionar entre dominios.
- `POST /api/auth/logout` revoca la sesión en base de datos; un token revocado devuelve 401.
- Login limitado a 5 intentos por correo e IP cada 15 minutos; registro limitado por IP y lecturas de IA con cuota diaria.
- En producción, el perfil `prod` fuerza cookies `Secure` y `SameSite=Lax`; el HTTPS lo aporta Nginx. Frontend y API comparten sitio mediante subdominios.
- Con frontend y API en dominios distintos, Safari/iOS puede bloquear la cookie de sesión como third-party. Producción usa subdominios del mismo dominio registrable para que la cookie sea first-party.
- El `astro-engine` calcula la carta y los tránsitos; el backend no inventa posiciones.
- No se guardan IPs, dominios, credenciales ni identificadores de infraestructura en la documentación.
