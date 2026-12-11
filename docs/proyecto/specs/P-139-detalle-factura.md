# P-139 · Detalle de factura emitida: lo importante arriba (issue #139)

## Objetivo
Que al abrir una factura ya emitida el joyero vea de un vistazo, también en el móvil, el número, el estado (pago y gestor), el cliente y el **total a pagar**, con las acciones a mano (PDF, enviar al gestor, ir al pedido o al cliente), sin campos vacíos de formulario ni datos fiscales que estorben.

Las decisiones de organización están en el issue #139 (jefe de proyecto, con delegación de Juanma). Esta spec las traduce a ficheros y criterios; no las reabre.

## Situación actual (comprobada en el código, base `origin/master` 90e9d2e)
- **Ruta**: `GET /facturas/ver/{id}` → `FacturaController.ver` (`src/main/java/com/bolsadeideas/springboot/app/controllers/FacturaController.java:178-209`) devuelve **`factura/form`** con `modoVista=true`. Es el formulario de alta con `<fieldset th:disabled>` (`templates/factura/form.html:226-227`).
- **`factura/ver.html` no la usa ningún controlador** (plantilla huérfana; solo la procesa `FacturaVerTemplateTest`). Contiene ya el modal de confirmación de envío al gestor con los campos ocultos `gestorIdConfirmado`, `nombreGestorConfirmado` y `correoGestorConfirmado` (`ver.html:155-190`), que hoy nadie ve.
- **Datos que el controlador ya pasa al modelo** en `ver`: `factura` (cargada con `IFacturaDao.findDetalleById`: `empresa`, `cliente`, `items` e `items.producto` con `join fetch`; filtrada por empresa en `ClienteServiceImpl.findFacturaById:136-139` y otra vez en el controlador), `clienteEmpresa` (`FacturaFiscalService.esEmpresa`), `empresaEmisora`, `totalConImpuestos` (= `factura.totalAPagar`), `gestorConfirmacion` (`GestorService.gestorDe(empresa)`), `titulo`, `uriAnterior`, `modoVista`, y tres atributos sin uso real (`fechadefactura` siempre null, `anticipo` siempre null, `total` = base imponible).
- **En la entidad** (`models/entity/Factura.java`) están todos los datos que pide el issue: estado de pago `npagadaFactura` (`PENDIENTE` / `PAGADO` / `PARCIAL`), estado del gestor `enviadoagestor` (`"SI"` = contabilizada; `"NO"` o null = sin contabilizar), `nfactura`, `serieFactura`, `dfechaFactura` (String `yyyy-MM-dd`), `createAt` (Date), `fechaOperacion` y `fechaVencimiento` (String `yyyy-MM-dd`), `dfechaAlbaran` (String; viene de `String.valueOf(pedido.getDfecha())`, formato variable), `formapago`, `iban`, `condicionesPago`, `iva` (%), `ivaTotal` (cuota), `retencionIrpf` (%), `nifCliente`, `domicilioCliente`, `nombreClienteEmitido`, `nombreEmisorEmitido`, `nifEmisorEmitido`, `domicilioEmisorEmitido`, `tipoFactura`, `claseOperacion`, `regimenEmisor`, `territorioOperacion`, `identificacionDestinatarioSolicitada`, `descripcion`, `observacion`, `npedido` (id del pedido) y `numeroPedidoEmitido` (número del pedido en la empresa). Líneas: `ItemFactura` con `nombreEmitido`, `codigoEmitido`, `precioEmitido`, `descuentoEmitido`, `cantidad`, `calcularImporte()` y fallback a `producto`.
- **Total**: `Factura.getTotalAPagar()` (`Factura.java:174-191`) ya calcula base + IVA − retención con `HALF_UP` (PR #137 fusionado). Solo devuelve el `total` guardado si la factura no tiene líneas. **No hay que tocar el cálculo.**
- **Enviar al gestor**: existe `POST /facturas/contabilizar/{id}` (`FacturaController.crearConta:490-506`) con `volverAFactura=true` + `gestorIdConfirmado`, `nombreGestorConfirmado`, `correoGestorConfirmado`: comprueba que el gestor no ha cambiado (`GestorService.coincideDestinatario`), envía con `GestorService.enviarFacturas` (filtra por empresa y descarta las ya enviadas) y vuelve a `/facturas/ver/{id}` con flash `success`/`error`. Para las ya contabilizadas existe `POST /facturas/reenviar-gestor/{id}` (fuera del alcance de esta vista, ver Alcance). **No falta ningún endpoint.**
- **PDF**: `GET /facturas/pdf/{id}` (`FacturaController.imprimirPdf:164-176`) siempre con `Content-Disposition: inline`. El botón "Descargar PDF" actual usa el atributo `download`.
- **Flash**: `form.html` solo pinta `error`; el `success` de "Facturas enviadas al gestor y contabilizadas." no se ve hoy al volver a la factura.
- **Botón flotante**: `initDynamicMobileFAB` (`templates/admin/admin_layout.html:249-330`) convierte cada `.toolbar` (sin `data-mobile-fab="static"`) en el `fab-menu` en móvil. Copia de los enlaces solo `href`, `data-toggle` y `data-target` (pierde `target` y `download`); los `<button>` se reenvían por `id` (`data-proxy-target`), así que necesitan `id`.
- **Regla de aspecto** (`.claude/agents/dev-frontend.md`, "Aspecto común y accesos rápidos"): tarjeta con cabecera en degradado azul, icono y título en mayúsculas; barra de herramientas solo en escritorio y los mismos accesos (icono y texto) en el `fab-menu` en móvil; botones `btn btn-outline-* btn-sm` con `title` y `aria-label`, 45×45 px en móvil; ver en azul, enviar en verde; confirmaciones con `mostrarConfirmacion`/`mostrarMensaje`, nunca `confirm()`/`alert()`; revisión con Playwright a 390 y 1600 px. Referencia visual: `factura/listarFactura.html`.

## Alcance
**Entra**
- Plantilla nueva `templates/factura/detalle.html` para la vista de una factura emitida, con el orden del issue.
- `FacturaController.ver` devuelve `factura/detalle` y deja de pasar atributos sin uso.
- Formato de fechas dd/MM/aaaa en esta vista (utilidad Java pequeña).
- Descarga real del PDF (`?descargar=true` → `attachment`), porque en el botón flotante el atributo `download` se pierde.
- "Enviar al gestor" desde la propia factura, solo si está sin contabilizar, con `mostrarConfirmacion`.
- Copiar `target` y `rel` de los enlaces al generar el `fab-menu`, para que "Ver/Imprimir PDF" abra pestaña nueva también en móvil.

**No entra**
- El alta de facturas (`GET /facturas/form/{clienteId}`, `POST /facturas/form`, `form.html` en modo creación, `factura-items.js`): no cambia. Las ramas `modoVista` de `form.html` se dejan como están (las cubre `FacturaListadoTemplatesTest`); su limpieza queda para la revisión general #138.
- `factura/ver.html` (huérfana) no se toca ni se borra en esta tarea.
- "Reenviar al gestor" de una factura ya contabilizada: el issue solo pide "Enviar al gestor, solo si está sin contabilizar". El reenvío sigue en `listarFacturaCon.html`.
- Cambiar el estado de pago desde la vista, editar la factura o rectificativas.
- Cálculo del total (hecho en PR #137).
- Por el PR #147 abierto: **no tocar** `SecurityConfig`, `UserController`, `templates/user/*`, ningún `.properties`, `docs/proyecto/backlog.md`, `estado.md`, `frontend.md` ni `backend.md`. Las notas de área van al final de esta spec.

## Criterios de aceptación
1. `GET /facturas/ver/{id}` de una factura de la empresa del usuario renderiza `factura/detalle` (no `factura/form`). Una factura inexistente o de otra empresa redirige a `/facturas/listarFacturasSinContabilizar` como hoy (sin cambios en la comprobación de tenant).
2. **Orden** de arriba abajo en el HTML (y por tanto en móvil): cabecera → barra de acciones → resumen (cliente / importes) → líneas → pago → "Más datos fiscales" → descripción y observaciones.
3. **Cabecera** (tarjeta con degradado azul como `listarFactura.html`, icono `fas fa-file-invoice-dollar`, título en mayúsculas):
   - "FACTURA Nº {nfactura}" (si `nfactura` es null, el `id`) y debajo "Emitida el dd/MM/aaaa" (`dfechaFactura`; si es null, `createAt`).
   - Etiquetas (`badge`): "Emitida · solo lectura" (sustituye a la franja `alert-info` actual), pago "Pendiente" (`badge-warning`) / "Pagada" (`badge-success`) / "Pago parcial" (`badge-info`) según `npagadaFactura` (null → "Pendiente"), y gestor "Sin contabilizar" (`badge-secondary`) / "Contabilizada" (`badge-success`) según `enviadoagestor == 'SI'`.
   - "TOTAL A PAGAR" con `factura.totalAPagar` en formato `1.234,56 €` (`#numbers.formatDecimal(x, 1, 'POINT', 2, 'COMMA')`), tamaño grande (≥ 1.75rem), `id="detalleTotalAPagar"`.
   - A 390 px de ancho, número, etiquetas y total se ven sin hacer scroll (cabecera compacta: sin subtítulo "Generación y desglose de materiales…").
4. **Acciones**: un `<div class="toolbar ...">` (sin `data-mobile-fab="static"`) con, en este orden y con icono + texto iguales en escritorio y en el `fab-menu`:
   - "Ver / Imprimir PDF" (`fas fa-print`, `btn-outline-primary`, `href=/facturas/pdf/{id}`, `target="_blank" rel="noopener"`).
   - "Descargar PDF" (`fas fa-download`, `btn-outline-primary`, `href=/facturas/pdf/{id}?descargar=true`).
   - "Enviar al gestor" (`fas fa-paper-plane`, `btn-outline-success`, `<button type="button" id="btnEnviarGestor">`) **solo si `enviadoagestor != 'SI'`**.
   - "Pedido #{numeroPedidoEmitido ?: npedido}" (`fas fa-tag`, `href=/pedidos/ver/{npedido}`), solo si `npedido` no es null.
   - "Cliente" (`fas fa-user`, `href=/ver/{cliente.id}`), solo si hay cliente.
   - "Facturas" (`fas fa-list-alt`, `href=/facturas/listarFacturasSinContabilizar` si está sin contabilizar; `/facturas/listarFacturasContabilizadas` si está contabilizada).
   - Todos con `title` y `aria-label`; ninguno `btn-link`.
5. **Enviar al gestor**: el botón abre `mostrarConfirmacion('Enviar al gestor', cuerpo)` con el nombre y el correo de `gestorConfirmacion` (escapados; nunca se inserta HTML sin escapar porque `mostrarConfirmacion` usa `.html()`). Si se acepta, se envía un `<form id="formEnviarGestor" method="post" action="/facturas/contabilizar/{id}">` con `volverAFactura=true`, `gestorIdConfirmado`, `nombreGestorConfirmado`, `correoGestorConfirmado` y el token CSRF (lo añade `th:action`). Si el gestor no está listo (`gestorConfirmacion` null, `id` null, `!activo`, `email` o `nombre` null) no se envía: `mostrarMensaje('Gestor sin configurar', 'Configura un gestor activo con nombre y correo antes de enviar. <a href="/gestor">Revisar gestor</a>', 'warning')`. No hay `confirm(` ni `alert(` en la plantilla.
6. **Avisos flash**: la plantilla pinta `error` (`alert-danger`, `role="alert"`), `warning` (`alert-warning`, `role="alert"`) y `success`/`info` (`<output class="d-block alert alert-success|info">`), según la convención de `frontend.md`. Tras enviar al gestor se ve "Facturas enviadas al gestor y contabilizadas." y la etiqueta "Contabilizada", y el botón "Enviar al gestor" ya no sale.
7. **Resumen** en `row` con dos `col-md-6` (una columna en móvil):
   - **Cliente**: nombre (`nombreClienteEmitido`; si es null, `cliente.nombre` + `cliente.apellido` en particulares o solo `cliente.nombre` en empresas, como hace hoy `form.html:247`), tipo "Particular"/"Empresa" (`clienteEmpresa`), "NIF/DNI" (`nifCliente`) solo si tiene valor, "Domicilio" (`domicilioCliente`) solo si tiene valor.
   - **Importes**: "Base imponible" (`baseImponible`), "IVA {iva} %" con la cuota (`ivaTotal`; si es null, base × iva / 100 con HALF_UP), "Retención IRPF {retencionIrpf} %" con su importe (base × % / 100, `BigDecimal` HALF_UP como hoy en `form.html:455`) **solo si `retencionIrpf` no es null ni 0**, y "Total a pagar" (`totalAPagar`). Todo en formato `1.234,56 €`. El "Total a pagar" coincide con el de la cabecera.
8. **Líneas**: título "Artículos facturados" con contador `"{n} artículo"` / `"{n} artículos"` = `#lists.size(factura.items)` (no "0 materiales añadidos"). Tabla `table table-striped table-bordered` con cabecera oscura y columnas **Concepto, Código, Precio, Cantidad, Descuento, Subtotal**; sin columna "Acción", sin `data-dt` (tabla corta, sin DataTables). Valores con snapshot y fallback a `producto` (como `form.html:417-423`); descuento como "{n} %" y "—" si es null o 0. Sin líneas: una fila "Esta factura no tiene líneas".
9. **Pago**: tarjeta con método (`formapago`), estado (texto de la etiqueta del punto 3), vencimiento (`fechaVencimiento`, dd/MM/aaaa), plazo o condiciones (`condicionesPago`; rótulo "Condiciones de pago" si `clienteEmpresa`, "Plazo de pago" si no) e IBAN (`iban`). Cada fila solo si tiene valor (no null ni vacía); el estado siempre.
10. **Más datos fiscales**: `<details id="masDatosFiscales">` **sin** atributo `open`, con `<summary>Más datos fiscales</summary>`. Dentro, solo los que tengan valor: tipo de factura (`COMPLETA` → "Completa", `SIMPLIFICADA` → "Simplificada"), clase de operación (texto legible, mismas etiquetas que las `<option>` de `form.html:298-313`), régimen (`GENERAL` → "Régimen general de IVA", `OTRO` → "Otro régimen"), territorio (mismas etiquetas que `form.html:322`), fecha de operación (dd/MM/aaaa), "El cliente solicitó identificación" solo si `identificacionDestinatarioSolicitada` es true, y emisor: nombre, NIF y domicilio (`*EmisorEmitido`; si son null, `empresaEmisora.nombre/cif/direccion`). Si no hay ninguno con valor, el `<details>` no se pinta.
11. **Descripción y observaciones**: cada bloque solo si `descripcion` / `observacion` tienen texto (`#strings.isEmpty` falso tras `trim`).
12. **Sin ruido**: en la vista no aparece ningún `<input>`, `<select>`, `<textarea>`, `<fieldset disabled>`, el texto "Seleccionar", "Generación y desglose", "materiales añadidos", ni la cabecera de columna "Acción". Tampoco el modal de catálogo (`#productoModal`) ni `factura-items.js`.
13. **Fechas**: todas las fechas de la vista salen en `dd/MM/aaaa` (emisión, vencimiento, operación; y fecha del pedido si se pinta). Ninguna en `aaaa-MM-dd`.
14. **PDF descargable**: `GET /facturas/pdf/{id}?descargar=true` responde con `Content-Disposition: attachment; filename="factura-{id}.pdf"`; sin el parámetro sigue `inline`. Misma comprobación de empresa que hoy (404 si es de otra empresa).
15. **Botón flotante**: en móvil, los enlaces del `fab-menu` conservan `target` y `rel` del original (si los tienen). Las demás pantallas con `.toolbar` no cambian de comportamiento (ninguna otra pierde ni gana atributos que no tuviera).
16. **Aspecto**: misma tarjeta, colores y botones que `listarFactura.html`; botones de la barra `btn btn-outline-* btn-sm`; en `<576px` las acciones visibles en la página (si alguna queda fuera del FAB) miden 45×45 px. Capturas de Playwright a 390 px y 1600 px de una factura sin contabilizar (con IRPF y sin él) y de una contabilizada, adjuntas al PR.
17. **El alta no cambia**: `GET /facturas/form/{clienteId}` sigue devolviendo `factura/form`; `FacturaListadoTemplatesTest` (incluidas las comprobaciones de `form.html` en modo vista) y `FacturaVerTemplateTest` siguen pasando sin cambios. `mvn -B -ntp test` en verde y CI en verde.

## Reparto

### dev-backend (pequeño; hacer primero, la plantilla depende de ello)
1. `src/main/java/com/bolsadeideas/springboot/app/controllers/FacturaController.java`
   - `ver(...)` (l.178-209): devolver `"factura/detalle"`. Mantener los atributos `factura`, `clienteEmpresa`, `empresaEmisora`, `totalConImpuestos`, `gestorConfirmacion`, `titulo` ("FACTURA Nº " + (`nfactura` ?: `id`)). Quitar `modoVista`, `fechadefactura`, `anticipo`, `total`, `uriAnterior` y el `log.info` de la URL (no los usa la nueva plantilla; `modoVista` solo lo usa `form.html`). No tocar la comprobación de empresa.
   - Atributo nuevo `contabilizada` (`boolean`, `"SI".equalsIgnoreCase(factura.getEnviadoagestor())`) para no repetir la comparación en la plantilla.
   - `imprimirPdf` (l.164-176): parámetro `@RequestParam(defaultValue = "false") boolean descargar`; si es true, `Content-Disposition: attachment; filename="factura-{id}.pdf"`, si no, `inline` como hoy. Resto igual.
   - No cambiar `crearConta`, `enviarSeleccionadas` ni `reenviarGestor`.
2. Nuevo `src/main/java/com/bolsadeideas/springboot/app/util/FechaVista.java`: clase final con `public static String dmy(Object valor)`:
   - null o cadena vacía → `null`.
   - `java.util.Date` (incluye `java.sql.Date`/`Timestamp`) → `dd/MM/yyyy`.
   - `LocalDate`/`LocalDateTime` → `dd/MM/yyyy`.
   - String que empieza por `yyyy-MM-dd` (también `yyyy-MM-ddTHH:mm…` o `yyyy-MM-dd HH:mm…`) → `dd/MM/yyyy` de los 10 primeros caracteres.
   - String ya en `dd/MM/yyyy` → igual.
   - String con el formato de `Date.toString()` (`EEE MMM dd HH:mm:ss zzz yyyy`, `Locale.ENGLISH`) → `dd/MM/yyyy`.
   - Cualquier otra cosa → la cadena original (nunca lanza excepción).
   - La plantilla la usa con `${T(com.bolsadeideas.springboot.app.util.FechaVista).dmy(...)}` (Spring Boot 2.5 / Thymeleaf 3.0 admite `T()`, como ya hace `form.html` con `BigDecimal`).
3. Tests: ver "Pruebas" (ampliar `FacturaNavigationTest`, `FacturaPdfAccessTest`; nuevo `FechaVistaTest`).

### dev-frontend (principal)
1. Nuevo `src/main/resources/templates/factura/detalle.html` (`layout:decorate="~{admin/admin_layout}"`), según los criterios 2-13 y 16. Pautas:
   - Copiar el esqueleto de tarjeta, cabecera y barra de `templates/factura/listarFactura.html` (no el de `form.html`).
   - Ids estables para los tests: `detalleCabecera`, `detalleTotalAPagar`, `detalleEstadoPago`, `detalleEstadoGestor`, `detalleAcciones` (la `.toolbar`), `btnEnviarGestor`, `formEnviarGestor`, `detalleCliente`, `detalleImportes`, `detalleLineas` (tabla), `detalleContadorLineas`, `detallePago`, `masDatosFiscales`, `detalleDescripcion`, `detalleObservaciones`.
   - "Mostrar solo si tiene valor": `th:if="${!#strings.isEmpty(#strings.trim(x))}"` para Strings y `th:if="${x != null}"` para números/booleanos.
   - Fechas siempre con `FechaVista.dmy(...)` (criterio 13).
   - Script inline al final (dentro del `layout:fragment`) para `#btnEnviarGestor`: lee nombre, correo y si el gestor está listo de atributos `th:data-gestor-nombre`, `th:data-gestor-correo`, `th:data-gestor-listo` del botón; construye el cuerpo escapando con `$('<div>').text(valor).html()`; `await mostrarConfirmacion(...)` y `document.getElementById('formEnviarGestor').submit()`. Debe funcionar igual cuando el clic llega desde el `fab-menu` (el FAB hace `.click()` sobre `#btnEnviarGestor`).
   - El `<form id="formEnviarGestor">` va fuera de la `.toolbar` (si estuviera dentro, el FAB lo ignoraría igualmente, pero así se evita que su botón submit, si lo hubiera, se copie al FAB). Sin botón submit visible: solo campos ocultos.
   - CSS propio en `<style>` dentro de la plantilla (como `form.html`); `@media (max-width: 575.98px)` para el tamaño del total y botones 45×45 de cualquier acción fuera de la barra.
2. `src/main/resources/templates/admin/admin_layout.html`, función `initDynamicMobileFAB` (l.249-330): al construir un enlace del FAB, copiar también `target` y `rel` si el original los tiene (mismo patrón que `data-toggle`/`data-target`, l.283-285). Nada más en ese fichero.
3. No tocar `factura/form.html`, `factura/ver.html`, `factura-items.js` ni los listados.
4. Revisión con Playwright a 390 px y 1600 px (factura sin contabilizar con IRPF, sin IRPF, contabilizada; y una factura antigua sin datos fiscales para comprobar que no sale "Más datos fiscales"). Comparar con `listarFactura.html`.

### dev-bd
No aplica: no hay cambios de esquema ni de consultas (`findDetalleById` ya trae empresa, cliente, líneas y productos).

## Pruebas (JUnit 5, sin contexto Spring salvo el arranque general; H2 en memoria / perfil de test donde aplique)
1. **`src/test/java/com/bolsadeideas/springboot/app/controllers/FacturaNavigationTest.java`** (ampliar; dev-backend)
   - `facturaEmitidaAbreFormularioOriginalEnSoloLectura`: renombrar a `facturaEmitidaAbreDetalle` y esperar `"factura/detalle"`; seguir comprobando `totalConImpuestos == 67.76` (factura 68); comprobar `contabilizada == false` con `enviadoagestor` "NO" y null, y `true` con "SI"; quitar las aserciones de `modoVista` y `total`.
   - Factura de otra empresa (tenant 1, factura de empresa 2) → redirige a `/facturas/listarFacturasSinContabilizar` y no añade `factura` al modelo.
2. **`src/test/java/com/bolsadeideas/springboot/app/controllers/FacturaPdfAccessTest.java`** (ampliar; dev-backend): actualizar las llamadas existentes `imprimirPdf(42L)` a `imprimirPdf(42L, false)` por el parámetro nuevo; con `descargar=true` la cabecera `Content-Disposition` empieza por `attachment`; sin él, `inline`; factura de otra empresa → 404 en los dos casos.
3. **Nuevo `src/test/java/com/bolsadeideas/springboot/app/util/FechaVistaTest.java`** (dev-backend): null y "" → null; "2026-09-22" → "22/09/2026"; "2026-09-22 00:00:00.0" → "22/09/2026"; "05/11/2026" → igual; `java.sql.Date.valueOf("2026-09-22")` → "22/09/2026"; `new Date(...).toString()` → dd/MM/aaaa; "basura" → "basura" sin excepción.
4. **Nuevo `src/test/java/com/bolsadeideas/springboot/app/controllers/FacturaDetalleTemplateTest.java`** (dev-frontend). Procesar la plantilla **completa** con el layout, con el mismo motor que `FacturaListadoTemplatesTest` (reutilizar su forma de montar `SpringTemplateEngine` + `LayoutDialect` + resolver de classpath), y comprobar el HTML con `contains`/expresiones regulares (Jsoup **no** está en el `pom.xml`; no añadir dependencias). Casos:
   - **Factura 68** (1 línea de 56,00, IVA 21 %, `ivaTotal` 11,76, `total` guardado 56,0, `enviadoagestor` "NO", `npagadaFactura` "PENDIENTE", `dfechaFactura` "2026-11-05", particular): `#detalleTotalAPagar` contiene "67,76"; etiquetas "Pendiente" y "Sin contabilizar"; existe `#btnEnviarGestor` y `#formEnviarGestor` con `action` `/facturas/contabilizar/{id}` y `volverAFactura=true`; `#detalleContadorLineas` = "1 artículo"; la tabla `#detalleLineas` tiene 6 `<th>` y ninguno es "Acción"; sale "05/11/2026" y no "2026-11-05"; no hay `input:not([type=hidden])`, `select`, `textarea`, ni los textos "Seleccionar", "materiales añadidos", "Generación y desglose"; no hay `confirm(` ni `alert(`.
   - **Orden**: en el HTML, el índice de `id="detalleCabecera"` < `id="detalleAcciones"` < `id="detalleCliente"` < `id="detalleLineas"` < `id="detallePago"` (< `id="masDatosFiscales"` si existe).
   - **Empresa con IRPF** (base 100, IVA 21, IRPF 15, `enviadoagestor` "SI", `npagadaFactura` "PAGADO"): total "106,00"; fila de retención con "15,00"; etiquetas "Pagada" y "Contabilizada"; **no** existe `#btnEnviarGestor` ni `#formEnviarGestor`; el enlace "Facturas" apunta a `/facturas/listarFacturasContabilizadas`.
   - **Sin IRPF**: no aparece "Retención IRPF".
   - **Datos fiscales**: con `tipoFactura` "SIMPLIFICADA" y `territorioOperacion` "CANARIAS" → `<details id="masDatosFiscales">` sin `open`, con "Simplificada" y "Canarias"; con todos los campos fiscales y de emisor null y sin `empresaEmisora` → no existe `#masDatosFiscales`.
   - **Pago**: sin `iban` ni `condicionesPago` ni `fechaVencimiento` → no aparecen los rótulos "IBAN", "Plazo de pago", "Vencimiento"; con ellos → aparecen y el vencimiento en dd/MM/aaaa.
   - **Descripción/observaciones**: vacías o solo espacios → no existen `#detalleDescripcion` ni `#detalleObservaciones`.
   - **Flash**: con `success` en el contexto se pinta `<output class="d-block alert alert-success">`; con `error`, `.alert-danger[role=alert]`.
   - **Escapado**: gestor con nombre `<b>X</b>` → en el HTML aparece escapado en el `data-gestor-nombre` (no como etiqueta).
   - **Gestor no listo** (`gestorConfirmacion` null): `#btnEnviarGestor` sigue existiendo con `data-gestor-listo="false"`.
5. **Sin cambios y deben pasar**: `FacturaListadoTemplatesTest`, `FacturaVerTemplateTest`, `FacturaGestorErroresTest`, y el test de arranque de contexto (`mvn -B -ntp test`).

## Riesgos y dudas
Ninguna bloquea. Decisiones tomadas en esta spec, dentro de lo que el issue delega:
- **Reenviar al gestor** en facturas ya contabilizadas no sale en la vista: el issue dice "solo si está sin contabilizar". Si Juanma lo quiere, es añadir un botón con el mismo patrón contra `/facturas/reenviar-gestor/{id}` (ya existe).
- **"Pago parcial"**: el issue solo nombra Pendiente/Pagada, pero el dato admite `PARCIAL`; se muestra como "Pago parcial".
- **Descarga en móvil**: se resuelve en el servidor (`?descargar=true`) porque el FAB pierde el atributo `download`; el cambio en `admin_layout.html` (copiar `target`/`rel`) afecta a todas las pantallas con `.toolbar`, pero solo añade atributos que el enlace original ya tenía.
- **Enlace al pedido**: `/pedidos/ver/{npedido}` ya filtra por empresa (`ClienteServiceImpl.findPedidoById` usa `findByNpedidoAndEmpresaId`); no hace falta nada más.
- **`factura/ver.html` y las ramas `modoVista` de `form.html`** quedan como código muerto tras este cambio; se proponen para limpiar en la revisión #138 (junto con `FacturaVerTemplateTest` y las comprobaciones de modo vista de `FacturaListadoTemplatesTest`).
- Facturas antiguas sin `nfactura` muestran el `id` como número (igual que hoy `ver.html`).

## Notas para los docs de área (aplicar cuando se fusione el PR #147; no editar ahora `frontend.md` ni `backend.md`)
**frontend.md** (sección "Facturas"):
- `factura/detalle.html` (P-139): vista de una factura emitida (`GET /facturas/ver/{id}`). Orden: cabecera (nº, fecha, etiquetas Emitida/pago/gestor, total a pagar) → `.toolbar` (Ver/Imprimir PDF, Descargar PDF `?descargar=true`, Enviar al gestor solo sin contabilizar con `mostrarConfirmacion` y `#formEnviarGestor` → `/facturas/contabilizar/{id}` con `volverAFactura=true` y los tres campos `*Confirmado`, Pedido, Cliente, Facturas) → resumen cliente/importes → líneas (sin "Acción") → pago → `<details id="masDatosFiscales">` cerrado → descripción/observaciones. Solo se pintan los campos con valor. Fechas con `FechaVista.dmy`.
- `factura/form.html` ya no se usa en modo vista; `factura/ver.html` sigue sin uso.
- `admin_layout.html` · `initDynamicMobileFAB`: los enlaces del FAB copian también `target` y `rel`.
- Pruebas: `FacturaDetalleTemplateTest`.

**backend.md** (sección "Facturas"):
- `FacturaController.ver` devuelve `factura/detalle`; modelo: `factura`, `clienteEmpresa`, `empresaEmisora`, `totalConImpuestos`, `gestorConfirmacion`, `contabilizada`, `titulo`.
- `GET /facturas/pdf/{id}?descargar=true` → `Content-Disposition: attachment`.
- `util/FechaVista.dmy(Object)`: fechas a `dd/MM/yyyy` desde String ISO, `dd/MM/yyyy`, `Date.toString()`, `Date` y `java.time`; nunca lanza.
- Pruebas: `FechaVistaTest`, ampliaciones de `FacturaNavigationTest` y `FacturaPdfAccessTest`.
