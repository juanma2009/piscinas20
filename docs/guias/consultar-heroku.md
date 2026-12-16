# Consultar Heroku en solo lectura (encargo #189)

El workflow **«Consultar Heroku»** permite ver qué hay desplegado en la app `taller` de Heroku sin cambiar nada:
- las releases;
- si la última release aplicó los scripts `V10xx` de Flyway;
- builds y despliegues;
- el estado de los dynos;
- un resumen del registro de la app;
- una lista cerrada de consultas de diagnóstico sobre la base de datos.

Lo pueden lanzar el jefe de proyecto y las rutinas, sin tener `HEROKU_API_KEY` en la sesión.

> **Repositorio público.** Cualquiera puede ver el registro de la ejecución y el resumen. El artefacto lo puede ver cualquier usuario con sesión en GitHub. Por eso el informe solo lleva **estado y recuentos**: ni variables de configuración, ni datos personales, ni secretos.

> El workflow solo se puede lanzar cuando está en `master`. El PR que lo añade cambia `.github/workflows`; si `FUSION_TOKEN` no tiene permiso de workflows, Juanma lo fusiona a mano.

## Qué consulta
Ficheros: workflow `.github/workflows/consultar-heroku.yml`, lógica en `.github/scripts/consultar-heroku.js` y consultas en `.github/heroku-consultas/*.sql`.

| Sección | De dónde sale | Qué se publica |
|---|---|---|
| Releases (10 últimas) | `GET /apps/taller/releases` | Versión, estado, descripción, fecha, si es la actual y el inicio del slug. **No** se publica el correo de quien la lanzó. Las descripciones del tipo «Set X config vars» se cambian por «Cambio de variables de configuración», para no dar los nombres. |
| Registro de la release (Flyway) | `GET /apps/taller/releases/{versión}` → registro firmado | Solo las líneas `Migraciones:` (las escribe `MigracionesRelease`, P-166) y las de inicio y fin del proceso release, saneadas. Por defecto se lee la última release; con el input `release`, la indicada. |
| Builds (5 últimos) | `GET /apps/taller/builds` | Estado, fecha y commit. |
| Despliegues | API de GitHub (`deployments`, entorno `taller`) | Id, commit, fecha y último estado. Esta sección sale también sin el token de Heroku. |
| Dynos | `GET /apps/taller/formation` y `/dynos` | Tipo, cantidad y tamaño; nombre, estado, fecha y release de cada dyno. **No** se publica el comando, porque puede llevar variables. |
| Registro de la app | `POST /apps/taller/log-sessions` → registro firmado | **Solo recuentos** de las N últimas líneas: líneas `ERROR`/`WARN` de la app, códigos de Heroku (`H10`, `H12`, `R14`…), eventos de dyno (arranque, levantado, caída, reinicio, parada, salida con estado N) y clases de respuesta del router (2xx…5xx). Ningún texto del registro se publica ni se guarda. |
| Consultas de la base de datos | `psql` con la credencial de solo lectura | Resultado de las consultas de la lista (como máximo 200 filas cada una). |
| Flyway: repositorio frente a producción | `db/migration` de `master` + registro de la release + `flyway-versiones` | Scripts del repositorio que no aparecen en `flyway_schema_history`. |

Nunca consulta **variables de configuración**: ni nombres ni valores, ni llama a `/config-vars`. Tampoco escribe nada en Heroku (variables, escalado, reinicio, despliegue, rollback, add-ons) ni en la base de datos.

### Consultas SQL disponibles
Cada una está en `.github/heroku-consultas/<nombre>.sql`. Solo devuelven **recuentos y estado**: nunca nombres, correos, teléfonos, direcciones, NIF ni importes de clientes concretos.

| Nombre | Qué devuelve |
|---|---|
| `flyway-versiones` | Últimas 30 filas de `flyway_schema_history`: `installed_rank`, `version`, `description`, `type`, `installed_on`, `execution_time` y `success` (sin `installed_by`). |
| `flyway-fallidas` | Versiones con `success = false` y cuántas filas tienen. |
| `recuentos-tablas` | Filas aproximadas por tabla (`pg_stat_user_tables`, sin recorrer las tablas). |
| `facturas-sin-total` | Facturas sin total guardado, por empresa (`bd.md`, consulta 1). |
| `facturas-total-descuadrado` | Facturas cuyo total guardado no cuadra, **recuento** por empresa (`bd.md`, consulta 2 reducida). |
| `lineas-sin-snapshot` | Líneas de factura sin snapshot de precio, por empresa (`bd.md`, consulta 3). |
| `productos-descuento-null` | Productos con descuento NULL, por empresa (`bd.md`, consulta 4). |

