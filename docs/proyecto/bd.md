# Base de datos

_Generado del código el 2026-12-07 y actualizado el 2026-12-10 (P-115, P-145 paso 1a). Lo mantiene `dev-bd`._

## Entidades (`models/entity/`)

- `ActivationToken` → tabla `activation_tokens`
- `Albaran` → tabla `ALBARAN`
- `ArchivoAdjunto` → tabla `archivos_adjuntos`
- `Cita` → tabla `citas`
- `CitaHistorial` → tabla `cita_historial`
- `Cliente` → tabla `clientes`
- `Comentario`
- `CompraInventario` → tabla `compras_inventario`
- `Empresa` → tabla `EMPRESAS`
- `EnvioGestor` → tabla `envios_gestor`
- `Estados`
- `Factura` → tabla `facturas`
- `GastoApp` → tabla `gastos_app`
- `GastoTaller` → tabla `gastos_taller`
- `Gestor` → tabla `gestores`
- `GoogleDriveToken` → tabla `google_drive_tokens`
- `GoogleOAuthProperties`
- `GoogleOAuthToken` → tabla `google_oauth_token`
- `IncidenciaApp` → tabla `incidencias_app`
- `IngresoEmpresa` → tabla `ingresos_empresa`
- `ItemAlbaran` → tabla `albaranes_items`
- `ItemFactura` → tabla `facturas_items`
- `LoteUso` → tabla `lote_uso`
- `MetodoPago` → tabla `Metodo_pago`
- `MovimientoStock` → tabla `movimientos_stock`
- `Notificacion` → tabla `notificaciones`
- `OrdenProduccion` → tabla `orden_produccion`
- `OrdenProduccionLote` → tabla `orden_produccion_lote`
- `Pedido` → tabla `PEDIDO` (ver apartado "Pedido: joyero asignado (P-115)")
- `PermisoRol` → tabla `permisos_rol` (P-134 fase 2): permisos Ver/Crear/Modificar de un rol en una sección (`SeccionApp`). Sin `empresa_id` (global). Ver apartado "Permisos por sección (P-134, fase 2a)".
- `PlantillaMensaje` → tabla `plantillas_mensaje` (P-126): una fila por empresa y tipo de mensaje. Columnas `id`, `empresa_id` (FK a `empresas`, NOT NULL), `tipo` (enum `TipoMensaje` como texto, 50), `activa` (boolean NOT NULL), `texto` (varchar 1000, nulo = texto por defecto), `fecha_modificacion` (se rellena en `@PrePersist`/`@PreUpdate`). Restricción única `uk_plantillas_mensaje_empresa_tipo (empresa_id, tipo)`, índice `ix_plantillas_mensaje_empresa` y `@Filter tenantFilter`. Si una empresa no tiene fila se usan los valores por defecto del enum (`PlantillaMensaje.porDefecto(tipo)`, no persistido).
- `Producto` → tabla `productos`
- `Proveedor` → tabla `PROVEEDOR`
- `Role` → tabla `roles`
- `TipoMensaje` (enum, no es tabla): canal (`TipoMensaje.Canal` SMS/WHATSAPP), activo por defecto y texto por defecto. De momento solo `SMS_PEDIDO_TERMINADO` (SMS, activo, texto actual del SMS con `{pedido}`); P-122/P-117 añadirán los de WhatsApp.
- `User` → tabla `users`
- `UserStatus`
- `configuracion/`: Estado Grupo Metal Servicio Subgrupo 
- `workshop/`: ChecklistInstance ChecklistItemInstance ChecklistTemplate ChecklistTemplateItem ChecklistTemplateSection ContactPreference EnumTranslator FinishType InputType IntakeCondition OrderStone OrderType PlatingType Priority SettingType StoneFamily StoneOrigin StoneRiskFlag StoneShape 
- `Role` (P-134 fase 1): columnas nuevas `etiqueta` (varchar 60, nombre visible) y `sistema` (boolean NOT NULL default false); `nombre` (código `ROLE_X`) NOT NULL con única `uk_roles_nombre`; `estado` default true (también en Java). Sin `empresa_id` ni `tenantFilter` (configuración global). Ver apartado "Roles (P-134, fase 1)".

- `CorreoEnvio` → tabla `correo_envios` (P-145 1b): registro de cada intento de envío de correo. Columnas `id`, `empresa_id` (FK `fk_correo_envios_empresa` a `empresas`, **nullable**: nulo en envíos de plataforma como el alta de empresa desde superadmin), `fecha` TIMESTAMP, `tipo` VARCHAR(30) (`TipoCorreo`, `@Enumerated(STRING)`), `destinatario` VARCHAR(255) **enmascarado** (`j***@dominio.es`), `resultado` VARCHAR(20) (`ResultadoCorreo`), `error` VARCHAR(255). Índice `ix_correo_envios_empresa_fecha (empresa_id, fecha)`. `@Filter tenantFilter` (con el filtro activo no se ven los envíos de plataforma). Crear filas con `CorreoEnvio.registrar(empresa, tipo, destinatarioEnClaro, resultado, error)`: enmascara el destinatario y limpia el error (quita URLs y valores de `token`/`password`/`contraseña`/`secret`/`authorization`, recorta a 255). Nunca se guardan contraseñas, tokens ni enlaces.
- `ResultadoCorreo` (enum, no es tabla, P-145 1b): `ENVIADO`, `ERROR`, `SIN_CONFIGURAR`.

