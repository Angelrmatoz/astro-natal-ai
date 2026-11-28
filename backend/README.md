# Backend — Astro Natal AI

API REST en Spring Boot para autenticación, cartas natales y tránsitos.

## Stack

- Java 25
- Spring Boot 4.1
- Spring Security + JWT HS256
- Spring Data JPA + Hibernate
- PostgreSQL 18
- Flyway
- Testcontainers
- Maven Wrapper

## Arquitectura

```text
controller → service → repository → PostgreSQL
                │
                ├─ client  (Open-Meteo, astro-engine)
                └─ entity  (mapeo JPA)
```

```text
src/main/java/org/astronatalai/backend/
├── controller/   AuthController, UserController, ChartController, TransitController, ReadingController
├── service/      AuthService, UserService, ChartService, TransitService, ReadingService, ReadingType, PromptBuilder, JwtService
├── repository/   UserRepository, BirthChartRepository, ReadingRepository
├── entity/       User, BirthChart, Reading
├── dto/          Requests, responses y comandos internos
├── client/       GeocodingClient, AstroEngineClient, GemmaClient
├── config/       SecurityConfig, CorsConfig, RestClientConfig, ClockConfig, EngineHealthIndicator
├── security/     Entry point y access denied handler
├── exception/    Excepciones y ApiExceptionHandler
└── BackendApplication
```

## Configuración

`src/main/resources/application.properties` es el archivo central: datasource por variables, JPA, Flyway, puerto `8080`, JWT, geocoding, modelos de IA y timeouts. Los secretos nunca se escriben ahí.

Los perfiles solo contienen lo que cambia entre entornos:

- `application-dev.properties`: motor en `http://localhost:3001` y CORS hacia Vite (`http://localhost:5173`) como defaults; salud con detalle.
- `application-prod.properties`: `PORT` de la plataforma, URL del motor obligatoria, CORS con default al frontend de Vercel y salud sin detalle.

Los valores reales vienen de:

1. `.env` local cargado en IntelliJ (ignorado por git), o
2. Infisical, o
3. variables de entorno de IntelliJ.

### Variables requeridas

| Variable | Descripción |
|---|---|
| `DB_HOST` | Host de PostgreSQL en desarrollo |
| `DB_PORT` | Puerto de PostgreSQL en desarrollo |
| `POSTGRES_DB` | Base de datos en desarrollo |
| `POSTGRES_USER` | Usuario en desarrollo |
| `POSTGRES_PASSWORD` | Contraseña; obligatoria, sin default en Compose |
| `PROD_DB_URL` | URL JDBC completa para producción; en Supabase incluye `sslmode=require` |
| `PROD_DB_USERNAME` | Usuario de producción/Supabase |
| `PROD_DB_PASSWORD` | Contraseña de producción/Supabase |
| `JWT_SECRET` | Secreto HS256, mínimo 32 bytes |
| `JWT_TTL` | Duración, por ejemplo `PT24H` |
| `JWT_ISSUER` | Emisor del JWT |
| `GEOCODING_URL` | Base de Open-Meteo |
| `ASTRO_ENGINE_URL` | URL interna del motor |
| `ASTRO_ENGINE_TOKEN` | Token compartido con el motor; obligatorio si no es loopback |
| `GOOGLE_AI_API_KEY` | API key de Google AI Studio |
| `GOOGLE_AI_MODEL` | Modelo principal: `gemma-4-31b-it` |
| `GOOGLE_AI_FALLBACK_MODEL` | Fallback 1: `gemma-4-26b-a4b-it` |
| `GOOGLE_AI_FALLBACK_MODEL_2` | Fallback 2: `gemini-flash-lite-latest` |
| `GOOGLE_AI_FALLBACK_MODEL_3` | Fallback 3: `gemini-3.1-flash-lite` |
| `GOOGLE_AI_TIMEOUT_SECONDS` | Timeout por modelo, en segundos (100) |
| `GOOGLE_AI_TOTAL_TIMEOUT_SECONDS` | Presupuesto total de la cadena de IA, en segundos (240) |
| `AI_DAILY_LIMIT` | Lecturas de IA por usuario y día (10) |
| `AUTH_REGISTRATION_LIMIT` | Registros por IP y hora (20) |
| `CORS_ALLOWED_ORIGINS` | Origen permitido del frontend |

`.env.example` contiene todas las claves con valores de ejemplo. El `.env` real no se versiona.

## Base de datos

```powershell
docker compose -f docker-compose.db.yml up -d
```

Flyway aplica las migraciones `V1`–`V5` al arrancar (incluye `reading_usage` para la cuota diaria). Para desarrollo, el perfil `dev` se activa con:

```powershell
$env:SPRING_PROFILES_ACTIVE = "dev"
```

## Ejecutar

Con Infisical:

```powershell
infisical run --env=dev -- .\mvnw.cmd spring-boot:run
```

O con el wrapper:

```powershell
.\run-dev.cmd
```

También puedes ejecutar `BackendApplication` desde IntelliJ con perfil `dev` y las variables de entorno configuradas.

## Docker

La imagen usa Maven y JDK solo en la etapa de build. El runtime es un JRE Alpine con usuario no-root:

```powershell
docker build -t astro-natal-ai-backend:prod backend
```

El contenedor arranca con perfil `prod`, límite de heap al 50% de la memoria disponible, `SerialGC` y metaspace/code cache acotados. Con `--memory=1g` consume aproximadamente 270 MB en reposo. Construí la imagen en tu máquina o en CI; no en la instancia de 1 GB.

