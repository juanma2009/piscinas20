# P-189 — Consultar Heroku en solo lectura desde GitHub Actions

_Spec del analista (Lucía), 2026-12-15. Issue: #189. Responsable: Elena (`dev-backend-seguridad`)._

## Objetivo
Que el jefe de proyecto y las rutinas puedan ver qué hay desplegado en Heroku (app `taller`): releases, si la release aplicó los scripts `V10xx` de Flyway, el estado de los dynos y unas consultas de diagnóstico de la base de datos. Todo en solo lectura, sin consultas libres y sin que salgan secretos ni datos personales.

## Alcance
**Entra**
- Workflow nuevo `.github/workflows/consultar-heroku.yml` («Consultar Heroku»), solo `workflow_dispatch`.
- Script `.github/scripts/consultar-heroku.js` (Node 20, sin dependencias, igual que `prueba-despliegue.js`) y sus pruebas `.github/scripts/consultar-heroku.test.js`.
- Lista cerrada de consultas `.github/heroku-consultas/*.sql`.
- Job nuevo en `ci.yml` que prueba el script sin red y las consultas contra un PostgreSQL de servicio.
- Documentación: guía, skill del jefe de proyecto y `bd.md`.

**No entra**
- Ninguna escritura en Heroku (variables, escalado, reinicio, despliegue, rollback, add-ons) ni en la BD.
- Variables de configuración: **ni nombres ni valores**. No se llama a `/config-vars` (con `--scope read` devolvería 403 de todos modos; aunque el token tuviera más permisos, no se consulta).
- Consultas SQL libres o pasadas como texto por un input.
- Crear los secretos (los crea Juanma) ni la credencial `claude_lectura` en Heroku Postgres.
- La app `young-tundra-97296` (solo `taller`; el nombre de la app es una constante del workflow, no un input).

## Diseño

### Platform API v3 (todas con `Accept: application/vnd.heroku+json; version=3` y `Authorization: Bearer $HEROKU_API_KEY_LECTURA`)
| Qué | Llamada | Notas |
|---|---|---|
| Releases | `GET /apps/taller/releases` con `Range: version ..; order=desc, max=10` | `version`, `status`, `description`, `created_at`, `current`, `slug.id`. Se omite `user.email` (dato personal). |
| Registro de la release | `GET /apps/taller/releases/{version}` → `output_stream_url`; después `GET <output_stream_url>` (sin cabecera de autorización, URL firmada) | Solo la última release (o la `version` del input). Si `output_stream_url` es `null` o la URL ya caducó (404/403), se indica «registro de release no disponible». |
| Builds | `GET /apps/taller/builds` con `Range: created_at ..; order=desc, max=5` | `status`, `created_at`, `source_blob.version` (commit). No se descarga el `output_stream_url` del build. |
| Despliegues | API de GitHub: `GET repos/juanma2009/piscinas20/deployments?environment=taller&per_page=5` y su último estado (con `GITHUB_TOKEN`, `deployments: read`) | La Platform API no tiene recurso «deployments»; la integración de Heroku los publica en GitHub. |
| Formación | `GET /apps/taller/formation` | `type`, `quantity`, `size`. |
| Dynos | `GET /apps/taller/dynos` | `name`, `type`, `state`, `updated_at`, `release.version`. **No** se muestra `command` (puede llevar variables). |
| Registro de la app | `POST /apps/taller/log-sessions` con `{"lines": N, "tail": false}` → `logplex_url`; después `GET <logplex_url>` | **Única llamada que no es GET** (ver Riesgos y dudas D1). No cambia la app: solo crea una sesión de lectura temporal. Si da 403 con el scope `read`, se omite y se explica. |

- Cliente HTTP: `fetch` de Node 20, sin `curl` en `run:`. Tiempo máximo por llamada 20 s, sin reintentos agresivos (1 reintento en 5xx).
- **Lista blanca de métodos en el código**: una única función `apiGet(ruta)` y una `crearSesionLog()`; cualquier otro método lanza error. Prueba unitaria que lo comprueba.
- `max=10`/`max=5` y `lineas_log` acotados (0–200, por defecto 100).