## Repositorios (`models/dao/`)

ActivationTokenRepository AlbaranDao ArchivoAdjuntoDao ArchivoAdjuntoRepository CitaHistorialDao CitaRepository ComentarioRepository CompraInventarioRepository ConfiguracionForm EmpresaRepository EnvioGestorRepository GastoAppRepository GastoTallerRepository GestorRepository GoogleOAuthTokenRepository IClienteDao IFacturaDao IProductoDao IncidenciaAppRepository IngresoEmpresaRepository LoteUsoRepository MetodoDao MovimientoStockRepository NotificacionRepository OrdenProduccionLoteRepository OrdenProduccionRepository PedidoDao PlantillaMensajeRepository ProveedorDao RoleRepository UserRepository EstadoDao GrupoDao MetalDao ServicioDao SubgrupoDao ChecklistInstanceDao ChecklistItemInstanceDao ChecklistTemplateDao ChecklistTemplateItemDao ChecklistTemplateSectionDao OrderStoneDao 

`UserRepository.findListadoByEmpresa(Long empresaId, Pageable)` (P-145): `Page<User>` con `u.empresa.id = :empresaId` explícito y `(active = true OR status = PENDIENTE_ACTIVACION)`; es la lista de usuarios del admin de empresa (incluye los pendientes de activación; los dados de baja no). `findActiveUsersByEmpresa` no cambia (otros usos).

`ActivationTokenRepository.findByUserId(Long userId)` (P-145): `Optional<ActivationToken>` del usuario. `activation_tokens.user_id` es `@OneToOne`: el reenvío/copia de enlace **reutiliza la fila** (sobrescribe `token_hash`, `expiry_date` y `used=false`) en vez de insertar otra. Sin script SQL en P-145 1a (el registro de envíos en BD, `V1017__`, va en 1b).

`PlantillaMensajeRepository`: `Optional<PlantillaMensaje> findByEmpresaIdAndTipo(Long empresaId, TipoMensaje tipo)` y `List<PlantillaMensaje> findByEmpresaId(Long empresaId)`. El `empresaId` sale de `TenantContext` o de la empresa del pedido, nunca de la petición.

`RoleRepository` (P-134): `findByNombreIgnoreCase`, `findByEstadoTrueAndNombreNotOrderByEtiquetaAsc` (asignables) y `findByNombreNotOrderBySistemaDescEtiquetaAsc` (página). `PermisoRolRepository` (P-134 fase 2): ver apartado "Permisos por sección". `UserRepository.countByRoles_Id(Long roleId)`: recuento global a propósito (solo lo ve el superadministrador; no devuelve usuarios).

`CorreoEnvioRepository` (P-145 1b): `Page<CorreoEnvio> findByEmpresaId(Long empresaId, Pageable)` (`@Query` con `c.empresa.id = :empresaId` explícito, más recientes primero: `fecha desc, id desc`), `List<CorreoEnvio> findTop50ByEmpresaIdOrderByFechaDescIdDesc(Long empresaId)` (pantalla de Configuración) y `Page<CorreoEnvio> findDePlataforma(Pageable)` (envíos sin empresa, solo superadmin/soporte). El `empresaId` sale de `TenantContext`, nunca de la petición.

## Scripts SQL (`src/main/resources/db/migration/`)

### Migraciones automáticas al desplegar (P-166, desde diciembre 2026)
Los scripts de `db/migration/` ya **no se aplican a mano**: los aplica Flyway en la **fase release de Heroku**, antes de activar cada versión nueva.

- **Cómo funciona.** El `Procfile` tiene `release: java ... -Dloader.main=com.bolsadeideas.springboot.app.migracion.MigracionesRelease -cp target/<jar> org.springframework.boot.loader.PropertiesLauncher`. Es un programa Java sin Spring (no arranca Tomcat, Hibernate, Redis, tareas programadas ni correo) que conecta con la misma base de datos que la app (`SPRING_DATASOURCE_URL` → `JDBC_DATABASE_URL` → `DATABASE_URL`, como `application-prod.properties`; `DATABASE_URL` `postgres://...` se convierte a JDBC con `sslmode=require` en `ConexionBdHeroku`) y ejecuta los scripts pendientes. Nadie maneja credenciales y nunca se escriben en el log.
- **Historial.** Tabla `flyway_schema_history` (la crea Flyway). Línea base **998**: en el primer despliegue con P-166 Flyway registra la versión 998 y ejecuta **todos** los scripts desde `V999`, que son idempotentes (los que ya se aplicaron a mano no cambian nada). `outOfOrder=true`: un script con número menor que el último aplicado (p. ej. `V1011` fusionado después de `V1020`) también se aplica.
- **Si un script falla**, Flyway deshace ese script (cada uno va en su transacción de PostgreSQL), la fase release termina con error y **Heroku no activa la versión nueva** (sigue la anterior, sin caída). El motivo sale en el log de release (Heroku → Activity → «Release log», o `heroku releases:output`). Al arreglar la causa y volver a desplegar, se reintenta.
- **Base de datos vacía** (sin tablas): no se migra nada ni se crea el historial; las tablas las crea Hibernate al arrancar y los scripts se aplican en el siguiente despliegue.
- **La app web y los tests no ejecutan Flyway** (`spring.flyway.enabled=false` en `src/main/resources/application.properties` y `src/test/resources/application.properties`; lo comprueba `FlywayDesactivadoTest`).
- **Emergencia**: la variable `MIGRACIONES_AUTO_DESACTIVADAS=true` hace que la fase release no migre nada (solo la pone Juanma en Heroku y crea una release nueva).
- **Comprobar qué versiones están aplicadas en producción** (P-189): workflow «Consultar Heroku» con `consultas` = `flyway-versiones,flyway-fallidas`. Muestra las 30 últimas filas de `flyway_schema_history` (sin `installed_by`), las versiones fallidas, las líneas `Migraciones:` del registro de la última release (o de la indicada en `release`) y la sección «Flyway: repositorio frente a producción» con los scripts de `db/migration` de `master` que no están en el historial. Guía: `docs/guias/consultar-heroku.md`.
- Versión de Flyway: la de Spring Boot 2.5.6 (7.7.3). Con PostgreSQL 16 avisa «Flyway upgrade recommended … newer than this version» pero funciona (probado en PostgreSQL 16.15).

