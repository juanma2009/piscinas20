# P-133 · Facturas: listado cortado y revisión de la lógica de principio a fin (issue #133)

## Objetivo
Que los listados de facturas (sin contabilizar y contabilizadas) muestren siempre el **total a pagar** y los botones de acción en todas las filas, y que ese total sea el mismo en el listado, en la pantalla de la factura, en el PDF y en la ficha del cliente: **base imponible + IVA − retención IRPF**. Cada empresa ve solo sus facturas, y queda probado con tests.

## Diagnóstico (confirmado leyendo el código)

### Causa raíz del listado cortado: `LazyInitializationException`, no el descuento a null
- `FacturaController.listar` (`controllers/FacturaController.java:122-140`) llama a `ClienteServiceImpl.findByvenviadoagestor` (`models/service/ClienteServiceImpl.java:222-225`), que **no es `@Transactional`** y usa `IFacturaDao.pendientesDeEmpresa` (`models/dao/IFacturaDao.java:253-255`). Esa consulta solo trae el cliente (`left join fetch f.cliente`); las líneas (`Factura.items`, `LAZY`, `Factura.java:41-43`) se quedan sin cargar.
- `spring.jpa.open-in-view=false` (`src/main/resources/application.properties:76`, también en `application-prod.properties:42`). Cuando Thymeleaf pinta la celda Total (`templates/factura/listarFactura.html:89`, `factura.subTotal`), `Factura.getSubTotal()` → `getTotal()` → `items.size()` (`Factura.java:141-154`) ya no tiene sesión de Hibernate y lanza `LazyInitializationException`. Thymeleaf ya ha enviado el principio de la fila (nº, fecha, cliente, tipo) y el resto se pierde. Pasa con **cualquier** factura, tenga o no descuento.
- Lo mismo ocurre en el listado de contabilizadas (`listarFacturaCon.html:45` + `contabilizadasDeEmpresa`, `IFacturaDao.java:256-258`), en la búsqueda (`FacturaController.buscar`, l.414-448, consultas de `IClienteDao.java:31-39` sin `fetch`) y en la tabla de facturas de la ficha del cliente (`RestFacturaController.java:37-45`, `findByEmpresaIdAndClienteId` sin `fetch`).
- Origen: el commit `96b7f10` cambió las consultas antiguas con `@EntityGraph(items)` (`findByvenviadoagestor`, `IFacturaDao.java:271-279`) por las nuevas filtradas por empresa, pero sin cargar las líneas.

### Sospecha del NPE en `ItemFactura.java:56`: descartada
`Producto.descuento` es un `int` primitivo (`models/entity/Producto.java:54`, getter l.115), así que `producto.getDescuento()` nunca devuelve null. (Si en producción hubiera filas de `productos` con `descuento` a NULL, fallaría al cargar el producto con `PropertyAccessException`, no en esa línea; ver la consulta de diagnóstico en el reparto de dev-bd.) Aun así, `calcularImporte()` debe protegerse para líneas sin producto ni snapshot (ya lo hace) y para `items == null` en `Factura`.

### Otros fallos encontrados en el recorrido completo

