# P-140 · Facturas fase 2: panel de inicio con el total con IVA, cuota de IVA en el PDF y resto de la revisión (issue #140)

## Objetivo
Que el panel de inicio sume las facturas igual que el listado, la pantalla y el PDF (**base imponible + IVA − retención IRPF**), que el PDF regenerado de una factura siempre pinte la cuota de IVA que suma en el total, y cerrar los puntos pendientes F10–F14 de `P-133-facturas.md` que aportan algo sin riesgo.

Continuación de #133 (fase 1: PR #135 y #137) y de #139. Decisión de Juanma en el issue (punto 1): **OK** a que el panel use base + IVA − retención. El issue no tiene comentarios; no hay más decisiones registradas.

## Estado actual (verificado en `origin/master` ceeaccc)

### Punto 1 · Panel de inicio
- El panel es `GET /admin/dashboard-gestion` (`controllers/AdminDashboardController.java:28`), plantilla `templates/admin/dashboard_gestion.html`.
- Usa tres métodos de `models/service/DashboardServiceImpl.java`, todos sobre la columna `total` guardada:
  - `getFacturacionTotal()` (l.30-35) → `IFacturaDao.totalDeEmpresa` (`models/dao/IFacturaDao.java:20-21`: `select coalesce(sum(f.total), 0) ... where f.empresa.id = ?1`). Se pinta en la tarjeta "Facturación Total" (`dashboard_gestion.html:306`).
  - `getFacturacionMesTotal(inicio, fin)` (l.106-111) → `IFacturaDao.totalDeEmpresaEnPeriodo` (`IFacturaDao.java:22-23`, filtro `f.createAt between ?2 and ?3`). Alimenta "Beneficio Este Mes" = facturación del mes − compras del mes (`AdminDashboardController.java:57-58`, `dashboard_gestion.html:344-345`).
  - `getFacturacionDia(inicio, fin)` (l.88-93) → la misma consulta, 7 veces, para la serie "ventas" del gráfico de 7 días (`AdminDashboardController.java:81-85`).
- `Factura.total` (`models/entity/Factura.java:108`) en facturas antiguas no lleva IVA (factura 68: base 56,00, `ivaTotal` 11,76, `total` 56,00). El listado, la pantalla y el PDF usan `Factura.getTotalAPagar()` (`Factura.java:174-190`), que calcula base + cuota − retención y solo usa `total` en facturas sin líneas. Por eso **el panel no coincide con el listado** (también lo anota `docs/proyecto/bd.md:206`).
- `getBaseImponible()` (`Factura.java:150-164`) suma `ItemFactura.calcularImporte()` (`models/entity/ItemFactura.java:48-59`: snapshot `precioEmitido`/`descuentoEmitido` si hay; si no, precio y descuento actuales del producto).
- Cargar entidades `Factura` para sumar en Java **no vale**: `Factura.pdfEmitido` (`Factura.java:84-85`, `bytea`) es un campo básico que se carga con la entidad; sumar todas las facturas de la empresa en cada visita al panel traería todos los PDF.
- Todas las consultas del panel filtran por `empresaActual()` (`DashboardServiceImpl.java:142-146`, lanza `AccessDeniedException` sin tenant).

### Punto 4 · Cuota de IVA en el PDF
- `models/service/FacturaPdfService.java:114`: la línea de cuota solo se pinta si `factura.getIvaTotal() != null`. Pero `TOTAL A PAGAR` (l.118) usa `getTotalAPagar()`, que, si `ivaTotal` es null y hay `iva`, suma base × iva / 100 (`Factura.java:182-183`). Resultado: en una factura con `iva` = 21 y `ivaTotal` null, el PDF pinta base 56,00 y TOTAL A PAGAR 67,76 sin ninguna línea que explique los 11,76.
- Además, en l.114 la etiqueta para particulares es `"IVA " + factura.getIva() + " % · cuota"`: si `iva` es null y `ivaTotal` no, sale "IVA null % · cuota".
- Solo afecta al PDF **regenerado**: `/facturas/pdf/{id}` devuelve el `pdfEmitido` guardado si existe (`controllers/FacturaController.java:177`); el PDF emitido no se toca (documento entregado al cliente). Las facturas antiguas no tienen `pdfEmitido` y se regeneran siempre.
- La vista de detalle (`templates/factura/detalle.html:149-151`, P-139) ya calcula la cuota con la misma regla que `getTotalAPagar()` y la pinta: no tiene el fallo.

