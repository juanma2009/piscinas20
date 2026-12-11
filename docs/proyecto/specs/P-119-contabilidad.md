# P-119 — Contabilidad del taller: ingresos, gastos, saldo e informe trimestral (issue #119)

> **Decisión del jefe de proyecto (2026-12-11), coordinación P-119 / P-120:** la tabla `auditoria_eventos`, la entidad y el servicio de auditoría **los crea P-120 F1** (`V1019__auditoria_eventos.sql`), que se desarrolla primero porque P-119 espera respuestas de Juanma. P-119 **no crea otra tabla**: `V1018__contabilidad.sql` queda con las tablas de contabilidad, y P-119 F1 usa el servicio de P-120. Para la trazabilidad contable, P-120 ofrece además `registrarEnTransaccion(...)` (`@Transactional(propagation = MANDATORY)`, síncrono): si no se puede auditar, no se guarda el movimiento. El resto de eventos usan el registro asíncrono, que no interrumpe la acción del usuario.

_Analista, 2026-12-11. Base: `origin/master` en `7011031`._

## Objetivo
Que cada taller apunte en un solo sitio lo que cobra y lo que paga (con su IVA), vea cuánto gana en el periodo que elija y descargue cada trimestre un Excel que la gestoría pueda usar sin retocar. Sin mezclarlo con la contabilidad de la plataforma (cuotas y servidor).

## Estado
**Esperando a Juanma.** Hay 11 preguntas al final (las 4 del issue y 7 nuevas). La fase 1 solo necesita las respuestas 1, 6, 8 y 9. Si contesta "OK propuestas", se puede empezar con las propuestas tal como están.

---

## Situación actual (verificada en el código)