La carpeta `pruebas/` solo se usa en el CI: no se puede pedir desde el workflow.

## Lanzarlo
Desde GitHub: **Actions** → «Consultar Heroku» → **Run workflow** (rama `master`).

Desde una sesión con `gh`:
```
gh api -X POST repos/juanma2009/piscinas20/actions/workflows/consultar-heroku.yml/dispatches \
  -f ref=master -f 'inputs[consultas]=todas' -f 'inputs[lineas_log]=100' -f 'inputs[release]='
```

| Input | Valores | Por defecto |
|---|---|---|
| `consultas` | `todas`, `ninguna` o hasta 10 nombres de la tabla separados por comas, **sin espacios** (p. ej. `flyway-versiones,flyway-fallidas`) | `todas` |
| `lineas_log` | Número entero de 0 a 200 (0 = no leer el registro de la app) | `100` |
| `release` | Número de versión de la release (p. ej. `123`) o vacío (= la última) | vacío |

Si un input no es válido, la parte afectada no se ejecuta y el resumen lo explica. Por ejemplo, si un nombre de consulta no existe o tiene caracteres que no sean `a-z`, `0-9`, `-` o `,`, no se ejecuta **ninguna** consulta.

## Leer el resultado
- **Registro del job, grupo «Informe»** (la vía para sesiones en la nube): el script escribe en el registro el mismo informe del resumen, entre las líneas `=== INFORME CONSULTAR HEROKU ===` y `=== FIN INFORME ===`. Solo lleva el informe ya comprobado (nada de CSV crudos); si el informe se retuvo por contener un secreto, entre los delimitadores solo pone `Informe retenido`. Desde una sesión:
  ```
  gh api 'repos/juanma2009/piscinas20/actions/workflows/consultar-heroku.yml/runs?per_page=1' --jq '.workflow_runs[0].id'   # id de la ejecución
  gh api repos/juanma2009/piscinas20/actions/runs/<run_id>/jobs --jq '.jobs[0].id'                                           # id del job
  gh api repos/juanma2009/piscinas20/actions/jobs/<job_id>/logs | sed -n '/=== INFORME CONSULTAR HEROKU ===/,/=== FIN INFORME ===/p' | cut -c30-
  ```
  (`cut -c30-` quita la marca de tiempo que GitHub pone al principio de cada línea.)
- **Resumen de la ejecución** (Job summary): en la página de la ejecución (GitHub → Actions → la ejecución), debajo de los jobs. La API de GitHub no lo devuelve; desde una sesión, usar el registro del job.
- **Artefacto** `consultar-heroku-<run_id>`: `informe.md` (lo mismo que el resumen) y `consultas/<nombre>.csv` (las mismas filas que se ven en el resumen). Se borra a los **3 días**. Desde una sesión:
  ```
  gh run list --workflow consultar-heroku.yml -L 1          # id de la última ejecución
  gh run download <id> -n consultar-heroku-<id> -D /tmp/consultar-heroku
  ```
- El artefacto se descarga de `blob.core.windows.net`; si el proxy de la sesión lo bloquea, usar el registro del job.

El job termina **siempre en verde**, porque es de consulta y no debe tapar otros checks. Si falta un secreto, la API da 401/403/5xx o falla una consulta, sale un aviso (warning) y la explicación en el resumen.

## Secretos (los crea Juanma)
Los dos secretos se guardan en un **Environment** de GitHub, **no como secretos del repositorio**. El job declara `environment: heroku-lectura`, y GitHub solo entrega los secretos de ese Environment a ejecuciones de las ramas permitidas. Así, aunque alguien con permiso de escritura lance desde otra rama una copia modificada del YAML, esa ejecución no recibe los secretos.

Pasos (una sola vez):
1. GitHub → **Settings** → **Environments** → **New environment**, con el nombre `heroku-lectura`.
2. En **Deployment branches and tags**, elegir **Selected branches and tags** y añadir la regla `master`. Ninguna otra rama.
3. En ese Environment, **Environment secrets** → **Add secret**: guardar `HEROKU_API_KEY_LECTURA` y `HEROKU_DB_LECTURA_URL` (tabla de abajo).
4. Si ya estaban creados como secretos del repositorio (Settings → Secrets and variables → Actions → Repository secrets), borrarlos de ahí.