| # | Fichero:línea | Fallo | Se arregla en esta fase |
|---|---|---|---|
| F1 | `Factura.java:141-154` | `getTotal()` sobrescribe el getter de Lombok y devuelve la **base calculada desde las líneas**; el campo `total` guardado (base + IVA − retención, lo pone `FacturaFiscalService.calcularImpuestos`, l.107-113) nunca se lee desde Java. Lo que se guarda y lo que se muestra no coinciden. El listado muestra la base sin IVA bajo el título "Total". | Sí |
| F2 | `FacturaFiscalService.java:88, 108, 117` · `FacturaPdfService.java:111-112, 117` · `FacturaController.java:190, 198` · `form.html:448, 459` | Todos usan `getTotal()` como "base". Al corregir F1 hay que cambiarlos a un método explícito de base imponible. | Sí |
| F3 | `templates/factura/form.html:459` | El total en pantalla calcula la retención como `total * retencionIrpf / 100` sin redondear; el servicio y el PDF la redondean a 2 decimales (`FacturaFiscalService.java:115-120`). Puede diferir en un céntimo del PDF. | Sí |
| F4 | `FacturaPdfService.java:117` | "TOTAL A PAGAR" solo se pinta si `ivaTotal != null`: las facturas antiguas sin cuota guardada salen sin total al regenerar el PDF. | Sí |
| F5 | `GestorService.java:44` (`zipDocumentacion`) | Al enviar al gestor **regenera** el PDF (`facturaPdfService.generar(f)`) en vez de usar el PDF emitido guardado (`pdfEmitido`), que es el que se entrega al cliente (`FacturaController.java:170`). El gestor podría recibir un PDF distinto del emitido. | Sí |
| F6 | `IFacturaDao.java:271-283, 291-299` | Métodos **sin filtro de empresa** y sin uso (comprobado con grep): `findByvenviadoagestor`, `findByvenviadoagestorS`, `findFacturaByClientid`, `count()` (sobrescrito con `@Query` sobre toda la tabla), `findTotalFacturas`, `findTotalFacturasEnPeriodo`. Solo los protegería el filtro de Hibernate. | Sí (se eliminan) |
| F7 | `FacturaController.java:125, 145` | `PageRequest.of(page, 4)` sin orden: 4 facturas por página y orden no determinista. | Sí: 10 por página, más recientes primero |
| F8 | `FacturaController.java:427` | La búsqueda pagina con la URL `/listarFactura`, que no existe; debe ser `/facturas/listarFacturasSinContabilizar` (o mantener la búsqueda). | Sí (URL corregida) |
| F9 | `templates/ver.html:516, 534` (ficha del cliente) | La tabla de facturas muestra el `id` en vez del nº de factura y tiene un botón "Editar" a `/facturas/formEditar/{id}`, ruta que no existe (y una factura emitida no se edita). | Sí |
| F10 | `RestFacturaController.java:36` | `PageRequest.of(page, Integer.MAX_VALUE)`: carga todas las facturas del cliente; con la carga de líneas por lotes es asumible. | No (fase 2) |
| F11 | `FacturaController.java:100-104, 190, 202-204` | Campos de instancia (`total`, `anticipo`, `fechadefactura`, `date`) en un controlador singleton: estado compartido entre peticiones. `date` del listado de contabilizadas se fija al arrancar. | No (fase 2) |
| F12 | `templates/factura/ver.html` | Plantilla sin uso (`ver` devuelve `factura/form`) que referencia `factura.totalIva` (no existe). Solo la usa `FacturaVerTemplateTest`. | No (fase 2) |
| F13 | `RestClienteController.java:61-75` | `/api/cliente/ver/{id}` recorre `c.getPedido()` y `c.getFacturas()` fuera de transacción: mismo `LazyInitializationException`. No lo usa ninguna plantilla. | No (fase 2) |
| F14 | `FacturaController.java:56, 194` | `@SessionAttributes("factura")` guarda en sesión la factura que se está viendo. | No (fase 2) |

Lo que se ha comprobado y **funciona**: crear factura (validaciones fiscales, snapshot de líneas en `FacturaController.java:336-343`, numeración por empresa, PDF emitido guardado), ver factura (control de empresa en l.181-184), PDF (`/facturas/pdf/{id}` con control de empresa y PDF original), enviar/reenviar al gestor (filtra por empresa en `GestorService.java:34-39`, no marca como contabilizada si falla el correo), eliminar (no deja borrar facturas numeradas).

## Alcance

**Entra**
- Arreglar los listados de sin contabilizar, contabilizadas, búsqueda y facturas de la ficha del cliente (sin `LazyInitializationException`).
- Un único cálculo de importes en la entidad: base imponible y total a pagar; usarlo en listado, pantalla, PDF y JSON de la ficha del cliente (F1–F4).
- Enviar al gestor el PDF emitido (F5).
- Quitar consultas de `IFacturaDao` sin filtro de empresa y sin uso (F6).
- Orden y tamaño de página de los listados (F7), URL de paginación de la búsqueda (F8), tabla de facturas de la ficha del cliente (F9).
- Tests que reproducen el fallo, de cálculo y de aislamiento por empresa.