### Punto 3 · F10–F14 (de `P-133-facturas.md`)
| # | Estado actual (fichero:línea) | Propuesta |
|---|---|---|
| F10 | `controllers/RestFacturaController.java:36`: `PageRequest.of(page, Integer.MAX_VALUE)` para las facturas de la ficha del cliente. Ya filtra por empresa y carga líneas por lotes (`ClienteServiceImpl.findFacturaByIdPage`, `models/service/ClienteServiceImpl.java:143-145` + `inicializarLineas` l.243-262; `@BatchSize(50)` en `Factura.items`, `Factura.java:46`). La tabla de `templates/ver.html:514-520` es DataTables en cliente y espera todas las filas. | **Fuera.** Un cliente de un taller tiene pocas facturas; paginar en servidor obliga a reescribir la tabla de `ver.html` (DataTables `serverSide`) sin beneficio visible. Reabrir solo si aparece un cliente con cientos de facturas. |
| F11 | `FacturaController.java:101-105`: campos de instancia `fechadefactura`, `total`, `anticipo` (sin uso tras P-139) y `date = new Date()` fijado al arrancar, que se pasa al modelo en `listarB` (l.157). Ninguna plantilla usa `${date}` (grep en `templates/factura/`). | **Entra.** Borrar los cuatro campos y la l.157. Riesgo nulo. |
| F12 | `templates/factura/ver.html` sin uso (solo `FacturaVerTemplateTest`); con P-139 también quedan muertas las ramas `modoVista` de `form.html`. | **Fuera.** P-139 lo asignó a la revisión general #138; se limpia allí junto con sus tests. |
| F13 | `controllers/RestClienteController.java:46-80`: `GET /api/cliente/ver/{id}` recorre `c.getPedido()` (l.61) y `c.getFacturas()` (l.71) fuera de transacción (`open-in-view=false`) → `LazyInitializationException` (500); además pinta `f.getSubTotal()` (l.74) = base sin IVA. Ninguna plantilla lo llama hoy (grep `api/cliente` en `src/main/resources`), pero el issue pide "con el total a pagar" y P-134 lo cubre en sus permisos. | **Entra.** Ver cambios. |
| F14 | `FacturaController.java:57`: `@SessionAttributes("factura")`. El alta depende de ello: `GET /facturas/form/{clienteId}` deja en sesión la factura con `dfechaAlbaran`, `tipoPedido`, `nifCliente`, etc. (l.203-237) y `POST /facturas/form` la completa y la cierra con `status.setComplete()` (l.376). `ver` también deja la factura vista en sesión, pero `guardar` ya rechaza facturas con `id`/`nfactura`/`serieFactura` (l.279-282). | **Fuera.** Quitarlo cambia el binding del alta (campos que hoy vienen de la sesión y no del formulario) y no hay fallo visible: el riesgo es mayor que lo que aporta. Si se quiere, que entre en #138 con pruebas del alta completa. |
| "Rendimiento de los listados" | Listados a 10 por página con orden (`FacturaController.java:108-109`), cliente con `join fetch`, líneas por lotes (`@BatchSize`). Queda una consulta por producto en líneas **sin snapshot** (`inicializarLineas`, `ClienteServiceImpl.java:255-258`; `Producto` no tiene `@BatchSize`, `models/entity/Producto.java:15-21`). | **Entra, pequeño:** `@BatchSize(size = 50)` a nivel de clase en `Producto`. Solo agrupa la carga de proxies; no cambia esquema ni resultados. |

