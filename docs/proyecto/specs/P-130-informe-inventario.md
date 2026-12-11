# P-130 · Informe de Inventario en PDF: inventario valorado y stock bajo (issue #130, fase 1)

## Objetivo
Desde la página de Inventario, el taller descarga un PDF con su inventario valorado a precio de compra, agrupado por tipo de material, y la lista de productos con stock bajo. Sirve para el control interno y para el cierre de año de la gestoría. La valoración a precio por gramo sale en una columna opcional.

Decisiones de Juanma (comentario del 2026-12-09, "OK propuestas"):
- Un solo informe para control interno y cierre.
- Fase 1 en PDF. Fase 2 en Excel/CSV con Apache POI.
- Valoración a precio de compra, con columna opcional a precio por gramo.
- Sin envío automático.
- "Stock bajo" sigue siendo menos de 5 unidades hasta que exista el mínimo por producto de #125.

## Situación actual (código real, `origin/master` 90e9d2e)
Rutas Java relativas a `src/main/java/com/bolsadeideas/springboot/app/`.

- `controllers/InventarioController.java` (`/inventario`):
  - `dashboard` (línea 68) calcula la empresa con `empresaActual()` (`TenantContext.getCurrentTenant()`; si es null lanza `AccessDeniedException`).
  - Pinta `stockBajo = productoDao.findByEmpresaIdAndCantidadLessThan(empresaId, 5.0)` (línea 92), `totalProductos = productoDao.countByEmpresaId(empresaId)` (línea 106), y los KPI de compras y consumo de hoy, semana, mes y año.
  - `api/kpi` (línea 313) repite el recuento de stock bajo (`stockBajoCount`).
  - **No muestra hoy ningún valor del inventario**: no hay un total en euros con el que cuadrar el informe.
  - Lleva un `@Secured("ROLE_ADMIN")` que no hace nada (según P-134, C15, no hay `@EnableGlobalMethodSecurity`). La protección real es `SecurityConfig.java:50`: `/inventario/**` → `hasRole("ADMIN")`.
- `templates/inventario/dashboard.html`:
  - Decora `admin/admin_layout.html`.
  - Tiene una barra "Acciones rápidas" (líneas ~106-127) y la tarjeta de stock bajo (líneas ~320-340).
  - Los scripts de la página van en `layout:fragment="script"` (línea 436).
- `models/entity/Producto.java` (tabla `productos`, `@Filter tenantFilter`):
  - Campos: `cantidad` (Double, stock actual), `precioCompra` (Double, `@NotNull`, pero puede haber nulos antiguos), `precio` (precio de venta), `nproveedor`.
  - Campos de joyería: `tipoMaterial` (ORO/PLATA/PLATINO/OTRO, puede ser nulo), `pureza`, `unidadMedida` (GR/UDS/ML, por defecto `UDS`) y `precioPorGramo` (Double).
  - **Ninguna pantalla deja editar `tipoMaterial`, `pureza`, `unidadMedida` ni `precioPorGramo`**. `productos/materialForm.html` no los tiene.
  - Además, `MaterialController.guardar` (`POST /materiales/form`) enlaza la entidad entera: `@SessionAttributes("Materiales")` no coincide con el atributo `material`. Por eso, al editar un material, esos cuatro campos se pierden: los tres primeros quedan a null y `unidadMedida` vuelve a `UDS`. Ver Riesgos.
- `models/entity/CompraInventario.java` (`compras_inventario`): cantidad, `precioUnitario`, `precioTotal`, `fechaCompra`, lote (`codigoLote`, `pesoInicialGr`, `pesoActualGr`, `tipoMaterial`, `pureza`).
- `models/entity/MovimientoStock.java` (`movimientos_stock`):
  - `tipo`: ENTRADA, SALIDA, AJUSTE, CONSUMO_LOTE, MERMA, RECICLAJE_OUT, RECICLAJE_IN.
  - Además: `cantidad` (siempre positiva), `fecha` y `stockResultante` (copia del stock después del movimiento).
