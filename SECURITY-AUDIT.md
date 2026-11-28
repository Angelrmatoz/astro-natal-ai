# Auditoría de seguridad — Astro Natal AI

> **Estado de remediación (2026-11-24):** los 7 hallazgos y los 2 leads de este informe fueron corregidos. Cambios, pruebas y hardening pendiente en `SECURITY-REMEDIATION.md`. El texto siguiente conserva la evidencia original de la auditoría.

Fecha: 2026-11-24
Commit revisado: `f825f8f` (`dev`, árbol limpio)
Alcance: backend Spring Boot, motor astrológico Node, SPA React, configuración de Docker y CI.
Método: revisión de fuente y comprobaciones locales con PostgreSQL, motor y un servidor Gemini falso. No se atacaron servicios desplegados ni se usaron credenciales reales.

## Resumen

7 hallazgos confirmados: **2 altos**, **4 medios** y **1 bajo**. No se encontraron criticos, IDOR, inyección SQL/XSS ni bypass de la revocación de sesión. Los problemas se concentran en recursos y despliegue:

- Una cuenta gratuita puede agotar el pool de conexiones con 10 lecturas concurrentes.
- La base de desarrollo queda publicada en todas las interfaces con la contraseña por defecto.
- Las cookies de producción no aplican `Secure` ni `SameSite=None` por un nombre de propiedad incorrecto.
- No hay cuota de generaciones de IA; cambiar la fecha de nacimiento crea lecturas nuevas.
- Las respuestas 500 filtran stack traces internos.
- El motor astrológico escucha en todas las interfaces y no autentica.
- El limitador de login se evade parcialmente en concurrencia y su mapa crece sin límite.

Además hay 2 leads que dependen del hosting (cabeceras de seguridad y lectura del token CSRF entre dominios) y una búsqueda de CVEs de dependencias que quedó fuera del alcance por requerir un registro.

## Hallazgos confirmados

| # | Severidad | Hallazgo | Evidencia local |
|---|---|---|---|
| 1 | Alta | La generación de lecturas agota el pool de conexiones | 10 lecturas concurrentes → `/api/auth/me` 500 a los 30 s; Hikari `total=10, active=10`; 10 conexiones `idle in transaction` |
| 2 | Alta | PostgreSQL de desarrollo expuesto con credenciales por defecto | `5432` en `0.0.0.0` y `[::]`; conexión desde otro contenedor con `astro/astro_dev_password` leyó `users` |
| 3 | Media | Cookies de producción sin `Secure` ni `SameSite=None` | `AUTH_TOKEN` y `XSRF-TOKEN` con `SameSite=Lax`, sin `Secure`, bajo perfil `prod` |
| 4 | Media | Sin límite de generaciones de IA | Dos fechas de nacimiento → dos lecturas natales y dos llamadas a Gemini |
| 5 | Baja | Stack traces en respuestas 500 | 500 con `trace` de Hibernate/Hikari, SQL y clases internas con `spring-boot:run` y perfil `prod` |
| 6 | Media | Motor astrológico público y sin autenticación | Listener `::`; `/health` respondió por LAN sin credenciales |
| 7 | Media | Limitador de login evadible y sin cota de memoria | 20 intentos concurrentes → 10 procesados (401); 100 000 claves retenidas |

## 1. Alta — La generación de lecturas agota el pool de conexiones

**Dónde**

- `backend/src/main/java/org/astronatalai/backend/service/ReadingService.java:35` abre la transacción; `:38` enlaza la conexión; `:52` llama al motor; `:54` llama a Gemini; `:67` guarda.
- `backend/src/main/java/org/astronatalai/backend/client/GemmaClient.java:37` fija 300 s; el fallback de `:63-64` puede duplicar la espera.
- `backend/src/main/resources/application.properties` no configura el pool. Spring Boot usa Hikari con máximo 10 y timeout de 30 s.

**Cómo se reproduce**

1. Registrar una cuenta y crear una carta.
2. Enviar 10 `POST /api/readings` concurrentes para el mismo periodo.
3. Pedir `GET /api/auth/me` con el mismo token.

**Resultado**

```
HTTP 500 después de 30.1 s
HikariPool-1 - Connection is not available, request timed out after 30002ms
(total=10, active=10, idle=0)
pg_stat_activity: idle in transaction | 10
```

**Impacto**

Todos los endpoints que usan la base (login, registro, carta, tránsitos, lecturas) quedan bloqueados mientras dura la generación. Una sola cuenta gratuita basta.

**Arreglo**

- Leer la carta en una transacción corta.
- Llamar al motor y a la IA fuera de la transacción.
- Guardar en otra transacción corta.
- Añadir un lock o mapa de peticiones en vuelo por carta/periodo.
- Limitar generaciones concurrentes con un bulkhead y configurar el pool de forma explícita.