### Punto 2 · Facturas antiguas que no cuadran
**Bloqueado — necesita a Juanma.** Él ejecuta en Heroku las consultas de diagnóstico de solo lectura de `docs/proyecto/bd.md` (sección "Consultas de diagnóstico", l.214 en adelante) y decide caso a caso. Esta spec **no** incluye scripts de datos; si hace falta corregir datos será un `V1010__...sql` (reservado, `bd.md:105`) en una tarea aparte, revisado por Juanma. Con los puntos 1 y 4, la aplicación ya muestra lo mismo en todas partes sin tocar datos.

## Alcance
**Entra**
- Punto 1: el panel (total, mes y gráfico de 7 días) suma `getTotalAPagar()` por factura, con una consulta nueva de solo lectura que no carga entidades.
- Punto 4: el PDF regenerado pinta la cuota de IVA siempre que entre en el total.
- F11, F13 y `@BatchSize` en `Producto`.
- Un único sitio para la regla de cálculo (métodos estáticos en las entidades), usado por las entidades y por el panel.
- Tests (incluida la factura tipo 68 con `%` de IVA y sin cuota guardada).

**No entra**
- Punto 2 (bloqueado, ver arriba). Ningún cambio de datos ni de esquema; ningún script SQL.
- F10, F12, F14 (motivos en la tabla).
- Cambiar el criterio de fechas del panel (sigue `createAt`, fecha de alta; ver Riesgos).
- Tocar `pdfEmitido` de facturas ya emitidas, `detalle.html`, listados o plantillas.
- `docs/proyecto/backend.md` y `bd.md` se actualizan en el mismo PR (notas al final).

## Criterios de aceptación
1. **Panel = listado.** Para una empresa con estas facturas, `DashboardServiceImpl.getFacturacionTotal()` devuelve la suma de `getTotalAPagar()` de cada una, redondeada a 2 decimales:
   - F68: una línea con snapshot 56,00 × 1, `iva` 21, `ivaTotal` 11,76, `total` guardado 56,00 → 67,76.
   - F68b (**tipo 68 sin cuota guardada**): una línea 56,00 × 1, `iva` 21, `ivaTotal` null, `total` guardado 56,00 → 67,76.
   - Sin líneas, `total` guardado 121,00 → 121,00.
   - Base 100, `iva` 21, `ivaTotal` 21,00, `retencionIrpf` 15 → 106,00.
   - Línea **sin snapshot**: producto precio 50, descuento 10, cantidad 2, sin IVA → 90,00.
   - Total esperado: 452,52. Una factura de otra empresa con cualquier importe no cuenta.
2. `getFacturacionMesTotal(inicio, fin)` y `getFacturacionDia(inicio, fin)` aplican la misma regla y solo cuentan facturas con `createAt` en el intervalo y de la empresa actual; una factura con `createAt` fuera del intervalo no cuenta.
3. El cálculo del panel no carga entidades `Factura` (no lee `pdf_emitido`): la consulta nueva es una proyección (constructor JPQL o `Object[]`) con los campos de importe de la factura y de cada línea.
4. La regla está en un solo sitio: `Factura.getTotalAPagar()` y el panel llaman al mismo método estático; `ItemFactura.calcularImporte()` y el panel, al mismo método estático de importe de línea. Para cada factura del criterio 1, el valor del panel por factura es **idéntico** (`assertEquals` exacto) al de `getTotalAPagar()` de la entidad.
5. Sin facturas, los tres métodos devuelven 0,0 (no null). Sin tenant, lanzan `AccessDeniedException` como hoy.
6. `IFacturaDao` ya no tiene `totalDeEmpresa` ni `totalDeEmpresaEnPeriodo` (grep en `src/main` y `src/test` sin resultados) y el proyecto compila.
7. **PDF.** El PDF generado por `FacturaPdfService.generar` para F68b (`iva` 21, `ivaTotal` null, particular) contiene una línea de cuota con "11,76" y "TOTAL A PAGAR" con "67,76"; para empresa (no particular), la línea "Cuota de IVA" con "11,76". Se cumple: base + cuota pintada − retención pintada = TOTAL A PAGAR para F68, F68b y la de 100/21/15.
8. El PDF con `ivaTotal` 11,76 e `iva` null no contiene el texto "null"; la etiqueta es "Cuota de IVA".
9. Factura sin `iva` ni `ivaTotal`: el PDF no pinta línea de cuota (como hoy) y TOTAL A PAGAR = base − retención.
10. `GET /facturas/pdf/{id}` de una factura con `pdfEmitido` sigue devolviendo exactamente esos bytes (sin cambios).
11. **F13.** `GET /api/cliente/ver/{id}` de un cliente de la empresa actual devuelve 200 sin transacción abierta, con `pedidos` (npedido, ref, estado) y `facturas` con `id`, `nfactura`, `total` = `totalAPagar` y `totalAPagar` (F68 → 67,76). Solo incluye pedidos y facturas de la empresa actual. Cliente de otra empresa o inexistente → 404 (hoy devuelve `null` con 200).
12. **F11.** `FacturaController` no tiene campos `fechadefactura`, `total`, `anticipo` ni `date`; `listarB` no añade `date` al modelo; los tests de listados siguen pasando.
13. `Producto` lleva `@org.hibernate.annotations.BatchSize(size = 50)` a nivel de clase; sin cambios de columnas.
14. Sin cambios de datos ni de esquema. `mvn -B -ntp test` en verde y CI en verde.