- `models/entity/LoteUso.java` (`lote_uso`): consumos de un lote.
- DAO:
  - `models/dao/IProductoDao.java` tiene métodos con empresa (`findByEmpresaId`, `countByEmpresaId`, `findByEmpresaIdAndCantidadLessThan`) y otros **sin empresa**, que no deben usarse (`findByCantidadLessThan`, `count()`).
  - `CompraInventarioRepository` y `MovimientoStockRepository` tienen consultas `...DeEmpresa` y otras sin empresa (`totalGastadoEnPeriodo`, `findByFechaBetween`, etc.).
- PDF:
  - `models/service/FacturaPdfService.java` y `models/service/PresupuestoPdfService.java` usan **OpenPDF** (`com.lowagie.text`): `Document` A4, `PdfPTable`, logo con `Image.getInstance(empresa.getLogo())` y moneda con `NumberFormat` es-ES.
  - El endpoint de referencia es `PresupuestoController.pdf` (`GET /presupuestos/pdf/{id}`): devuelve `ResponseEntity<byte[]>`, `application/pdf`, `inline`, `Cache-Control: private, no-store` y un 500 si falla con `IllegalStateException`.
  - Los tests de referencia son `PresupuestoPdfServiceTest` (`PdfReader` + `PdfTextExtractor`) y `PresupuestoAccessTest`.
  - **Se reutiliza esta técnica. No se añaden dependencias** (Jasper solo se usa para `pedido.jrxml`).
- `Empresa` tiene `nombre`, `nombreFiscal`, `cif`, `direccion` y `logo` (byte[]): lo necesario para la cabecera del PDF.

## ¿Se puede valorar a una fecha pasada? Análisis
Reconstruir el stock en una fecha F sería: stock(F) = `Producto.cantidad` actual − Σ(entradas posteriores a F) + Σ(salidas posteriores a F). **Con los datos de hoy no es fiable**:

1. **Hay cambios de stock que no dejan movimiento:**
   - `FacturaController.java:371-379` resta `cantidad` al facturar sin crear `MovimientoStock`.
   - El alta y la edición en `/materiales/form` fijan `cantidad` directamente.
2. **El signo de algunos tipos es ambiguo:**
   - `MERMA` es solo de auditoría: `InventarioJoyeriaService` dice que "el stock ya bajó al consumir el lote".
   - `AJUSTE` no tiene signo.
   - `RECICLAJE_OUT` no se usa en ningún sitio.
3. **No hay histórico de precios:** `Producto.precioCompra` se sobrescribe, así que tampoco se conoce el precio de compra que había en la fecha F.
4. `stockResultante` solo existe en los productos que tienen movimientos.

**Propuesta (provisional, a confirmar por Juanma):**
- En la fase 1 la fecha de valoración es **hoy**, en el momento de generar el informe. Se imprime con fecha y hora ("Inventario a 11/12/2026 10:32").
- Para tener cierres a una fecha pasada hay dos caminos, a decidir para la fase 2 (ver Dudas):
  - (a) que todo cambio de stock registre un movimiento con signo y, después, reconstruir;
  - (b) guardar una "foto de cierre" (tabla de líneas valoradas por empresa y fecha) cuando se genera el informe de cierre. Esta es más sencilla y es la que se recomienda.
- Para el cierre de año del 31/12, la recomendación práctica es generar el PDF ese mismo día o el primer día hábil, antes de registrar movimientos.

## Alcance
**Fase 1 (entra):**
- Botón "Generar informe" en `/inventario`, que abre un diálogo con estas opciones:
  - secciones: valorado (marcada) y stock bajo (marcada);
  - casilla "Añadir valor a precio por gramo";
  - fecha mostrada como "hoy", sin poder editarla.
- `GET /inventario/informe/pdf`: PDF con estas partes:
  - Cabecera: logo, nombre fiscal o nombre, CIF, fecha y hora de valoración, y usuario que lo genera.
  - Sección 1, inventario valorado:
    - Una tabla por tipo de material, con estas columnas: código, nombre, proveedor, cantidad y unidad, precio de compra, valor a precio de compra y, si se pide, precio por gramo y valor a precio por gramo.
    - Subtotal por material.
    - Tabla resumen por material: número de productos, gramos, unidades, valor a precio de compra y, si se pide, valor a precio por gramo.
    - Total general.
  - Sección 2, stock bajo: productos con `cantidad < 5`. Columnas: código, nombre, proveedor, cantidad y unidad. Los que tienen cantidad ≤ 0 se marcan "Sin stock".
  - Pie: "Valoración a precio de compra registrado en la ficha del producto. Documento de control interno." y número de página.
