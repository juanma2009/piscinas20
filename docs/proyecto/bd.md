# Base de datos

_Generado del código el 2026-12-07. Lo mantiene `dev-bd`._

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
- `Pedido` → tabla `PEDIDO`
- `Producto` → tabla `productos`
- `Proveedor` → tabla `PROVEEDOR`
- `Role` → tabla `roles`
- `User` → tabla `users`
- `UserStatus`
- `configuracion/`: Estado Grupo Metal Servicio Subgrupo 
- `workshop/`: ChecklistInstance ChecklistItemInstance ChecklistTemplate ChecklistTemplateItem ChecklistTemplateSection ContactPreference EnumTranslator FinishType InputType IntakeCondition OrderStone OrderType PlatingType Priority SettingType StoneFamily StoneOrigin StoneRiskFlag StoneShape 

## Repositorios (`models/dao/`)

ActivationTokenRepository AlbaranDao ArchivoAdjuntoDao ArchivoAdjuntoRepository CitaHistorialDao CitaRepository ComentarioRepository CompraInventarioRepository ConfiguracionForm EmpresaRepository EnvioGestorRepository GastoAppRepository GastoTallerRepository GestorRepository GoogleOAuthTokenRepository IClienteDao IFacturaDao IProductoDao IncidenciaAppRepository IngresoEmpresaRepository LoteUsoRepository MetodoDao MovimientoStockRepository NotificacionRepository OrdenProduccionLoteRepository OrdenProduccionRepository PedidoDao ProveedorDao RoleRepository UserRepository EstadoDao GrupoDao MetalDao ServicioDao SubgrupoDao ChecklistInstanceDao ChecklistItemInstanceDao ChecklistTemplateDao ChecklistTemplateItemDao ChecklistTemplateSectionDao OrderStoneDao 

## Scripts SQL (`src/main/resources/db/migration/`)

- V1000__add_readonly_to_checklist_item_instance.sql
- V1001__create_cita_historial_table.sql
- V1002__gestor_trimestral.sql
- V1003__factura_snapshot.sql
- V1004__numeracion_registros_empresa.sql
- V1005__configuracion_por_empresa.sql
- V1006__notificaciones_por_empresa.sql
- V999__update_checklist_to_spanish.sql
- add_sort_order_to_checklist_item_instance.sql
- cleanup_checklist_duplicates.sql
- translate_checklist_items_to_spanish.sql

Siguiente número libre: `V1006__`. Sin Flyway: se aplican a mano en producción y hay que indicarlo en el PR.

## Tests de datos

- EmpresaVigenciaJpaTest.java
- NumeracionFacturaJpaTest.java
- NumeracionRegistroJpaTest.java
- TenantIsolationJpaTest.java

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