### Cómo añadir un script a partir de ahora
1. Fichero `src/main/resources/db/migration/V<número>__<descripcion_con_guiones_bajos>.sql`, con el siguiente número libre (ver abajo). Cualquier otro nombre hace fallar el CI (`MigracionesReleaseTest`) y el despliegue.
2. **Idempotente**: `CREATE TABLE/INDEX IF NOT EXISTS`, `ADD COLUMN IF NOT EXISTS`, `DO $$ ... IF NOT EXISTS (SELECT 1 FROM pg_constraint ...)`, `UPDATE ... WHERE <aún no hecho>`, `INSERT ... WHERE NOT EXISTS` / `ON CONFLICT DO NOTHING`.
3. **Se ejecuta antes que Hibernate**: en la fase release la app nueva aún no ha arrancado, así que `ddl-auto=update` todavía no ha creado las tablas o columnas de las entidades nuevas. El script debe crear lo que necesite (con los mismos nombres y tipos que la entidad) o comprobar que existe.
4. **Sin control de transacciones**: Flyway mete cada script en una transacción. No usar `BEGIN;`/`COMMIT;`, `CREATE INDEX CONCURRENTLY` ni `VACUUM`.
5. **Si hay que parar** (datos que necesitan una decisión humana, p. ej. duplicados), `RAISE EXCEPTION` con un mensaje claro dentro de un `DO $$`: el script no cambia nada y el despliegue se detiene. Solo esos casos son «pasos manuales en producción» en el PR.
6. **No editar un script ya desplegado**: Flyway guarda su checksum y el siguiente despliegue fallaría la validación. Para corregirlo, script nuevo.
7. Probarlo dos veces seguidas en un PostgreSQL 16 temporal y anotarlo aquí.

### Scripts
Todos idempotentes (revisados uno a uno en P-166 y ejecutados dos veces sobre PostgreSQL 16).
- V999__update_checklist_to_spanish.sql (opciones y valores del checklist en español; las opciones coinciden con las que siembra `WorkshopServiceImpl`)
- V1000__add_readonly_to_checklist_item_instance.sql
- V1001__create_cita_historial_table.sql (P-166: índices con `IF NOT EXISTS`; antes fallaba al repetirlo)
- V1002__gestor_trimestral.sql
- V1003__factura_snapshot.sql
- V1004__numeracion_registros_empresa.sql (P-166: solo numera filas con `numero_empresa` NULL, a continuación del máximo de su empresa; mismo resultado en la primera ejecución y sin chocar con el índice único al repetirlo)
- V1005__configuracion_por_empresa.sql
- V1006__notificaciones_por_empresa.sql
- V1007__plantillas_mensaje.sql (P-126: tabla `plantillas_mensaje`, única `(empresa_id, tipo)` e índice por `empresa_id`; sin migración de datos)
- V1008__cliente_no_recibir_sms.sql
- V1009__presupuestos.sql
- V1013__tienda_online.sql (P-118 F1)
- V1016__pedido_empleado_usuario.sql (P-115: columna `pedido.empleado_usuario_id`, FK `fk_pedido_empleado_usuario` a `users(id)` ON DELETE SET NULL, índice `idx_pedido_empresa_empleado` y relleno de pedidos existentes; al repetirlo solo rellena pedidos sin joyero cuyo texto coincide con un único usuario)
- V1017__registro_envios_correo.sql (P-145 1b: tabla `correo_envios`, FK a `empresas` solo si no existe ya otra FK de la tabla a `empresas` e índice `(empresa_id, fecha)`; sin migración de datos)
- V1019__auditoria_eventos.sql (P-120 F1)
- V1020__invalidar_codigos_2fa.sql (S-2FA: deja a NULL `users.secret`, no toca `clientes`; la app ya no escribe esa columna, así que repetirlo no cambia nada)

