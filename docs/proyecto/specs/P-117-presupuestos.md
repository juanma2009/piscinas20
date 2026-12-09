# P-117 — Presupuestos: crear, imprimir (PDF) y enviar por email/WhatsApp (issue #117)

## Objetivo
Que cada taller pueda preparar presupuestos para sus clientes, con líneas, IVA y total, imprimirlos en PDF y enviarlos por email o WhatsApp. Cada empresa ve solo sus presupuestos y tiene su propia numeración, independiente de la de facturas.

Se entrega en tres fases, con un PR por fase:
1. **Fase 1**: presupuestos y PDF. Esta spec la detalla al completo.
2. **Fase 2**: envío por email con el PDF adjunto.
3. **Fase 3**: envío por WhatsApp.

## Situación actual (verificada en el código)

| Pieza | Dónde | Notas para presupuestos |
|---|---|---|
| Entidad factura | `models/entity/Factura.java` | `@Filter(name="tenantFilter")`, `empresa` asignada en `@PrePersist` desde `TenantContext`, clave única `(empresa_id, serie_factura, ejercicio_serie, numero_serie)`. **`getTotal()` recalcula a partir de las líneas e ignora el campo `total` guardado**, así que el total persistido y el mostrado pueden no coincidir. **No hay que copiar esto**: en el presupuesto los importes se calculan en el servicio y se guardan. |
| Líneas | `models/entity/ItemFactura.java` (tabla `facturas_items`) | `cantidad` es `Integer`, `producto` es obligatorio en la práctica, hay snapshot (`nombreEmitido`, `precioEmitido`...) e importes en `Double`. |
| Numeración | `models/service/NumeracionFacturaService.java` | Bloquea la empresa con `EmpresaRepository.bloquearParaNumeracion(id)` (`PESSIMISTIC_WRITE`) y luego hace `max(numero)+1` por empresa, serie y ejercicio. Formato `%s-%d-%06d`. **Es el patrón que hay que replicar.** |
| Cálculo de IVA | `models/service/FacturaFiscalService.java` (`calcularImpuestos`, `retencion`) | Usa `BigDecimal` con `HALF_UP`. Los tipos de IVA admitidos son 21, 10 y 4. |
| PDF | `models/service/FacturaPdfService.java` (OpenPDF, `com.lowagie`) | Pinta el logo de `Empresa.logo` y los bloques EMISOR/CLIENTE, la tabla de líneas y los importes. **Hay que replicar su estilo.** |
| Controlador | `controllers/FacturaController.java` | `/facturas/pdf/{id}` devuelve 404 si la factura es de otra empresa (y lleva `Cache-Control: private, no-store`). `/facturas/ver/{id}` comprueba el tenant. Los listados paginados delegan en `ClienteServiceImpl`, que filtra con `empresaActual()`. |
| REST | `controllers/RestFacturaController.java` (`/api/factura/listarPorCliente`) | JSON para el DataTable de la ficha del cliente. Filtra por empresa vía `ClienteServiceImpl.findFacturaByIdPage`. |
| Plantillas | `templates/factura/form.html` (alta y vista, `layout:decorate="~{admin/admin_layout}"`), `listarFactura.html`, `plantilla-items.html`, `static/js/factura-items.js` | Las líneas se añaden con autocompletado de productos (`/facturas/cargar-productos/{term}`). |
| Menú | `templates/admin/shared/left_side.html:108-113` | Hay una entrada "Facturas" dentro del bloque "Pedidos". |
| Seguridad | `SecurityConfig.java:51` | `anyRequest().access("isAuthenticated() and !hasRole('SUPER_ADMIN')")` ya cubre `/presupuestos/**`, así que **en la fase 1 no hay que tocar `SecurityConfig`**. |
| Aislamiento | `util/HibernateFilterAspect.java`, `util/TenantContext.java` (`requireTenant()`) | El filtro Hibernate solo se activa en métodos de `models/service/*`. **Por norma del proyecto, toda consulta filtra además por `empresa.id` de forma explícita** (ver `TenantIsolationJpaTest`). |
| Correo | `models/service/EmailService.java` | `enviarDocumentacionGestor(...)` ya adjunta ficheros con `MimeMessageHelper` y `ByteArrayDataSource`. Credenciales: `spring.mail.username=${MAIL_USER}` y `spring.mail.password=${MAIL_PASS}`. |
| Preferencia de contacto | `models/entity/workshop/ContactPreference.java` | **El enum no se usa en ningún sitio.** La preferencia existe solo como ítem del checklist **por pedido** (`A004_CONTACT_PREF`, `WorkshopServiceImpl.java:42`), no como campo del `Cliente`. El cliente solo tiene `email` y `telefono` (texto libre). |
| Checklist | `WorkshopServiceImpl.java:51` (`A013_BUDGET_RANGE`, "Presupuesto orientativo", TEXT) y `:84` (`E005_FINAL_BUDGET_ACCEPTED`, "Presupuesto final aceptado", CHECKBOX) | Son `ChecklistItemInstance` de un `ChecklistInstance` ligado a un `Pedido` (`pedido_id`). |
| Migraciones | `src/main/resources/db/migration/` | La última en master es `V1006`. El PR #131 (rama `claude/beautiful-edison-tj7afd`, sin fusionar) usa `V1007__plantillas_mensaje.sql`. **Para este trabajo: `V1009__presupuestos.sql`.** | **Actualización 2026-12-09:** #131 reserva `V1008` para P-126 fase 2, así que presupuestos usa `V1009`.