## Cambios por punto

### Punto 1 · Panel
1. **Regla única (entidades, sin columnas nuevas)**
   - `ItemFactura`: método `public static double importe(Integer cantidad, Double precioEmitido, Double descuentoEmitido, Double precioProducto, Integer descuentoProducto)` con la lógica actual de `calcularImporte()` (snapshot si `precioEmitido` y `cantidad` no son null; si no, producto; `descuentoProducto` null = 0; 0,0 si falta precio o cantidad). `calcularImporte()` delega en él pasando `producto.getPrecio()` y `producto.getDescuento()`.
   - `Factura`:
     - `public static BigDecimal calcularCuotaIva(BigDecimal base, Double iva, Double ivaTotal)`: `ivaTotal` si no es null; si no, base × iva / 100 a 2 decimales `HALF_UP` si `iva` no es null; si no, `null`.
     - `public static double calcularTotalAPagar(double base, Double total, Double iva, Double ivaTotal, Double retencionIrpf)`: exactamente la lógica actual de `getTotalAPagar()` (l.174-190), con cuota null = 0.
     - `getTotalAPagar()` delega en `calcularTotalAPagar(getBaseImponible(), total, iva, ivaTotal, retencionIrpf)`.
     - Nuevo getter `getCuotaIva()` → `Double` (`calcularCuotaIva(...)`, null si no hay ni `iva` ni `ivaTotal`). Lo usa el PDF (punto 4). Cuidado: es un getter nuevo, así que aparece en el JSON si alguien serializa `Factura` entera; no hay endpoints que lo hagan (los REST construyen `Map`).
2. **Consulta nueva (dev-bd)** en `IFacturaDao`, proyección por línea (una fila por línea; facturas sin líneas salen con una fila de línea nula por el `left join`):
   ```java
   @Query("select new com.bolsadeideas.springboot.app.models.dto.LineaTotalFactura(f.id, f.total, f.iva, f.ivaTotal, f.retencionIrpf, i.cantidad, i.precioEmitido, i.descuentoEmitido, p.precio, p.descuento) "
        + "from Factura f left join f.items i left join i.producto p where f.empresa.id = ?1 order by f.id, i.id")
   List<LineaTotalFactura> lineasParaTotalesDeEmpresa(Long empresaId);
   // ...EnPeriodo(Long empresaId, Date desde, Date hasta) con "and f.createAt between ?2 and ?3"
   ```
   - DTO nuevo `models/dto/LineaTotalFactura.java` (constructor con esos 10 argumentos; `p.descuento` llega como `Integer` y puede ser null si el producto no existe).
   - Se eliminan `totalDeEmpresa` y `totalDeEmpresaEnPeriodo` (único uso: `DashboardServiceImpl`).
   - Si el constructor JPQL da problemas con el tipo de `p.descuento` (`int` primitivo en la entidad), alternativa aceptada: devolver `List<Object[]>` y mapear en el servicio.