## 2. Alta — PostgreSQL de desarrollo expuesto con credenciales por defecto

**Dónde**

- `backend/docker-compose.db.yml:9-13` usa `astro` / `astro_dev_password` por defecto y publica `"${DB_PORT:-5432}:5432"`.
- `backend/.env.example:7-8` repite la misma contraseña.

**Cómo se reproduce**

```
docker port astro-natal-db
docker run --rm postgres:18-alpine psql \
  "postgresql://astro:astro_dev_password@<IP-LAN>:5432/astro_natal" \
  -tAc "select current_user, count(*) from users;"
```

**Resultado**

```
5432/tcp -> 0.0.0.0:5432
5432/tcp -> [::]:5432
astro|1
```

**Impacto**

Lectura y escritura total como superusuario de correos, hashes BCrypt, fecha/hora/lugar de nacimiento y lecturas. Es la ruta de desarrollo, pero el comando está documentado y una laptop en una red compartida queda expuesta.

**Arreglo**

```yaml
ports:
  - "127.0.0.1:${DB_PORT:-5432}:5432"
environment:
  POSTGRES_PASSWORD: ${POSTGRES_PASSWORD:?POSTGRES_PASSWORD is required}
```

Usar además un rol de aplicación sin superusuario.

## 3. Media — Las cookies de producción no aplican `Secure` ni `SameSite=None`

**Dónde**

- `application.properties:26-27` y `application-prod.properties:12-13` usan `app.auth.cookie-secure` y `app.auth.cookie-same-site`.
- `AuthCookieProperties.java:14-16` declara `secure` y `sameSite`, que se enlazan con `app.auth.secure` y `app.auth.same-site`.
- El binder deja los defaults `false` y `Lax`.

**Cómo se reproduce**

Arrancar con `SPRING_PROFILES_ACTIVE=prod`, registrar una cuenta y pedir `/api/auth/csrf`.

**Resultado**

```
Set-Cookie: AUTH_TOKEN=<jwt>; Path=/; Max-Age=86399; HttpOnly; SameSite=Lax
Set-Cookie: XSRF-TOKEN=<uuid>; Path=/; Max-Age=28800; SameSite=Lax
```

**Impacto**

- Si la API acepta HTTP, el JWT puede viajar sin `Secure`.
- Con `SameSite=Lax`, el navegador no envía la cookie en peticiones cross-site: el frontend y el backend en dominios distintos no autentican.
- No debilita CSRF: `Lax` es más estricto que `None`.

**Arreglo**

```properties
app.auth.secure=${AUTH_COOKIE_SECURE:false}
app.auth.same-site=${AUTH_COOKIE_SAME_SITE:Lax}
```

```properties
# application-prod.properties
app.auth.secure=true
app.auth.same-site=None
```

Añadir una prueba de integración que arranque prod y exija ambos atributos en `AUTH_TOKEN` y `XSRF-TOKEN`.

## 4. Media — Sin límite de generaciones de IA

**Dónde**

- `ChartService.java:57-70` reutiliza la carta y actualiza `fechaNac`.
- `ReadingType.java:38` hace que el rango natal sea la fecha de nacimiento.
- `ReadingService.java:44` deduplica por `(chart, tipo, rango_inicio)`; `V1__init.sql:41` define la unicidad.
- `SecurityConfig.java:45` permite el registro público y `AuthService.java:34-47` no lo limita.

**Cómo se reproduce**

1. Crear la carta con `1990-05-15` y pedir la lectura natal.
2. Volver a guardar la carta con `1991-06-16`.
3. Pedir otra lectura natal.

**Resultado**

```
first: rango=1990-05-15
second: rango=1991-06-16
differentId=True
fakeHits=2
```

**Impacto**

Consumo de cuota o coste de IA y crecimiento de filas. El registro público multiplica las cuentas. No permite leer datos de otros usuarios.

**Arreglo**

Cuota por usuario (por ejemplo, N lecturas al día), presupuesto global de IA, cooldown para regenerar la natal y límite de registro. Mantener la llamada de IA fuera de la transacción.

## 5. Baja — Las respuestas 500 filtran stack traces

**Dónde**

- `backend/pom.xml:71-76` incluye `spring-boot-devtools` con scope `runtime`.
- `spring-boot-autoconfigure` aporta defaults de DevTools: `include-stacktrace=always`, `include-message=always`, `include-binding-errors=always`.
- `application-prod.properties` no los sobrescribe. Con `spring-boot:run`, DevTools está activo también en prod.
- `spring-boot-maven-plugin` excluye DevTools por defecto al empaquetar (`excludeDevtools=true`), así que un `java -jar` normal no reproduce el leak. El riesgo se limita a `spring-boot:run` o al IDE; por eso la severidad es baja.