| # | Dónde | Qué hay | Consecuencia para P-119 |
|---|---|---|---|
| S1 | `models/entity/GastoTaller.java`, `models/dao/GastoTallerRepository.java`, script `V1002__gestor_trimestral.sql` | Tabla `gastos_taller`: empresa, proveedor (opcional), `fecha` (`LocalDate`, por defecto hoy), concepto, `importe` `NUMERIC(12,2)`, `referenciaFactura`, observaciones y `enviadoGestor`. **No tiene IVA**, ni categoría, ni anulación, ni auditoría. | Es un gasto con el total y sin desglose de IVA. Si se migra, queda marcado como "IVA sin desglosar" (pregunta 2). |
| S2 | `controllers/InventarioController.java:150-173`, `templates/inventario/compras.html:142-153` | El alta de `GastoTaller` está en la pestaña "Gastos" de Inventario → Historial de compras (`POST /inventario/gastos/guardar`). No pide fecha, así que se guarda la de hoy. | Es la única pantalla de gastos que existe. Fase 1 **no la toca** (`InventarioController` está en un PR que no se debe pisar). Se redirige en la fase 2. |
| S3 | `controllers/BalanceController.java`, `templates/balance/ver.html:27-31` | `/balance/listarBalance` es un **marcador vacío**: solo muestra "Sección en desarrollo". No sale en el menú (`admin/shared/left_side.html` no lo enlaza). | Hoy no hay dos pantallas con cifras distintas. Basta con redirigirla al panel nuevo (pregunta 4). La spec P-134 incluye `/balance/**` en la sección `FACTURAS` (`specs/P-134-roles.md:179`), así que hay que coordinarlo. |
| S4 | `controllers/GestorController.java` (`/gestor`, solo configura el gestor), `models/service/GestorService.java:41-44`, `models/entity/EnvioGestor.java` | El envío trimestral (`enviarTrimestre`) genera un ZIP con los PDF de las facturas pendientes, las compras de lotes (`CompraInventario`) y los `GastoTaller` no enviados. Marca `enviadoGestor` y guarda `EnvioGestor`, único por `(empresa, ejercicio, trimestre)`. Lo dispara `GestorTrimestralScheduler`. | La exportación de la fase 4 se añade a **ese mismo ZIP** (Excel y CSV del trimestre). No se crea otro flujo de envío. |
| S5 | `models/entity/Factura.java:95-117`, `templates/factura/form.html:344` | Importes en `Double`: `total`, `iva` (**un solo tipo** por factura), `ivaTotal`, `retencionIrpf`, `nanticipo`. Las fechas son `String` (`dfechaFactura`, `fechaOperacion`). El estado de pago `npagadaFactura` (`PENDIENTE`/`PAGADO`/`PARCIAL`) solo se elige **al crear** la factura. Una factura emitida no se edita ni se borra (`FacturaController.java:398-410`). | **No existe la acción "registrar cobro"**: hay que crearla en la fase 2. Los importes de la factura se pasan a `BigDecimal` (2 decimales, redondeo `HALF_UP`) al crear el movimiento. Desglose de IVA de una factura: una línea con su tipo. |
| S6 | `models/entity/Pedido.java:66`, `controllers/PedidoController.java:487`, `templates/pedido/pedidoform.html:530-534` | `Pedido.cobrado` es un `Double` de texto libre ("Cobrado"), sin fecha ni método de pago. `PedidoServiceImpl.java:346-442` lo suma en estadísticas por mes. Al facturar, `pedido.facturado = true` (`FacturaController.java:383`). La factura guarda el pedido de origen en `Factura.npedido`. | No sirve como "cobro": no tiene fecha ni se sabe si es una señal o el pago completo (pregunta 7). `Factura.npedido` es lo que permite unir pedido y factura en **un solo movimiento**. |
| S7 | `models/entity/MetodoPago.java` (tabla `Metodo_pago`, por empresa), `FacturaController.java:247` (`metodos`) | La factura guarda la forma de pago como **texto** (`formapago`), no como FK. | El movimiento guarda también el método como texto (copia en el momento), igual que la factura. |
| S8 | `controllers/AdminDashboardController.java:52-55,74-87`, `models/service/DashboardServiceImpl.java:32,51,83,90,108`, `models/dao/IFacturaDao.java:20-23`, `CompraInventarioRepository.java:17-18` | "Facturación" es la suma de `Factura.total` por `createAt` (fecha de alta, no de emisión), esté cobrada o no. "Compras" es la suma de `CompraInventario.precioTotal`. "Beneficio del mes" es facturación − compras. **No cuenta los `GastoTaller`**. `getIngresosDia` devuelve en realidad las compras (nombre engañoso). | Hoy el dashboard y una contabilidad por cobros **no cuadrarían**. En la fase 3 el dashboard pasa a usar el mismo servicio que el panel (pregunta 10). |
| S9 | `models/entity/CompraInventario.java` | Compras de lotes de metal (`precioTotal` `Double`, `fechaCompra`, proveedor, `enviadoGestor`). Sin IVA. | Es el gasto más grande del taller y el issue no lo menciona (pregunta 5). |
| S10 | `models/entity/IngresoEmpresa.java` (`ingresos_empresa`), `GastoApp.java` (`gastos_app`), `templates/superadmin/ingresos.html`, `gastos.html` | Contabilidad de la plataforma (superadmin). | **No se toca ni se reutiliza.** Los nombres nuevos (`movimientos_contables`, `categorias_contables`) no se parecen a estos para no confundirlos. |
| S11 | `util/HibernateFilterAspect.java:25` | El `tenantFilter` de Hibernate solo se activa en métodos de clases **directamente** en `models.service` (no en subpaquetes) y nunca para `SUPER_ADMIN`. | Todas las consultas nuevas filtran **explícitamente** por `empresa_id` (como `GastoTallerRepository`). El `@Filter` se pone además, como segunda barrera. |
| S12 | `SecurityConfig.java:53` | Cualquier ruta no listada (y `/contabilidad/**` lo sería) queda abierta a todo usuario de empresa autenticado. `@Secured` no hace nada (no hay `@EnableGlobalMethodSecurity`, ver `specs/P-134-roles.md` C15). | Fase 1 **no toca `SecurityConfig`**. El controlador comprueba el rol ADMIN él mismo y responde 403 (ver backend). |
| S13 | Proyecto | No hay auditoría de cambios en ningún sitio (ni Envers ni `@EntityListeners`). Apache POI no está en `pom.xml`. | La auditoría se crea en la fase 1 (y la puede usar #120). POI se añade en la fase 4. |

---

## Alcance

**Entra (en 4 fases, un PR por fase):**
1. **Fase 1:** modelo de movimientos con desglose de IVA, categorías, anulación y auditoría. Alta, edición, anulación y listado paginado con filtros básicos. Solo ficheros nuevos, más la entrada del menú.
2. **Fase 2:** ingresos automáticos al registrar un cobro de pedido o factura (en la misma transacción y uno solo para pedido + factura). Migración o integración de `GastoTaller` y, si Juanma dice que sí, de las compras de lotes.
3. **Fase 3:** panel con ingresos, gastos y saldo; gráficos de evolución y de gastos por categoría; filtros por trimestre, rango, tipo y categoría. `/balance` redirige al panel y el dashboard de gestión usa las mismas cifras. Gestión de categorías propias.
4. **Fase 4:** CSV de ingresos y de gastos y Excel con las hojas «Ingresos», «Gastos» y «Resumen» (IVA repercutido y soportado). Se añaden al envío trimestral del gestor. Apache POI, coordinado con P-130 fase 2.

**No entra:** las ampliaciones opcionales del issue (gastos automáticos desde facturas de proveedor, subcategorías y centros de coste, informes PDF, coste por joya); el modelo 303/130 ni la presentación de impuestos; la contabilidad de la plataforma (`IngresoEmpresa`, `GastoApp`); convertir a cobros los importes antiguos de `Pedido.cobrado` (pregunta 7).

---

## Modelo de datos (fase 1)

Script: **`src/main/resources/db/migration/V1018__contabilidad.sql`**. `V1017` está reservado para P-145 1b, así que `V1018` es el primer número libre. Se reserva además **`V1021`** para la fase 2 (`V1019` lo usa P-120 y `V1020` el refuerzo de la verificación en dos pasos) (índice anti-duplicados y migración de `GastoTaller`). El script es PostgreSQL e idempotente (`IF NOT EXISTS`) y se aplica a mano en producción, como los anteriores. En los tests (H2, `create-drop`) las tablas las crea Hibernate a partir de las entidades.

### `categorias_contables` (entidad `CategoriaContable`)
| Columna | Tipo | Notas |
|---|---|---|
| `id` | `BIGSERIAL PK` | |
| `empresa_id` | `BIGINT NOT NULL REFERENCES empresas(id)` | Cada taller tiene las suyas. |
| `tipo` | `VARCHAR(10) NOT NULL` | `INGRESO` / `GASTO` (`@Enumerated(STRING)`, enum `TipoMovimiento`). |
| `nombre` | `VARCHAR(80) NOT NULL` | |
| `orden` | `INTEGER NOT NULL DEFAULT 0` | |
| `activa` | `BOOLEAN NOT NULL DEFAULT true` | Una categoría desactivada no se ofrece en altas nuevas, pero sigue en los movimientos antiguos. |
| `sistema` | `BOOLEAN NOT NULL DEFAULT false` | Las de partida no se pueden borrar (sí desactivar, en la fase 3). |
| | `UNIQUE (empresa_id, tipo, nombre)` como `uk_categorias_contables_empresa_tipo_nombre` | |

Índice `ix_categorias_contables_empresa_tipo (empresa_id, tipo, activa)`.

**Categorías de partida** (propuesta de la pregunta 1). El script las inserta para todas las empresas existentes (`INSERT ... SELECT ... FROM empresas WHERE NOT EXISTS`). `ContabilidadService.asegurarCategorias(empresaId)` hace lo mismo, de forma idempotente, al entrar por primera vez en la sección, así que cubre también las empresas nuevas y H2.

### `movimientos_contables` (entidad `MovimientoContable`)
| Columna | Tipo | Notas |
|---|---|---|
| `id` | `BIGSERIAL PK` | |
| `empresa_id` | `BIGINT NOT NULL REFERENCES empresas(id)` | `@Filter tenantFilter` y filtro explícito en todas las consultas. |
| `tipo` | `VARCHAR(10) NOT NULL` | `INGRESO` / `GASTO`. |
| `estado` | `VARCHAR(10) NOT NULL DEFAULT 'ACTIVO'` | `ACTIVO` / `ANULADO`. **Sin borrado físico.** |
| `origen` | `VARCHAR(20) NOT NULL DEFAULT 'MANUAL'` | `MANUAL`; en la fase 2: `COBRO`, `GASTO_TALLER`, `COMPRA_INVENTARIO`. Se crea ya en la fase 1 para no tener que migrar después. |
| `fecha_factura` | `DATE NULL` | Fecha de la factura (emitida o recibida). |
| `fecha_cobro_pago` | `DATE NOT NULL` | Fecha en que entra o sale el dinero. |
| `concepto` | `VARCHAR(255) NOT NULL` | |
| `categoria_id` | `BIGINT NOT NULL REFERENCES categorias_contables(id)` | Debe ser de la misma empresa y del mismo tipo (se valida en el servicio). |
| `cliente_id` | `BIGINT NULL REFERENCES clientes(id)` | Solo en ingresos. |
| `proveedor_id` | `BIGINT NULL REFERENCES proveedor(nproveedor)` | Solo en gastos. |
| `tercero_nombre` | `VARCHAR(150) NULL` | Cliente o proveedor que no está dado de alta (texto libre). |
| `referencia` | `VARCHAR(60) NULL` | Número de la factura del proveedor o referencia libre. |
| `factura_id` | `BIGINT NULL REFERENCES facturas(id)` | Se rellena en la fase 2; en la fase 1 solo se puede elegir a mano una factura de la empresa. |
| `pedido_id` | `BIGINT NULL REFERENCES pedido(npedido)` | Igual que `factura_id`. |
| `metodo_pago` | `VARCHAR(60) NULL` | Copia del nombre de `MetodoPago` (S7). |
| `base_imponible` | `NUMERIC(12,2) NOT NULL` | Suma de las bases de las líneas de IVA. |
| `cuota_iva` | `NUMERIC(12,2) NOT NULL DEFAULT 0` | Suma de las cuotas de las líneas. |
| `cuota_retencion` | `NUMERIC(12,2) NOT NULL DEFAULT 0` | IRPF retenido (lo traen algunas facturas, `Factura.retencionIrpf`). |
| `importe_total` | `NUMERIC(12,2) NOT NULL` | **= base + cuota IVA − retención** (`CHECK`). |
| `iva_pendiente` | `BOOLEAN NOT NULL DEFAULT false` | Total conocido pero IVA sin desglosar (gastos migrados o compras de lotes). Se avisa en el listado y en el Resumen. |
| `enviado_gestor` | `BOOLEAN NOT NULL DEFAULT false` | Para la fase 4 (mismo criterio que `GastoTaller`/`CompraInventario`). |
| `observaciones` | `VARCHAR(2000) NULL` | |
| `motivo_anulacion` | `VARCHAR(255) NULL` | Obligatorio al anular. |
| `creado_por_id`, `modificado_por_id`, `anulado_por_id` | `BIGINT NULL REFERENCES users(id) ON DELETE SET NULL` | |
| `creado_en`, `modificado_en`, `anulado_en` | `TIMESTAMP` | `creado_en NOT NULL`. |
| `version` | `BIGINT NOT NULL DEFAULT 0` | `@Version`: si dos personas editan a la vez, la segunda recibe un aviso en lugar de pisar los cambios. |

Restricciones: `CHECK (importe_total > 0)`, `CHECK (importe_total = base_imponible + cuota_iva - cuota_retencion)`, `CHECK (tipo IN ('INGRESO','GASTO'))`, `CHECK (estado IN ('ACTIVO','ANULADO'))`.

Índices (los campos de filtro, criterio del issue):
- `ix_mov_cont_empresa_fcobro (empresa_id, fecha_cobro_pago)`
- `ix_mov_cont_empresa_ffactura (empresa_id, fecha_factura)`
- `ix_mov_cont_empresa_tipo_fcobro (empresa_id, tipo, fecha_cobro_pago)`
- `ix_mov_cont_empresa_categoria (empresa_id, categoria_id)`
- `ix_mov_cont_empresa_pedido (empresa_id, pedido_id)` y `ix_mov_cont_empresa_factura (empresa_id, factura_id)` (los usará la fase 2)

### `movimientos_contables_iva` (entidad `LineaIvaMovimiento`, `@OneToMany` con `orphanRemoval`)
| Columna | Tipo | Notas |
|---|---|---|
| `id` | `BIGSERIAL PK` | |
| `movimiento_id` | `BIGINT NOT NULL REFERENCES movimientos_contables(id) ON DELETE CASCADE` | |
| `tipo_iva` | `VARCHAR(15) NOT NULL` | Enum `TipoIva`: `GENERAL_21`, `REDUCIDO_10`, `SUPERREDUCIDO_4`, `CERO`, `EXENTO` (cada valor lleva su porcentaje). |
| `porcentaje` | `NUMERIC(5,2) NOT NULL` | Copia del porcentaje en la fecha del movimiento (por si un tipo cambia por ley). |
| `base` | `NUMERIC(12,2) NOT NULL` | `> 0`. |
| `cuota` | `NUMERIC(12,2) NOT NULL` | `= base × porcentaje / 100`, redondeado `HALF_UP` a 2 decimales. Se admite ±0,02 € por línea para cuadrar con la factura en papel del proveedor. `EXENTO` y `CERO` exigen cuota 0. |
| | `UNIQUE (movimiento_id, tipo_iva)` | Un tipo, una línea. |

Índice `ix_mov_cont_iva_movimiento (movimiento_id)`.

Un movimiento tiene **al menos una línea**, salvo si `iva_pendiente = true` (entonces no tiene ninguna y la base es igual al total).

### `auditoria_eventos` (entidad `AuditoriaEvento`, genérica, pensada para #120)
| Columna | Tipo | Notas |
|---|---|---|
| `id` | `BIGSERIAL PK` | |
| `empresa_id` | `BIGINT NULL REFERENCES empresas(id)` | `NULL` solo para eventos del superadministrador (#120). |
| `usuario_id` | `BIGINT NULL REFERENCES users(id) ON DELETE SET NULL` | |
| `usuario_nombre` | `VARCHAR(150) NOT NULL` | Copia del nombre visible (`CustomUserDetails.getNombreCompleto()`), para que se siga leyendo aunque se borre el usuario. |
| `fecha` | `TIMESTAMP NOT NULL` | |
| `accion` | `VARCHAR(30) NOT NULL` | P-119 usa `ALTA`, `MODIFICACION`, `ANULACION`; #120 añadirá `LOGIN`, `ACCESO`, etc. |
| `entidad` | `VARCHAR(60) NULL` | `MovimientoContable` (y en el futuro, otras). |
| `entidad_id` | `BIGINT NULL` | |
| `detalle` | `TEXT NULL` | JSON con los cambios: `[{"campo":"importeTotal","antes":"121.00","despues":"145.20"}, ...]`; en `ANULACION`, `{"motivo": "..."}`. Lo escribe Jackson (ya está en el proyecto). |
| `ip`, `ruta` | `VARCHAR(45)`, `VARCHAR(255)`, ambas `NULL` | No las usa P-119; se crean para #120 y así no hace falta otra migración. |

Índices `ix_auditoria_empresa_fecha (empresa_id, fecha)` y `ix_auditoria_entidad (empresa_id, entidad, entidad_id)`.

**Encaje con #120.** #119 va antes que #120 en el orden de Juanma, así que esta tabla y el servicio `AuditoriaService` nacen aquí con una interfaz neutra: `registrar(accion, entidad, entidadId, detalle)`, que toma la empresa y el usuario del contexto de seguridad. #120 solo tiene que añadir quien escriba los eventos de acceso y navegación (interceptor o filtro) y la pantalla para consultarlos. Si el analista de #120 decide otra estructura, el único que escribe es `AuditoriaService`, así que adaptarlo es un cambio localizado. Los eventos se guardan **en la misma transacción** que el cambio: si no se puede auditar, no se guarda el movimiento.

---

## Supuestos por defecto (válidos si Juanma contesta "OK propuestas")
- Importes siempre positivos. El tipo (ingreso o gasto) da el signo en el saldo.
- **Fecha del periodo**: se usa la de la factura si la hay y, si no, la de cobro o pago (pregunta 6). La aplica un único método, `ContabilidadService.fechaPeriodo(m)`, y el filtro de rango usa `COALESCE(fecha_factura, fecha_cobro_pago)`. Panel, listado y exportación comparten así el mismo criterio.
- Solo cuentan los movimientos `ACTIVO`. Los anulados se ven en el listado con un filtro "incluir anulados", tachados.
- Un movimiento anulado no se puede editar ni "desanular": se da de alta otro.

---

# FASE 1 — Movimientos, IVA y auditoría (PR 1, script `V1018`)

### Restricción de ficheros
Para no chocar con los PR abiertos, la fase 1 **no modifica**: `SecurityConfig`, `UserController`, `templates/user/*`, `templates/factura/*`, `templates/presupuesto/*`, `configuracion.html`, `admin_layout.html`, `InventarioController`, `IProductoDao`, `PedidoController`, `FacturaController` (PR #151), `.properties` ni `pom.xml`. Solo crea ficheros nuevos, añade una entrada en `templates/admin/shared/left_side.html` (ningún PR abierto lo toca) y actualiza la documentación. Ojo con `docs/proyecto/bd.md`, `backend.md` y `frontend.md`, que también los modifica el PR #147: añadir solo líneas nuevas al final de cada lista y rebasar si #147 se fusiona antes.

## Criterios de aceptación (fase 1)
1. En el menú lateral aparece **"Contabilidad"** (icono `fa-calculator`) para usuarios con rol ADMIN, con dos entradas: "Movimientos" (`/contabilidad/movimientos`) y "Nuevo movimiento".
2. Un usuario sin ROLE_ADMIN que abre cualquier URL `/contabilidad/**` recibe **403** y no ve la entrada del menú.
3. El alta pide: tipo, fecha de cobro/pago (obligatoria), fecha de factura (opcional), concepto (obligatorio, máx. 255), categoría (obligatoria, solo las activas del tipo elegido y de su empresa), cliente (ingresos) o proveedor (gastos) de su empresa, o un nombre libre, referencia, pedido o factura de su empresa (opcionales), método de pago (lista de `MetodoPago` de la empresa) y observaciones.
4. Desglose de IVA: una o varias líneas (21 %, 10 %, 4 %, 0 %, exento) con base y cuota. La cuota se calcula sola al escribir la base y se puede corregir ±0,02 €. Se puede indicar la retención IRPF. El total se muestra en vivo y **siempre es base + cuotas − retención**.
5. El servidor **recalcula y valida** todo lo anterior aunque llegue manipulado: fechas válidas, importes `> 0` con 2 decimales como máximo, cuota dentro de la tolerancia, `EXENTO`/`CERO` con cuota 0, categoría del mismo tipo y empresa, cliente, proveedor, pedido o factura de la empresa y tipo de IVA no repetido. Si algo falla, vuelve al formulario con el mensaje junto al campo, nunca un 500.
6. Todos los importes se guardan como `BigDecimal` con escala 2. Ninguna clase nueva usa `double`/`Double` para dinero.
7. Editar un movimiento activo guarda los cambios y registra un evento `MODIFICACION` con solo los campos que cambian (antes y después). Si no cambia nada, no se registra ningún evento.
8. Anular pide un motivo obligatorio y pone `estado = ANULADO`, con quién y cuándo. La fila **no se borra**. Se registra `ANULACION` con el motivo. Un anulado no se puede editar ni anular otra vez (mensaje claro).
9. Cada alta registra `ALTA` con usuario, fecha y un resumen (tipo, total, categoría). El alta, la edición y la anulación guardan el movimiento, sus líneas de IVA y el evento **en una sola transacción**: si falla la auditoría, el movimiento no se guarda.
10. La ficha del movimiento muestra su **historial**: fecha, usuario, acción y cambios.
11. Listado **paginado** (20 por página, `paginator-nav.html`), ordenado por fecha descendente, con filtros por tipo, categoría, rango de fechas, trimestre (año + T1–T4) y "incluir anulados". Debajo, los totales de la búsqueda: ingresos, gastos y saldo (solo activos).
12. **Aislamiento**: un usuario de la empresa B no ve, edita ni anula movimientos ni categorías de la empresa A, ni puede asociar clientes, proveedores, pedidos o facturas de A (por id directo, respuesta "no encontrado"). Los totales del listado solo suman la empresa propia.
13. Edición concurrente: si alguien guardó antes, se muestra "Otro usuario ha modificado este movimiento; recarga la página" (por `@Version`) y no se pierden datos.
14. Cada empresa tiene las categorías de partida (pregunta 1) sin duplicados, tanto en producción (script) como en una empresa nueva (`asegurarCategorias`).
15. `GastoTaller`, `/inventario/compras`, `/balance`, el dashboard y el envío al gestor **no cambian** en esta fase.
16. Tests de la sección "Pruebas" y CI en verde.

## Reparto (fase 1)

### dev-bd
1. Nuevo `src/main/resources/db/migration/V1018__contabilidad.sql` con las cuatro tablas, sus `CHECK`, índices, claves únicas con nombre y la carga idempotente de categorías de partida para las empresas existentes. Al final, una consulta comentada para comprobarlo (número de categorías por empresa).
2. Entidades nuevas en `models/entity/`: `MovimientoContable`, `LineaIvaMovimiento`, `CategoriaContable`, `AuditoriaEvento` y los enums `TipoMovimiento`, `EstadoMovimiento`, `OrigenMovimiento` y `TipoIva` (este con el porcentaje como `BigDecimal`). `@Filter(name = "tenantFilter", ...)` en `MovimientoContable`, `CategoriaContable` y `AuditoriaEvento`. Las columnas `NUMERIC` se mapean con `@Column(precision = 12, scale = 2)`.
3. Repositorios nuevos en `models/dao/`: `MovimientoContableRepository` (`JpaRepository` + `JpaSpecificationExecutor`, `findByIdAndEmpresaId`, sumas por tipo con `COALESCE`, siempre con `empresa_id`), `MovimientoContableSpecs` (patrón de `PresupuestoSpecs`: empresa obligatoria, tipo, categoría, rango sobre `COALESCE(fecha_factura, fecha_cobro_pago)`, estado), `CategoriaContableRepository` (`findByEmpresaIdAndTipoAndActivaTrueOrderByOrdenAsc`, `findByIdAndEmpresaId`) y `AuditoriaEventoRepository` (`findByEmpresaIdAndEntidadAndEntidadIdOrderByFechaDesc`).
4. Actualizar `docs/proyecto/bd.md`: tablas nuevas, `V1018` usado y `V1021` reservado para P-119 fase 2. El siguiente libre pasa a ser `V1022`.

### dev-backend
1. Nuevo `models/service/AuditoriaService.java` (directamente en `models/service`, para que le aplique `HibernateFilterAspect`): `registrar(AccionAuditoria, String entidad, Long id, Object detalle)` con `@Transactional(propagation = MANDATORY)`, para que siempre vaya dentro de la transacción del cambio. Obtiene la empresa de `TenantContext` y el usuario del `SecurityContext` (`CustomUserDetails`), con el mismo patrón que `PresupuestoService.usuarioActual()` (línea 467). Incluye `diferencias(antes, despues)`, que devuelve la lista de campos cambiados.
2. Nuevo `models/service/ContabilidadCalculoService.java` (sin estado, fácil de probar): cuota por línea, totales, tolerancia y redondeo `HALF_UP`. Es la única fuente de los cálculos.
3. Nuevo `models/service/ContabilidadService.java`: `buscar(filtro, pageable)`, `totales(filtro)`, `obtener(id)` (lanza "no existe" si es de otra empresa), `crear(form)`, `actualizar(id, form)`, `anular(id, motivo)`, `historial(id)`, `asegurarCategorias(empresaId)`, `categorias(tipo)` y `fechaPeriodo(m)`. Todas las escrituras son `@Transactional`. Valida que categoría, cliente (`IClienteDao.findByIdAndEmpresaId`), proveedor (`ProveedorDao.findByNproveedorAndEmpresaId`), pedido y factura sean de la empresa, usando métodos que ya existen o métodos nuevos en los DAO que **no** estén en la lista de prohibidos. Lanza `ContabilidadValidacionException` (nueva) con campo y mensaje.
4. DTOs nuevos `MovimientoForm`, `LineaIvaForm` y `FiltroMovimientos` (en `models/service/` o `models/dto/`), con Bean Validation (`@NotNull`, `@Size`, `@DecimalMin("0.01")`, `@Digits(integer = 10, fraction = 2)`).
5. Nuevo `controllers/ContabilidadController.java` (`@RequestMapping("/contabilidad")`):
   - `GET /movimientos` (listado + filtros + totales), `GET /movimientos/nuevo?tipo=`, `GET /movimientos/{id}` (ficha + historial), `GET /movimientos/{id}/editar`, `POST /movimientos` (alta), `POST /movimientos/{id}` (edición), `POST /movimientos/{id}/anular` (motivo) y `GET /api/categorias?tipo=` (JSON para el select).
   - **Control de acceso sin tocar `SecurityConfig`**: un `@ModelAttribute` o una comprobación al inicio de cada método con `request.isUserInRole("ADMIN")`. Si no es ADMIN, `AccessDeniedException` → 403, que Spring Security ya traduce. Cuando se fusione P-134 fase 2 (`SeccionApp`), esto se sustituye por la sección `CONTABILIDAD` (ver "Relación con #134").
   - Errores de validación → vuelve al formulario con `BindingResult`. `ObjectOptimisticLockingFailureException` → mensaje del criterio 13. "No existe" → redirección al listado con flash `error`. Se registran con logger (no hay `catch` vacíos, regla de P-116).
6. Actualizar `docs/proyecto/backend.md` con el servicio, las rutas y la regla de acceso.

### dev-frontend
1. Nuevas plantillas `templates/contabilidad/listar.html`, `form.html` y `ver.html` (`layout:decorate="admin/admin_layout"`, igual que `presupuesto/*`, sin modificar ese layout). Bootstrap 4, Font Awesome 5 y la navegación AJAX actual.
   - `listar.html`: tarjeta de filtros (tipo, categoría, desde/hasta con `type="date"`, año + trimestre e "incluir anulados"); tabla con fecha, tipo (insignia verde o roja), concepto, categoría, tercero, base, IVA, total y estado (insignia "Anulado" y fila tachada; aviso "IVA sin desglosar" si `ivaPendiente`); totales de la búsqueda y paginador (`paginator-nav.html`). Importes con `#numbers.formatDecimal(x,1,'POINT',2,'COMMA')` y " €".
   - `form.html`: campos del criterio 3. Al cambiar el tipo se recargan las categorías por AJAX y se muestra cliente o proveedor. Tabla de líneas de IVA con "Añadir línea" y "Quitar": la cuota se calcula en JS al cambiar base o tipo y el total se actualiza en vivo. Validación en el navegador con `required`, `min="0.01"`, `step="0.01"` y la comprobación de que no se repita el tipo de IVA, pero los mensajes del servidor (`th:errors`) mandan.
   - `ver.html`: datos, desglose, botones "Editar" y "Anular" (modal con motivo obligatorio), ocultos si está anulado, e "Historial" con una tabla de eventos (fecha, usuario, acción y lista de cambios).
2. `templates/admin/shared/left_side.html`: nuevo grupo "Contabilidad" (`fa-calculator`) con `sec:authorize="hasRole('ADMIN')"`, colocado tras "Inventario" y antes de "Configuración", con las entradas "Movimientos" y "Nuevo movimiento".
3. Actualizar `docs/proyecto/frontend.md` (carpeta `contabilidad/` y la sección de la pantalla).

## Pruebas (fase 1; JUnit 5, H2 en memoria, `src/test/resources/application.properties`)
1. **Nuevo `models/service/ContabilidadCalculoServiceTest`** (unitario): 100,00 al 21 % → 21,00; 33,33 al 21 % → 7,00 (`HALF_UP`); varias líneas (21 % + 10 % + exento) suman bien; total = base + cuotas − retención; cuota fuera de ±0,02 → error; exento con cuota ≠ 0 → error; importe ≤ 0 o con 3 decimales → error.
2. **Nuevo `models/service/ContabilidadServiceJpaTest`** (`@DataJpaTest` + `@Import` de los servicios, patrón de `PresupuestoServiceJpaTest`):
   - El alta guarda el movimiento, sus líneas y un evento `ALTA`.
   - La edición del total crea `MODIFICACION` con `importeTotal` antes y después. Guardar sin cambios no crea ningún evento.
   - La anulación deja la fila con `ANULADO`, el motivo y el usuario, y crea `ANULACION`. Editar o anular un anulado lanza excepción.
   - Transacción única: con `@SpyBean`/`@MockBean` de `AuditoriaEventoRepository` que lanza una excepción en `save`, no queda ningún movimiento guardado.
   - `asegurarCategorias` dos veces no duplica categorías.
   - Los totales del filtro excluyen los anulados.
3. **Nuevo `models/dao/MovimientoContableJpaTest`** (aislamiento, patrón de `TenantIsolationJpaTest`): con dos empresas, `findByIdAndEmpresaId`, `findAll(spec)` y las sumas de B no devuelven nada de A; la categoría de A no se puede usar en B; paginación (25 movimientos → 2 páginas); filtro por trimestre y por `COALESCE` de fechas (un movimiento con factura en marzo y pago en abril cae en T1).
4. **Nuevo `controllers/ContabilidadControllerTest`** (MockMvc *standalone*, patrón de `PresupuestoControllerBindingTest`): alta válida → redirección a la ficha; concepto vacío → formulario con error en `concepto`, sin 500; id de otra empresa → redirección con `error`; conflicto de versión → mensaje del criterio 13.
5. **Nuevo `controllers/ContabilidadAccessTest`** (patrón de `PresupuestoAccessTest`): usuario con ROLE_USER → 403 en GET y POST; ROLE_ADMIN → 200.
6. **Nuevo `controllers/ContabilidadTemplatesTest`** (patrón de `PresupuestoTemplatesTest`): se renderizan `listar`, `form` y `ver` con datos de ejemplo (anulado tachado, aviso de IVA pendiente, historial).

---

# FASE 2 — Cobros automáticos y gastos existentes (PR 2, script `V1019`) — resumen

**Espera a que se fusione el PR #151** (toca `FacturaController` y `templates/factura/`). Además, no debe coincidir con ningún PR abierto sobre `PedidoController`/`pedidoform.html` ni `InventarioController`.

- **Botón "Registrar cobro"** en la ficha de factura y en la de pedido (modal con importe, fecha, método y nota). Crea un movimiento `INGRESO`, `origen = COBRO`, con `pedido_id` y/o `factura_id`, **en la misma transacción** que el cambio de estado de la factura (`npagadaFactura` pasa a `PARCIAL`/`PAGADO` según lo cobrado). Lo hace un nuevo `CobroService` en `models/service/`, usado desde los dos controladores.
- **Uno solo para pedido + factura:** al cobrar una factura con `npedido`, se cuentan los cobros ya registrados del pedido (señales). Solo se permite cobrar lo que falta y el nuevo cobro lleva los dos ids. Al crear una factura desde un pedido, los cobros del pedido sin factura se **enlazan** a ella (no se duplican). Si la factura se crea ya como "Pagado", se registra el cobro de lo pendiente en la misma transacción que la factura. `V1019` añade un índice para impedir el duplicado según lo que conteste Juanma en la pregunta 3 (por ejemplo, un `UNIQUE (empresa_id, factura_id) WHERE origen='COBRO' AND estado='ACTIVO'` si no hay cobros parciales).
- Desglose de IVA del cobro: el de la factura (un tipo, `Factura.iva`), proporcional si el cobro es parcial. Un cobro de pedido sin factura usa el IVA general (21 %) incluido en el importe.
- Anular un cobro vuelve a calcular el estado de pago de la factura.
- `Pedido.cobrado` pasa a calcularse como la suma de los cobros activos y se muestra en solo lectura (pregunta 7).
- **`GastoTaller`** (pregunta 2): `V1019` los copia a `movimientos_contables` (`GASTO`, `origen = GASTO_TALLER`, categoría "Otros gastos", `iva_pendiente = true`, mismo `enviado_gestor` y columna `gasto_taller_id` para no copiarlos dos veces). La pestaña Gastos de `inventario/compras.html` enlaza al alta de Contabilidad y `GestorService` deja de leer `GastoTaller` para leer los movimientos (no se envía nada dos veces). La tabla antigua no se borra.
- **Compras de lotes** (pregunta 5): al guardar una `CompraInventario` se crea el gasto (categoría "Materiales y metales", `iva_pendiente = true`) en la misma transacción.
- Tests: pedido + factura del mismo cobro → **un** movimiento (lo pide el issue); señal + resto → dos movimientos que suman el total; fallo al guardar el movimiento → la factura no cambia de estado (rollback); migración sin duplicados; aislamiento.

# FASE 3 — Panel (PR 3) — resumen
- `GET /contabilidad` → panel: tarjetas de ingresos, gastos y saldo neto del periodo; gráfico de evolución mensual (barras de ingresos y gastos y línea de saldo); y gráfico circular de gastos por categoría (Chart.js, que no está en el layout: se carga en la propia plantilla del panel igual que hace `admin/dashboard_gestion.html`). Filtros por trimestre, rango, tipo y categoría. Todas las cifras salen de `ContabilidadService.totales(...)`.
- `BalanceController`: `/balance/listarBalance` redirige a `/contabilidad` y se borra `templates/balance/ver.html` (pregunta 4).
- Dashboard de gestión (pregunta 10): `DashboardServiceImpl` obtiene "Gastos del mes" y "Saldo del mes" de `ContabilidadService`. Test que compruebe que el dashboard y el panel dan lo mismo para el mismo mes.
- Gestión de categorías propias (añadir, renombrar, desactivar). Se audita.
- Si ya se ha fusionado P-134 fase 2: se añade la sección `CONTABILIDAD` a `SeccionApp` y se quita la comprobación de ADMIN del controlador (esto sí toca `SecurityConfig` y `left_side.html`, a través de P-134).

# FASE 4 — Exportación y gestoría (PR 4) — resumen
- **Coordinación con P-130 fase 2:** el primero de los dos PR que se haga añade a `pom.xml` `org.apache.poi:poi-ooxml` (una única versión, compatible con Java 17) y un pequeño ayudante común para hojas (cabecera en negrita, formato `#,##0.00 €`, fechas `dd/MM/yyyy`). El otro lo reutiliza. **Tampoco debe coincidir con los PR de Dependabot sobre `pom.xml` (#105, #107–#109)**: rebasar tras ellos.
- CSV de ingresos y de gastos en UTF-8 con BOM, separador `;` y coma decimal, para que Excel en español lo abra bien.
- Excel `contabilidad-AAAA-Tn.xlsx` con las hojas «Ingresos» y «Gastos» (una fila por línea de IVA, con fecha de factura, fecha de cobro/pago, tercero, NIF, referencia, base, tipo, cuota, retención y total) y «Resumen» (totales, IVA repercutido y soportado por tipo, saldo y número de movimientos con IVA pendiente).
- Botones de descarga en el panel con el filtro activo. `GestorService.enviarTrimestre` añade el Excel y los dos CSV al ZIP y marca `enviado_gestor`.
- Tests: los totales del Excel (leído con POI) y de los CSV son **iguales** a los de `ContabilidadService.totales` del mismo periodo (lo pide el issue); un movimiento anulado no aparece; otra empresa no aparece.

---

## Relación con otras peticiones
- **#120 (auditoría):** se resuelve como se explica en "Encaje con #120". `auditoria_eventos` y `AuditoriaService` nacen en la fase 1 de P-119 con columnas para los eventos de acceso (`ip`, `ruta`, `empresa_id` nulo para superadmin). Si #120 se adelantara y creara su propia tabla, P-119 fase 1 usaría esa y no crearía otra.
- **#134 (permisos por sección):** P-134 fase 2 define `SeccionApp` y pone `/balance/**` dentro de `FACTURAS`. Propuesta para su analista: una sección propia `CONTABILIDAD` (rutas `/contabilidad/**` y `/balance/**`; "Crear / modificar" para los POST), con permiso inicial solo para Administrador. Así se puede dar a un rol "Contable" sin darle Facturas. Mientras P-134 fase 2 no esté, vale la comprobación de ADMIN del controlador (fase 1).
- **#130 (informe de Inventario):** comparte Apache POI (fase 4 aquí, fase 2 allí).
- **#115/#121:** no les afecta.

## Riesgos
1. **Cifras distintas mientras no se hace la fase 3:** el dashboard sigue sumando facturas emitidas y compras, y la contabilidad sumará cobros y gastos. Se acepta de forma temporal. La fase 3 lo unifica.
2. **Doble envío al gestor** si en la fase 2 se migran los `GastoTaller` sin cambiar `GestorService` a la vez. Mitigación: mismo PR y `enviado_gestor` copiado.
3. **Factura en `Double`:** al pasar a `BigDecimal` puede haber diferencias de 1 céntimo con el PDF. Se redondea `HALF_UP` y se prueba con importes "difíciles" (p. ej. 33,33 €).
4. **`ddl-auto=update`** no crea los `CHECK` ni los índices con nombre: hay que aplicar `V1018` a mano en producción **antes** de desplegar (indicarlo en el PR).
5. **Rendimiento:** con el `COALESCE` en el filtro de fechas, los índices simples no se usan del todo. Para el volumen de un taller es suficiente. Si hiciera falta, se añade un índice de expresión en `V1019`.
6. **Conflictos de documentación con el PR #147** (`bd.md`, `backend.md`, `frontend.md`): solo se añaden líneas nuevas y se rebasa.

---

## Preguntas para Juanma

1. **¿Con qué categorías empezamos?** Propuesta:
   - Ingresos: Venta de joyas · Reparaciones y arreglos · Encargos a medida · Venta de oro o metal · Otros ingresos.
   - Gastos: Materiales y metales · Piedras y fornituras · Trabajos externos (engastador, pulidor…) · Alquiler · Suministros (luz, agua, internet) · Seguros · Gestoría · Herramientas y maquinaria · Publicidad · Comisiones del banco y TPV · Impuestos y tasas · Sueldos y Seguridad Social · Otros gastos.
   - Más adelante (fase 3), cada taller podrá añadir las suyas.
2. **¿Pasamos los gastos que ya están apuntados en Inventario → Compras → Gastos a la contabilidad nueva?** Propuesta: sí. Se copian una vez (fase 2) y se marcan como "IVA sin desglosar", porque se apuntaron sin IVA. Desde entonces los gastos se apuntan solo en Contabilidad. Los antiguos no se borran.
3. **¿Qué es un "cobro"?** Propuesta: cada vez que entra dinero de un cliente, sea el pago completo, una parte o una señal. Se apunta con un botón "Registrar cobro" en el pedido o en la factura (importe, fecha y forma de pago). Si el pedido ya tenía una señal y luego se hace la factura, la señal cuenta para esa factura y no se apunta dos veces. Si la factura se crea como "Pagado", el cobro se apunta solo.
4. **¿Quitamos la pantalla de Balance?** Hoy está vacía (solo dice "Sección en desarrollo") y no aparece en el menú. Propuesta: sí. En la fase 3 su dirección lleva al panel nuevo de Contabilidad.
5. **(Nueva) ¿Las compras de material de Inventario (lotes de oro, plata…) cuentan como gastos?** Hoy no se tienen en cuenta en ninguna contabilidad salvo en el dashboard, y es el gasto más grande del taller. Propuesta: sí. Cada compra crea su gasto automáticamente (categoría "Materiales y metales") con el IVA marcado "por completar", y el IVA se rellena después.
6. **(Nueva) ¿Qué fecha manda para decidir en qué trimestre va cada movimiento?** Un gasto puede tener la factura en marzo y pagarse en abril. Propuesta: manda la fecha de la factura (es la que usa la gestoría para el IVA) y, si no hay factura, la del cobro o pago. El panel y el Excel usan la misma regla, así que siempre cuadran.
7. **(Nueva) ¿Qué hacemos con el campo "Cobrado" del pedido?** Hoy es un número libre, sin fecha. Propuesta: desde la fase 2 se calcula solo (la suma de los cobros apuntados) y no se puede escribir a mano. Los valores antiguos se quedan como están y no se pasan a la contabilidad, porque no tienen fecha.
8. **(Nueva) ¿Quién puede ver y usar Contabilidad?** Propuesta: de momento, solo los administradores del taller. Cuando estén los permisos por sección (#134), habrá una sección "Contabilidad" para dársela, por ejemplo, a un rol "Contable" sin que vea lo demás.
9. **(Nueva) ¿Qué IVA usa tu taller?** Propuesta: tipos 21 %, 10 %, 4 %, 0 % y exento, más la retención de IRPF solo cuando venga en la factura. **Sin recargo de equivalencia.** Si alguna joyería que use la aplicación está en recargo de equivalencia, dínoslo y lo añadimos.
10. **(Nueva) ¿El dashboard de gestión debe mostrar las mismas cifras que Contabilidad?** Hoy "Beneficio del mes" es lo facturado (cobrado o no) menos las compras de lotes, sin los demás gastos. Propuesta: en la fase 3, "Gastos" y "Beneficio del mes" del dashboard salen de Contabilidad, y "Facturación" sigue mostrando lo facturado.
11. **(Nueva) ¿Se puede corregir un trimestre que ya se ha enviado a la gestoría?** Propuesta: sí, pero con un aviso ("Este trimestre ya se envió a la gestoría el …"). El cambio queda registrado en la auditoría y se puede volver a enviar el Excel.

---

## Comentario para el issue

> Texto listo para pegar en #119.

Hola Juanma. Antes de empezar Contabilidad necesito que me respondas a estas preguntas. Junto a cada una va una propuesta; si te valen todas, contesta **"OK propuestas"**. Para la primera fase basta con la 1, la 6, la 8 y la 9.

Antes, dos cosas que he visto en el código:
- La pantalla de **Balance** está vacía (solo pone "Sección en desarrollo") y no sale en el menú.
- En la aplicación **no existe todavía la acción de "registrar un cobro"**: el estado de pago de la factura solo se elige al crearla, y "Cobrado" del pedido es un número sin fecha.

1. **¿Con qué categorías empezamos?** Propuesta:
   - Ingresos: Venta de joyas, Reparaciones y arreglos, Encargos a medida, Venta de oro o metal, Otros ingresos.
   - Gastos: Materiales y metales, Piedras y fornituras, Trabajos externos, Alquiler, Suministros, Seguros, Gestoría, Herramientas y maquinaria, Publicidad, Comisiones del banco y TPV, Impuestos y tasas, Sueldos y Seguridad Social, Otros gastos.
   - Más adelante cada taller podrá añadir las suyas.
2. **¿Pasamos los gastos que ya están apuntados en Inventario → Compras → Gastos a la contabilidad nueva?** Propuesta: sí. Se copian una vez y se marcan como "IVA sin desglosar", porque se apuntaron sin IVA. Desde entonces los gastos se apuntan solo en Contabilidad. Los antiguos no se borran.
3. **¿Qué es un "cobro"?** Propuesta: cada vez que entra dinero de un cliente, sea el pago completo, una parte o una señal. Se apunta con un botón "Registrar cobro" en el pedido o en la factura. Si el pedido tenía una señal y luego se factura, la señal cuenta para esa factura y no se apunta dos veces. Si la factura se crea como "Pagado", el cobro se apunta solo.
4. **¿Quitamos la pantalla de Balance?** Propuesta: sí. Su dirección llevará al panel nuevo de Contabilidad.
5. **¿Las compras de material de Inventario (lotes de oro, plata…) cuentan como gastos?** Es el gasto más grande del taller y hoy no entra en ninguna cuenta salvo en el dashboard. Propuesta: sí. Cada compra crea su gasto automáticamente, con el IVA "por completar".
6. **¿Qué fecha manda para el trimestre?** Un gasto puede tener la factura en marzo y pagarse en abril. Propuesta: la fecha de la factura (la que usa la gestoría para el IVA) y, si no hay factura, la del cobro o pago. El panel y el Excel usan la misma regla y siempre cuadran.
7. **¿Qué hacemos con el campo "Cobrado" del pedido?** Propuesta: pasa a calcularse solo (la suma de los cobros apuntados) y no se escribe a mano. Los valores antiguos se quedan como están y no se pasan a la contabilidad, porque no tienen fecha.
8. **¿Quién puede ver Contabilidad?** Propuesta: de momento, solo los administradores del taller. Cuando estén los permisos por sección (#134), se podrá dar a un rol "Contable".
9. **¿Qué IVA usa tu taller?** Propuesta: 21 %, 10 %, 4 %, 0 % y exento, más la retención de IRPF si viene en la factura. Sin recargo de equivalencia. Si algún taller está en recargo de equivalencia, dínoslo.
10. **¿El dashboard debe dar las mismas cifras que Contabilidad?** Hoy "Beneficio del mes" es lo facturado menos las compras de lotes, sin los demás gastos. Propuesta: sí. "Gastos" y "Beneficio" saldrán de Contabilidad, y "Facturación" seguirá siendo lo facturado.
11. **¿Se puede corregir un trimestre ya enviado a la gestoría?** Propuesta: sí, con un aviso. El cambio queda registrado y se puede volver a enviar el Excel.

Plan (un PR por fase):
1. Movimientos con IVA, anulación e historial de cambios.
2. Cobros automáticos de pedidos y facturas, y paso de los gastos antiguos.
3. Panel con gráficos y filtros, que sustituye a Balance.
4. CSV y Excel para la gestoría, añadidos al envío trimestral.