3. **`DashboardServiceImpl`** (dev-backend): helper privado `sumarTotalesAPagar(List<LineaTotalFactura>)` que agrupa por `facturaId` (respetando el orden), suma la base con `ItemFactura.importe(...)` y aplica `Factura.calcularTotalAPagar(...)` por factura; acumula en `BigDecimal` y devuelve `Double` a 2 decimales. `getFacturacionTotal`, `getFacturacionMesTotal` y `getFacturacionDia` lo usan con la consulta correspondiente. Siguen `@Transactional(readOnly = true)` y con `empresaActual()`.
4. `AdminDashboardController` y `dashboard_gestion.html`: **sin cambios** (mismos nombres y tipos).

### Punto 4 · PDF
`FacturaPdfService.java:113-114`:
- Calcular `Double cuota = factura.getCuotaIva()`.
- Si `cuota != null`: pintar la línea con etiqueta `particular && factura.getIva() != null ? "IVA " + iva + " % · cuota" : "Cuota de IVA"` e importe `cuota`.
- La l.113 ("Tipo de IVA" para empresas) no cambia.
- No cambia nada más del PDF; `TOTAL A PAGAR` sigue con `getTotalAPagar()`.
- Excepción conocida: factura **sin líneas** con `total` guardado (base 0) → el total es el guardado y la cuota pintada es `ivaTotal` o 0,00; no se intenta reconstruir el desglose (son facturas antiguas sin líneas; ver Riesgos).

### Punto 3 · F11, F13, rendimiento
- **F11** (`FacturaController.java:101-105, 157`): borrar los campos y la línea del modelo. Revisar con grep que no queda ningún uso.
- **F13** (`RestClienteController.java:46-80`):
  - Cliente con `clienteService.findOne(id)` (ya filtra por empresa, `ClienteServiceImpl.java:84-86`); si es null → `ResponseEntity.notFound()` (cambiar el tipo de retorno a `ResponseEntity<Map<String, Object>>`).
  - Pedidos con `pedidoService.findAllByClienteIds(id)` (`PedidoServiceImpl.java:295-297`, filtra por empresa; solo se leen campos básicos), inyectando `PedidoService`.
  - Facturas con `clienteService.findFacturaByIdPage(id, PageRequest.of(0, Integer.MAX_VALUE, Sort.by(DESC, "id")))` (transaccional, filtra por empresa e inicializa líneas). Por factura: `id`, `nfactura`, `total` = `getTotalAPagar()` (se mantiene la clave) y `totalAPagar`.
  - No usar `c.getPedido()` ni `c.getFacturas()`.
- **Rendimiento**: `@BatchSize(size = 50)` en la clase `Producto`.

## Reparto (orden: dev-bd → dev-backend)

### dev-bd (pequeño: solo la consulta)
- `src/main/java/com/bolsadeideas/springboot/app/models/dto/LineaTotalFactura.java` (nuevo).
- `src/main/java/com/bolsadeideas/springboot/app/models/dao/IFacturaDao.java`: añadir `lineasParaTotalesDeEmpresa` y `lineasParaTotalesDeEmpresaEnPeriodo`; quitar `totalDeEmpresa` y `totalDeEmpresaEnPeriodo` (en el mismo PR que el cambio de `DashboardServiceImpl`, para que compile).
- `src/test/java/com/bolsadeideas/springboot/app/models/dao/FacturaDaoJpaTest.java`: casos de la consulta (ver Pruebas).
- `docs/proyecto/bd.md`: sustituir la nota de l.206 por la nueva consulta del panel; marcar en la sección de `IFacturaDao` los métodos eliminados.