**Cómo se reproduce**

Perfil `prod` con `spring-boot:run`, 10 lecturas concurrentes para agotar el pool y `GET /api/auth/me`.

**Resultado**

```
HTTP 500 con "trace":
org.springframework.dao.DataAccessResourceFailureException:
Unable to acquire JDBC Connection [HikariPool-1 ... total=10, active=10, idle=0]
... at org.astronatalai.backend.security.SessionRevocationFilter.doFilterInternal(...)
... at com.zaxxer.hikari.pool.HikariPool.createTimeoutException(...)
```

**Impacto**

Divulgación de estructura interna, versiones, rutas SQL y estado del pool en ejecuciones con DevTools. No expone directamente datos de otros usuarios, pero facilita ataques dirigidos si producción se arranca con `spring-boot:run` o el IDE.

**Arreglo**

- En prod: `spring.web.error.include-stacktrace=never`, `include-message=never`, `include-binding-errors=never`.
- Poner `spring.devtools.add-properties=false` y mantener DevTools fuera del artefacto de producción.
- Añadir una prueba que arranque prod y compruebe que el 500 no contiene `trace`.

## 6. Media — Motor astrológico accesible sin autenticación

**Dónde**

- `astro-engine/src/server.mjs:148` llama `server.listen(PORT)` sin host.
- `:121-134` expone `/health`, `/natal-chart` y `/transits` sin auth.
- `:69-77` solo exige que `carta.planets` sea un array; `astro.mjs:255-287` construye pares 10 × N y evalúa cinco aspectos por par.

**Cómo se reproduce**

```
PORT=3002 node src/server.mjs
GET http://<IP-LAN>:3002/health
```

**Resultado**

```
LocalAddress ::
{"status":"ok","engine":"astronomy-engine"}
```

**Impacto**

Amplificación de CPU/memoria y errores 500 que afectan carta y lecturas. El motor no guarda datos, así que no hay impacto de confidencialidad.

**Arreglo**

Enlazar a `127.0.0.1` o a una red interna, exigir secreto compartido o mTLS, limitar `carta.planets` y validar cada planeta. No publicar el puerto.

## 7. Media — El limitador de login se evade en concurrencia y crece sin límite

**Dónde**

- `LoginRateLimiter.java:24` usa un mapa sin límite; `:30-49` separa `check` y `recordFailure`; `:55-59` solo limpia timestamps.
- `AuthService.java:52-57` llama `check` antes de BCrypt y registra el fallo después.
- `AuthController.java:46` usa `getRemoteAddr`.

**Cómo se reproduce**

1. Registrar una cuenta y enviar 20 intentos fallidos concurrentes.
2. Enviar uno secuencial.
3. Invocar `recordFailure` con 100 000 claves distintas.

**Resultado**

```
401=10
429=10
sequential=429
mapSize=100000
```

**Impacto**

Más intentos de los previstos, credential stuffing sin cubo por IP, crecimiento de heap y bloqueo de cuentas detrás de proxy.

**Arreglo**

Token bucket atómico por cuenta y por IP, caché acotada con TTL (Caffeine) o Redis, IP de proxy confiable con `ForwardedHeaderFilter`, límite separado para registro y pruebas de concurrencia.

## Needs validation

| Lead | Traza | Bloqueo | Siguiente paso |
|---|---|---|---|
| Faltan cabeceras de seguridad en el frontend | `frontend/index.html:1-14`, `frontend/vite.config.ts:5` | La configuración del hosting no está en el repositorio y no hay URL desplegada | `curl -I` al frontend real; comprobar CSP, `X-Frame-Options`/`frame-ancestors`, HSTS y `Referrer-Policy`; añadirlas en el hosting |
| El token CSRF no es legible por el SPA entre dominios | `frontend/src/api/client.ts:28-48`, `CsrfCookieFilter.java:69`, `AGENTS.md:119` | La topología final y los dominios no están elegidos (F7 pendiente) | Comprobar `document.cookie` y una mutación en los dominios finales; si falta el token, devolverlo en `/api/auth/csrf` o servir SPA y API bajo el mismo host; no desactivar CSRF |

Estos leads no tienen severidad asignada.

## Hardening recomendado