Si el Environment no existe, GitHub lo crea **vacío y sin regla de ramas** en la primera ejecución. El workflow funciona sin secretos y dice qué falta, pero antes de guardar los secretos hay que añadir la regla del paso 2.

Efecto secundario: cada ejecución deja un «deployment» del entorno `heroku-lectura` en GitHub. No afecta a la fusión automática ni a «Prueba tras el despliegue», porque las dos solo miran el entorno `taller`.

| Secreto | Qué es | Cómo se crea |
|---|---|---|
| `HEROKU_API_KEY_LECTURA` | Token de Heroku de solo lectura | `heroku authorizations:create --scope read --description "GitHub Actions consultar-heroku"` y guardar el token como secreto del Environment `heroku-lectura`. |
| `HEROKU_DB_LECTURA_URL` | URL de la credencial de **solo lectura** `claude_lectura` de Heroku Postgres | Solo en planes Standard o superiores (en Essential no hay credenciales adicionales): crear la credencial, darle permisos de lectura y guardar su URL como secreto del Environment `heroku-lectura`. |

- Sin `HEROKU_API_KEY_LECTURA` se omiten las secciones de la API de Heroku y siguen saliendo los despliegues de GitHub.
- Sin `HEROKU_DB_LECTURA_URL` se omiten las consultas.
- **Nunca se usa la credencial principal** de la base de datos (`DATABASE_URL`).
- En los dos casos el resumen dice qué falta y quién lo crea.