**No entra (fase 2 / propuesta)**
- F10–F14.
- Cambiar importes ya guardados en la base de datos. **No hay script SQL en esta fase**: no cambia el esquema ni los datos. Si en fase 2 hiciera falta, sería `V1010__...sql` (V1008 reservado por el PR #131, V1009 ya existe).
- Rediseño visual de los listados más allá de las celdas citadas.
- Las búsquedas con filtros de fecha/lugar (`buscarCon`, no se llega desde la interfaz).

## Criterios de aceptación
1. `GET /facturas/listarFacturasSinContabilizar` devuelve 200 y cada fila tiene la celda Total y las acciones "Ver" y "Enviar al gestor", también para: factura sin líneas, factura con líneas sin snapshot (`precioEmitido` null) y producto con descuento 0, y factura con `total` guardado a null.
2. `GET /facturas/listarFacturasContabilizadas` cumple lo mismo con las acciones "Ver" y "Reenviar".
3. Con `open-in-view=false` y sin transacción abierta, las facturas devueltas por los métodos de servicio de los listados (`findByvenviadoagestor`, `findByvenviadoagestorS`, `findByClienteAndProveedorAndTipo`, `findFacturaByIdPage`) permiten llamar a `getTotalAPagar()` y `getBaseImponible()` sin excepción.
4. `Factura.getBaseImponible()` = suma de `ItemFactura.calcularImporte()` de las líneas (0 si no hay líneas o `items` es null).
5. `Factura.getTotalAPagar()` **se calcula** y no se confía en el `total` guardado: `base + cuota − retención`, redondeado a 2 decimales con `HALF_UP`, igual que `FacturaFiscalService.calcularImpuestos`. Cuota = `ivaTotal` si no es null; si es null y hay `iva`, base × iva / 100 redondeado; si no, 0. Retención = base × `retencionIrpf` / 100 redondeado (0 si null). Solo si la factura no tiene líneas (base 0) y hay `total` guardado, se devuelve el guardado. (Revisado tras PR #135, ver "Decisión: total a pagar calculado".)
6. Para una factura creada con base 100 €, IVA 21 % e IRPF 15 %: total guardado = 106,00 €; el listado, la pantalla de la factura (`gran_total`), el PDF ("TOTAL A PAGAR") y el JSON de `/api/factura/listarPorCliente` muestran 106,00.
7. `Factura.getTotal()` devuelve el valor guardado en la columna `total` (getter de Lombok); ningún código de la aplicación usa `getTotal()` como base imponible.
8. El PDF regenerado de una factura antigua sin `ivaTotal` muestra "TOTAL A PAGAR" (con cuota 0 si tampoco tiene `iva`).
11. Factura 68 de producción: base 56,00, `ivaTotal` 11,76 y `total` guardado 56,00 → listado, pantalla (`gran_total`/`totalConImpuestos`) y PDF muestran 67,76. Factura sin líneas con `total` guardado 121,00 → 121,00.
9. Al enviar al gestor una factura con `pdfEmitido`, el ZIP contiene exactamente esos bytes; si no tiene `pdfEmitido`, se genera como hoy.
10. Aislamiento: con dos empresas A y B, `pendientesDeEmpresa(A)` y `contabilizadasDeEmpresa(A)` solo devuelven facturas de A; con el tenant de A, el servicio no devuelve facturas de B en listados, búsqueda ni `findFacturaById`; `enviarFacturas(A, [id de B])` no envía ni marca la factura de B.
11. `IFacturaDao` ya no tiene los métodos de F6 y el proyecto compila.
12. Los listados muestran 10 facturas por página, la más reciente (id mayor) primero.
13. En la ficha del cliente, la tabla de facturas muestra el nº de factura (o el id si no tiene) y no tiene botón "Editar".
14. `mvn -B -ntp test` en verde (CI de GitHub Actions).

## Reparto (orden: dev-bd → dev-backend → dev-frontend)

### dev-bd
Ficheros: `models/entity/Factura.java`, `models/entity/ItemFactura.java`, `models/dao/IFacturaDao.java`, `docs/proyecto/bd.md`.
1. `Factura.java`:
   - Quitar el `getTotal()` personalizado (l.141-150) para que Lombok genere el getter del campo `total`.
   - Añadir `getBaseImponible()` (suma de `calcularImporte()`, null-safe con `items == null`).
   - Añadir `getTotalAPagar()` según el criterio 5 (BigDecimal, 2 decimales, `HALF_UP`; retención = base × `retencionIrpf` / 100 redondeada a 2 decimales, como `FacturaFiscalService.retencion`).
   - `getSubTotal()` pasa a devolver `getBaseImponible()` y se marca `@Deprecated` (lo usan JSON y plantillas antiguas).
   - Añadir `@org.hibernate.annotations.BatchSize(size = 50)` a `items` para que la carga de líneas de una página sea en pocas consultas.
   - Ningún cambio de columnas: `ddl-auto` no toca el esquema.
2. `ItemFactura.java`: sin cambio de lógica; solo comprobar que `calcularImporte()` sigue devolviendo 0 sin producto ni snapshot.
3. `IFacturaDao.java`: eliminar los métodos de F6 (l.269-283 incluida la constante `em`, y l.291-299). Comprobar con grep que nadie los usa.
4. `docs/proyecto/bd.md`: documentar `getBaseImponible`/`getTotalAPagar` y añadir **consultas de diagnóstico de solo lectura** para que Juanma las ejecute si quiere (no se ejecutan desde aquí): facturas con `total` null; facturas cuyo `total` difiere más de 0,01 de base + `iva_total` − retención; líneas sin `precio_emitido`; productos con `descuento` null.

### dev-backend
Ficheros: `models/service/ClienteServiceImpl.java`, `models/service/FacturaFiscalService.java`, `models/service/FacturaPdfService.java`, `models/service/GestorService.java`, `controllers/FacturaController.java`, `controllers/RestFacturaController.java`.
1. `ClienteServiceImpl.java`: `findByvenviadoagestor`, `findByvenviadoagestorS` (l.222-230), `findByClienteAndProveedorAndTipo` (l.249-252) y `findFacturaByIdPage` (l.140-143) pasan a `@Transactional(readOnly = true)` e inicializan las líneas y su producto antes de devolver (helper privado, p. ej. `inicializarLineas(Page<Factura>)` con `Hibernate.initialize(f.getItems())` y el producto de las líneas sin snapshot). Siguen filtrando por `empresaActual()`.
2. `FacturaFiscalService.java`: l.88, 108 y 117 usan `getBaseImponible()` en lugar de `getTotal()`.
3. `FacturaPdfService.java`: l.111-112 usan `getBaseImponible()`; "TOTAL A PAGAR" (l.117) siempre, con `getTotalAPagar()` (criterio 8); cuota 0 si `ivaTotal` es null.
4. `GestorService.java:44`: en el ZIP usar `f.getPdfEmitido()` si no es null; si no, `facturaPdfService.generar(f)`.
5. `FacturaController.java`:
   - l.125 y l.145: `PageRequest.of(page, 10, Sort.by(Sort.Direction.DESC, "id"))`.
   - l.190 y l.198: `totalConImpuestos` = `factura.getTotalAPagar()`; `total` = `getBaseImponible()`.
   - l.427: URL del `PageRender` de la búsqueda a `/facturas/listarFacturasSinContabilizar`.
6. `RestFacturaController.java:45`: `subTotal` pasa a `f.getTotalAPagar()` (se mantiene la clave por compatibilidad con `ver.html`) y añadir `nfactura`.

### dev-frontend
Ficheros: `templates/factura/listarFactura.html`, `templates/factura/listarFacturaCon.html`, `templates/factura/form.html`, `templates/ver.html`.
1. `listarFactura.html:89` y `listarFacturaCon.html:45`: pintar `factura.totalAPagar` en lugar de `factura.subTotal`.
2. `form.html:448` (Base imponible en modo vista): `factura.baseImponible`. `form.html:459` (`gran_total` en modo vista): `factura.totalAPagar`. No tocar el cálculo en JavaScript del modo creación.
3. `templates/ver.html` (ficha del cliente, ~l.516 y l.534): columna "N° Factura" con `nfactura` (o `id` si viene vacío) y quitar el botón "Editar".

## Pruebas (JUnit, H2 en memoria, perfil de test)
Añadir:
- `src/test/java/.../models/entity/FacturaTotalesTest.java` (unitario): base con líneas con snapshot, con línea sin snapshot y producto con descuento 0, sin líneas, `items` null; `getTotalAPagar()` con `total` guardado y con `total` null (base 100, IVA 21, IRPF 15 → 106,00); coincide con `FacturaFiscalService.calcularImpuestos`.
- `src/test/java/.../models/dao/FacturaDaoJpaTest.java` (`@DataJpaTest`): aislamiento de `pendientesDeEmpresa`, `contabilizadasDeEmpresa`, `findByEmpresaIdAndClienteId` y `findByIdAndEmpresaId` con dos empresas (criterio 10), y orden por id descendente.
- `src/test/java/.../models/service/FacturaListadoServiceTest.java`: reproduce el fallo. `@DataJpaTest` + `@Import(ClienteServiceImpl.class)` con `@MockBean` para el resto de dependencias del servicio, y `@Transactional(propagation = Propagation.NOT_SUPPORTED)` en la clase para que, como en producción, no haya sesión abierta al leer el resultado. Con `TenantContext` de la empresa A: llamar a los cuatro métodos del criterio 3 y a `getTotalAPagar()` sobre cada factura sin excepción; no aparecen facturas de B. Antes del arreglo debe fallar con `LazyInitializationException`. Limpiar `TenantContext` en `@AfterEach`.
- Test de plantilla (patrón de `FacturaVerTemplateTest`): renderizar la fila de `listarFactura.html` y `listarFacturaCon.html` con una factura sin líneas y `total` = 121,0 y comprobar que salen "121,00" y los enlaces `/facturas/ver/{id}` y `/facturas/contabilizar/{id}` (o `/facturas/reenviar-gestor/{id}`).

Ampliar:
- `FacturaFiscalServiceTest.calculaIvaYRetencionSoloCuandoSeIndica` (l.39 y l.44): la base se comprueba con `getBaseImponible()` (180,0) y el total con `getTotal()` = 190,8.
- `FacturaPdfServiceTest`: PDF de factura sin `ivaTotal` contiene "TOTAL A PAGAR"; con base 100/IVA 21/IRPF 15 contiene 106,00.
- `GestorPdfExportTest`: factura con `pdfEmitido` → el ZIP contiene esos bytes; `enviarFacturas` con id de otra empresa no envía ni marca.

## Riesgos y dudas
- **Facturas antiguas**: las emitidas antes de `FacturaFiscalService` pueden tener `total` guardado con otro criterio (lo rellenaba el JavaScript del formulario) o a null. Con esta spec el listado calcula el total (base + IVA − retención) y solo usa lo guardado en facturas sin líneas; **no se modifica ningún importe en la base de datos**. Las consultas de diagnóstico de `bd.md` permiten ver cuántas no cuadran.
- ~~**Pregunta para Juanma (no bloquea)**: si alguna factura antigua tiene un total guardado que no coincide con base + IVA − retención, ¿qué se muestra? Propuesta: mostrar el total guardado.~~ **Resuelta, ver la decisión siguiente.**
- **Decisión: total a pagar calculado (tras PR #135)**. Juanma delegó la decisión en el jefe de proyecto. Se calcula base + cuota de IVA − retención y **no se confía en el total guardado** (criterio 5). Motivo: la factura 68 en producción tiene `ivaTotal` 11,76 y `total` guardado 56,00 (base 56,00, una línea con snapshot); con "el total guardado gana" (bc9da85) el listado y la pantalla mostraban 56,00 € en vez de 67,76 €, que es lo que se veía antes del PR. Hay más facturas antiguas con el total guardado sin IVA. Solo las facturas sin líneas usan el total guardado. No se cambian datos ni esquema; `getTotal()` sigue devolviendo la columna. El dashboard suma la columna `total` guardada y puede no coincidir en esas facturas (consulta de diagnóstico 2 de `bd.md`); corregirlo, si se quiere, es fase 2.
- **Confirmación en producción**: la causa se confirma por código y la reproducirá el test; si Juanma quiere, puede comprobar en el log de Heroku que aparece `LazyInitializationException ... Factura.items` al abrir el listado. No es necesario para avanzar.
- **Cambio de semántica de `getTotal()`**: pasa de "base calculada" a "total guardado". Por eso se cambian todos sus usos en el mismo PR (F2) y se revisa con grep que no queda ninguno (`getTotal()` de `Albaran`, `Pedido` y presupuestos no se tocan).
- **PRs abiertos**: el PR #131 (P-126) no toca ficheros de facturas; esta spec no depende de él. P-116 (PR #124) ya está en master.
- **Rendimiento**: con `@BatchSize` la página carga las líneas en pocas consultas; la ficha del cliente sigue cargando todas sus facturas (F10, fase 2).
- Sin cambios de esquema, credenciales ni configuración de Heroku.