### dev-backend (principal)
- `src/main/java/com/bolsadeideas/springboot/app/models/entity/ItemFactura.java`: `importe(...)` estático y delegación.
- `src/main/java/com/bolsadeideas/springboot/app/models/entity/Factura.java`: `calcularCuotaIva`, `calcularTotalAPagar`, `getCuotaIva`, delegación de `getTotalAPagar`. Sin columnas nuevas.
- `src/main/java/com/bolsadeideas/springboot/app/models/entity/Producto.java`: `@BatchSize(size = 50)` de clase.
- `src/main/java/com/bolsadeideas/springboot/app/models/service/DashboardServiceImpl.java`: suma con la proyección.
- `src/main/java/com/bolsadeideas/springboot/app/models/service/FacturaPdfService.java`: línea de cuota (l.113-114).
- `src/main/java/com/bolsadeideas/springboot/app/controllers/RestClienteController.java`: F13.
- `src/main/java/com/bolsadeideas/springboot/app/controllers/FacturaController.java`: F11.
- Tests (ver Pruebas) y `docs/proyecto/backend.md` (notas al final).

### dev-frontend
No aplica: el panel, el detalle y los listados no cambian de plantilla.

## Pruebas (JUnit 5, H2 en memoria, perfil de test)
**Nuevas**
1. `src/test/java/com/bolsadeideas/springboot/app/models/service/DashboardFacturacionTest.java` (`@DataJpaTest` + `@Import(DashboardServiceImpl.class)`, `@MockBean IUploadFileService` como `FacturaDaoJpaTest`; `TenantContext` de la empresa A y limpieza en `@AfterEach`):
   - Crear las cinco facturas del criterio 1 en A y una en B. `getFacturacionTotal()` = 452,52.
   - **Panel = listado**: recargar cada factura de A con `IFacturaDao.findDetalleById` y comprobar que la suma de `getTotalAPagar()` es igual a lo que devuelve el panel (criterio 4).
   - Caso explícito **tipo 68 sin cuota guardada** (`iva` 21, `ivaTotal` null, `total` 56,00, una línea 56,00): sola en la empresa → 67,76 (no 56,00).
   - Periodo: mover el `createAt` de una factura a hace 2 meses con una actualización JPQL tras guardar (`@PrePersist` lo pisa al guardar), `em.flush()/clear()`; `getFacturacionMesTotal(inicioMes, finMes)` no la cuenta y `getFacturacionDia` del día de hoy sí cuenta las demás.
   - Empresa sin facturas → 0,0. Sin tenant → `AccessDeniedException`.
2. `src/test/java/com/bolsadeideas/springboot/app/controllers/RestClienteControllerTest.java` (unitario con Mockito, como `FacturaNavigationTest`): `ver` devuelve `facturas[0].total` = 67,76 para una F68; usa `findFacturaByIdPage` y `findAllByClienteIds` (verificar que no se llama a `getFacturas()`/`getPedido()` del cliente, p. ej. con un `Cliente` cuyo `getFacturas()` lanzaría); cliente null → 404.

**Ampliar**
3. `src/test/java/com/bolsadeideas/springboot/app/models/entity/FacturaTotalesTest.java`: `calcularTotalAPagar` estático = `getTotalAPagar()` para los casos existentes; `getCuotaIva()` → 11,76 con `ivaTotal`; 11,76 con `iva` 21 y base 56 sin `ivaTotal`; null sin ninguno.
4. `src/test/java/com/bolsadeideas/springboot/app/models/entity/ItemFacturaSnapshotTest.java`: `ItemFactura.importe(...)` = `calcularImporte()` con snapshot, sin snapshot (precio 50, descuento 10, cantidad 2 → 90,0), sin producto, `descuentoProducto` null.
5. `src/test/java/com/bolsadeideas/springboot/app/models/dao/FacturaDaoJpaTest.java`: `lineasParaTotalesDeEmpresa(A)` devuelve una fila por línea, una fila con campos de línea null para la factura sin líneas, ninguna de B; la variante de periodo respeta `createAt`.
6. `src/test/java/com/bolsadeideas/springboot/app/models/service/FacturaPdfServiceTest.java`: factura tipo 68 (`iva` 21, `ivaTotal` null, particular) → el texto contiene "11,76" y "67,76"; empresa → "Cuota de IVA" y "11,76"; `ivaTotal` 11,76 e `iva` null → no contiene "null"; sin `iva` ni `ivaTotal` → no contiene "Cuota de IVA" ni "· cuota". Revisar que `totalAPagarNoConfiaEnElTotalGuardadoSinIva` (l.177) y `totalAPagarSiempreAunqueNoHayaCuotaNiTotalGuardado` (l.133) siguen pasando.
7. Sin cambios y deben pasar: `FacturaNavigationTest`, `FacturaPdfAccessTest`, `FacturaListadoTemplatesTest`, `FacturaDetalleTemplateTest`, `FacturaListadoServiceTest`, `InventarioInformeControllerTest` (mockea `IDashboardService`) y el arranque de contexto.