- KPI nuevo "Valor del inventario" en `inventario/dashboard.html`, calculado con **la misma consulta** que el total del PDF. Así los dos cuadran y hay algo que comparar en la página.
- Campos de joyería en la ficha del material (`productos/materialForm.html`): tipo de material, pureza, unidad de medida y precio por gramo. Sin ellos la agrupación por material y la columna por gramo saldrían vacías. Esto corrige además la pérdida de esos datos al editar.
- Consultas agregadas con empresa explícita y tests de aislamiento y de cuadre.

**Fase 1 (no entra):**
- Fechas pasadas.
- Excel/CSV.
- Movimientos y lotes.
- Envío automático.
- Stock mínimo por producto (#125).
- Precio de mercado en vivo.
- Permisos finos (#134).

**Fase 2 (solo esbozo; se especificará al empezarla):**
- Sección "Movimientos del periodo" (entradas y salidas con fecha, producto, cantidad, lote, pedido u orden y usuario), con una consulta paginada `MovimientoStockRepository` por empresa y rango.
- Sección "Lotes activos" (peso inicial, peso actual y consumo con `LoteUsoRepository` agregado por `compra.id` y empresa).
- Resumen del periodo, reutilizando `totalGastadoDeEmpresa`, `totalSalidasDeEmpresa` y `topProductosDeEmpresa`.
- Selector de periodo (mes, trimestre, año o fechas).
- Exportación a Excel/CSV con Apache POI: la dependencia la añade P-119 o esta fase; tocar `pom.xml` exige coordinarse.
- Valoración a fecha pasada según la decisión (a) o (b).
- Usar el mínimo de #125 cuando exista.

## Criterios de aceptación (fase 1)
1. En `/inventario` hay un botón "Generar informe" en la barra de acciones rápidas. Abre un diálogo con las casillas "Inventario valorado" y "Stock bajo" (las dos marcadas) y "Añadir valor a precio por gramo" (sin marcar). Muestra el texto "Fecha de valoración: hoy (dd/mm/aaaa)". Al pulsar "Descargar PDF" abre `GET /inventario/informe/pdf?valorado=true&stockBajo=true&porGramo=false` en una pestaña nueva, fuera de la navegación AJAX.
2. `GET /inventario/informe/pdf` devuelve:
   - `200`, `Content-Type: application/pdf`, `Content-Disposition: attachment; filename="inventario-AAAA-MM-DD.pdf"` y `Cache-Control: private, no-store`;
   - el cuerpo empieza por `%PDF`.
   - Parámetros: `valorado`, `stockBajo` y `porGramo` son booleanos opcionales (por defecto `true`, `true` y `false`). Si llegan `valorado=false` y `stockBajo=false`, responde `400` y no genera nada.
3. La empresa sale siempre de `TenantContext.requireTenant()`; ningún parámetro de la petición la cambia. El PDF solo contiene productos con `productos.empresa_id` igual a la empresa del usuario. Sin empresa en el contexto, responde 403 (`AccessDeniedException`).
4. Valor a precio de compra de un producto = `cantidad × precioCompra`:
   - si `precioCompra` es nulo, cuenta como 0 y la fila muestra "Sin precio";
   - si la cantidad es ≤ 0, el valor es 0 (no resta) y la fila muestra "Sin stock".
   Los subtotales por material y el total general se calculan en BD con `SUM` y `GROUP BY` sobre esa misma regla. El PDF muestra el total general con dos decimales y en formato es-ES (`1.234,56 €`).
5. Agrupación por material:
   - clave = `upper(trim(tipoMaterial))`; si es nula o vacía, "Sin clasificar";
   - orden: ORO, PLATA, PLATINO, OTRO, resto alfabético y "Sin clasificar" al final;
   - dentro de cada grupo, por nombre.
   En el resumen, "Gramos" suma `cantidad > 0` de los productos con `unidadMedida = 'GR'` y "Unidades" suma el resto (`UDS`, nulo y otras; `ML` se suma aquí, con una nota al pie).
6. Con `porGramo=true` aparece la columna "Valor por gramo". Su valor es `cantidad × precioPorGramo` y solo se calcula si `unidadMedida = 'GR'`, `precioPorGramo` no es nulo y la cantidad es > 0; en cualquier otro caso se muestra "—". El total de esa columna lleva la nota "Parcial: N productos sin precio por gramo" si N > 0. Con `porGramo=false`, la columna no aparece.
7. Stock bajo = productos de la empresa con `cantidad < 5` (el mismo umbral que la página, como constante única `InformeInventarioService.UMBRAL_STOCK_BAJO = 5.0`, que también usan `dashboard` y `api/kpi`). Orden: cantidad ascendente y luego nombre. Si no hay ninguno, el PDF dice "No hay productos con stock bajo".
8. **Cuadre con la página** para la misma fecha (hoy), con los mismos datos:
   - el número de filas de stock bajo del informe es igual a `stockBajo.size()` de `/inventario` y a `stockBajoCount` de `/inventario/api/kpi`;
   - el número de productos valorados es igual a `totalProductos`;
   - el total general del PDF es igual al KPI "Valor del inventario" de la página (mismo método del servicio).
9. El dashboard muestra el KPI "Valor del inventario (precio de compra)" en euros, a partir de `InformeInventarioService.valorTotal(empresaId)`.
10. Rendimiento:
    - el informe no carga entidades `Producto` (usa proyecciones con solo las columnas necesarias, con el nombre del proveedor por `LEFT JOIN`);
    - los totales se calculan en BD;
    - como mucho, 4 consultas: filas valoradas, totales por material, stock bajo y empresa.
    - Con 5.000 productos en H2, el servicio genera el PDF sin errores (el test mide que termina, no el tiempo exacto).
11. Acceso: lo pueden generar exactamente quienes hoy entran en `/inventario` (rol ADMIN, por la regla `/inventario/**` de `SecurityConfig`, que **no se modifica**). Con #134 pasará a ser un "Ver" de la sección INVENTARIO sin más cambios, porque la ruta cuelga de `/inventario/**`.
12. La ficha del material (`/materiales/form`) permite ver y editar:
    - tipo de material: selector ORO, PLATA, PLATINO, OTRO o vacío;
    - pureza: texto, máximo 10;
    - unidad de medida: selector UDS, GR o ML; por defecto UDS;
    - precio por gramo: número ≥ 0, opcional.
    Al editar un material sin tocar esos campos, se conservan los valores guardados.
13. Si OpenPDF falla, el endpoint responde `500`, registra un `log.error` con el id de la empresa (sin datos de productos) y no se cae la página.
14. CI en verde (`mvn test` con H2).

## Reparto

### dev-bd (primero): consultas
Ficheros:
- `models/dao/IProductoDao.java`
- nuevas proyecciones en `models/dto/` (por ejemplo, `LineaInventarioValorado` y `TotalMaterialInventario` como interfaces de proyección o DTO de constructor JPQL)

Tareas:
- `List<LineaInventarioValorado> lineasValoradasDeEmpresa(Long empresaId)`:
  - JPQL con `p.empresa.id = :empresaId` explícito (sin depender de `tenantFilter`) y `LEFT JOIN p.nproveedor pr`;
  - devuelve `id`, `codigo`, `nombre`, `pr.vnombre`, `tipoMaterial`, `pureza`, `unidadMedida`, `cantidad`, `precioCompra` y `precioPorGramo`;
  - orden: material normalizado y nombre. El orden fijo de materiales (criterio 5) puede ir en el servicio.
- `List<TotalMaterialInventario> totalesPorMaterialDeEmpresa(Long empresaId)`:
  - `GROUP BY` sobre el material normalizado (`upper(trim(coalesce(tipoMaterial,'')))`);
  - devuelve `count`, gramos (`SUM(CASE WHEN unidadMedida='GR' AND cantidad>0 THEN cantidad ELSE 0 END)`), unidades (el resto con `cantidad>0`), valor de compra (`SUM(CASE WHEN cantidad>0 THEN cantidad*COALESCE(precioCompra,0) ELSE 0 END)`), valor por gramo (`SUM(CASE WHEN unidadMedida='GR' AND cantidad>0 AND precioPorGramo IS NOT NULL THEN cantidad*precioPorGramo ELSE 0 END)`) y el número de productos GR sin precio por gramo con cantidad > 0.
- `Double valorCompraDeEmpresa(Long empresaId)`: la misma expresión de valor sin agrupar, con `COALESCE(...,0)`.
- `List<LineaInventarioValorado> stockBajoDeEmpresa(Long empresaId, Double umbral)`: misma proyección, `cantidad < :umbral`, orden por cantidad ascendente y nombre.
- Comprobar en H2 (`MODE=PostgreSQL`) que `CASE` dentro de `SUM` y `upper(trim(coalesce()))` en `GROUP BY` funcionan. Si el `GROUP BY` por expresión da problemas en H2 o en Hibernate 5.4, agrupar por `p.tipoMaterial` en crudo y normalizar en el servicio, sumando grupos.
- No hacen falta índices nuevos (`productos.empresa_id` ya se filtra en todas las consultas actuales) ni migración SQL.
- Test: `IProductoDaoInventarioJpaTest` (ver Pruebas).

### dev-backend: servicio, PDF y endpoint
Ficheros nuevos:
- `models/service/InformeInventarioService.java`
- `models/service/InformeInventarioPdfService.java`
- `models/dto/InformeInventario.java`: modelo del informe con la fecha y hora, la empresa, las líneas por material, los totales, el stock bajo y las opciones.

Fichero modificado:
- `controllers/InventarioController.java`

Tareas:
- `InformeInventarioService`:
  - `UMBRAL_STOCK_BAJO = 5.0`;
  - `InformeInventario generar(boolean valorado, boolean stockBajo, boolean porGramo, String usuario)`: la empresa sale de `TenantContext.requireTenant()` y se carga con `EmpresaRepository.findById`; usa `java.time.Clock` inyectable para la fecha y hora en los tests;
  - `double valorTotal(Long empresaId)`;
  - `long stockBajoCount(Long empresaId)`;
  - `@Transactional(readOnly = true)`.
  - Las líneas se cuentan como "valoradas" aunque tengan cantidad ≤ 0 (salen con valor 0), para que el criterio 8 cuadre con `countByEmpresaId`.
- `InformeInventarioPdfService.generar(InformeInventario)`:
  - OpenPDF con el estilo de `FacturaPdfService`/`PresupuestoPdfService` (mismos colores, fuentes, logo y `NumberFormat` es-ES);
  - A4 vertical; apaisado si `porGramo`, para que quepan las columnas;
  - `setHeaderRows(1)` para repetir la cabecera de las tablas en cada página;
  - número de página con `PdfPageEventHelper`;
  - si falla, lanza `IllegalStateException("No se pudo generar el PDF del inventario", e)`;
  - solo usa datos del DTO; no accede a la BD.
- `InventarioController`:
  - `GET /inventario/informe/pdf` con los parámetros `valorado`, `stockBajo` y `porGramo`, respuesta según los criterios 2, 3 y 13;
  - `dashboard` y `api/kpi` usan `UMBRAL_STOCK_BAJO` y añaden `valorInventario` (modelo) y `valorInventario` (JSON).
  - No cambiar el resto de métodos.
- Detalles:
  - El usuario del pie se toma de `Principal.getName()`.
  - No se registra el contenido del informe en los logs.
- No tocar `SecurityConfig`, `pom.xml` ni `.properties`.

### dev-frontend: botón, diálogo, KPI y ficha del material
Ficheros:
- `templates/inventario/dashboard.html`
- `templates/productos/materialForm.html`
- `controllers/MaterialController.java`: solo si hace falta para conservar los campos (ver abajo). Coordinar con dev-backend.

Tareas:
- `dashboard.html`:
  - En la barra "Acciones rápidas", botón `btn btn-secondary rounded-pill` con el icono `fa-file-pdf` y el texto "Generar informe". Abre un modal Bootstrap 4 (`#modalInformeInventario`) con:
    - las tres casillas del criterio 1;
    - la fecha de hoy, sin poder editarla, con la nota "De momento el informe se valora a la fecha de hoy";
    - el botón "Descargar PDF", que monta la URL con `th:href`/JS y la abre con `window.open(url, '_blank')`, o es un `<a target="_blank">` que no intercepta la navegación SPA.
  - Si se desmarcan las dos secciones, el botón se deshabilita.
  - El JS va en `layout:fragment="script"` y es idempotente si la página llega por AJAX.
  - Tarjeta KPI "Valor del inventario" junto a las existentes (`${valorInventario}` en formato `#numbers.formatDecimal(...,1,'POINT',2,'COMMA')` + " €").
- `materialForm.html`:
  - Campos `tipoMaterial`, `pureza`, `unidadMedida` y `precioPorGramo` (criterio 12), con etiquetas en castellano.
  - Para que una edición no los pierda, el formulario siempre los envía rellenos con su valor actual (`th:field`).
  - Revisar que `MaterialController.editar` (`/materiales/form/{id}`) ponga el producto en el modelo como `material` y lleve esos valores.
- No tocar `admin_layout.html` ni las plantillas `user/`, `factura/` ni `presupuesto/`.

## Pruebas (JUnit 5, H2 en memoria, perfil `test`)
- `models/dao/IProductoDaoInventarioJpaTest` (`@DataJpaTest`):
  - Datos: dos empresas con productos ORO/GR, PLATA/GR, nulo/UDS, uno con `precioCompra` nulo, uno con cantidad negativa y uno con cantidad 4.
  - Comprueba:
    - el **aislamiento**: ninguna consulta devuelve ni suma productos de la otra empresa;
    - los totales por material y `valorCompraDeEmpresa` (negativos a 0 y precio nulo a 0);
    - el número de productos GR sin precio por gramo;
    - que `stockBajoDeEmpresa(…, 5.0)` coincide con `findByEmpresaIdAndCantidadLessThan(…, 5.0)` en ids.
- `models/service/InformeInventarioServiceJpaTest` (`@DataJpaTest` + `@Import(InformeInventarioService)`, `TenantContext` fijado y limpiado en `@AfterEach`). Comprueba:
  - criterio 8: líneas valoradas = `countByEmpresaId`, stock bajo = `findByEmpresaIdAndCantidadLessThan(...).size()` y total del informe = `valorTotal(empresaId)` = Σ de los subtotales por material = Σ de los valores por línea (tolerancia 0,005);
  - que con el tenant B el informe no contiene códigos de la empresa A;
  - que sin tenant lanza `AccessDeniedException`;
  - un caso de 5.000 productos que termina sin error (criterio 10).
- `models/service/InformeInventarioPdfServiceTest` (unitario, `PdfReader` + `PdfTextExtractor` como en `PresupuestoPdfServiceTest`). Comprueba:
  - que empieza por `%PDF`;
  - que contiene el nombre de la empresa, "Inventario a dd/MM/yyyy", los nombres de los grupos, el total formateado es-ES, "Sin stock", "Sin precio" y "No hay productos con stock bajo" cuando la lista está vacía;
  - que con `porGramo=false` no sale "Valor por gramo" y con `true` sí sale, junto con "Parcial: N productos";
  - que se genera con y sin logo.
- `controllers/InventarioInformeControllerTest` (unitario con mocks, estilo `PresupuestoAccessTest`). Comprueba:
  - el 200 con las cabeceras del criterio 2;
  - el 400 con las dos secciones desactivadas, sin llamar al servicio PDF;
  - el 500 si el PDF lanza `IllegalStateException`;
  - que `dashboard` añade `valorInventario` y que su valor es el mismo que devuelve el servicio.
- Ampliar `models/service/TenantIsolationJpaTest`: un caso en el que `lineasValoradasDeEmpresa`/`stockBajoDeEmpresa` de la empresa 1 no ven productos de la 2.
- Opcional (dev-frontend): un test de plantilla al estilo de `PresupuestoTemplatesTest` que compruebe que `dashboard.html` renderiza el botón, el modal y el KPI, y que `materialForm.html` tiene los cuatro campos.

## Riesgos y dudas

### No bloquean: se aplica la propuesta y Juanma puede cambiarla
1. **Fecha de valoración = hoy (provisional).** Valorar a una fecha pasada no es fiable con los datos actuales (ver el análisis). Para la fase 2, Juanma tiene que elegir entre:
   - (a) registrar todos los cambios de stock como movimientos y reconstruir;
   - (b) guardar una foto de cierre al generar el informe. Esta es la recomendada: es más sencilla y vale para la gestoría.
2. **"Precio actual por gramo" = `Producto.precioPorGramo`** (precio de referencia que guarda el taller), no la cotización en vivo de `dashboardService.getExternalMetalsData`. La cotización en vivo depende de una API externa, va por onza troy de metal puro y habría que ajustarla por pureza, así que no se podría reproducir en un test. Si Juanma la prefiere, entra en la fase 2.
3. **Stock negativo y precio nulo cuentan 0** en la valoración (con la etiqueta "Sin stock" o "Sin precio" en la fila). Hay stock negativo porque `FacturaController` resta sin comprobar.
4. **`precioCompra` se interpreta como precio por unidad de medida del producto** (por gramo si la unidad es GR). Si en algunos talleres es el precio por pieza, la valoración de esos productos no es correcta. Conviene que Juanma lo confirme con un taller real.
5. **Unidades:** gramos y unidades se suman por separado; `ML` se suma con las unidades, con una nota.

### Riesgos técnicos
- **Pérdida de datos al editar un material (error que ya existe):** `MaterialController.guardar` enlaza la entidad entera sin `@SessionAttributes` efectivo. Los campos que no vienen en el formulario (`tipoMaterial`, `pureza`, `precioPorGramo`, `unidadMedida`) se pierden en cada edición. Esta fase lo resuelve llevando esos campos al formulario (criterio 12). Lo correcto a largo plazo es un DTO (regla Sonar S4684), y conviene tenerlo en cuenta en una tarea aparte.
- **Datos actuales sin clasificar:** como hasta ahora no se podían editar, la mayoría de productos saldrán en "Sin clasificar" y sin precio por gramo hasta que el taller los rellene. Se avisa en el pie del PDF si "Sin clasificar" supera el 50 % de las líneas.
- **Consultas sin empresa** en `IProductoDao`, `CompraInventarioRepository` y `MovimientoStockRepository` (`findByCantidadLessThan`, `count()`, `totalGastadoEnPeriodo`, `findByFechaBetween`…): el informe no debe usarlas. No se borran en esta tarea para no ampliar el alcance; se recomienda limpiarlas como se hizo en P-133.
- **H2 y PostgreSQL:** las expresiones `CASE`/`COALESCE` en `GROUP BY` pueden comportarse de forma distinta. dev-bd valida en H2 y deja la consulta en JPQL portable.
- **PR en paralelo:**
  - #147 (seguridad) y #134 (roles) cambiarán la regla de `/inventario/**`. Este encargo no toca `SecurityConfig`, y la ruta nueva hereda la regla.
  - P-119 (#119) y la fase 2 compartirán Apache POI: coordinar quién añade la dependencia a `pom.xml`.

## Notas de área (para integrar en los documentos de área cuando se fusione; no se editan ahora)
- **bd.md:** `IProductoDao` añade `lineasValoradasDeEmpresa`, `totalesPorMaterialDeEmpresa`, `valorCompraDeEmpresa` y `stockBajoDeEmpresa`, todas con `p.empresa.id` explícito. Proyecciones `LineaInventarioValorado` y `TotalMaterialInventario`. Test `IProductoDaoInventarioJpaTest`. Sin cambios de esquema ni migración.
- **backend.md:** `InformeInventarioService` (`UMBRAL_STOCK_BAJO`, `generar`, `valorTotal`, `stockBajoCount`) y `InformeInventarioPdfService` (OpenPDF). Endpoint `GET /inventario/informe/pdf?valorado&stockBajo&porGramo` → `application/pdf` como adjunto, 400 sin secciones, 403 sin empresa y 500 si falla. Atributo de modelo `valorInventario` en `inventario/dashboard` y en `api/kpi`.
- **frontend.md:** botón "Generar informe" y modal `#modalInformeInventario` en `inventario/dashboard.html` (abre el PDF en una pestaña nueva, fuera de la navegación AJAX), KPI "Valor del inventario" y campos de joyería en `productos/materialForm.html`.