### Registro de la release (Flyway)
`MigracionesRelease` escribe líneas con el prefijo `Migraciones:` (`aplicado V… `, `no hay scripts pendientes (versión …)`, `ERROR, el despliegue se detiene…`, `el esquema está vacío…`). El script:
1. Descarga el `output_stream_url` de la release (máx. 2 MB / 30 s).
2. Publica **solo** las líneas que contienen `Migraciones:` y las de arranque/fin del proceso release (`Release command executing`, `exited with status`). El resto del registro no se publica.
3. Compara con los ficheros `src/main/resources/db/migration/V*.sql` del commit descargado y, si hay credencial de BD, con `flyway_schema_history`: «scripts del repositorio no registrados en el historial».

### Registro de la app (dynos)
Para no publicar datos personales en un repositorio **público**, de las N últimas líneas solo se publican:
- las de `heroku[...]` (cambios de estado, `Process exited`, errores `H**`/`R**`) **sin** las de `heroku[router]` (llevan IP, ruta y parámetros);
- de `app[...]`, solo el nivel (`ERROR`/`WARN`) y el nombre de la clase/excepción, no el mensaje.
- Antes de publicar cualquier línea se aplica un saneado: correos, IP, teléfonos, `token=`, `password`, `Bearer …`, URLs `postgres://…` → `[oculto]`.
- Además se publica un recuento por tipo (`H10: 2`, `R14: 1`, `ERROR: 5`, códigos de estado del router agregados 2xx/3xx/4xx/5xx).