## Riesgos y dudas
- **Punto 2 — Bloqueado, necesita a Juanma.** Ejecutar en Heroku las consultas 1-4 de `bd.md` (solo lectura) y decidir caso a caso. Sin eso no se escribe ningún `V1010`. No bloquea los puntos 1, 3 y 4.
- **Cifras del panel cambiarán** al desplegar: "Facturación Total", "Beneficio Este Mes" y el gráfico subirán en las facturas antiguas sin IVA en `total`. Es lo decidido, pero conviene avisar a los talleres.
- **Pregunta para Juanma (no bloquea):** "Beneficio Este Mes" = facturación **con IVA** − compras. El IVA cobrado no es ingreso del taller; con el cambio el "beneficio" sube por el IVA. Propuesta: mantenerlo así en esta tarea (es lo decidido para el panel) y, si quiere, que el beneficio use la base imponible en una tarea aparte.
- **Pregunta para Juanma (no bloquea):** el panel cuenta por `createAt` (fecha de alta en la aplicación), no por `dfechaFactura` (fecha de emisión). Casi siempre coinciden; se deja como está.
- **Coste del panel:** la proyección trae una fila por línea de factura de la empresa en cada visita (más 9 llamadas: total, mes y 7 días). Para el volumen de un taller es poco; si creciera, la alternativa es agregar la base en SQL por factura, a costa de duplicar en JPQL la regla de `calcularImporte()` (y vigilar la división entera `descuento / 100`).
- **Céntimos:** el panel y la entidad suman las líneas en `double` y redondean al final; se usa el mismo método estático y el mismo orden (`order by f.id, i.id`). Si la lista `items` de la entidad viniera en otro orden, la diferencia sería de orden 1e-12 y no cambia el redondeo salvo empates exactos en ,xx5. El test del criterio 4 lo comprueba con los casos reales.
- **PDF de facturas sin líneas** con `total` guardado: el total es el guardado y la cuota pintada puede no cuadrar con él. Son facturas antiguas; entran en el diagnóstico del punto 2.
- **PDF emitido:** no se regenera ni se modifica; el arreglo solo se ve en facturas sin `pdfEmitido` (las antiguas).
- **F13 cambia la respuesta** de cliente inexistente de 200 con cuerpo vacío a 404. No lo usa ninguna plantilla; se documenta en `backend.md`.
- **F10, F12, F14 fuera** por lo explicado en la tabla; F12 y F14 se proponen para #138.
- Sin cambios de esquema, datos, credenciales ni configuración de Heroku.

## Notas para los docs de área (en el mismo PR)
**backend.md** (sección "Facturas" y panel):
- Panel (`DashboardServiceImpl`): total, mes y 7 días suman `Factura.calcularTotalAPagar` por factura a partir de `IFacturaDao.lineasParaTotalesDeEmpresa[EnPeriodo]` (proyección, no carga `pdfEmitido`). Igual que listado, detalle y PDF.
- `Factura.getCuotaIva()`; reglas estáticas `Factura.calcularCuotaIva/calcularTotalAPagar` e `ItemFactura.importe`.
- PDF: la cuota se pinta siempre que haya `iva` o `ivaTotal`.
- `GET /api/cliente/ver/{id}`: pedidos y facturas de la empresa, `total` = total a pagar; 404 si el cliente no es de la empresa.
- Quitar F10–F14 de "Pendiente (fase 2)" (l.194): F11 y F13 hechos; F10 descartado; F12 y F14 a #138.

**bd.md**: ver reparto de dev-bd.