Siguiente número libre: `V1021__`. Reservados: `V1010` (P-133 fase 2 / #140), `V1014`–`V1015` (P-118). Gracias a `outOfOrder` se pueden fusionar en cualquier orden.
- V1011__roles_catalogo.sql (P-134 fase 1): columnas `roles.etiqueta` y `roles.sistema`, códigos normalizados a `ROLE_<MAYÚSCULAS>` (se para si hay duplicados), crea `ROLE_TIENDA` y `ROLE_TALLER`, deja activos y `sistema = true` los cinco roles del sistema y añade `uk_roles_nombre`. No toca `user_roles`. Idempotente, en transacción; lo aplica Flyway en la fase release.
- V1012__permisos_rol.sql (P-134 fase 2): crea `permisos_rol` (la crea él mismo: corre antes que Hibernate), sustituye cualquier FK de `role_id` sin `ON DELETE CASCADE` por `fk_permisos_rol_role` (cascada), añade `uk_permisos_rol_role_seccion` y siembra los permisos iniciales de Tienda, Taller y Usuario (antiguo) **solo en los roles sin ninguna fila**. No toca `roles` ni `user_roles`. Probado dos veces en PostgreSQL 16.15 (tabla nueva, tabla previa con una fila personalizada de Taller que no se toca, y tabla creada por Hibernate con FK sin cascada y otro nombre): la segunda pasada no cambia nada (mismo md5 de `permisos_rol`, `roles` y `user_roles`).

### Scripts manuales (`src/main/resources/db/manual/`, fuera de Flyway)
- `add_sort_order_to_checklist_item_instance.sql`: columna `sort_order` y relleno desde la plantilla (histórico; Hibernate ya crea la columna).
- `cleanup_checklist_duplicates.sql`: borra instancias de checklist duplicadas y añade la única `uk_checklist_pedido_template`. Borra datos: solo a mano y tras revisar el diagnóstico que trae.
- `translate_checklist_items_to_spanish.sql` se ha eliminado (estaba vacío: «ARCHIVO ELIMINADO»).

## Tests de datos

- EmpresaVigenciaJpaTest.java
- FacturaDaoJpaTest.java (P-133)
- FacturaTotalesTest.java (P-133, unitario de la entidad)
- NumeracionFacturaJpaTest.java
- NumeracionRegistroJpaTest.java
- PlantillaMensajeJpaTest.java (`models/dao/`: aislamiento por empresa de `plantillas_mensaje` y restricción única empresa+tipo)
- TenantIsolationJpaTest.java
- UserListadoJpaTest.java (P-145, `models/dao/`: `findListadoByEmpresa` devuelve activos y pendientes de la empresa indicada, no los de otra empresa ni los dados de baja; `findActiveUsersByEmpresa` sigue sin pendientes; `findByUserId` devuelve el token del usuario o vacío)
- UserAsignablesJpaTest.java (P-115, `models/dao/`, lo escribe dev-backend con `UserRepository.findAsignablesByEmpresaId`: aislamiento por empresa, solo activos con status `ACTIVO` o nulo, y persistencia de `Pedido.empleadoUsuarioId` y del texto histórico `empleado`)
- PermisoRolSeederJpaTest.java (P-134 fase 2, `models/service/`: permisos iniciales del seeder, idempotencia, no pisa casillas, repositorio de `permisos_rol`, UNIQUE, sección desconocida leída como null y coherencia con `V1012`)
- RoleSeederJpaTest.java (P-134, `models/service/`: dos ejecuciones de `RoleSeeder` dejan cinco roles del sistema activos sin duplicar, `ROLE_ADMIN` inactivo pasa a activo sin perder su usuario, no pisa una etiqueta editada, `uk_roles_nombre` rechaza un segundo `ROLE_TIENDA`, y consultas de asignables/página)

- CorreoEnvioJpaTest.java (P-145 1b, `models/dao/`: paginación y orden por empresa sin ver otras empresas ni los envíos de plataforma, `tenantFilter` activo solo devuelve los de la empresa, `findDePlataforma`, destinatario enmascarado y error sin contraseña/token/enlace y recortado a 255)

## Pedido: joyero asignado (P-115)

Script: `V1016__pedido_empleado_usuario.sql` (idempotente, PostgreSQL, se aplica a mano en producción). `ddl-auto=update` crea la columna, pero no la FK con `ON DELETE SET NULL`, el índice ni el relleno. En los tests (H2, `create-drop`) la columna la crea Hibernate desde la entidad.

### `pedido` (`Pedido`): columnas relacionadas
| Columna | Tipo | Notas |
|---|---|---|
| empleado | VARCHAR(255) NULL | texto con el nombre visible del joyero en el momento de asignar. Los pedidos antiguos conservan su valor (p. ej. "Anselmo"). Lo muestran `pedidover.html`, listados e informes |
| empleado_usuario_id | BIGINT NULL → users(id) ON DELETE SET NULL | campo `Long empleadoUsuarioId`, **sin** relación JPA con `User` (el JSON de `RestPedidoController` solo expone el número). FK `fk_pedido_empleado_usuario` |

- Índice `idx_pedido_empresa_empleado (empresa_id, empleado_usuario_id)`: para el filtro "mis pedidos" de #121 (consulta que se añadirá en `PedidoDao`, siempre con `empresa_id`).
- Relleno en V1016: solo pedidos con `empleado_usuario_id` nulo cuyo `trim(empleado)` coincide con el nombre visible de **exactamente un** usuario de la **misma empresa** (incluidos inactivos o bloqueados). Nombre visible: `nombre || ' ' || apellido` si ambos no están en blanco; `nombre` si solo hay nombre; `username` si no hay nombre (misma regla que `CustomUserDetails.getNombreCompleto()`). Ambiguos o desconocidos se quedan a nulo y el texto `empleado` no se toca. Al final del script hay una consulta comentada para contar los pedidos que quedan sin joyero por empresa.
- `UserRepository.findAsignablesByEmpresaId(Long empresaId)` (dev-backend): usuarios con `empresa.id = :empresaId` explícito, `active = true` y `status` nulo o `ACTIVO`, con roles cargados; la exclusión de `ROLE_SUPER_ADMIN` la hace `EmpleadoPedidoService`.

## Presupuestos (P-117, fase 1)

Entidades nuevas: `Presupuesto` (tabla `presupuestos`), `ItemPresupuesto` (tabla `presupuestos_items`) y el enum `EstadoPresupuesto`. Repositorio `PresupuestoDao` (+ `PresupuestoSpecs`). Tests: `PresupuestoDaoJpaTest` y `TenantIsolationJpaTest` (incluye presupuestos). _(Las listas generales de arriba se completarán cuando se fusione el PR #131, para no generar conflictos.)_

Script de referencia: `V1009__presupuestos.sql` (`V1008` queda reservada para P-126 fase 2, PR #131; siguiente libre tras ambos: `V1010__`) (idempotente, se aplica a mano en producción; `ddl-auto=update` crea las tablas, pero no el `ON DELETE CASCADE` ni los `DEFAULT`).

### `presupuestos` (`Presupuesto`)
| Columna | Tipo | Notas |
|---|---|---|
| id | BIGSERIAL PK | |
| empresa_id | BIGINT NOT NULL → empresas(id) | multiempresa; `@PrePersist` la toma de `TenantContext` si falta |
| cliente_id | BIGINT NOT NULL → clientes(id) | |
| pedido_id | BIGINT NULL → pedido(npedido) | pedido asociado opcional (S8) |
| numero | VARCHAR(20) NOT NULL | `PR-AAAA-NNNNNN` |
| ejercicio, numero_serie | INTEGER NOT NULL | contador por empresa y año |
| fecha_emision, fecha_validez | DATE NOT NULL | `LocalDate` |
| estado | VARCHAR(20) NOT NULL | `BORRADOR`, `ENVIADO`, `ACEPTADO`, `RECHAZADO`. `CADUCADO` nunca se guarda (la entidad lo impide) |
| concepto | VARCHAR(255) | |
| observaciones, condiciones | VARCHAR(2000) | |
| iva_porcentaje | NUMERIC(5,2) NOT NULL | 21/10/4 |
| retencion_irpf | NUMERIC(5,2) NULL | solo clientes empresa; null = sin retención |
| cuota_retencion | NUMERIC(12,2) NOT NULL DEFAULT 0 | |
| base_imponible, cuota_iva, total | NUMERIC(12,2) NOT NULL | calculados y guardados por el servicio |
| creado_por | VARCHAR(100) | |
| create_at, update_at | TIMESTAMP | `@PrePersist` / `@PreUpdate` |
| fecha_envio, fecha_respuesta | TIMESTAMP NULL | envío (fases 2-3) y aceptación/rechazo |

- Clave única `uk_presupuestos_empresa_ejercicio_numero (empresa_id, ejercicio, numero_serie)`.
- Índices `ix_presupuestos_empresa_fecha`, `ix_presupuestos_empresa_cliente`, `ix_presupuestos_empresa_estado`.
- `@Filter(tenantFilter)` (el `@FilterDef` está en `Factura`).

### `presupuestos_items` (`ItemPresupuesto`)
| Columna | Tipo | Notas |
|---|---|---|
| id | BIGSERIAL PK | |
| presupuesto_id | BIGINT NOT NULL → presupuestos(id) ON DELETE CASCADE | índice `ix_presupuestos_items_presupuesto` |
| producto_id | BIGINT NOT NULL → productos(id) | solo productos del catálogo (S4) |
| orden | INTEGER NOT NULL | `@OrderBy("orden")` |
| concepto | VARCHAR(500) NOT NULL | snapshot del nombre del producto |
| cantidad | NUMERIC(12,3) NOT NULL | |
| precio_unitario | NUMERIC(12,2) NOT NULL | snapshot, sin IVA |
| descuento | NUMERIC(5,2) NOT NULL DEFAULT 0 | % |
| importe | NUMERIC(12,2) NOT NULL | calculado por el servicio |

### `PresupuestoDao` y `PresupuestoSpecs`
- `Optional<Presupuesto> findByIdAndEmpresaId(Long id, Long empresaId)`
- `Optional<Presupuesto> findDetalle(Long id, Long empresaId)`: carga cliente, empresa, pedido y líneas.
- `Integer ultimoNumero(Long empresaId, Integer ejercicio)`: 0 si no hay ninguno.
- `Page<Presupuesto> findByEmpresaIdAndClienteId(Long empresaId, Long clienteId, Pageable pageable)`
- `findAll(PresupuestoSpecs.filtrar(empresaId, clienteId, estado, desde, hasta, numero, hoy), pageable)`: el primer predicado es siempre la empresa (lanza `IllegalArgumentException` si es null). `CADUCADO` = `BORRADOR`/`ENVIADO` con validez < hoy; filtrar por `BORRADOR` o `ENVIADO` excluye los caducados. `numero` busca por texto contenido sin distinguir mayúsculas (escapa `%` y `_`). Orden del listado: `PresupuestoSpecs.ORDEN_LISTADO` (fecha de emisión desc, número desc).
- No usar `findById`/`findAll()` heredados sin empresa.

## Facturas: importes y consultas (P-133, fase 1)

Sin cambios de esquema ni de datos: no hay script SQL. `ddl-auto` no toca nada (solo cambian getters y una anotación de carga).

### Importes en `Factura`
- `getTotal()`: ahora es el getter de Lombok y devuelve la columna `facturas.total` tal como está guardada (la rellena `FacturaFiscalService.calcularImpuestos` al emitir con base + IVA − retención, pero en facturas antiguas puede estar **sin IVA** o ser null). Antes devolvía la base calculada desde las líneas. No se usa para mostrar el total a pagar.
- `getBaseImponible()`: suma de `ItemFactura.calcularImporte()` de las líneas (snapshot `precio_emitido`/`descuento_emitido` si existe; si no, precio y descuento actuales del producto). 0 si no hay líneas o `items` es null. Necesita las líneas cargadas.
- `getTotalAPagar()`: **se calcula siempre**, no se confía en `total` guardado: base imponible + cuota de IVA − retención, redondeado a 2 decimales `HALF_UP`, como `FacturaFiscalService.calcularImpuestos`.
  - Cuota: `iva_total` si no es null; si es null y hay `iva`, base × `iva` / 100 a 2 decimales `HALF_UP`; si no, 0.
  - Retención: base × `retencion_irpf` / 100 a 2 decimales `HALF_UP` (0 si es null).
  - Única excepción: factura **sin líneas** (base 0) con `total` guardado → devuelve el `total` guardado (facturas antiguas sin líneas).
  - Motivo (fallo en producción tras PR #135): la factura 68 tiene base 56,00, `iva_total` 11,76 y `total` guardado 56,00 (sin IVA); con "el total guardado gana" el listado y la pantalla mostraban 56,00 € en vez de 67,76 €. Sin cambios de datos ni de esquema: la columna `total` sigue como está.
  - P-140: el panel de inicio ya suma lo mismo que el listado: `DashboardServiceImpl` aplica `Factura.calcularTotalAPagar` por factura sobre la proyección `IFacturaDao.lineasParaTotalesDeEmpresa[EnPeriodo]` (ver abajo). La consulta de diagnóstico 2 sigue sirviendo para localizar facturas cuyo `total` guardado no cuadra (punto 2 de #140, pendiente de Juanma).
  - Reglas estáticas (P-140, una sola regla para entidad y panel): `Factura.calcularCuotaIva(base, iva, ivaTotal)`, `Factura.calcularTotalAPagar(base, total, iva, ivaTotal, retencionIrpf)` e `ItemFactura.importe(cantidad, precioEmitido, descuentoEmitido, precioProducto, descuentoProducto)`. `getTotalAPagar()` y `calcularImporte()` delegan en ellas. Nuevo getter `Factura.getCuotaIva()` (`Double`, null sin `iva` ni `iva_total`), sin columna.
- `getSubTotal()`: `@Deprecated`, igual a `getBaseImponible()` (lo usan JSON y plantillas antiguas).
- `Producto` lleva `@BatchSize(size = 50)` a nivel de clase (P-140): los proxies de producto de las líneas sin snapshot se cargan por lotes. Sin cambios de columnas.
- `items` lleva `@BatchSize(size = 50)`: al recorrer una página de facturas las líneas se cargan en lotes, no una consulta por factura (sigue haciendo falta sesión abierta: lo resuelve el servicio).

### `IFacturaDao`
Todas las consultas que quedan filtran por empresa salvo `findDetalleById` (lo usa el servicio, que comprueba la empresa después) y los heredados de `PagingAndSortingRepository` (`findById`, `findAll`, `count`), que no deben usarse sin empresa.
- `lineasParaTotalesDeEmpresa(empresaId)` y `lineasParaTotalesDeEmpresaEnPeriodo(empresaId, desde, hasta)` (P-140): proyección por constructor JPQL a `models/dto/LineaTotalFactura` (`facturaId`, `total`, `iva`, `ivaTotal`, `retencionIrpf`, `cantidad`, `precioEmitido`, `descuentoEmitido`, `precioProducto`, `descuentoProducto`) con `left join f.items i left join i.producto p`, filtro `f.empresa.id = ?1` (y `f.createAt between ?2 and ?3` en la de periodo) y `order by f.id, i.id`. Una fila por línea; las facturas sin líneas salen con una fila de campos de línea a null. No carga entidades `Factura` (no lee `pdf_emitido`). Solo la usa el panel de inicio.

Eliminados en P-140 (único uso: `DashboardServiceImpl`, sustituidos por las consultas anteriores; grep en `src/main` y `src/test` sin resultados): `totalDeEmpresa` y `totalDeEmpresaEnPeriodo` (sumaban la columna `total` guardada).

Eliminados en P-133 por no filtrar por empresa y no tener uso (comprobado con grep en `src/main` y `src/test`, incluidas plantillas): `findByvenviadoagestor`, `findByvenviadoagestorS` (los métodos del servicio con ese nombre siguen y usan `pendientesDeEmpresa`/`contabilizadasDeEmpresa`), `findFacturaByClientid`, `count()` sobrescrito con `@Query` sobre toda la tabla, `findTotalFacturas`, `findTotalFacturasEnPeriodo` y la constante `em`.

### Consultas de diagnóstico (solo lectura, PostgreSQL)
Para que Juanma las ejecute si quiere en producción (no modifican nada). Añadir `and f.empresa_id = <id>` para ver una sola empresa.

**También se pueden lanzar con el workflow «Consultar Heroku»** (P-189, guía `docs/guias/consultar-heroku.md`), en una transacción de solo lectura y con la credencial `claude_lectura` (secreto `HEROKU_DB_LECTURA_URL`). Cada una es un fichero de `.github/heroku-consultas/`: consulta 1 → `facturas-sin-total`, consulta 2 → `facturas-total-descuadrado`, consulta 3 → `lineas-sin-snapshot`, consulta 4 → `productos-descuento-null` (p. ej. input `consultas` = `facturas-sin-total,facturas-total-descuadrado`). Como el repositorio es público, la **consulta 2 del workflow solo devuelve el recuento por `empresa_id`**: para ver qué facturas son (`id`, `nfactura`, importes) hay que ejecutar la versión completa de abajo directamente en producción (Juanma). Además, el workflow trae `flyway-versiones`, `flyway-fallidas` y `recuentos-tablas` (filas aproximadas por tabla).

```sql
-- 1. Facturas sin total guardado (el listado lo calcula con getTotalAPagar)
select f.empresa_id, count(*) from facturas f where f.total is null group by f.empresa_id;

-- 2. Facturas cuyo total guardado no cuadra con base + cuota de IVA - retención (diferencia > 0,01).
--    En ellas la aplicación muestra el total calculado (getTotalAPagar) y no el guardado; p. ej. la factura 68.
with base as (
  select f.id, f.empresa_id, f.nfactura, f.total, f.iva, f.iva_total, f.retencion_irpf,
         coalesce(sum(case when i.precio_emitido is not null
                           then i.cantidad * i.precio_emitido * (1 - coalesce(i.descuento_emitido, 0) / 100.0)
                           else i.cantidad * p.precio * (1 - coalesce(p.descuento, 0) / 100.0) end), 0) as base
  from facturas f
  left join facturas_items i on i.factura_id = f.id
  left join productos p on p.id = i.producto_id
  group by f.id, f.empresa_id, f.nfactura, f.total, f.iva, f.iva_total, f.retencion_irpf
)
select id, empresa_id, nfactura, total, round(base::numeric, 2) as base, iva_total, retencion_irpf,
       round((base + coalesce(iva_total, round((base * coalesce(iva, 0) / 100.0)::numeric, 2)) - round((base * coalesce(retencion_irpf, 0) / 100.0)::numeric, 2))::numeric, 2) as calculado
from base
where total is not null and base <> 0
  and abs(total - (base + coalesce(iva_total, round((base * coalesce(iva, 0) / 100.0)::numeric, 2)) - round((base * coalesce(retencion_irpf, 0) / 100.0)::numeric, 2))) > 0.01
order by empresa_id, id;

-- 3. Líneas de factura sin snapshot (importe depende del precio actual del producto)
select f.empresa_id, count(*) from facturas_items i join facturas f on f.id = i.factura_id
where i.precio_emitido is null group by f.empresa_id;

-- 4. Productos con descuento a NULL (Producto.descuento es int: fallaría al cargarlos)
select empresa_id, count(*) from productos where descuento is null group by empresa_id;
```

## Roles (P-134, fase 1)

Tabla `roles` (`Role`), común a todos los talleres (sin `empresa_id`, decisión D2): solo se escribe desde la instancia superadmin. La asignación a usuarios (`user_roles`) sigue limitada a la propia empresa en `UserController`.

| Columna | Tipo | Notas |
|---|---|---|
| `nombre` | varchar (50 en entidades nuevas) NOT NULL, única `uk_roles_nombre` | Código técnico `ROLE_X`; no cambia al editar. |
| `etiqueta` | varchar(60) | Nombre visible. `Role.getNombreVisible()` devuelve la etiqueta o el código sin `ROLE_`. |
| `descripcion` | varchar(255) | |
| `estado` | boolean, default true | Un rol inactivo no concede su autoridad (siguiente login). |
| `sistema` | boolean NOT NULL, default false | Roles del sistema: no se eliminan ni desactivan. |

- Se elimina la relación inversa `Role.users` (cargaba en EAGER todos los usuarios de todas las empresas); no cambia la tabla. `equals`/`hashCode` por `id`.
- Constantes en `Role`: `SUPER_ADMIN`, `ADMIN`, `TIENDA`, `TALLER`, `USER`, `PREFIJO` y `ROLES_SISTEMA` (código → nombre visible por defecto).
- `RoleSeeder` (`CommandLineRunner`) hace lo mismo que `V1011` (y desde la fase 2, que `V1012`) al arrancar, salvo el renombrado de códigos; no pisa una etiqueta ya editada ni toca `user_roles`.
- Producción: `V1011` lo aplica Flyway en la fase release (P-166). Si se para por roles sin nombre o duplicados, Heroku no activa la versión y el motivo sale en el log de release: corregir a mano y volver a desplegar. Después, comprobar el login de un administrador.

## Permisos por sección (P-134, fase 2a)

Tabla `permisos_rol` (`PermisoRol`), común a todos los talleres (sin `empresa_id` ni `tenantFilter`, decisión D3b: los permisos de un rol valen igual en todas las empresas; solo los escribe el superadministrador). **Denegar por defecto**: sin fila o con `ver = false` no hay acceso.

| Columna | Tipo | Notas |
|---|---|---|
| `id` | bigserial PK | |
| `role_id` | bigint NOT NULL, FK `fk_permisos_rol_role` → `roles(id)` ON DELETE CASCADE | `@ManyToOne(LAZY)`. En H2 (`ddl-auto`) no hay cascada: borrar antes con `deleteByRole_Id`. |
| `seccion` | varchar(30) NOT NULL | Nombre de `SeccionApp` (`PANEL`, `CLIENTES`, `TRABAJOS`, `PRESUPUESTOS`, `FACTURAS`, `CITAS`, `INVENTARIO`, `CONFIGURACION`, `USUARIOS`). |
| `ver`, `crear`, `modificar` | boolean NOT NULL DEFAULT false | En secciones de casilla única `crear = modificar`; en `PANEL` ambas a false. |
| | UNIQUE `uk_permisos_rol_role_seccion (role_id, seccion)` | |

- `SeccionApp` (enum): nombre visible, icono, URL de entrada, `Casillas` (`SOLO_VER`, `VER_Y_EDITAR`, `VER_CREAR_MODIFICAR`), autoridades `SECCION_<X>_VER|_CREAR|_MODIFICAR`, `desdeCodigo(String)` y el estático `urlEntrada(autoridades)` (página tras el login).
- La sección se mapea con `SeccionAppConverter` (equivale a `@Enumerated(STRING)`): un valor que ya no exista en el enum se lee como `null` con WARN en vez de romper la carga. **Quien lea filas debe ignorar las de `seccion == null`.**
- `PermisoRolRepository`: `findByRole_IdIn(Collection<Long>)` (login; no llamarlo con colección vacía), `findByRole_Id(Long)` (pantalla 2b), `existsByRole_Id(Long)` (seeder), `deleteByRole_Id(Long)` (`@Modifying` JPQL, requiere transacción).
- Permisos iniciales (`RoleSeeder.PERMISOS_INICIALES`, iguales a `V1012`): Tienda V/C/M en Clientes, Trabajos, Presupuestos, Facturas y Citas; Taller V y M (sin C) en Trabajos; Usuario (antiguo) V en Panel y V/C/M en Clientes, Trabajos, Presupuestos y Facturas. Administrador y superadministrador sin filas. Solo se siembra un rol sin ninguna fila (no pisa cambios).
- Test: `PermisoRolSeederJpaTest` (siembra, dos ejecuciones, no pisa casillas, rol personalizado sin filas, repositorio, UNIQUE, sección desconocida, y que la lista de `V1012` coincide con la del seeder).
- Producción: `V1012` lo aplica Flyway en la fase release; no hay paso manual. Tras desplegar, comprobar el login de un administrador y de un usuario `ROLE_USER`.

## Tienda online (P-118 F1)

`V1013__tienda_online.sql` (PostgreSQL, idempotente, a mano antes de desplegar). `V1013` usado; `V1014`/`V1015` siguen reservados para F3/F4. Entidades en `models/entity/tiendaonline/`, repositorios en `models/dao/tiendaonline/`. Ningún cambio en tablas existentes. `ddl-auto=update` no crea los `ON DELETE`, los `CHECK` ni el índice parcial: el servicio no depende de ellos.

- `tienda_joyas` (`TiendaJoya`, `@Filter tenantFilter`): `empresa_id`, `referencia` (única por empresa), `nombre`, `descripcion`, `categoria` (`CategoriaJoya`: ANILLO, COLLAR, PULSERA, PENDIENTES, OTRO), `precio_base`, `admite_dos_metales`, `suplemento_dos_metales`, `medida_etiqueta`, `medida_obligatoria`, `publicada`, `orden`, `pedido_origen_id` (FK `pedido(npedido)` ON DELETE SET NULL, lo usa F2), `created_at`, `updated_at`. Índice `(empresa_id, publicada, orden)`.
- `tienda_joya_metales` (`TiendaJoyaMetal`): `joya_id` (CASCADE), `metal_id` -> `metal` (CASCADE en PostgreSQL; sin cascada en H2), `suplemento`; única `(joya_id, metal_id)`.
- `tienda_joya_medidas` (`TiendaJoyaMedida`): `joya_id` (CASCADE), `valor`, `orden`; única `(joya_id, valor)`.
- `tienda_joya_fotos` (`TiendaJoyaFoto`, `@Filter tenantFilter`): `joya_id` (CASCADE), `empresa_id`, `url`, `public_id`, `principal`, `orden`; índice único parcial `ux_tienda_joya_foto_principal` (una principal por joya).
- Repositorios: `TiendaJoyaRepository` (`findByIdAndEmpresaId`, `existsByEmpresaIdAndReferenciaIgnoreCase[AndIdNot]`, `buscar(empresaId, categoria, publicada, q, pageable)`, `findReferenciasByEmpresaIdAndPrefijo`), `TiendaJoyaFotoRepository`, `TiendaJoyaMetalRepository` (`findByMetalId`, `deleteByMetalId`). Test: `TiendaJoyaRepositoryJpaTest`.
