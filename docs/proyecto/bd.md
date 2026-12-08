# Base de datos

_Generado del código el 2026-12-07 y actualizado el 2026-12-08 (P-126). Lo mantiene `dev-bd`._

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
- `PlantillaMensaje` → tabla `plantillas_mensaje` (P-126): una fila por empresa y tipo de mensaje. Columnas `id`, `empresa_id` (FK a `empresas`, NOT NULL), `tipo` (enum `TipoMensaje` como texto, 50), `activa` (boolean NOT NULL), `texto` (varchar 1000, nulo = texto por defecto), `fecha_modificacion` (se rellena en `@PrePersist`/`@PreUpdate`). Restricción única `uk_plantillas_mensaje_empresa_tipo (empresa_id, tipo)`, índice `ix_plantillas_mensaje_empresa` y `@Filter tenantFilter`. Si una empresa no tiene fila se usan los valores por defecto del enum (`PlantillaMensaje.porDefecto(tipo)`, no persistido).
- `Producto` → tabla `productos`
- `Proveedor` → tabla `PROVEEDOR`
- `Role` → tabla `roles`
- `TipoMensaje` (enum, no es tabla): canal (`TipoMensaje.Canal` SMS/WHATSAPP), activo por defecto y texto por defecto. De momento solo `SMS_PEDIDO_TERMINADO` (SMS, activo, texto actual del SMS con `{pedido}`); P-122/P-117 añadirán los de WhatsApp.
- `User` → tabla `users`
- `UserStatus`
- `configuracion/`: Estado Grupo Metal Servicio Subgrupo 
- `workshop/`: ChecklistInstance ChecklistItemInstance ChecklistTemplate ChecklistTemplateItem ChecklistTemplateSection ContactPreference EnumTranslator FinishType InputType IntakeCondition OrderStone OrderType PlatingType Priority SettingType StoneFamily StoneOrigin StoneRiskFlag StoneShape 

## Repositorios (`models/dao/`)

ActivationTokenRepository AlbaranDao ArchivoAdjuntoDao ArchivoAdjuntoRepository CitaHistorialDao CitaRepository ComentarioRepository CompraInventarioRepository ConfiguracionForm EmpresaRepository EnvioGestorRepository GastoAppRepository GastoTallerRepository GestorRepository GoogleOAuthTokenRepository IClienteDao IFacturaDao IProductoDao IncidenciaAppRepository IngresoEmpresaRepository LoteUsoRepository MetodoDao MovimientoStockRepository NotificacionRepository OrdenProduccionLoteRepository OrdenProduccionRepository PedidoDao PlantillaMensajeRepository ProveedorDao RoleRepository UserRepository EstadoDao GrupoDao MetalDao ServicioDao SubgrupoDao ChecklistInstanceDao ChecklistItemInstanceDao ChecklistTemplateDao ChecklistTemplateItemDao ChecklistTemplateSectionDao OrderStoneDao 

`PlantillaMensajeRepository`: `Optional<PlantillaMensaje> findByEmpresaIdAndTipo(Long empresaId, TipoMensaje tipo)` y `List<PlantillaMensaje> findByEmpresaId(Long empresaId)`. El `empresaId` sale de `TenantContext` o de la empresa del pedido, nunca de la petición.

## Scripts SQL (`src/main/resources/db/migration/`)

- V1000__add_readonly_to_checklist_item_instance.sql
- V1001__create_cita_historial_table.sql
- V1002__gestor_trimestral.sql
- V1003__factura_snapshot.sql
- V1004__numeracion_registros_empresa.sql
- V1005__configuracion_por_empresa.sql
- V1006__notificaciones_por_empresa.sql
- V1007__plantillas_mensaje.sql (P-126: tabla `plantillas_mensaje`, única `(empresa_id, tipo)` e índice por `empresa_id`; sin migración de datos)
- V999__update_checklist_to_spanish.sql
- add_sort_order_to_checklist_item_instance.sql
- cleanup_checklist_duplicates.sql
- translate_checklist_items_to_spanish.sql

Siguiente número libre: `V1008__` (reservado para P-126 fase 2: `V1008__cliente_no_recibir_sms.sql`). Sin Flyway: se aplican a mano en producción y hay que indicarlo en el PR.

## Tests de datos

- EmpresaVigenciaJpaTest.java
- NumeracionFacturaJpaTest.java
- NumeracionRegistroJpaTest.java
- PlantillaMensajeJpaTest.java (`models/dao/`: aislamiento por empresa de `plantillas_mensaje` y restricción única empresa+tipo)
- TenantIsolationJpaTest.java