### Consultas SQL (lista cerrada)
- Una consulta por fichero en `.github/heroku-consultas/<nombre>.sql`, nombre `^[a-z0-9-]+$`. Cabecera `-- Descripción: …` y `-- Origen: …` (p. ej. `bd.md`, consulta 1).
- Cada fichero: **una sola sentencia** que empieza por `SELECT` o `WITH`, sin `;` intermedios, sin `\` (metacomandos de psql), y que **no** contiene `insert|update|delete|merge|truncate|drop|alter|create|grant|revoke|copy|call|do|set|reset|lock|vacuum|listen|notify|pg_terminate_backend|pg_cancel_backend|pg_read_file|pg_ls_dir|lo_|dblink|set_config|nextval|setval` (comprobado en test).
- Solo devuelven **recuentos y estado** (versiones, conteos por `empresa_id`), nunca nombres, correos, teléfonos, direcciones, NIF, importes de clientes concretos ni texto libre.
- Lista inicial:
  | Nombre | Qué devuelve |
  |---|---|
  | `flyway-versiones` | últimas 30 filas de `flyway_schema_history`: `installed_rank, version, description, type, installed_on, execution_time, success` (sin `installed_by`) |
  | `flyway-fallidas` | filas con `success = false` (recuento y versión) |
  | `recuentos-tablas` | `relname, n_live_tup` de `pg_stat_user_tables` (aproximado, sin recorrer tablas) |
  | `facturas-sin-total` | `bd.md` consulta 1 (recuento por `empresa_id`) |
  | `facturas-total-descuadrado` | `bd.md` consulta 2 **reducida a recuento por `empresa_id`** (la original lista `id`, `nfactura` e importes) |
  | `lineas-sin-snapshot` | `bd.md` consulta 3 |
  | `productos-descuento-null` | `bd.md` consulta 4 |
- Input `consultas`: texto, por defecto `todas`; si no, nombres separados por comas. Se valida con `^(todas|[a-z0-9-]+(,[a-z0-9-]+){0,9})$` y cada nombre debe existir como fichero; si no, se informa y no se ejecuta ninguna.
- Ejecución con `psql` del runner (`execFile`, nunca con shell), cadena de conexión en la variable `PGURL`/`DATABASE_URL` de entorno del proceso, no en argumentos:
  - `PGOPTIONS='-c default_transaction_read_only=on -c statement_timeout=15000 -c idle_in_transaction_session_timeout=30000'`, `PGSSLMODE=require`, `PGCONNECT_TIMEOUT=10`, `PGAPPNAME=consultar-heroku`.
  - `psql -X -v ON_ERROR_STOP=1 --csv`, por cada consulta: `BEGIN TRANSACTION READ ONLY; SET LOCAL statement_timeout = '15s';` + contenido del fichero + `; ROLLBACK;`.
  - Máximo 200 filas por consulta en la salida (se avisa si se recorta).
  - Si una consulta falla (p. ej. tabla inexistente), se anota el código SQLSTATE y el mensaje **sin** la cadena de conexión y se sigue con las demás.

### Secretos y enmascarado
- Secretos: `HEROKU_API_KEY_LECTURA` (token `--scope read`) y `HEROKU_DB_LECTURA_URL` (credencial `claude_lectura`). Solo se pasan como `env:` al paso que los usa; nunca `${{ secrets.* }}` ni `${{ inputs.* }}` dentro de `run:`.
- Al inicio del script: `core.setSecret()` (equivale a `::add-mask::`) del token, de la URL de BD completa, de la contraseña y el usuario extraídos de la URL, y de cada `output_stream_url`/`logplex_url` en cuanto se reciben.
- Nunca `set -x`, nunca imprimir cabeceras ni cuerpos crudos de error de la API (solo `status` + `id` del error de Heroku).
- Prueba: el texto del resumen y del artefacto se pasa por un comprobador que falla si contiene cualquiera de los valores enmascarados.

### Salida
- **Job summary**: secciones Releases, Registro de la release (Flyway), Builds/Despliegues, Dynos, Registro de la app (filtrado), Consultas BD, y «Qué falta» si no hay secretos.
- **Artefacto** `consultar-heroku-<run_id>` (`informe.md` + `consultas/*.csv`), `retention-days: 3`.
- Recordatorio en cabecera del informe: «Repositorio público: este informe es visible para cualquiera».

### Sin secretos
- Sin `HEROKU_API_KEY_LECTURA`: se omiten las secciones de la API (se siguen mostrando los despliegues de GitHub) y el resumen dice qué secreto falta y quién lo crea (Juanma).
- Sin `HEROKU_DB_LECTURA_URL`: se omiten las consultas, con el mismo aviso.
- En ambos casos el job termina en **verde** (aviso `core.warning`, no `setFailed`). Un error de la API (401/403/5xx) también deja el job en verde con aviso: el workflow es de consulta y no debe tapar otros checks.

### Workflow
```yaml
on:
  workflow_dispatch:
    inputs:
      consultas:  { description: "Consultas SQL: 'todas', 'ninguna' o nombres separados por comas", default: "todas" }
      lineas_log: { description: "Líneas del registro de la app (0-200)", default: "100" }
      release:    { description: "Versión de la release cuyo registro se lee (vacío = la última)", default: "" }
permissions:
  contents: read
  deployments: read
concurrency: { group: consultar-heroku, cancel-in-progress: false }
```
- `if: github.repository == 'juanma2009/piscinas20'`; `timeout-minutes: 10`; `actions/checkout@v4` con `persist-credentials: false` (rama por defecto); `actions/github-script@v7` lanza el script (como `prueba-despliegue.yml`).
- Inputs leídos desde `env:` y validados en el script (`release` `^[0-9]{1,6}$` o vacío; `lineas_log` entero 0–200).
- Sin disparadores `push`, `pull_request`, `pull_request_target` ni `schedule` (los secretos no deben estar al alcance de código de ramas o forks).

## Criterios de aceptación
1. Lanzado sin ningún secreto, el job termina en verde y el resumen indica «Falta HEROKU_API_KEY_LECTURA» y «Falta HEROKU_DB_LECTURA_URL», con quién los crea.
2. El código solo hace `GET` a `api.heroku.com`, salvo `POST /apps/taller/log-sessions`; un test falla si aparece otro método o ruta (`/config-vars`, `/dynos` con DELETE, `/formation` con PATCH, etc.).
3. No se llama nunca a `/config-vars` (test que lo verifica con un `fetch` simulado).
4. Con el token, el resumen muestra las 10 últimas releases (sin correo del autor), el estado de los dynos (sin `command`) y las líneas `Migraciones:` de la release.
5. Las consultas se ejecutan en `BEGIN TRANSACTION READ ONLY` con `default_transaction_read_only=on` y `statement_timeout`; en CI, un `INSERT` puesto en una consulta de prueba falla con SQLSTATE `25006`.
6. Un input `consultas` con un nombre inexistente o caracteres fuera de `[a-z0-9-,]` no ejecuta ninguna consulta y lo explica.
7. Ningún fichero de `.github/heroku-consultas/` contiene palabras prohibidas ni más de una sentencia (test).
8. Ninguna consulta de la lista devuelve columnas con datos personales: test que comprueba las columnas del resultado contra el esquema de prueba (lista negra: `nombre`, `apellido*`, `email`, `telefono`, `movil`, `direccion`, `nif`, `dni`, `password`, `token`, `nfactura`).
9. El resumen y el artefacto no contienen el token, la URL de BD, el usuario ni la contraseña (test con valores ficticios), ni correos/IP de las líneas de registro (test de saneado).
10. El artefacto se publica con `retention-days: 3`.
11. `ci.yml` ejecuta las pruebas nuevas y queda en verde.
12. Guía `docs/guias/consultar-heroku.md`, sección «Heroku: solo lectura» del skill y `bd.md` actualizadas; documento de entrega `docs/proyecto/entregas/P-189.md` y QA (Raúl).

## Reparto
**Elena (`dev-backend-seguridad`)**, un solo PR:
- `.github/workflows/consultar-heroku.yml` (nuevo).
- `.github/scripts/consultar-heroku.js` y `.github/scripts/consultar-heroku.test.js` (nuevos).
- `.github/heroku-consultas/*.sql` (7 ficheros de la lista) y `.github/heroku-consultas/pruebas/esquema-minimo.sql` (tablas mínimas para CI: `flyway_schema_history`, `facturas`, `facturas_items`, `productos`, con 2–3 filas ficticias) + `.github/heroku-consultas/pruebas/escritura.sql` (consulta trampa con `INSERT`, solo para el test; el script de producción ignora la subcarpeta `pruebas/`).
- `.github/workflows/ci.yml`: añadir `consultar-heroku.test.js` a la línea de `node --test` y un job «Probar consultas de Heroku» con `services: postgres:16` (usuario/clave ficticios del propio job, no secretos) que carga el esquema mínimo, crea un rol `lectura` con solo `SELECT` y ejecuta todas las consultas con el script en modo local.
- `docs/guias/consultar-heroku.md` (nueva) y entrada en `docs/guias/README.md`.
- `.claude/skills/jefe-proyecto/SKILL.md`: en «Heroku: solo lectura», cómo lanzarlo (`gh api -X POST repos/juanma2009/piscinas20/actions/workflows/consultar-heroku.yml/dispatches -f ref=master -f inputs[consultas]=todas`), cómo leer el resultado (`gh run view --log` no; Job summary / artefacto) y que ya no hace falta `HEROKU_API_KEY` en la sesión. Quitar «nombres de las variables de configuración» de lo consultable por el workflow.
- `docs/proyecto/bd.md`: en «Consultas de diagnóstico», indicar que también se pueden lanzar con el workflow y el nombre de cada fichero; en la sección de Flyway, cómo comprobar versiones aplicadas con `flyway-versiones`.
- `docs/proyecto/entregas/P-189.md`.

No toca código Java, `pom.xml`, `application*.properties` ni migraciones.

## Pruebas
No hay tests JUnit: el cambio es de CI (Node + SQL). `mvn test` debe seguir en verde sin cambios.
- **Unitarias sin red** (`node --test .github/scripts/consultar-heroku.test.js`, con `fetch` y `execFile` simulados, como `prueba-despliegue.test.js`):
  - sin secretos → resumen con «qué falta», sin `setFailed`;
  - métodos/rutas permitidos (CA 2 y 3); 401/403/500 de la API → aviso y verde;
  - validación de inputs (CA 6) incluyendo `"; drop table"`, `../`, `$(...)`, nombres repetidos, más de 10;
  - filtro de la release (solo `Migraciones:`) y saneado de registro (correos, IP, `postgres://u:p@h/db`, `Bearer x`);
  - comprobador de secretos sobre el resumen y el artefacto (CA 9);
  - análisis estático de los `.sql` (CA 7).
- **Integración en CI con PostgreSQL de servicio** (job nuevo de `ci.yml`): carga `esquema-minimo.sql`, ejecuta las 7 consultas con el rol `lectura` → todas OK y columnas sin datos personales (CA 8); ejecuta `pruebas/escritura.sql` → error `25006` (CA 5); una consulta con `pg_sleep(20)` en `pruebas/` → cancelada por `statement_timeout` (`57014`).
- **Manual (QA, Raúl)**: lanzar el workflow en `master` tras la fusión sin secretos (CA 1). Cuando Juanma cree los secretos, segunda ejecución: revisar que el resumen no tiene correos/IP/secretos y que las versiones Flyway cuadran con `db/migration`.
- Un `workflow_dispatch` nuevo no se puede lanzar hasta que el fichero existe en `master`: antes de fusionar, la prueba es el job de CI (sin secretos); la ejecución real, tras fusionar.

## Riesgos y dudas
**Riesgos**
- **Repositorio público**: los registros de ejecución, el Job summary y los artefactos son visibles para cualquiera (artefactos, para cualquier usuario con sesión en GitHub). De ahí: solo recuentos/estado en SQL, registro de la app filtrado, sin `heroku[router]`, sin correo del autor de la release y retención de 3 días.
- **Inyección por inputs**: mitigada leyendo inputs por `env:`, validando con regex y ejecutando `psql` con `execFile` y ficheros de la lista (nunca texto del input).
- **Secretos en registros**: enmascarado temprano + comprobador en tests; los errores de `psql` pueden incluir host/usuario (se enmascaran porque se derivan de la URL).
- **Token con más permisos de los pedidos**: el código no los usa (lista blanca), pero el riesgo depende de que Juanma cree el token con `--scope read`.
- **Consulta pesada en producción**: `statement_timeout` 15 s y `recuentos-tablas` usa estadísticas, no `count(*)`.
- **Quien puede lanzarlo**: cualquier persona con permiso de escritura en el repositorio (incluido el token de las rutinas). Aceptable: solo lee.

**Dudas para Juanma**
- **D1 (no bloquea)**: el registro de la app exige `POST /apps/taller/log-sessions` (no modifica la app, crea una sesión de lectura temporal). ¿Se acepta como excepción a «solo GET»? Si no, se omite el registro de la app y solo queda el de la release. Propuesta: aceptarlo.
- **D2 (no bloquea)**: con el repo público, ¿vale el filtrado propuesto del registro de la app (solo `heroku[...]` sin router y niveles/clases de error de `app[...]`), o prefiere solo recuentos?
- **D3 (bloquea solo la prueba real, no el PR)**: crear los secretos `HEROKU_API_KEY_LECTURA` (`heroku authorizations:create --scope read --description "GitHub Actions consultar-heroku"`) y, si el plan de Heroku Postgres lo permite (Standard o superior; en Essential no hay credenciales adicionales), la credencial `claude_lectura` con permisos de solo lectura como `HEROKU_DB_LECTURA_URL`. Si el plan no lo permite, ¿se usa la credencial principal (con la transacción read-only como única barrera) o se deja sin consultas SQL? Propuesta: no usar la principal.
- **D4 (no bloquea)**: la consulta 2 de `bd.md` lista facturas concretas (`id`, `nfactura`, importes); en el workflow queda reducida a recuento por empresa. ¿De acuerdo?