- **JWT en el cuerpo**: `AuthResponse.java:6` y `AuthController.java:75-79` devuelven el token además de la cookie. El SPA lo ignora, pero una captura del cuerpo obtiene un bearer de 24 h que no necesita CSRF. Para el navegador, devolver solo el usuario.
- **Contraseña en bytes**: `RegisterRequest.java:9` y `LoginRequest.java:9` limitan a 72 caracteres, pero BCrypt 7.1.2 lanza `IllegalArgumentException` por encima de 72 bytes UTF-8. Validar bytes y devolver 400.
- **Enumeración de correo**: el registro devuelve 409 para un correo existente y el login omite BCrypt cuando el usuario no existe. Unificar respuestas y usar un hash dummy.
- **Verificación de correo**: se descartó por complejidad. Si se pospone, añadir al menos un límite de registro.
- **Retención y borrado**: no hay `DELETE /api/users/me` ni purga de `auth_sessions`/`readings`. Los datos de nacimiento y las lecturas se conservan indefinidamente y se envían a Google/Open-Meteo.
- **Prompt de Gemma**: la ciudad del usuario se interpola en `PromptBuilder.java:28-35,79-90`. El impacto es su propia lectura y el modelo no tiene herramientas; tratar la entrada como dato y limitar su longitud.
- **Lecturas obsoletas**: la clave `(chart, tipo, rango_inicio)` no incluye una versión de la carta; tras editar la fecha/hora, la lectura del periodo actual se sigue devolviendo con datos antiguos.
- **CI/cadena de suministro**: acciones con tags mutables (`@v5`, `@v4`), Maven Wrapper sin `distributionSha256Sum` y `postgres:18-alpine` flotante. El token de CI es `contents: read` y no hay secretos, lo que limita el impacto.
- **Health de desarrollo**: `application-dev.properties:8-9` muestra detalles y `EngineHealthIndicator.java:24-26` incluye la URL del motor. No usar el perfil dev en producción.
- **Rotación CSRF**: el token no se rota al iniciar sesión ni se liga a la sesión. El doble envío actual es correcto, pero un token firmado o ligado a la sesión sería más fuerte.
- **Sesiones**: no hay purga de filas expiradas/revocadas.
- **Rate limit del registro y geocoding**: `POST /api/auth/register` y `GET /api/geocoding/search` no tienen límite. El segundo es un proxy público a Open-Meteo; un atacante puede consumir la cuota compartida y ocultar su origen.

## Lo que se verificó bien

- **Autorización**: todos los handlers derivan el usuario del `sub` firmado; `findByIdAndUser_Id`/`findByUserId` impiden IDOR. No se encontró un `userId` aceptado del cliente.
- **JWT**: HS256, secreto de al menos 32 bytes, issuer y exp validados, `jti` aleatorio y revocación por fila en cada request. Logout revoca la sesión.
- **CSRF**: doble envío con comparación de tiempo constante para mutaciones autenticadas por cookie; los clientes Bearer quedan fuera por diseño.
- **Inyección**: repositorios JPA parametrizados, sin SQL crudo; React escapa el texto de las lecturas; no hay `dangerouslySetInnerHTML` ni `innerHTML`.
- **CORS**: allowlist explícita, credenciales solo con orígenes conocidos; un origen desconocido no recibe `Access-Control-Allow-Origin`.
- **Secretos**: `.env` e Infisical están ignorados; `.env.example` solo tiene placeholders; `JWT_SECRET` y `GOOGLE_AI_API_KEY` son obligatorias al arrancar.
- **Migraciones**: Flyway, `ddl-auto=validate`, constraints de unicidad y cascadas; sin secretos en migraciones.
- **Frontend**: el JWT no se guarda en `localStorage`; solo se persiste el perfil. Las peticiones usan `credentials: include` y el header CSRF cuando existe.

## Antes de desplegar (F7)

Orden recomendado:

1. Corregir los nombres de las propiedades de cookies y probar el perfil prod.
2. Resolver el token CSRF cross-site o servir SPA y API bajo el mismo host.
3. Sacar la llamada de IA de la transacción y añadir un límite de generaciones concurrentes.
4. Publicar PostgreSQL solo en loopback y exigir contraseña.
5. Excluir DevTools y desactivar stack traces en prod.
6. Enlazar el motor a una red privada.
7. Reforzar el limitador de login.
8. Añadir CSP, `X-Frame-Options`/`frame-ancestors` y HSTS en el hosting.
9. Definir cuota de IA y límite de registro.
10. Revisar retención/borrado de datos antes de abrir el registro al público.

## Nota de reproducibilidad

Las pruebas locales se hicieron contra una base PostgreSQL de Docker, un motor Node local y un servidor Gemini falso. No se usó la clave real de Google. Al terminar, se eliminaron las cuentas de prueba; `users`, `birth_charts`, `readings` y `auth_sessions` quedaron en 0.

Los artefactos completos de la auditoría (ledger, JSON de hallazgos, detalles y planes de validación) están en `~/security-audit-skill/astro-natal-ai/run-1/`.