**Conflictos con el PR #131** (P-126, sin fusionar): toca `SecurityConfig`, `PedidoController`, `Pedido`, `pedidoform.html`, `pedidover.html` y `configuracion.html`. **La fase 1 no debe tocar ninguno de esos ficheros**, para que no dependa de #131 ni choque con él.

## Alcance

**Entra (fase 1):**
- Entidades `Presupuesto` y `ItemPresupuesto`, con sus tablas y la migración `V1009`.
- Numeración propia por empresa y año.
- Estados del presupuesto y fecha de validez (según la propuesta de la duda D1).
- Alta, edición, detalle y listado con filtros (cliente, estado, fechas, número).
- Cambio manual de estado.
- Duplicar un presupuesto.
- Borrar, solo en `BORRADOR`.
- Botón "Imprimir / PDF".
- Entrada en el menú.
- Pestaña o tabla de presupuestos en la ficha del cliente, vía REST.
- Tests de aislamiento.

**No entra en la fase 1:**
- Envío por email (fase 2) y por WhatsApp (fase 3).
- Convertir en pedido o factura (duda D2; iría en una fase posterior).
- Sincronizar con el checklist del taller (duda D4).
- Botones dentro de `pedidover.html` y `pedidoform.html` (para no chocar con #131).
- Descontar stock: un presupuesto **nunca** toca el inventario.
- Retención IRPF.
- Varios tipos de IVA en un mismo presupuesto.

## Supuestos por defecto de la fase 1
D1 y D5 respondidas por Juanma el 2026-12-09: la fase 1 está desbloqueada.
- **S1. Estados** (decidido por Juanma el 2026-12-09: "como lo hacen las aplicaciones de presupuestos"; se sigue el ciclo habitual de las aplicaciones de facturación y presupuestos):
  - `BORRADOR`, `ENVIADO`, `ACEPTADO`, `RECHAZADO` y `CADUCADO`. En la fase 4 se añadirá `CONVERTIDO` (presupuesto pasado a pedido).
  - `CADUCADO` **no se guarda**: se calcula al leer. Un presupuesto está caducado si su estado es `BORRADOR` o `ENVIADO` y `fechaValidez < hoy`. Así no hace falta ningún proceso programado. Para "revivirlo" basta con ampliar la fecha de validez.
  - Transiciones permitidas:
    - `BORRADOR` → `ENVIADO`, `ACEPTADO` o `RECHAZADO`;
    - `ENVIADO` → `ACEPTADO` o `RECHAZADO`;
    - `ACEPTADO` o `RECHAZADO` → `BORRADOR` con el botón **"Reabrir"** (por si el cliente cambia de opinión). Desde la fase 4, un `CONVERTIDO` ya no se puede reabrir.
  - Al pasar a `ACEPTADO` o `RECHAZADO` se guarda `fecha_respuesta`.
  - En la fase 1 el paso a `ENVIADO` es manual ("Marcar como enviado"). En las fases 2 y 3 lo hará el envío.
  - Siempre se puede **Duplicar** un presupuesto (crea un borrador nuevo con número nuevo).
- **S2. Fecha de validez:** por defecto es la fecha de emisión + 30 días y se puede editar en cada presupuesto. Tiene que ser igual o posterior a la emisión. Un plazo por defecto distinto por empresa queda fuera de la fase 1.
- **S3. Edición:** se puede editar en `BORRADOR` y en `ENVIADO`. Si se edita uno `ENVIADO`, **sigue como `ENVIADO`** y la pantalla avisa "Has modificado un presupuesto ya enviado; vuelve a enviarlo al cliente". `ACEPTADO` y `RECHAZADO` son de solo lectura (hay que "Reabrir" o "Duplicar"). El número no cambia nunca.
- **S4. Líneas:**
  - Decidido por Juanma el 2026-12-09: **solo productos del catálogo** de la empresa. No hay líneas de texto libre.
  - Cada línea lleva un producto obligatorio (`IProductoDao.findByIdAndEmpresaId`), elegido con el buscador de productos. Al elegirlo se rellenan el concepto (nombre del producto, solo lectura) y el precio unitario sin IVA (editable, por si se negocia).
  - Cantidad decimal > 0, precio unitario sin IVA ≥ 0 y descuento entre 0 y 100.
  - Se guarda el snapshot del concepto y del precio, además de la referencia al producto, para que el presupuesto no cambie si luego cambia el catálogo.
  - Al menos una línea.
- **S5. IVA e IRPF** (decidido por Juanma el 2026-12-09: "IVA para particulares y retención para empresas"; igual que ya hace la factura):
  - IVA: un único tipo por presupuesto (21, 10 o 4; por defecto 21) para todos los clientes. Precios sin IVA.
  - Retención IRPF: el campo "IRPF %" **solo aparece si el cliente es una empresa** (`FacturaFiscalService.esEmpresa`); vacío = sin retención, valor entre 0 y 100. A un particular nunca se le aplica (error de validación, como en `FacturaFiscalService.pendientes`). El PDF muestra la línea "Retención IRPF (x %)" y "TOTAL A PAGAR".
  - Al convertir en pedido y facturar, el IVA y la retención se copian a la factura. Los importes se calculan así:
  - `base = Σ round2(cantidad × precio × (1 − dto/100))`;
  - `cuota = round2(base × iva/100)`;
  - `retencion = round2(base × irpf/100)` (0 si no hay retención);
  - `total = base + cuota − retencion`;
  - todo con `BigDecimal` y `HALF_UP`.
- **S6. Numeración:**
  - Formato `PR-AAAA-NNNNNN` (por ejemplo, `PR-2026-000001`).
  - Contador por empresa y por año de la fecha de emisión, independiente de la serie de facturas.
  - Se asigna **al crear** el presupuesto, incluso en borrador, y no cambia aunque se edite la fecha.
  - Al borrar un borrador (no se ha enviado nunca) se puede reutilizar su número si era el último. Es aceptable porque un presupuesto no es un documento fiscal.
- **S7. Cliente:** es obligatorio y debe ser de la empresa (`IClienteDao.findByIdAndEmpresaId`). El PDF muestra los datos actuales de la empresa y del cliente, sin snapshot, porque un presupuesto se puede editar. El snapshot del PDF enviado se decide en la fase 2.
- **S8. Pedido asociado (opcional):** columna `pedido_id`, que puede ser nula. En la fase 1 solo se puede elegir desde el formulario del presupuesto entre los pedidos **del mismo cliente y de la misma empresa** (`PedidoDao.findByNpedidoAndEmpresaId`). No se toca `Pedido` ni sus plantillas.
- **S9. Permisos:** `ROLE_ADMIN` y `ROLE_USER` de la empresa, igual que en facturas. `SUPER_ADMIN` no tiene acceso, por la regla general.

## Criterios de aceptación (fase 1)
1. El menú lateral (`left_side.html`) tiene la entrada "Presupuestos", que lleva a `GET /presupuestos/listar`.
2. `GET /presupuestos/listar` muestra solo presupuestos de la empresa del usuario, paginados y ordenados por fecha de emisión descendente y número descendente. Columnas: número, fecha, cliente, total con IVA, estado (con "Caducado" cuando corresponda según S1) y validez.
3. Se puede filtrar por cliente (de la empresa), estado (incluido `CADUCADO`), rango de fechas de emisión y texto en el número. Ningún filtro devuelve presupuestos de otra empresa.
4. `GET /presupuestos/form` (y `GET /presupuestos/form?clienteId=X`) abre el formulario de alta con fecha de emisión = hoy, validez = hoy + 30, IVA 21 y estado `BORRADOR`. Si `clienteId` es de otra empresa, se ignora y no aparece el nombre de ese cliente.
5. `POST /presupuestos/form` sin líneas, sin cliente, con cantidad ≤ 0, precio < 0, descuento fuera de 0–100, IVA distinto de 21/10/4 o validez anterior a la emisión vuelve al formulario con el error concreto y no guarda nada.
6. Un alta válida guarda el presupuesto con número `PR-<año>-<NNNNNN>` correlativo **por empresa y año**. Dos empresas distintas empiezan las dos en `PR-2026-000001`. Crear facturas no altera la numeración de presupuestos, ni al revés.
7. La base, la cuota y el total guardados coinciden con S5. Ejemplo: 2 × 100 € con 10 % de descuento + 1 × 50 € al 21 % de IVA da base 230,00, cuota 48,30 y total 278,30.
8. `GET /presupuestos/editar/{id}` y su `POST` funcionan en `BORRADOR` y `ENVIADO` (S3). En `ACEPTADO` y `RECHAZADO` redirigen a `ver` con el flash `error` "Un presupuesto aceptado o rechazado no se puede modificar".
9. `POST /presupuestos/{id}/estado` aplica solo las transiciones de S1. Las demás devuelven el flash `error` y no cambian nada.
10. `POST /presupuestos/{id}/duplicar` crea un `BORRADOR` nuevo con número nuevo, fechas de hoy y las mismas líneas.
11. `POST /presupuestos/{id}/eliminar` borra solo los `BORRADOR`. En cualquier otro estado da el flash `error`.
12. `GET /presupuestos/pdf/{id}` devuelve `application/pdf` (`inline; filename="presupuesto-PR-2026-000001.pdf"`, `Cache-Control: private, no-store`). El PDF tiene:
    - el título "PRESUPUESTO", el número, la fecha y "Válido hasta";
    - el logo y los datos de la empresa (nombre fiscal o nombre, CIF, dirección, CP, ciudad, teléfono y email);
    - los datos del cliente (nombre, NIF si es empresa, dirección, teléfono y email);
    - las líneas, la base, el IVA y el total;
    - las observaciones y condiciones;
    - el pie "Este documento no es una factura".
13. **Aislamiento.** Un usuario de la empresa A que pide `ver`, `editar`, `pdf`, `estado`, `duplicar` o `eliminar` de un presupuesto de B recibe 404 (en `pdf`) o una redirección al listado con el flash "El presupuesto no existe" (en el resto). Nunca ve datos de B y nunca se modifica nada de B.
14. `GET /api/presupuesto/listarPorCliente?clienteId=X` devuelve el JSON (`recordsTotal`, `recordsFiltered`, `data`) solo con los presupuestos de X dentro de la empresa actual. Si X es de otra empresa, devuelve una lista vacía.
15. `docs/proyecto/bd.md`, `backend.md` y `frontend.md` están actualizados.
16. `mvn test` pasa con H2 y el CI (`.github/workflows/ci.yml`) termina en verde.
17. El PR indica que `V1009__presupuestos.sql` hay que aplicarlo a mano en producción, aunque `ddl-auto=update` también crea las tablas.

## Reparto (fase 1)

### dev-bd
1. **`src/main/resources/db/migration/V1009__presupuestos.sql`**. Script de referencia para PostgreSQL, idempotente (`IF NOT EXISTS`) y con la cabecera "Sin Flyway: se aplica a mano en producción":
   - `presupuestos`:
     - `id BIGSERIAL PK`;
     - `empresa_id BIGINT NOT NULL REFERENCES empresas(id)`;
     - `cliente_id BIGINT NOT NULL REFERENCES clientes(id)`;
     - `pedido_id BIGINT NULL REFERENCES pedido(npedido)`;
     - `numero VARCHAR(20) NOT NULL`, `ejercicio INTEGER NOT NULL`, `numero_serie INTEGER NOT NULL`;
     - `fecha_emision DATE NOT NULL`, `fecha_validez DATE NOT NULL`;
     - `estado VARCHAR(20) NOT NULL`;
     - `concepto VARCHAR(255)`, `observaciones VARCHAR(2000)`, `condiciones VARCHAR(2000)`;
     - `iva_porcentaje NUMERIC(5,2) NOT NULL`, `retencion_irpf NUMERIC(5,2) NULL`, `cuota_retencion NUMERIC(12,2) NOT NULL DEFAULT 0`;
     - `base_imponible NUMERIC(12,2) NOT NULL`, `cuota_iva NUMERIC(12,2) NOT NULL`, `total NUMERIC(12,2) NOT NULL`;
     - `creado_por VARCHAR(100)`, `create_at TIMESTAMP`, `update_at TIMESTAMP`;
     - `fecha_envio TIMESTAMP NULL` y `fecha_respuesta TIMESTAMP NULL` (se reservan ya para las fases 2 y 3, para no tener que migrar otra vez);
     - `CONSTRAINT uk_presupuestos_empresa_ejercicio_numero UNIQUE (empresa_id, ejercicio, numero_serie)`;
     - índices `ix_presupuestos_empresa_fecha (empresa_id, fecha_emision)`, `ix_presupuestos_empresa_cliente (empresa_id, cliente_id)` e `ix_presupuestos_empresa_estado (empresa_id, estado)`.
   - `presupuestos_items`:
     - `id BIGSERIAL PK`;
     - `presupuesto_id BIGINT NOT NULL REFERENCES presupuestos(id) ON DELETE CASCADE`;
     - `producto_id BIGINT NOT NULL REFERENCES productos(id)`;
     - `orden INTEGER NOT NULL`;
     - `concepto VARCHAR(500) NOT NULL`;
     - `cantidad NUMERIC(12,3) NOT NULL`, `precio_unitario NUMERIC(12,2) NOT NULL`, `descuento NUMERIC(5,2) NOT NULL DEFAULT 0`, `importe NUMERIC(12,2) NOT NULL`;
     - índice `ix_presupuestos_items_presupuesto`.
   - Antes de cerrar, comprobar en las entidades los nombres reales de tabla y PK: `empresas`, `clientes`, `pedido(npedido)` y `productos`.
2. **`models/entity/EstadoPresupuesto.java`** (enum): `BORRADOR, ENVIADO, ACEPTADO, RECHAZADO, CADUCADO`. `CADUCADO` solo se usa para filtrar y mostrar; nunca se guarda. Debe tener `boolean puedePasarA(EstadoPresupuesto destino)` con las transiciones de S1.
3. **`models/entity/Presupuesto.java`**:
   - `@Entity @Table(name="presupuestos", uniqueConstraints=...)` y `@Filter(name="tenantFilter", condition="empresa_id = :tenantId")`. **Sin `@FilterDef`, porque ya está declarado en `Factura`.**
   - Relaciones `@ManyToOne(LAZY)` con `empresa`, `cliente` y `pedido` (este último `nullable`).
   - Fechas con `LocalDate`, importes con `BigDecimal`, `@Enumerated(STRING) estado`.
   - `@OneToMany(mappedBy="presupuesto", cascade=ALL, orphanRemoval=true) @OrderBy("orden") List<ItemPresupuesto> items`.
   - `@PrePersist`/`@PreUpdate` para `createAt` y `updateAt`. En `@PrePersist`, si falta la empresa, se asigna la de `TenantContext`, como hace `Factura`.
   - `@Transient boolean isCaducado()` y `@Transient EstadoPresupuesto getEstadoVisible()`.
   - **No** debe haber getters que recalculen importes.
4. **`models/entity/ItemPresupuesto.java`**: `@Table(name="presupuestos_items")`, `@ManyToOne(LAZY) presupuesto` y `producto` (obligatorio, `optional=false`), además de `orden`, `concepto`, `cantidad`, `precioUnitario`, `descuento` e `importe` (`BigDecimal`).
5. **`models/dao/PresupuestoDao.java`** (`PagingAndSortingRepository<Presupuesto, Long>` y `JpaSpecificationExecutor<Presupuesto>` para los filtros). Todas las consultas reciben `empresaId`:
   - `Optional<Presupuesto> findByIdAndEmpresaId(Long id, Long empresaId)`.
   - `@Query("select distinct p from Presupuesto p left join fetch p.cliente left join fetch p.empresa left join fetch p.items where p.id = ?1 and p.empresa.id = ?2") Optional<Presupuesto> findDetalle(Long id, Long empresaId)`.
   - `@Query("select coalesce(max(p.numeroSerie), 0) from Presupuesto p where p.empresa.id = ?1 and p.ejercicio = ?2") Integer ultimoNumero(Long empresaId, Integer ejercicio)`.
   - `Page<Presupuesto> findByEmpresaIdAndClienteId(Long empresaId, Long clienteId, Pageable p)`.
   - La especificación de filtros (cliente, estado, `CADUCADO`, fechas, número) **siempre** con `empresa.id = :empresaId` como primer predicado. Puede ir en `models/dao/PresupuestoSpecs.java`.
6. **Tests JPA**: ver la sección de Pruebas, apartados 1 y 2.

### dev-backend
1. **`models/service/NumeracionPresupuestoService.java`**: es una copia del patrón de `NumeracionFacturaService`.
   - `@Transactional public void asignar(Presupuesto p, Long empresaId)`:
     - si ya tiene número, lanza `IllegalArgumentException`;
     - llama a `empresas.bloquearParaNumeracion(empresaId)`;
     - calcula `ejercicio = p.getFechaEmision().getYear()` y `siguiente = presupuestos.ultimoNumero(empresaId, ejercicio) + 1`;
     - asigna `numero = String.format(Locale.ROOT, "PR-%d-%06d", ejercicio, siguiente)`.
2. **`models/service/PresupuestoCalculoService.java`** (sin estado y testeable): `void calcular(Presupuesto p)`, que rellena `importe` por línea y `baseImponible`, `cuotaIva` y `total` según S5. También tiene `List<String> validar(Presupuesto p)` con los errores del criterio 5.
3. **`models/service/PresupuestoService.java`** (`@Service`, `@Transactional`). Todos los métodos obtienen la empresa con `TenantContext.requireTenant()`:
   - `Page<Presupuesto> buscar(FiltroPresupuesto filtro, Pageable p)`. `FiltroPresupuesto` es un DTO nuevo en `models/dto/`.
   - `Presupuesto obtener(Long id)`: devuelve `null` si no es de la empresa.
   - `Presupuesto nuevo(Long clienteId)`: aplica los valores por defecto de S2 y S5 y valida que el cliente sea de la empresa.
   - `Presupuesto guardar(Presupuesto p, List<LineaPresupuestoForm> lineas)`:
     - comprueba que cliente, pedido y productos son de la empresa (`IClienteDao.findByIdAndEmpresaId`, `PedidoDao.findByNpedidoAndEmpresaId` y `IProductoDao.findByIdAndEmpresaId`) y que el pedido es de ese mismo cliente;
     - valida y calcula;
     - en un alta asigna el número;
     - en una edición aplica S3;
     - si un id ajeno llega en el formulario, lanza `AccessDeniedException`.
   - `void cambiarEstado(Long id, EstadoPresupuesto destino)`, `Presupuesto duplicar(Long id)` y `void eliminar(Long id)` (solo `BORRADOR`).
   - Nunca toca `Producto.cantidad` (no hay movimientos de stock).
4. **`models/service/PresupuestoPdfService.java`**: `byte[] generar(Presupuesto p)` con OpenPDF, el mismo estilo que `FacturaPdfService` y los contenidos del criterio 12. Para saber si el cliente es empresa y cuál es su NIF, reutilizar `FacturaFiscalService.esEmpresa` y `nifRegistrado`. Ante un error se lanza `IllegalStateException("No se pudo generar el PDF del presupuesto", e)`.
5. **`controllers/PresupuestoController.java`** (`@Controller @RequestMapping("/presupuestos")`, **sin `@SessionAttributes`**: el id viaja en un campo oculto y se vuelve a cargar con `obtener(id)` para no arrastrar estado de sesión):
   - `GET /listar` y `GET /listar?cliente=&estado=&desde=&hasta=&numero=&page=` (GET, para que la paginación conserve los filtros);
   - `GET /form`, `GET /editar/{id}`, `POST /form`, `GET /ver/{id}`;
   - `POST /{id}/estado`, `POST /{id}/duplicar`, `POST /{id}/eliminar`;
   - `GET /pdf/{id}`, con 404 si no es de la empresa y las cabeceras del criterio 12;
   - `GET /cargar-productos/{term}`, igual que `FacturaController.cargarProductos`, que ya filtra por empresa en `ClienteServiceImpl`;
   - `GET /pedidos-cliente/{clienteId}`, que devuelve JSON con los pedidos del cliente en la empresa para el selector opcional.
   - Errores según `docs/proyecto/backend.md` (P-116): `log.error(..., e)` solo con ids y un flash con texto no vacío.
6. **`controllers/RestPresupuestoController.java`** (`/api/presupuesto/`): `GET listarPorCliente`, igual que `RestFacturaController`, pero con la empresa explícita a través de `PresupuestoService`.
7. **No tocar** `SecurityConfig`, `PedidoController`, `Pedido` ni `FacturaController`.

### dev-frontend
1. **`templates/admin/shared/left_side.html`**: añadir la entrada "Presupuestos" (icono `fas fa-file-signature`) justo después de "Facturas" (línea ~113), apuntando a `@{'/presupuestos/listar'}`.
2. **`templates/presupuesto/listar.html`**:
   - layout `admin/admin_layout`;
   - formulario de filtros GET: Select2 de clientes, estado, fechas con bootstrap-datepicker y número;
   - tabla con badges por estado (Caducado en gris o naranja);
   - `paginator-nav :: paginator`;
   - botones Ver, PDF y Duplicar;
   - avisos flash según la convención de `frontend.md`.
3. **`templates/presupuesto/form.html`**:
   - alta y edición: cliente (Select2), pedido opcional (cargado por AJAX al elegir cliente), fechas, IVA (21/10/4), concepto, observaciones y condiciones;
   - tabla de líneas editable: concepto, cantidad, precio, descuento, importe y botón para quitar;
   - buscador de producto (obligatorio) que añade una línea; no hay "línea libre";
   - base, IVA y total calculados en vivo (solo como ayuda: **el servidor recalcula**);
   - errores de validación por campo y lista de errores generales.
4. **`templates/presupuesto/ver.html`**:
   - detalle de solo lectura con el estado y "Válido hasta";
   - botones Imprimir/PDF (`target="_blank"`), Editar (solo si S3 lo permite), Duplicar, Eliminar (solo `BORRADOR`, con `mostrarConfirmacion`) y cambio de estado (solo las transiciones válidas);
   - en las fases 2 y 3 se añadirán aquí "Enviar por email" y "Enviar por WhatsApp".
5. **`templates/presupuesto/plantilla-lineas.html`** y **`static/js/presupuesto-lineas.js`**:
   - el JS es nuevo y no reutiliza `factura-items.js`, porque las líneas de factura dependen de `item_id[]` de producto;
   - campos `linea_concepto[]`, `linea_cantidad[]`, `linea_precio[]`, `linea_descuento[]` y `linea_producto[]` (obligatorio);
   - compatible con la navegación SPA (inicializar en cada carga de contenido, sin `document.ready` global);
   - `mostrarMensaje` en vez de `alert`;
   - detectar la sesión caducada en las llamadas AJAX.
6. **Ficha de cliente**: añadir una tabla "Presupuestos" que consuma `/api/presupuesto/listarPorCliente`. Antes de tocar la plantilla, ver en `ClienteController` cuál es la del detalle (probablemente `templates/ver.html` o `templates/listar.html`) y comprobar que no es una de las que toca #131.

## Pruebas (fase 1; JUnit 5, H2 en memoria, `src/test/resources/application.properties`)
1. **`src/test/java/.../models/service/NumeracionPresupuestoJpaTest.java`**: `@DataJpaTest @Import(NumeracionPresupuestoService.class)` y `@MockBean IUploadFileService`, siguiendo el patrón de `NumeracionFacturaJpaTest`. Comprueba:
   - números correlativos `PR-2026-000001` y `000002` en la empresa A;
   - la empresa B empieza en `000001`;
   - cambiar de año reinicia el contador;
   - una factura creada en A no altera el contador;
   - un presupuesto con número ya asignado lanza una excepción.
2. **Ampliar `src/test/java/.../models/service/TenantIsolationJpaTest.java`**: con un presupuesto de la empresa primera, `findByIdAndEmpresaId(id, segunda)`, `findDetalle(id, segunda)`, `findByEmpresaIdAndClienteId(segunda, cliente)` y la especificación de filtros con `segunda` devuelven vacío. `ultimoNumero(segunda, 2026)` vale 0.
3. **`src/test/java/.../models/service/PresupuestoCalculoServiceTest.java`** (unitario):
   - el ejemplo del criterio 7;
   - el redondeo `HALF_UP` con cantidades decimales;
   - cada uno de los errores del criterio 5.
4. **`src/test/java/.../models/service/PresupuestoServiceTest.java`** (Mockito y `TenantContext.setCurrentTenant(1L)`; `@AfterEach TenantContext.clear()`):
   - un cliente, pedido o producto de otra empresa lanza `AccessDeniedException` y no se llama a `save`;
   - un pedido de otro cliente se rechaza;
   - las transiciones válidas e inválidas (S1);
   - editar un `ENVIADO` lo deja en `ENVIADO` (S3) y devuelve el aviso de reenviar;
   - `ACEPTADO` no se puede editar;
   - eliminar solo funciona en `BORRADOR`;
   - duplicar genera un número nuevo;
   - nunca se llama a `ProductoServiceImpl.save` ni se modifica `Producto.cantidad`;
   - sin tenant lanza `AccessDeniedException`.
5. **`src/test/java/.../models/service/PresupuestoPdfServiceTest.java`**, siguiendo `FacturaPdfServiceTest`:
   - el PDF empieza por `%PDF` y se genera sin logo, con cliente sin email y sin líneas de producto;
   - si se extrae el texto (OpenPDF `PdfTextExtractor`), contiene "PRESUPUESTO", el número y "Válido hasta".
6. **`src/test/java/.../controllers/PresupuestoAccessTest.java`**, siguiendo `FacturaPdfAccessTest` (Mockito y `ReflectionTestUtils`):
   - `pdf` de otra empresa da 404 y no llama al servicio de PDF;
   - `ver`, `editar`, `estado`, `duplicar` y `eliminar` de otra empresa redirigen al listado con el flash `error` y no modifican nada;
   - el PDF propio devuelve `application/pdf` con `no-store`.
7. **`src/test/java/.../controllers/RestPresupuestoControllerTest.java`**: con un cliente de otra empresa, `data` sale vacío.

Para iterar: `mvn test -Dtest='Presupuesto*,NumeracionPresupuestoJpaTest,TenantIsolationJpaTest'`. Al final, `mvn test` completo y el CI en verde.

## Fase 2 — Envío por email (resumen)
- **dev-backend:**
  - `EmailService.enviarPresupuesto(String destino, String asunto, String cuerpoHtml, byte[] pdf, String nombrePdf)`, con el patrón de `enviarDocumentacionGestor`. Remitente `spring.mail.username` (`MAIL_USER`). Reply-To con el email de la empresa (`Empresa.email`) para que el cliente responda al taller.
  - `PresupuestoController`: `POST /presupuestos/{id}/enviar-email`. Comprueba el tenant. Si el cliente no tiene email o no es válido, da el flash `warning` "El cliente no tiene email" y no envía. Si no, genera el PDF, envía, pasa a `ENVIADO` (si estaba en `BORRADOR`), guarda `fecha_envio` y da el flash `success`. Ante un error SMTP: `log.error` solo con ids, flash `error` y el estado no cambia.
  - Opcional (a decidir, D7): guardar el PDF enviado en `presupuestos.pdf_enviado BYTEA` (migración `V1010` o posterior) para poder demostrar qué se envió.
- **dev-frontend:** en `ver.html`, botón "Enviar por email" con un modal que confirma el destinatario (editable solo para ese envío) y el asunto.
- **Pruebas:** `PresupuestoEmailTest`, con `JavaMailSender` en mock: adjunto `application/pdf`, aviso cuando falta el email, aislamiento por empresa y estado sin cambiar si falla el envío.

## Flujo presupuesto → pedido → factura (decidido por Juanma el 2026-12-09)
Juanma pidió "aplicar la lógica de otras aplicaciones de gestión de presupuesto, pedido y factura" y que **el cliente reciba el presupuesto por SMS en su entorno de cliente y, al aceptarlo, se cree automáticamente el pedido al taller**. Se sigue el ciclo habitual de las aplicaciones de gestión (documentos encadenados y trazables):

```
Presupuesto ──(cliente acepta online o el taller lo marca)──▶ Pedido al taller ──▶ Albarán (opcional) ──▶ Factura
     │                                                                  ▲
     └──────────────────────(botón "Facturar")──────────────────────────┘  (crea/usa el pedido y abre la factura)
```

Reglas:
- **Trazabilidad:** cada documento guarda de dónde viene (`presupuestos.pedido_id`; el pedido y la factura muestran "Viene del presupuesto PR-AAAA-NNNNNN" con enlace). Un presupuesto solo se convierte una vez.
- **Aceptar = crear pedido automáticamente.** Tanto si acepta el cliente desde su enlace como si el taller pulsa "Aceptar", se crea el pedido en la empresa del presupuesto, en estado inicial `Pendiente`, con el cliente, la fecha de entrega prevista (si se indica) y en observaciones el número de presupuesto y el resumen de líneas. El presupuesto pasa a `CONVERTIDO`. `Pedido` no tiene líneas propias: las líneas siguen en el presupuesto enlazado.
- **Aviso al taller:** al aceptar el cliente, el taller ve una notificación en la app ("El cliente X ha aceptado el presupuesto PR-… → pedido nº …") y el pedido aparece en la lista de pedidos.
- **Facturar:** la factura se sigue creando desde el pedido (`/facturas/form/{pedido}`), pero si el pedido viene de un presupuesto, **las líneas del presupuesto (productos, cantidades, precios y descuentos) se copian a la factura** para no teclearlas otra vez. Botón "Facturar" en el presupuesto convertido, que lleva a esa pantalla.
- **Rechazar:** el cliente puede rechazar con un comentario opcional; el presupuesto pasa a `RECHAZADO` y el taller recibe el aviso.
- **Caducado:** pasada la validez, el enlace muestra "Este presupuesto ha caducado; contacta con el taller" y no deja aceptar.

## Fase 3 — Envío por SMS y página del cliente para aceptar o rechazar (resumen; depende de #131)
- **Página del cliente** (sin usuario ni contraseña, como en las aplicaciones de presupuestos online; **confirmado por Juanma el 2026-12-09**). Un área de cliente con login queda para P-118 y reutilizará esta página: `GET /p/presupuesto/{token}`.
  - Token aleatorio (32 bytes, Base64 URL) en `presupuestos.token_publico`, válido hasta `fecha_validez`. Es la única barrera: nunca se usan ids en la URL.
  - Muestra los datos del taller, el presupuesto (líneas, IVA, total, validez y condiciones) y botones **Descargar PDF**, **Aceptar** y **Rechazar**. Para aceptar, el cliente escribe su nombre y marca "Acepto el presupuesto y sus condiciones"; se guardan fecha, hora, nombre e IP como prueba de aceptación.
  - Cambios en `SecurityConfig` (`permitAll` solo en `/p/presupuesto/**`) y en `util/TenantFilter` (ruta exenta; la empresa se obtiene del presupuesto del token). Límite de intentos por IP. Base común para la futura web de clientes (P-118) y el seguimiento de pedidos (P-122).
- **Envío por SMS:** botón "Enviar por SMS" con Infobip (`apisms/AppSms`, el mismo proveedor del SMS de pedido terminado). Texto con plantilla por empresa (`TipoMensaje.PRESUPUESTO_SMS` sobre `PlantillaMensaje` del PR #131), por ejemplo: "Taller X: tu presupuesto PR-2026-000012 (350,00 €) está listo. Revísalo y acéptalo aquí: <enlace>". Al enviarlo pasa a `ENVIADO`. Avisa si el cliente no tiene teléfono. Cada SMS tiene coste en Infobip.
- **WhatsApp (complemento):** botón con enlace `wa.me` y el mismo texto y enlace, gratis, desde el WhatsApp del taller.
- **No se abre el PR de la fase 3 hasta que #131 esté en master** (plantillas de mensaje y `SecurityConfig`).
- **Pruebas:** token ajeno o caducado da 404; aceptar dos veces no crea dos pedidos; aceptación crea el pedido en la empresa correcta; aislamiento; normalización del teléfono.

## Fase 4 — Conversión a pedido y factura (resumen; depende de #131 y de la fase 3)
- `PresupuestoConversionService.convertirEnPedido(presupuesto)` (transaccional e idempotente), usado por "Aceptar" del taller y por la aceptación del cliente.
- Estado `CONVERTIDO` en `EstadoPresupuesto`; un convertido no se puede reabrir ni editar.
- Notificación al taller y enlaces cruzados presupuesto ↔ pedido ↔ factura.
- Checklist del taller (D4): al convertir, rellenar "Presupuesto orientativo" (A013) con el total y marcar "Presupuesto final aceptado" (E005), solo si están vacíos.
- `FacturaController`: si el pedido viene de un presupuesto, precargar las líneas en el formulario de factura.
- **Pruebas:** conversión idempotente, líneas copiadas a la factura, aislamiento por empresa.

## Riesgos y dudas para Juanma

| # | Duda | Propuesta | ¿Bloquea la fase 1? |
|---|---|---|---|
| D1 | Estados y fecha de validez | **Respondida por Juanma (2026-12-09): "como lo hacen las aplicaciones de presupuestos"** (S1–S3). | Resuelta. |
| D2 | Convertir un presupuesto aceptado en pedido o factura | **Respondida por Juanma (2026-12-09): "la lógica de otras aplicaciones de gestión de presupuesto, pedido y factura"**, y que el cliente acepte desde su enlace recibido por SMS y se cree automáticamente el pedido al taller. Ver "Flujo presupuesto → pedido → factura" y fases 3 y 4. | Resuelta. |
| D3 | WhatsApp: `wa.me` o API de WhatsApp Business | **Resuelta por la respuesta de D2:** el canal principal es **SMS (Infobip)** con el enlace a la página del cliente; WhatsApp `wa.me` queda como botón complementario gratuito. | Resuelta. |
| D4 | Enlace con el checklist del taller ("Presupuesto orientativo" A013 y "Presupuesto final aceptado" E005) | **Respondida por Juanma (2026-12-09): OK.** En la fase 4, al convertir el presupuesto en pedido se pone el total en A013 y se marca E005 en el checklist de ese pedido, solo si esos ítems están vacíos y no son de solo lectura (no se pisa lo rellenado a mano). | Resuelta. |
| D5 | Líneas del presupuesto: texto libre o solo productos del catálogo | **Respondida por Juanma (2026-12-09): solo productos del catálogo** (S4). Cantidad decimal, precio editable, descuento por línea; nunca descuenta inventario. Consecuencia: la mano de obra, engastes o diseño tienen que existir como productos del catálogo para poder presupuestarlos. | Resuelta. |
| D6 | Enlace público al presupuesto | **Resuelta por la respuesta de D2:** página del cliente `/p/presupuesto/{token}` con token aleatorio que caduca con la validez, donde descarga el PDF y acepta o rechaza. | Resuelta. |
| D7 | ¿Guardar copia del PDF tal como se envió? | **Respondida por Juanma (2026-12-09): OK.** Se guarda en la fase 2 (`pdf_enviado`). | Resuelta. |
| D8 | IVA e IRPF | **Respondida por Juanma (2026-12-09):** IVA para todos (21/10/4, uno por presupuesto) y **retención IRPF para clientes empresa**, igual que en las facturas (S5). | Resuelta. Afecta a la fase 1. |
| D9 | Formato del número | **Respondida por Juanma (2026-12-09): OK.** `PR-AAAA-NNNNNN`, correlativo por empresa, se reinicia cada año. | Resuelta. |
| D10 | Preferencia de contacto | `ContactPreference` **no está en el cliente**: solo existe como ítem del checklist de cada pedido y el enum no se usa. Propuesta: en las fases 2 y 3 se muestran los dos botones siempre. Si Juanma quiere que la preferencia sea un dato del cliente, sería otra tarea (columna `clientes.preferencia_contacto`). | **No.** |
| D11 | Entorno del cliente: enlace sin registro o área con login | **Respondida por Juanma (2026-12-09): OK al enlace sin registro** (token secreto que caduca con la validez). El área con login va con P-118. | Resuelta. |

**Riesgos:**
- **Seguridad (para Juanma, urgente aunque no bloquea):** `src/main/resources/application-dev.properties:71-72` tiene como valores por defecto de `MAIL_USER` y `MAIL_PASS` una cuenta de Gmail y su contraseña de aplicación, en claro y versionadas. Antes de la fase 2 conviene que Juanma **rote esa contraseña de aplicación** y que un desarrollador deje esos valores por defecto vacíos (`${MAIL_PASS:}`), como ya están en `application-prod.properties`. No se ha copiado el valor en esta spec.
- **PR #131 sin fusionar:** la fase 1 está diseñada para no tocar sus ficheros y usar `V1009`. Las fases 3 (plantillas de mensaje) y 4 (conversión a pedido) sí dependen de #131: no se abren hasta que esté en master.
- **Bug existente en `Factura.getTotal()`:** recalcula desde las líneas e ignora el `total` guardado (que ya incluye el IVA). No entra en el alcance, pero conviene anotarlo como deuda en el backlog.
- **Concurrencia en la numeración:** el bloqueo `PESSIMISTIC_WRITE` sobre la empresa funciona en PostgreSQL. En H2 los tests son secuenciales y no prueban la concurrencia. La clave única `(empresa_id, ejercicio, numero_serie)` es la red de seguridad.
- **Migración manual:** sin Flyway, `ddl-auto=update` crea las tablas, pero no la clave única con ese nombre ni los índices. Hay que aplicar `V1009` a mano en Heroku. Lo hace Juanma: el equipo no toca Heroku.
