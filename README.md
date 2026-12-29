# MindSync API v2

[![CI](https://github.com/carcer21/mindsync-api/actions/workflows/ci.yml/badge.svg)](https://github.com/carcer21/mindsync-api/actions/workflows/ci.yml)

**[Probar la demo (Swagger UI)](https://mindsync-api-lmuo.onrender.com/swagger-ui/index.html)**

> **Antes de entrar:** la primera visita puede tardar más de un minuto, porque el servidor gratuito se duerme si nadie lo usa. Es una demo pública: **no introduzcas datos reales**.

Backend de **MindSync**, un diario emocional: cada día registras tu energía, tu emoción y unas notas, y la aplicación te devuelve estadísticas y un análisis generado con IA (Google Gemini).

Este repositorio es la **segunda versión** del backend de mi Trabajo de Fin de Grado (DAM). La primera funcionaba, pero al auditarla contra el [OWASP API Security Top 10](https://owasp.org/API-Security/editions/2023/en/0x11-t10/) encontré fallos graves. La v2 la he reescrito desde cero con dos objetivos: **arquitectura hexagonal** y **seguridad bien hecha y demostrada con tests**.

> Los datos de un diario emocional son datos de salud. Todo lo que hay en los tests y ejemplos es inventado.

## Tecnologías

| Área | Herramientas |
|---|---|
| Lenguaje y framework | Java 21, Spring Boot 4.1 |
| Seguridad | Spring Security, JWT (OAuth2 Resource Server, HS256), BCrypt |
| Datos | PostgreSQL 18, Spring Data JPA, Flyway |
| IA | Google Gemini mediante `RestClient` |
| Tests | JUnit, Mockito, AssertJ, Testcontainers, MockMvc, ArchUnit |
| Calidad | GitHub Actions, JaCoCo, OpenAPI / Swagger UI |

## Arquitectura hexagonal

El dominio y los casos de uso no conocen Spring, ni la base de datos, ni Gemini. Solo conocen **puertos** (interfaces). La infraestructura aporta los **adaptadores** que los implementan.

```mermaid
flowchart LR
    Cliente([Cliente HTTP])

    subgraph Infra_in [Adaptadores de entrada]
        Web[Controllers REST<br/>+ Spring Security JWT]
    end

    subgraph App [Aplicación]
        In[[Puertos de entrada<br/>casos de uso]]
        Svc[Servicios]
        Out[[Puertos de salida]]
    end

    subgraph Dom [Dominio · Java puro]
        Model[User · JournalEntry<br/>JournalStats · Emotion]
    end

    subgraph Infra_out [Adaptadores de salida]
        Jpa[Persistencia JPA]
        Ai[GeminiAdapter]
        Sec[BCrypt · emisor de JWT]
    end

    Cliente --> Web --> In --> Svc --> Out
    Svc --> Model
    Jpa -. implementa .-> Out
    Ai -. implementa .-> Out
    Sec -. implementa .-> Out
    Jpa --> DB[(PostgreSQL)]
    Ai --> Gemini([API de Gemini])
```

```
src/main/java/com/carlos/mindsync
├── domain/            modelo y reglas de negocio (sin dependencias)
├── application/
│   ├── port/in/       casos de uso (lo que la app sabe hacer)
│   ├── port/out/      lo que la app necesita de fuera (BD, IA, hash, token)
│   └── service/       implementación de los casos de uso
└── infrastructure/
    ├── adapter/in/web/            controllers, DTOs, manejo de errores
    ├── adapter/out/persistence/   entidades JPA, mappers, repositorios
    ├── adapter/out/ai/            cliente de Gemini y prompt
    ├── security/                  configuración de seguridad, JWT, BCrypt
    └── config/                    cableado de beans y OpenAPI
```

Ventaja práctica: los tests de la lógica no necesitan ni base de datos ni red, y **ningún test llama a Gemini**.

## Cómo arrancarlo

Requisitos: **JDK 21** y **Docker**.

```bash
# 1. Variables de entorno: copia la plantilla y rellénala
cp .env.example .env
```

| Variable | Para qué sirve |
|---|---|
| `DB_URL` | URL JDBC de PostgreSQL (la plantilla ya apunta al contenedor local) |
| `DB_USER`, `DB_PASSWORD` | Credenciales de la base de datos (elígelas tú) |
| `JWT_SECRET` | Secreto para firmar los tokens: mínimo 32 bytes aleatorios. `openssl rand -base64 32` |
| `GEMINI_API_KEY` | Clave de Google AI Studio. **Opcional**: sin ella, el consejo de IA devuelve un texto de reserva |

```bash
# 2. Solo la base de datos
docker compose up -d postgres

# 3. Aplicación (Flyway crea las tablas al arrancar)
./mvnw spring-boot:run        # en Windows: .\mvnw.cmd spring-boot:run
```

- API: `http://localhost:8080`
- Documentación interactiva: añade `SWAGGER_ENABLED=true` al `.env` y abre `http://localhost:8080/swagger-ui.html` (haz login, pulsa **Authorize** y pega el `accessToken`)

`.env` está en `.gitignore`: ningún secreto se sube al repositorio.

## Ejecutar con Docker

Solo hace falta **Docker** (ni Java ni Maven). Con el `.env` relleno como en el apartado anterior:

```bash
docker compose up --build
```

Levanta PostgreSQL, espera a que esté sano y arranca la API en `http://localhost:8080`.

- **Otro puerto**: añade `PORT=9090` al `.env`.
- `DB_URL` no se usa aquí: dentro de Docker, la API se conecta a la base de datos por el nombre del servicio (`postgres`).
- Si falta una variable obligatoria, Compose no arranca y dice cuál es.
- **Parar**: `docker compose down`. Los datos siguen en el volumen `pgdata` (no añadas `-v`: lo borraría).

La imagen no ejecuta los tests, porque necesitan Docker (Testcontainers): pásalos antes con `./mvnw verify`.

## Despliegue

Desplegada en [Render](https://render.com) (plan gratis, con el `Dockerfile` del repositorio) y PostgreSQL en [Neon](https://neon.com). La imagen usa el perfil `prod`: exige TLS con la base de datos, no enseña errores internos y no escribe datos personales en los logs.

Variables que hay que definir en el panel del hosting, nunca en el repositorio:

| Variable | Obligatoria | Qué poner |
|---|---|---|
| `DB_URL` | Sí | `jdbc:postgresql://<host>/<base>`, sin usuario, contraseña ni parámetros. En Neon, el host directo (sin `-pooler`), porque Flyway migra al arrancar |
| `DB_USER`, `DB_PASSWORD` | Sí | Credenciales de la base de datos |
| `JWT_SECRET` | Sí | Uno nuevo, distinto del local: `openssl rand -base64 32` |
| `CLIENT_IP_HEADER` | En Render, sí | `CF-Connecting-IP` |
| `GEMINI_API_KEY` | No | Sin ella, el consejo de IA devuelve un texto de reserva |
| `SWAGGER_ENABLED` | No | `true` para publicar Swagger UI. Apagado por defecto |

`PORT` lo pone Render. `DB_SSLMODE` no hace falta: por defecto es `verify-full` (cifrado y certificado comprobado).

- **Comprobación de salud**: `/livez`. Responde solo `{"status":"UP"}` y no consulta la base de datos, así no la mantiene despierta.
- **IP del cliente**: Render pone Cloudflare delante. `X-Forwarded-For` se puede falsificar en parte, así que el límite por IP usa `CF-Connecting-IP`, que escribe Cloudflare. No definas `CLIENT_IP_HEADER` en un hosting sin Cloudflare: cualquiera podría inventarse esa cabecera.
- **Neon se duerme** tras 5 minutos sin consultas. La API cierra antes las conexiones inactivas y abre otra cuando hace falta; la primera petición tarda algo más.
- **Arranque**: con los límites del plan gratis (512 MB y 0.1 CPU), medido en local: unos 85 segundos y 222 MB de memoria.

Comprobado en la demo desplegada:

| Prueba | Resultado |
|---|---|
| Petición sin token | `401` |
| Login fallido número 11 en un minuto | `429` |
| Lo mismo, cambiando `X-Forwarded-For` en cada petición | `429` |
| Petición que envía su propia `CF-Connecting-IP` | `403` |

## Endpoints

| Método | Ruta | Token | Descripción |
|---|---|---|---|
| `POST` | `/api/auth/register` | No | Crear cuenta |
| `POST` | `/api/auth/login` | No | Iniciar sesión; devuelve un JWT (caduca a los 30 min) |
| `GET` | `/api/users/me` | Sí | Mi perfil |
| `DELETE` | `/api/users/me` | Sí | Borrar mi cuenta y todo mi diario (definitivo). Pide la contraseña en el cuerpo: `{"password": "..."}` |
| `POST` | `/api/entries` | Sí | Crear una entrada del diario |
| `GET` | `/api/entries?page=0&size=20` | Sí | Mis entradas, de la más reciente a la más antigua |
| `GET` | `/api/entries/{id}` | Sí | Una de mis entradas |
| `PUT` | `/api/entries/{id}` | Sí | Sustituir una de mis entradas (mismo cuerpo que al crearla) |
| `DELETE` | `/api/entries/{id}` | Sí | Borrar una de mis entradas |
| `GET` | `/api/stats/me` | Sí | Racha, energía media, emoción predominante y total del mes (últimos 90 días) |
| `GET` | `/api/ai/advice` | Sí | Análisis de IA de mis últimas 14 entradas |

No existe ninguna ruta con el id de usuario: el dueño sale **siempre** del token.

Ejemplo:

```bash
curl -X POST localhost:8080/api/auth/register -H 'Content-Type: application/json' \
  -d '{"name":"Ana","email":"ana@example.com","password":"una-clave-larga"}'

TOKEN=$(curl -s -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"ana@example.com","password":"una-clave-larga"}' | sed 's/.*"accessToken":"\([^"]*\)".*/\1/')

curl -X POST localhost:8080/api/entries -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"date":"2026-11-10","energy":7,"emotion":"CALM","notes":"Día tranquilo","tags":["descanso"]}'
```

Emociones admitidas: `JOY`, `CALM`, `GRATITUDE`, `NEUTRAL`, `SADNESS`, `ANXIETY`, `ANGER`, `STRESS`, `FATIGUE`.

Los errores usan siempre el formato estándar `application/problem+json` (RFC 9457); los de validación indican qué campo falla.

Login y registro admiten 10 peticiones por minuto y por IP; el consejo de IA, 5 por minuto y por usuario; borrar la cuenta, 5 intentos cada 15 minutos y por usuario. Al superarlo se responde `429 Too Many Requests` con la cabecera `Retry-After`.

## Tests

```bash
./mvnw verify
```

- **337 tests**: unitarios (dominio y servicios), de capa (`@WebMvcTest`, `@DataJpaTest`), de integración con la aplicación completa y de arquitectura.
- **La arquitectura también se prueba** (ArchUnit): `domain` solo puede depender de sí mismo y del JDK; `application`, además, de `domain`. Un `import` de Spring o de `infrastructure` en el núcleo rompe el build.
- La base de datos de los tests es un **PostgreSQL real** en Docker (Testcontainers), no H2.
- Gemini se sustituye por un servidor HTTP falso o un mock.
- **Cobertura**: 100 % de líneas y ramas en `domain` y `application`. El build falla si baja del 90 %. Informe en `target/site/jacoco/index.html`.
- Los tests de seguridad se han validado **rompiendo el código a propósito** (prueba de mutación manual): por ejemplo, al quitar el filtro por dueño de la consulta, fallan los tests de IDOR.
- GitHub Actions ejecuta todo en cada push y pull request.

## Seguridad: auditoría OWASP API Top 10 de la v1

Esta es la parte más importante del proyecto. Audité el backend original de mi TFG contra el OWASP API Security Top 10 (2023). Esto es lo que encontré y cómo lo corrige la v2. Cada corrección tiene un test que la vigila.

### API1 · Autorización a nivel de objeto rota (BOLA / IDOR)

**v1.** El identificador del usuario viajaba en la URL o en el cuerpo, y el servidor se lo creía:

- `GET /api/diario/usuario/{usuarioId}` devolvía el diario de **cualquier** usuario cambiando un número.
- `GET /api/ia/analizar/{usuarioId}` enviaba a la IA el diario de cualquiera y devolvía el análisis.
- `GET /api/diario` devolvía **todas** las entradas de todos los usuarios.
- Al crear una entrada, `usuarioId` iba en el JSON: se podía escribir en el diario de otra persona.
- Los ids eran números consecutivos (1, 2, 3…), fáciles de recorrer.

**v2.**
- El dueño sale del `sub` del JWT validado. Ningún DTO de entrada tiene campo `userId`; si el cliente lo envía, se ignora.
- El filtro está en la propia consulta: `findByIdAndUserId`, `deleteByIdAndUserId`. No hay método para leer una entrada sin indicar su dueño.
- Al editar, primero se comprueba que la entrada es del usuario del token y solo después se guarda. Guardar con un id existente sobrescribe esa fila, así que sin esa comprobación un usuario podría **quedarse con la entrada de otro**.
- Una entrada ajena responde **404, igual que una inexistente**, para no revelar que existe.
- Identificadores UUID.
- Tests: `JournalEntryFlowIntegrationTest` (dos usuarios reales: uno no puede ver, listar, editar, borrar ni crear a nombre del otro) y `AdviceFlowIntegrationTest` (a la IA solo llegan entradas del usuario que llama).

### API2 · Autenticación rota

**v1.**
- No había autenticación: sin Spring Security, sin tokens. El "login" devolvía el usuario y a partir de ahí cualquier petición era aceptada.
- Las contraseñas se guardaban **en texto plano** y se comparaban con `equals`.
- El login respondía distinto si el email no existía (`404`) o si la contraseña era incorrecta (`401`): permitía averiguar qué emails estaban registrados.

**v2.**
- Spring Security sin estado; todas las rutas exigen un JWT salvo registro, login, `/livez` y la documentación (si está encendida).
- JWT firmado con HS256, algoritmo fijado, emisor y caducidad (30 min) validados. Tests con token caducado, con firma falsa y con `alg: none`.
- Contraseñas con BCrypt; mínimo 8 caracteres y máximo 72 bytes (límite real de BCrypt).
- Mismo `401` y mismo mensaje para email desconocido y contraseña incorrecta.
- Límite de intentos por IP en login y registro, para frenar la fuerza bruta. La IP es la de la conexión o, detrás de Cloudflare, la de `CF-Connecting-IP`: hay tests que comprueban que falsificar `X-Forwarded-For` no da un contador nuevo.
- Borrar la cuenta pide la contraseña otra vez (reautenticación): un token robado no basta para una acción que no se puede deshacer. Si la contraseña no coincide se responde `403`, no `401`, porque el token sigue siendo válido y el cliente no debe cerrar la sesión. Ese endpoint tiene su propio límite por usuario: si no, serviría para adivinar la contraseña con un token robado.

### API3 · Exposición excesiva de datos

**v1.** Los controllers devolvían la entidad JPA `Usuario` tal cual: la respuesta del registro, del login y de `GET /api/usuarios/{id}` incluía el campo **`password`** y todas las entradas del diario.

**v2.**
- Entidades JPA y modelo de dominio separados; las respuestas son DTOs que solo tienen los campos públicos (`UserResponse`: id, nombre, email).
- `toString()` sobrescrito donde hay datos sensibles, para que no acaben en logs.
- Los errores no repiten el valor rechazado (podría ser una contraseña o una nota) y el `500` es genérico: el detalle solo va al log del servidor.
- Tests: ninguna respuesta contiene la contraseña ni su hash; el esquema OpenAPI no expone `passwordHash` ni `userId`.

### API4 · Consumo de recursos sin límite

**v1.** Listados sin paginación; a Gemini se enviaban **todas** las entradas del usuario; se creaba un `RestTemplate` nuevo en cada llamada, sin timeouts.

**v2.** Paginación con máximo de 50 por página; a la IA van solo las últimas 14 entradas; las estadísticas leen como mucho 90 días y 1000 filas; un `RestClient` reutilizable con timeouts de conexión y lectura; límites de tamaño en notas y etiquetas; **límite de peticiones** (`429` + `Retry-After`) en login, registro y consejo de IA, que es la llamada que cuesta dinero.

### API5 · Autorización a nivel de función rota

**v1.** Cualquiera podía llamar a `GET /api/usuarios` (lista de todos los usuarios, con sus contraseñas), `PUT /api/usuarios/{id}` y `DELETE /api/usuarios/{id}` sobre cualquier cuenta.

**v2.** Esas operaciones no existen. Solo hay `GET /api/users/me` y `DELETE /api/users/me`, que por construcción solo pueden actuar sobre el usuario del token: no hay ninguna ruta `/api/users/{id}`.

Borrar la cuenta elimina de verdad al usuario, sus entradas y sus etiquetas (`ON DELETE CASCADE` en la base de datos, en una sola operación): es el derecho de supresión del RGPD. Un test comprueba que no queda ninguna fila y que los datos de los demás usuarios siguen intactos.

### API8 · Configuración de seguridad incorrecta

**v1.**
- La clave de Gemini estaba escrita en `application.properties`, y la base de datos usaba `root` sin contraseña.
- La clave de Gemini viajaba en la URL (`?key=...`), donde acaba en logs y proxies.
- `@CrossOrigin(origins = "*")` en todos los controllers.
- `ddl-auto=update` (Hibernate modificaba el esquema por su cuenta) y `show-sql=true`.

**v2.**
- Secretos solo en variables de entorno; `.env.example` sin valores; `.env` ignorado por Git. La aplicación no arranca con un secreto JWT de menos de 32 bytes.
- La clave de Gemini va en la cabecera `x-goog-api-key`, y un test comprueba que no aparece ni en la URL ni en los logs.
- Sin CORS abierto: no hay ninguna configuración CORS, así que el navegador bloquea las llamadas desde otros orígenes.
- Esquema versionado con Flyway y `ddl-auto: validate`; restricciones en la BD (`UNIQUE`, `CHECK`, claves foráneas).
- Lo único público de Actuator es `/livez`, sin detalles.
- CI con permisos mínimos y acciones fijadas por hash de commit.

### API10 · Consumo inseguro de APIs de terceros

**v1.** La respuesta de Gemini se leía sin comprobaciones y cualquier error se tapaba con un `catch (Exception)` sin registrar nada.

**v2.**
- El adaptador devuelve un texto de reserva ante error HTTP, timeout, JSON inválido o respuesta bloqueada, y lo registra **sin** la clave, las notas ni el cuerpo de la respuesta.
- El prompt mantiene la regla de seguridad del original (recomendar ayuda profesional en casos graves y recordar que MindSync no sustituye a un profesional) y trata las notas como **datos, no instrucciones**, para reducir el riesgo de *prompt injection*.
- A Gemini solo se envían fecha, energía, emoción, etiquetas y notas: ni ids ni email.

## Limitaciones conocidas

Prefiero dejarlas escritas a que parezca que no las he visto:

- **El límite de peticiones es sencillo y vive en memoria.** Los contadores se pierden al reiniciar y no se comparten entre instancias: con más de una haría falta Redis o un gateway. Detrás de un proxy hay que indicar qué cabecera lleva la IP real (`CLIENT_IP_HEADER`); si no, todos los clientes comparten contador. Al ser de ventana fija permite una ráfaga de hasta el doble justo en el cambio de ventana. Y al contar por IP no frena un ataque repartido entre muchas IP contra una misma cuenta.
- **Sin refresh token ni revocación.** Un token robado vale hasta que caduca (30 min). Lo mismo pasa con el token de una cuenta borrada: sigue siendo válido, pero ya no hay datos detrás y cualquier intento de leer o escribir responde vacío o `404`.
- **Swagger UI y `/v3/api-docs` son públicos si se encienden.** Están apagados por defecto (`SWAGGER_ENABLED`); en la demo se encienden a propósito.
- **Las notas se guardan sin cifrar** en la base de datos.
- **La defensa contra *prompt injection* es parcial.** Por eso la respuesta de la IA solo se muestra, nunca se ejecuta ni se usa para tomar decisiones.
- **Fechas en UTC.** "Hoy" es el día UTC; la racha se calcula sobre 90 días como máximo.
- Al editar una entrada, la comprobación de dueño y el guardado no van en una misma transacción: si la entrada se borra justo entre ambos pasos, el guardado la volvería a crear (siempre para su dueño, nunca para otro usuario).

## Próximos pasos

- Filtros en el listado.
- Cliente Android.

## Licencia

[MIT](LICENSE).

## Autor

Carlos Cervera — [github.com/carcer21](https://github.com/carcer21)
Linkedin - https://www.linkedin.com/in/carlos-cervera-torres/