En Oracle Cloud, pasá las variables por `--env-file` o por el gestor de secretos del servidor y apuntá `ASTRO_ENGINE_URL` al motor. Si el motor corre en otro contenedor, usá su nombre de servicio; si corre en el host, `host.docker.internal` o la IP privada.

## Tests

```powershell
.\mvnw.cmd test
```

- Unitarios: servicios y clientes.
- Integración: `@SpringBootTest` + `MockMvc` + PostgreSQL con Testcontainers.
- El contexto de integración usa el perfil `dev` y propiedades exclusivas de test.
- Docker Desktop debe estar corriendo para Testcontainers.
- Cobertura actual: **116 tests**, 0 fallos. Incluye cuota concurrente, cookies de producción, ausencia de stack traces, límites de login/registro y el bind loopback del motor.

## Endpoints

| Método | Ruta | Descripción |
|---|---|---|
| `POST` | `/api/auth/register` | Registro, cookie de sesión y token |
| `POST` | `/api/auth/login` | Login, cookie de sesión y token |
| `POST` | `/api/auth/logout` | Revoca la sesión y borra la cookie |
| `GET` | `/api/auth/me` | Usuario de la sesión actual |
| `GET` | `/api/auth/csrf` | Emite la cookie CSRF y devuelve el token |
| `GET` | `/api/geocoding/search?q=` | Sugerencias de ciudades con coordenadas y zona horaria (público) |
| `PATCH` | `/api/users/me` | Actualizar nombre y zona horaria del perfil |
| `POST` | `/api/charts` | Crear o actualizar la carta |
| `GET` | `/api/charts/me` | Carta del usuario autenticado |
| `GET` | `/api/transits/current` | Tránsitos actuales |
| `POST` | `/api/readings` | Lectura IA: `day`, `week`, `month` o `natal` |
| `GET` | `/actuator/health` | Healthcheck |

Los errores usan `application/problem+json` (`ProblemDetail`).

## Seguridad de sesión

- Contraseñas con BCrypt (coste 10, sal por usuario). Mínimo 12 caracteres.
- JWT HS256 de 24 h con `jti`; el navegador lo recibe en cookie `HttpOnly` (`AUTH_TOKEN`). El campo `token` de la respuesta queda para clientes API.
- Cada token tiene fila en `auth_sessions`; `POST /api/auth/logout` la revoca y el filtro rechaza tokens revocados.
- CSRF de doble envío: cookie `XSRF-TOKEN` + header `X-XSRF-TOKEN` en métodos que mutan cuando la autenticación viaja por cookie. `GET /api/auth/csrf` devuelve el mismo token en el cuerpo para el SPA cuando el frontend y la API están en hosts distintos.
- Login limitado a 5 intentos por correo e IP cada 15 minutos; registro limitado por IP (`AUTH_REGISTRATION_LIMIT`, 20/hora por defecto); lecturas de IA con cuota diaria (`AI_DAILY_LIMIT`, 10 por defecto).
- `AUTH_COOKIE_SECURE` y `AUTH_COOKIE_SAME_SITE`: en producción `true` y `Lax` porque frontend y API son subdominios del mismo sitio. Usar `None` solo si se vuelve a un frontend cross-site.

## Smoke manual

Con el backend arriba:

```powershell
curl.exe -s http://localhost:8080/actuator/health/liveness

$body = '{"email":"<correo>","password":"secret12345678","nombre":"Smoke"}'
$register = curl.exe -s -X POST http://localhost:8080/api/auth/register -H "Content-Type: application/json" -d $body
$token = (ConvertFrom-Json $register).token

curl.exe -s http://localhost:8080/api/charts/me -H "Authorization: Bearer $token"
```

- Registro, login y endpoints protegidos funcionan sin `astro-engine`.
- Carta, tránsitos y lecturas responden `503` si el motor o la IA no están disponibles.
- `/actuator/health` incluye el engine; si está apagado puede dar `DOWN`. Para comprobar el proceso usa `/actuator/health/liveness`.

## Estado

- Autenticación, carta natal, borradores, tránsitos, lecturas IA, CORS y health del engine implementados.
- Imagen JVM multi-stage, GHCR privado y despliegue en Oracle; el perfil `prod` lee Supabase desde entorno.
- CORS de producción apunta al frontend de Vercel; Nginx le pasa la IP real del cliente para los límites por IP.
- Seguridad: cookies HttpOnly, CSRF de doble envío, revocación de sesiones y cuota de IA. Migración `V6` aplicada.
- `astro-engine` implementado y verificado contra JPL Horizons con error menor a `0.01°`.
- Lectura integral de carta (`type: natal`) con Gemma 4; modelo principal `gemma-4-31b-it` y cadena de fallbacks `gemma-4-26b-a4b-it`, `gemini-flash-lite-latest`, `gemini-3.1-flash-lite`. El cliente usa la API `v1beta` porque el alias `gemini-flash-lite-latest` no existe en `v1`.
- El prompt exige honestidad y empatía: oportunidades y dificultades, riesgos o áreas de cuidado, sin fatalismo, alarmismo ni optimismo vacío.
- La generación es idempotente por carta, tipo y rango: `ReadingGenerationGate` deduplica llamadas concurrentes y el resultado se guarda antes de responder. Si el navegador se desconecta, la generación puede completarse y recuperarse con `/api/readings/current`.
- Gemma puede responder `504`; la cadena de fallbacks tiene un presupuesto total de 240 s y devuelve `503` si todos fallan.
- Los tests mockean motor e IA; el flujo real se valida con Postgres, motor y clave de Google arriba.
- Mientras `astro-engine` no esté arriba, `/actuator/health` puede reportar `DOWN`; `/actuator/health/liveness` sigue disponible.
