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

## Repositorios (`models/dao/`)

ActivationTokenRepository AlbaranDao ArchivoAdjuntoDao ArchivoAdjuntoRepository CitaHistorialDao CitaRepository ComentarioRepository CompraInventarioRepository ConfiguracionForm EmpresaRepository EnvioGestorRepository GastoAppRepository GastoTallerRepository GestorRepository GoogleOAuthTokenRepository IClienteDao IFacturaDao IProductoDao IncidenciaAppRepository IngresoEmpresaRepository LoteUsoRepository MetodoDao MovimientoStockRepository NotificacionRepository OrdenProduccionLoteRepository OrdenProduccionRepository PedidoDao PlantillaMensajeRepository ProveedorDao RoleRepository UserRepository EstadoDao GrupoDao MetalDao ServicioDao SubgrupoDao ChecklistInstanceDao ChecklistItemInstanceDao ChecklistTemplateDao ChecklistTemplateItemDao ChecklistTemplateSectionDao OrderStoneDao 

`UserRepository.findListadoByEmpresa(Long empresaId, Pageable)` (P-145): `Page<User>` con `u.empresa.id = :empresaId` explícito y `(active = true OR status = PENDIENTE_ACTIVACION)`; es la lista de usuarios del admin de empresa (incluye los pendientes de activación; los dados de baja no). `findActiveUsersByEmpresa` no cambia (otros usos).

`ActivationTokenRepository.findByUserId(Long userId)` (P-145): `Optional<ActivationToken>` del usuario. `activation_tokens.user_id` es `@OneToOne`: el reenvío/copia de enlace **reutiliza la fila** (sobrescribe `token_hash`, `expiry_date` y `used=false`) en vez de insertar otra. Sin script SQL en P-145 1a (el registro de envíos en BD, `V1017__`, va en 1b).

`PlantillaMensajeRepository`: `Optional<PlantillaMensaje> findByEmpresaIdAndTipo(Long empresaId, TipoMensaje tipo)` y `List<PlantillaMensaje> findByEmpresaId(Long empresaId)`. El `empresaId` sale de `TenantContext` o de la empresa del pedido, nunca de la petición.

`RoleRepository` (P-134): `findByNombreIgnoreCase`, `findByEstadoTrueAndNombreNotOrderByEtiquetaAsc` (asignables) y `findByNombreNotOrderBySistemaDescEtiquetaAsc` (página). `UserRepository.countByRoles_Id(Long roleId)`: recuento global a propósito (solo lo ve el superadministrador; no devuelve usuarios).

## Scripts SQL (`src/main/resources/db/migration/`)

- V1000__add_readonly_to_checklist_item_instance.sql
- V1001__create_cita_historial_table.sql
- V1002__gestor_trimestral.sql
- V1003__factura_snapshot.sql
- V1004__numeracion_registros_empresa.sql
- V1005__configuracion_por_empresa.sql
- V1006__notificaciones_por_empresa.sql
- V1007__plantillas_mensaje.sql (P-126: tabla `plantillas_mensaje`, única `(empresa_id, tipo)` e índice por `empresa_id`; sin migración de datos)
- V1009__presupuestos.sql
- V1016__pedido_empleado_usuario.sql (P-115: columna `pedido.empleado_usuario_id`, FK `fk_pedido_empleado_usuario` a `users(id)` ON DELETE SET NULL, índice `idx_pedido_empresa_empleado` y relleno de pedidos existentes; preparado para #121)
- V999__update_checklist_to_spanish.sql
- add_sort_order_to_checklist_item_instance.sql
- cleanup_checklist_duplicates.sql
- translate_checklist_items_to_spanish.sql
- V1020__invalidar_codigos_2fa.sql (S-2FA: reforzar la verificación en dos pasos; deja a NULL `users.secret`, no toca `clientes`; idempotente, se aplica a mano en producción). `V1020` usado.

Siguiente número libre: `V1010__` (y `V1017__` tras los reservados). Reservados: `V1008__cliente_no_recibir_sms.sql` (P-126 fase 2), `V1010` (P-133 fase 2 / #140), `V1011`–`V1012` (P-134), `V1013`–`V1015` (P-118). `V1016` ya está usado (P-115). Sin Flyway: se aplican a mano en producción y hay que indicarlo en el PR.
- V1011__roles_catalogo.sql (P-134 fase 1): columnas `roles.etiqueta` y `roles.sistema`, códigos normalizados a `ROLE_<MAYÚSCULAS>` (se para si hay duplicados), crea `ROLE_TIENDA` y `ROLE_TALLER`, deja activos y `sistema = true` los cinco roles del sistema y añade `uk_roles_nombre`. No toca `user_roles`. Idempotente, en transacción; se aplica a mano **antes** de desplegar la fase 1. `V1011` usado; `V1012` sigue reservado para la fase 2 de P-134.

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
- RoleSeederJpaTest.java (P-134, `models/service/`: dos ejecuciones de `RoleSeeder` dejan cinco roles del sistema activos sin duplicar, `ROLE_ADMIN` inactivo pasa a activo sin perder su usuario, no pisa una etiqueta editada, `uk_roles_nombre` rechaza un segundo `ROLE_TIENDA`, y consultas de asignables/página)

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
  - El dashboard (`IFacturaDao.totalDeEmpresa`/`totalDeEmpresaEnPeriodo`) sigue sumando la columna `total` guardada: en facturas como la 68 no coincide con lo que se muestra. La consulta de diagnóstico 2 las localiza.
- `getSubTotal()`: `@Deprecated`, igual a `getBaseImponible()` (lo usan JSON y plantillas antiguas).
- `items` lleva `@BatchSize(size = 50)`: al recorrer una página de facturas las líneas se cargan en lotes, no una consulta por factura (sigue haciendo falta sesión abierta: lo resuelve el servicio).

### `IFacturaDao`
Todas las consultas que quedan filtran por empresa salvo `findDetalleById` (lo usa el servicio, que comprueba la empresa después) y los heredados de `PagingAndSortingRepository` (`findById`, `findAll`, `count`), que no deben usarse sin empresa.
Eliminados en P-133 por no filtrar por empresa y no tener uso (comprobado con grep en `src/main` y `src/test`, incluidas plantillas): `findByvenviadoagestor`, `findByvenviadoagestorS` (los métodos del servicio con ese nombre siguen y usan `pendientesDeEmpresa`/`contabilizadasDeEmpresa`), `findFacturaByClientid`, `count()` sobrescrito con `@Query` sobre toda la tabla, `findTotalFacturas`, `findTotalFacturasEnPeriodo` y la constante `em`.

### Consultas de diagnóstico (solo lectura, PostgreSQL)
Para que Juanma las ejecute si quiere en producción (no modifican nada; desde aquí no se ejecutan). Añadir `and f.empresa_id = <id>` para ver una sola empresa.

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
- `RoleSeeder` (`CommandLineRunner`) hace lo mismo que `V1011` al arrancar, salvo el renombrado de códigos; no pisa una etiqueta ya editada ni toca `user_roles`.
- Producción, en este orden: consultas de diagnóstico de `V1011` → `V1011` → despliegue → comprobar el login de un administrador.