### Configuración actual (16 dic 2026)
- **Environment** `heroku-lectura` limitado a `master`: configurado por Juanma.
- **`HEROKU_API_KEY_LECTURA`**: creado desde la web de Heroku (Account settings → Applications → Authorizations → Create authorization), con **caducidad de 30 días**. Ese token tiene **permiso total**, porque la web no deja elegir solo lectura. Cuando caduque, o antes, se sustituye por uno creado con `heroku authorizations:create --scope read …` y se revoca el de la web. Si el resumen dice que el token es inválido (401), probablemente ha caducado: **Bloqueado — necesita a Juanma**.
- **`HEROKU_DB_LECTURA_URL`**: **no se configura**. Heroku Postgres está en el plan **Essential-0**, que no permite crear la credencial `claude_lectura`. El workflow omite las consultas SQL y lo avisa. No es un fallo.
- **Recuentos de tablas y diagnóstico de facturas (#140, consultas de `docs/proyecto/bd.md`)**: mientras no haya credencial de lectura, **el jefe de proyecto se los pide a Juanma** (comentario en el issue y tarjeta en «⏳ Esperan a Juanma»). Juanma los ejecuta como hasta ahora con `heroku pg:psql -a taller` o con Dataclips (data.heroku.com) y comparte solo los recuentos, sin datos personales. Si algún día se pasa a Standard o superior, se crea `claude_lectura` siguiendo la tabla de arriba.

## Medidas de seguridad
- **Solo se lanza a mano** (`workflow_dispatch`). No hay disparadores `push`, `pull_request` ni programados. El script y las consultas se descargan de la rama por defecto, con `persist-credentials: false`.
- **Secretos en el Environment `heroku-lectura`, limitado a `master`.** Un `workflow_dispatch` usa el YAML de la rama elegida al lanzarlo, y el `ref:` del checkout solo fija el script, no el YAML. Por eso la barrera es el Environment: una ejecución desde otra rama no recibe los secretos (GitHub la rechaza al no cumplir la regla de ramas).
- **Permisos mínimos** del `GITHUB_TOKEN`: `contents: read` y `deployments: read`.
- **Inputs por `env:`**, nunca interpolados en `run:`/`script:`. El script los valida con lista blanca: `consultas` con `^(todas|ninguna|[a-z0-9-]+(,[a-z0-9-]+){0,9})$` y sin repetidos; `lineas_log` entero de 0 a 200; `release` con `^[0-9]{1,6}$` o vacío.
- **Lista blanca de llamadas**: `apiGet()` solo hace `GET` a releases, builds, formation y dynos de `taller`. `crearSesionLog()` hace el único `POST` (`/apps/taller/log-sessions`), que solo abre una sesión de lectura temporal. Cualquier otro método o ruta lanza un error antes de llamar. Cada llamada tiene un máximo de 20 s y un reintento si hay error 5xx. Los registros firmados se descargan sin autorización, con un máximo de 2 MB y 30 s.
- **Secretos enmascarados al empezar** (`core.setSecret`): el token, la URL de la base de datos, su usuario, su contraseña y su host, y también cada URL firmada en cuanto llega. Además, un **comprobador** revisa el informe y los CSV antes de publicarlos. Detecta el secreto sin distinguir mayúsculas, codificado para URL y partido por espacios o saltos de línea. Si encuentra algo (ante la duda, también), no publica el informe y deja un aviso. La ocultación previa (`***`) tampoco distingue mayúsculas e incluye la forma codificada. Los errores de la API solo muestran el código HTTP y el `id` de Heroku, nunca el cuerpo.
- **Descripciones de las releases**: solo se publican las de patrones conocidos y seguros (`Deploy <sha>`, `Rollback to vN`, `Initial release`). Las de variables («Set/Remove … config vars») salen como «Cambio de variables de configuración»; las de add-ons («Attach/Detach/Update X by …»), como «Cambio de add-ons»; las de promoción, como «Promoción desde otra app»; cualquier otra, como «Otro cambio (descripción no publicada)».
- **Flyway**: una versión con `success = f` en `flyway_schema_history` cuenta como **fallida**, no como aplicada, y el resumen la lista aparte.
- **Saneado** de las líneas de la release antes de publicarlas: correos, IP, teléfonos, `token=`, `password`, `Bearer …` y URL `postgres://…` se sustituyen por `[oculto]`.
- **SQL**:
  - `psql` se lanza con `execFile`, sin shell. La conexión va en variables `PG*` del proceso hijo, nunca en los argumentos, y el proceso hijo no recibe el token.
  - Se usan `PGOPTIONS=-c default_transaction_read_only=on -c statement_timeout=15000 -c idle_in_transaction_session_timeout=30000` y `PGSSLMODE=require`.
  - Cada consulta va dentro de `BEGIN TRANSACTION READ ONLY; SET LOCAL statement_timeout = '15s'; … ROLLBACK;`.
  - Antes de ejecutar cada fichero se repite el análisis estático: una sola sentencia `SELECT`/`WITH`, sin metacomandos y sin palabras prohibidas.
  - No se publica ninguna consulta que devuelva columnas con nombres personales (`nombre`, `email`, `telefono`, `nif`…).

## Añadir una consulta
1. Crear `.github/heroku-consultas/<nombre>.sql`. El nombre solo puede tener letras minúsculas, números y guiones.
2. Ponerle las cabeceras `-- Descripción: …` y `-- Origen: …`.
3. Escribir **una sola** sentencia `SELECT` o `WITH` que devuelva solo recuentos y estado.
4. Si usa tablas nuevas, añadirlas a `pruebas/esquema-minimo.sql` con datos ficticios.
5. Ajustar las pruebas: el test cuenta 7 consultas.

El CI (`consultar-heroku.test.js` y el job «Probar consultas de Heroku») rechaza:
- palabras como `insert`, `update`, `set`, `copy`…;
- familias de funciones peligrosas: `dblink*`, `pg_read_*`, `pg_ls_*`, `pg_stat_file`, `pg_file_*`, `lo_*`, `pg_sleep*`, `pg_advisory*`, `query_to_*`, funciones de administración y de replicación;
- `SELECT … INTO`, `FOR UPDATE/SHARE` y órdenes que no son de consulta (`execute`, `prepare`, `analyze`…);
- más de una sentencia;
- columnas con datos personales.

## Pruebas
- `node --test .github/scripts/consultar-heroku.test.js`: pruebas sin red, con `fetch` y `psql` simulados. Se ejecutan en el job «Probar fusión automática» del CI.
- `.github/scripts/consultar-heroku.pg.test.js`: pruebas contra el PostgreSQL 16 de servicio del job «Probar consultas de Heroku». Comprueban que:
  - las 7 consultas funcionan con un rol de solo `SELECT`;
  - no devuelven columnas personales;
  - un `INSERT` falla con `25006`, también con un rol que puede escribir;
  - una consulta de 20 s se cancela con `57014`;
  - el informe completo no tiene secretos ni datos personales.
- Prueba real: tras fusionar, se lanza en `master`. Primero sin secretos y después, cuando Juanma los cree, con ellos.
