# Remediación de seguridad — Astro Natal AI

Fecha: 2026-11-24
Base auditada: `SECURITY-AUDIT.md` (7 hallazgos confirmados y 2 leads).
Estado: **9 de 9 corregidos**. Quedan solo elementos de hardening no incluidos en los hallazgos.

## Cambios por hallazgo

| Hallazgo | Estado | Cambio principal |
|---|---|---|
| Pool de conexiones agotado por lecturas | Corregido | `ReadingService.generate` ya no es `@Transactional`; las llamadas a motor/IA ocurren fuera de la transacción. `ReadingGenerationGate` deduplica peticiones idénticas. `ReadingQuotaService` reserva cuota en una transacción corta. |
| PostgreSQL de desarrollo expuesto | Corregido | `backend/docker-compose.db.yml` publica solo `127.0.0.1` y exige `POSTGRES_PASSWORD`; `.env.example` ya no trae una contraseña por defecto. |
| Cookies de producción sin `Secure`/`SameSite=None` | Corregido | Propiedades renombradas a `app.auth.secure` y `app.auth.same-site`; prod fija `true` y `None`. Prueba `SecureCookieIntegrationTest`. |
| Sin límite de generaciones de IA | Corregido | Migración `V5__reading_usage.sql`, cuota diaria `AI_DAILY_LIMIT` (10 por defecto), reserva atómica y reembolso si falla la generación. |
| Stack traces en respuestas 500 | Corregido | `spring.devtools.add-properties=false` y `spring.web.error.include-* = never` en prod. Prueba `ErrorDisclosureIntegrationTest`. |
| Motor astrológico público sin auth | Corregido | Escucha en `127.0.0.1` por defecto (`ASTRO_ENGINE_HOST`), token opcional obligatorio si se publica (`ASTRO_ENGINE_TOKEN`) y límite de 20 planetas con validación. |
| Limitador de login con carrera y mapa sin cota | Corregido | `SlidingWindowLimiter` atómico, con máximo de 10 000 claves. Login reserva el intento antes de BCrypt. Registro limitado por IP con `RegistrationRateLimiter`. |
| Lead: faltan cabeceras de seguridad | Corregido | `frontend/vercel.json` define CSP, `X-Frame-Options`, HSTS, `Referrer-Policy`, `Permissions-Policy` y `nosniff`. |
| Lead: CSRF entre dominios | Corregido | `GET /api/auth/csrf` devuelve el token en el cuerpo además de la cookie; el SPA lo guarda en memoria y lo envía en `X-XSRF-TOKEN`. Ya no depende de `document.cookie` entre hosts. |

## Detalles técnicos

### Lecturas y cuota

- `ReadingService` lee la carta (transacción corta), comprueba si existe la lectura, y solo entonces llama al motor y a Gemini. El guardado es otra transacción corta.
- `ReadingGenerationGate` evita que dos peticiones idénticas llamen a la IA a la vez; las seguidoras esperan el mismo resultado.
- `ReadingQuotaService.tryConsume` usa `INSERT ... ON CONFLICT DO NOTHING` + `SELECT ... FOR UPDATE` para reservar la cuota diaria sin condición de carrera.
- Si la generación falla, la cuota se devuelve con `refund`.
- `application.properties`: `app.ai.daily-limit=${AI_DAILY_LIMIT:10}`.

### Rate limiting

- `SlidingWindowLimiter`: `LinkedHashMap` acotado a 10 000 claves; `checkAndRecord` es `synchronized` y cuenta el intento antes de verificar la contraseña.
- `LoginRateLimiter`: 5 intentos / 15 minutos por correo+IP; un login correcto limpia la clave.
- `RegistrationRateLimiter`: `AUTH_REGISTRATION_LIMIT` (20/hora por IP por defecto).
- `application-prod.properties`: `server.forward-headers-strategy=framework` para usar la IP del cliente detrás del proxy.

### Cookies y CSRF

- `application.properties`: `app.auth.secure` y `app.auth.same-site`.
- `application-prod.properties`: `app.auth.secure=true`, `app.auth.same-site=None`.
- `GET /api/auth/csrf` devuelve `{"token":"..."}` y mantiene la cookie `XSRF-TOKEN`.
- `frontend/src/api/client.ts` usa el token de memoria y, como fallback, la cookie.
- `frontend/src/auth/AuthContext.tsx` carga el token al montar.

### Motor

- `astro-engine/src/server.mjs`:
  - `ASTRO_ENGINE_HOST` con default `127.0.0.1`.
  - `ASTRO_ENGINE_TOKEN`; si está definido, `/natal-chart` y `/transits` exigen `Authorization: Bearer`.
  - máximo 20 planetas y validación de `name`/`longitude`/timezone.
  - el módulo se puede importar en tests sin abrir el puerto.
- `AstroEngineClient` envía el token cuando `app.astro-engine.token` está configurado.

### Cabeceras

`frontend/vercel.json` aplica las cabeceras al desplegar el frontend en Vercel. La CSP permite `connect-src 'self' https:` porque el dominio de la API se elige en F7; conviene restringirlo al dominio final.

## Pruebas ejecutadas

| Suite | Resultado |
|---|---|
| Backend `.\mvnw.cmd test` | **136 tests**, 0 fallos, 0 errores |
| Motor `pnpm test` | **15 tests**, 0 fallos |
| Frontend `pnpm test` | **12 tests**, 0 fallos |
| Frontend `pnpm test:e2e` | **14 tests** (Chromium + WebKit), 0 fallos |
| Frontend `pnpm build` | OK |
| `docker compose ... config` | bind `127.0.0.1`, contraseña obligatoria |

También se verificó manualmente:

- 10 lecturas concurrentes con Gemini lento: `/api/auth/me` respondió **200 inmediato** y solo hubo **1** llamada a Gemini. Antes devolvía 500 a los 30 s.
- PostgreSQL: `docker port` mostró `127.0.0.1:5432`; una conexión desde otro contenedor por la IP LAN fue rechazada.
- Motor: escuchó en `127.0.0.1:3002`; la IP LAN fue rechazada.
- Perfil prod: `AUTH_TOKEN` salió con `Secure; HttpOnly; SameSite=None`; `XSRF-TOKEN` con `Secure; SameSite=None`; `/api/auth/csrf` devolvió el mismo token en el cuerpo.
- La base quedó limpia: `users`, `birth_charts`, `readings`, `auth_sessions` y `reading_usage` en 0.

## Hardening pendiente (no eran hallazgos)

- El JWT sigue viajando también en el cuerpo de login/registro para clientes API.
- La longitud de contraseña se valida en caracteres, no en bytes UTF-8.
- No hay verificación de correo, recuperación de contraseña ni MFA.
- No hay borrado/exportación de cuenta ni purga de sesiones/lecturas.
- Las acciones de CI usan tags mutables y el wrapper de Maven no fija checksum.
- Las lecturas del periodo actual no se invalidan si cambia la carta.
- El endpoint de geocoding no tiene rate limit propio.
- El prompt de Gemma interpola la ciudad del usuario (solo afecta su propia lectura).
- La CSP permite cualquier HTTPS en `connect-src` hasta fijar el dominio de la API.

## Nota de despliegue

- `POSTGRES_PASSWORD` es obligatoria; un `.env` existente debe conservar su valor.
- Si el motor se despliega en otro host/contenedor, definir `ASTRO_ENGINE_HOST=0.0.0.0` y `ASTRO_ENGINE_TOKEN`, y mantenerlo en una red privada.
- En Vercel, el proyecto debe apuntar a `frontend/` para que tome `vercel.json`.
- Sin commit: los cambios están en el árbol de trabajo.
