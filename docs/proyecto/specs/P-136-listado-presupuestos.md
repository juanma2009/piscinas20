# P-136 · Listado de Presupuestos con el aspecto del de Trabajos (issue #136)

## Objetivo
Que el listado de presupuestos tenga el mismo aspecto y manejo que el de trabajos: tarjeta azul, accesos directos, tabla igual y filtros plegados con el botón "Mostrar filtros". En el móvil, los accesos van en el botón flotante. Los filtros, la paginación y las acciones no cambian de comportamiento.

## Decisiones provisionales (Juanma no ha respondido a las dudas del issue; las puede confirmar o cambiar)
| # | Duda del issue | Decisión provisional, confirmable por Juanma |
|---|---|---|
| D1 | ¿Filtros plegables solo en presupuestos o en todos los listados? | **Ahora solo en presupuestos.** El bloque de filtros plegables y el botón flotante se sacan a un **fragmento Thymeleaf nuevo y reutilizable** (más su CSS y su JS). **No** se cambia en este PR el listado de pedidos, facturas, clientes ni ningún otro. Si se aplica a otros listados, irá en #138 o en el issue de cada pantalla. |
| D2 | ¿Qué accesos directos? | **Nuevo presupuesto, Filtros, Nuevo cliente, Clientes**, en este orden y con los mismos iconos y textos en escritorio y en móvil. Sin "Galería" ni "Crear material", que en presupuestos no pintan nada. |
| D3 | Con filtros aplicados, ¿desplegar o mostrar un contador? (el issue acepta cualquiera de las dos) | **Las dos cosas**: si hay algún filtro activo, el bloque llega **desplegado** desde el servidor y el botón muestra **cuántos** hay (p. ej. "Ocultar filtros 2"). |

## Situación actual (leída en el código, base `90e9d2e`)
- `src/main/resources/templates/presupuesto/listar.html`:
  - Cabecera propia con degradado oscuro (`.presupuestos-card`).
  - Botón "Nuevo presupuesto" dentro de la cabecera.
  - Formulario GET `#filtrosPresupuestos` **siempre visible**. Campos: cliente (Select2), estado, emitido desde/hasta (bootstrap-datepicker) y número.
  - Tabla `table-striped table-hover table-sm tabla-presupuestos` **sin DataTables**, con cabecera `thead-dark`.
  - Acciones por fila: Ver (`btn-info`), PDF y Duplicar (POST `form.js-accion-presupuesto`).
  - Contador "N presupuestos" y la paginación del servidor (`paginator-nav :: paginator`).
  - **Sin botón flotante.**
- `controllers/PresupuestoController.java:95-117` (`listar`):
  - Filtro `FiltroPresupuesto` por GET (`models/dto/FiltroPresupuesto.java`), páginas de `TAMANO_PAGINA`.
  - `PageRender` con `filtro.urlListado(...)`, para que la paginación conserve los filtros.
  - Si un filtro llega mal formado, se ignora (queda a `null`) y se avisa con `warning`.
  - El aislamiento por empresa está en `presupuestoService.buscar` y en la lista de `clientes`. **Este PR no lo toca.**
- `static/js/presupuestos.js`:
  - Inicializa Select2 y el datepicker sobre `#filtrosPresupuestos`. **Ese id debe mantenerse.**
  - Usa `noConflict` del datepicker por el choque con jQuery UI.
  - Se vuelve a inicializar en `ajaxComplete`, para la navegación SPA.
- Referencias de aspecto:
  - `templates/pedido/pedidolistar.html`, con el CSS "Filtros: toggle con altura real", el texto "Mostrar/Ocultar Filtros" y el FAB `#fabMenu`.
  - `templates/factura/listarFactura.html`, la pantalla de referencia de la regla de `.claude/agents/dev-frontend.md`:
    - Barra `.toolbar` con `data-mobile-fab="static"`.
    - FAB propio con la clase `factura-fab-wrapper`.
    - Tabla `data-dt="auto" data-dt-paging="false"` y columnas `class="all"`.
    - Una sola paginación, a la derecha.
- Layout: `admin/admin_layout.html:249-330` (`initDynamicMobileFAB`).
  - Si hay una `.toolbar` **sin** `data-mobile-fab="static"`, genera un FAB a partir de ella y **borra todo `.fab-wrapper`** de la página.
  - Por eso hay que marcar la barra como `static` y que el FAB propio no dependa de la clase `.fab-wrapper` (ver la sección "Fragmento reutilizable").
- DataTables:
  - `admin/shared/file_script.html:66-140`: textos en castellano (`DATATABLES_ES`), `initAutoDataTables` y `data-dt-paging="false"` para la paginación del servidor.
  - En móvil (≤ 1400 px) activa Responsive.

## Alcance
**Entra**
1. Rehacer `presupuesto/listar.html` con el esqueleto común:
   - tarjeta con cabecera en degradado azul;
   - barra de accesos en escritorio;
   - filtros plegables;
   - tabla DataTables con la paginación del servidor;
   - una sola paginación, a la derecha;
   - FAB en móvil.
2. Fragmento Thymeleaf **nuevo** y reutilizable para el botón de filtros, el panel plegable y el FAB, con su CSS y su JS propios en ficheros estáticos nuevos.
3. Contador de filtros activos, calculado en la plantilla. No hacen falta cambios de backend.
4. Tests de plantilla.

**No entra**
- Cambiar `pedido/pedidolistar.html`, `factura/*` u otros listados para usar el fragmento (D1).
- Añadir acciones nuevas por fila (editar, cambiar de estado). Hoy el listado solo tiene Ver, PDF y Duplicar; el resto sigue en la ficha `presupuesto/ver.html`.
- Los textos de DataTables y la doble carga de jQuery en `admin/shared/header.html` y `left_side.html` (#138): **no se arreglan aquí**.
- Cambiar los filtros, la consulta, la paginación o la seguridad. **No se tocan**:
  - `SecurityConfig`, `UserController`, `templates/user/*`, `templates/factura/*`;
  - `admin/admin_layout.html`, `admin/shared/*`, `static/css/style.css`;
  - los `.properties`;
  - `docs/proyecto/backlog.md`, `estado.md`, `frontend.md` y `backend.md`. Las notas de área van al final de esta spec.

## Criterios de aceptación
1. **Esqueleto.** `presupuesto/listar.html` pinta:
   - una tarjeta `card` con `card-header` en degradado azul (`#0062cc → #004085`), icono `fa-file-signature` y título "Presupuestos" en mayúsculas;
   - debajo, una barra `.toolbar d-none d-md-flex` con `data-mobile-fab="static"`.

   El CSS de la página va limitado a un contenedor propio (p. ej. `.listado-presupuestos`), para no afectar a otras pantallas cargadas por SPA. Se elimina el degradado oscuro `.presupuestos-card`.
2. **Accesos (D2).** La barra de escritorio tiene exactamente estos 4 accesos, en este orden:

   | Acceso | Destino | Botón | Icono |
   |---|---|---|---|
   | Nuevo presupuesto | `@{/presupuestos/form}` | `btn-outline-success` | `fa-plus` |
   | Mostrar filtros | botón, no enlace | `btn-outline-primary` | `fa-filter` |
   | Nuevo cliente | `@{/form}` | `btn-outline-primary` | `fa-user-plus` |
   | Clientes | `@{/listar}` | `btn-outline-primary` | `fa-user` |

   El FAB de móvil (`d-block d-md-none`) tiene **los mismos 4 accesos**, con el mismo texto (`fab-label` y `title`) y el mismo icono. El botón "Nuevo presupuesto" sale de la cabecera.
3. **Filtros plegados por defecto.** Sin filtros activos:
   - el panel de filtros se pinta cerrado: clase sin `abierto`, `max-height:0`, contenido no enfocable con el teclado (`visibility:hidden` al cerrar);
   - el botón dice "Mostrar filtros" y lleva `aria-expanded="false"` y `aria-controls` con el id del panel.
4. **Animación y texto.**
   - Al pulsar el botón, el panel se despliega con la misma animación que pedidos: `transition: max-height .3s ease-in-out` hasta `scrollHeight`, y después `max-height:none` en `transitionend`, para que Select2 y el datepicker no queden cortados.
   - El texto pasa a "Ocultar filtros" y `aria-expanded="true"`.
   - Al volver a pulsar, se pliega y vuelve a "Mostrar filtros".
   - En móvil, el acceso "Filtros" del FAB hace lo mismo y cierra el menú del FAB.
5. **Filtros activos (D3).**
   - Son filtros activos `filtro.cliente`, `filtro.estado`, `filtro.desde` y `filtro.hasta` cuando no son `null`, y `filtro.numero` cuando no está en blanco. `page` no cuenta.
   - Si hay N > 0 filtros activos:
     - el panel llega **ya desplegado desde el servidor** (clase `abierto` y `aria-expanded="true"`, sin esperar al JS);
     - el botón dice "Ocultar filtros" con un contador `<span class="badge ...">N</span>`, más `title`/`aria-label` "N filtros activos";
     - el FAB muestra el mismo contador en "Filtros".
   - Un filtro mal formado, que el controlador ignora, no cuenta.
6. **Formulario de filtros.** Siguen igual:
   - el `id="filtrosPresupuestos"`, el método GET, la acción `@{/presupuestos/listar}` y los nombres `cliente`, `estado`, `desde`, `hasta` y `numero`;
   - los ids de los campos (`filtroPresupuestoCliente`, etc.);
   - los botones "Filtrar" y "Limpiar filtros" (este último enlaza a `@{/presupuestos/listar}`).

   Select2 y el datepicker de `presupuestos.js` siguen funcionando, también con el panel plegado al cargar.
7. **Tabla.** Es `table table-striped table-bordered datatable w-100` con:
   - `id="tablaPresupuestos"`, `data-dt="auto"` y `data-dt-paging="false"`;
   - `thead class="table-dark"`;
   - las mismas columnas que hoy, con "Número" y "Acciones" marcadas `class="all"` y `data-priority="1"`. No usa `data-dt-control`.

   DataTables solo busca y ordena dentro de la página actual. No pinta su paginación ni su "Mostrando X de Y".
8. **Acciones por fila.** Se mantienen las mismas acciones y destinos:
   - Ver: `btn-outline-primary` (azul).
   - PDF: `btn-outline-info`, `target="_blank" rel="noopener"`.
   - Duplicar: `btn-outline-secondary`, POST con `class="js-accion-presupuesto"` y CSRF.

   Todos son `btn-sm` con `title` y `aria-label`, y miden 45×45 px en móvil (≤ 575.98 px).
9. **Paginación.**
   - Hay una sola, la del servidor (`paginator-nav :: paginator`), alineada a la derecha. Solo se pinta si hay más de una página (`page.totalPaginas > 1`).
   - Sigue conservando los filtros (`/presupuestos/listar?cliente=...&page=N`).
   - El contador "N presupuestos" puede quedarse a la izquierda.
10. **Estado vacío.**
    - Con 0 resultados no se pinta la tabla, pero sí la tarjeta, la barra, el FAB y los filtros. Si el vacío se debe a los filtros, estos llegan desplegados (criterio 5).
    - Se mantiene el aviso "No hay presupuestos con estos filtros." y su botón "Crear el primero".
11. **Mensajes.** `success`, `error`, `warning` e `info` siguen pintándose, ahora dentro de `card-body` como en facturas.
12. **SPA y robustez.**
    - El JS del fragmento usa **delegación sobre `document` con `addEventListener` nativo**, protegida contra un doble registro (bandera `window.ListadoPlegable`). Así funciona aunque el contenido llegue por AJAX (`#mainContent`) y no depende de qué instancia de jQuery quede cargada (#138).
    - El estado inicial lo decide el servidor, no el JS.
    - No usa `alert` ni `confirm`.
13. **Responsive.** Se revisa con Playwright a 390 px y a 1600 px:
    - en escritorio se ven la barra y la tabla, sin FAB;
    - en móvil se ven el FAB y la tabla con las columnas Número y Acciones visibles, sin barra;
    - no hay scroll horizontal de la página fuera de la tabla.
14. **Ids únicos.** Todos los ids del fragmento se derivan de su parámetro `id` (`<id>-panel`, `<id>-toggle`, `<id>-fab`, `<id>-fab-menu`, `<id>-fab-filtros`). Si se incluye dos veces con ids distintos, no se repite ninguno.
15. **CI en verde** (`mvn -B -ntp test`).

## Fragmento reutilizable (diseño)
Son ficheros **nuevos** (ninguno es del layout compartido):
- `src/main/resources/templates/fragmentos/listado-plegable.html` (carpeta nueva `fragmentos/`). Tiene tres fragmentos:
  - `botonFiltros(id, activos)`:
    - es el `<button type="button">` de la barra;
    - lleva `data-filtros-toggle` con el id del panel, `aria-controls`, `aria-expanded` y el texto "Mostrar filtros"/"Ocultar filtros" según `activos > 0`;
    - lleva el contador si `activos > 0`.
  - `fab(id, etiqueta, activos, accesos)`:
    - es el FAB de móvil. El contenedor lleva la clase `listado-fab d-block d-md-none`, **no** `.fab-wrapper`, para que `initDynamicMobileFAB` no lo borre, y usa el `.fab-menu`, `.fab-btn`, `.fab-item` y `.fab-label` de `style.css`;
    - el botón principal es `<id>-fab` con `aria-label` = etiqueta y `aria-expanded`;
    - `accesos` es una **expresión de fragmento** con los accesos propios de la pantalla y se inserta con `th:insert="${accesos}"`;
    - el fragmento añade él mismo el acceso "Filtros" (`<id>-fab-filtros`, con `data-filtros-toggle` y el contador), en la posición que indica la pantalla. Opción sencilla: pasar dos expresiones, `accesosAntes` y `accesosDespues`, para respetar el orden de D2. Elige la variante más simple y documéntala en el propio fichero.
  - `panelAtributos`: no es un fragmento. El panel lo pone la pantalla, envolviendo su formulario en un `<div id="<id>-panel" class="listado-filtros" th:classappend="${activos > 0} ? 'abierto'">`. Las clases y los atributos se documentan en un comentario del fichero.
- `src/main/resources/static/css/listado-plegable.css`: estilos de `.listado-filtros` (cerrado, `.abierto`, transición), `.listado-fab` (posición fija abajo a la derecha, `z-index` 1040) y el contador. Debe ser genérico, sin nada de presupuestos.
- `src/main/resources/static/js/listado-plegable.js`: abre y cierra por delegación (`[data-filtros-toggle]` y `[data-fab-toggle]`), actualiza el texto, `aria-expanded` y la clase `abierto`, y ajusta las columnas de DataTables tras la animación, si existen. Es idempotente y no usa jQuery UI.

Para los accesos del FAB de presupuestos, añadir en `templates/presupuesto/fragmentos.html` (fichero que ya existe) un fragmento `accesosListadoFab`. El texto y el icono deben coincidir con la barra; el test lo comprueba.

> Patrón de cálculo de filtros activos en la plantilla (sin backend):
> `th:with="filtrosActivos=${(filtro.cliente != null ? 1 : 0) + (filtro.estado != null ? 1 : 0) + (filtro.desde != null ? 1 : 0) + (filtro.hasta != null ? 1 : 0) + (#strings.isEmpty(filtro.numero) ? 0 : 1)}"`
> (`#strings.isEmpty` trata como vacío un texto en blanco, igual que `FiltroPresupuesto.urlListado`).

## Reparto

### dev-frontend (único responsable)
| Fichero | Cambio |
|---|---|
| `src/main/resources/templates/fragmentos/listado-plegable.html` | **Nuevo**: fragmentos `botonFiltros` y `fab` (ver la sección "Fragmento reutilizable"). |
| `src/main/resources/static/css/listado-plegable.css` | **Nuevo**. |
| `src/main/resources/static/js/listado-plegable.js` | **Nuevo**. |
| `src/main/resources/templates/presupuesto/listar.html` | Rehacer con el esqueleto común (criterios 1-14). Cargar `listado-plegable.css` en `<head>` y `listado-plegable.js` en `layout:fragment="script"`, **antes** de `presupuestos.js`. Mantener Select2 y el datepicker. Usar rutas sin barra inicial en `th:replace` (`fragmentos/listado-plegable :: ...`). |
| `src/main/resources/templates/presupuesto/fragmentos.html` | Añadir `accesosListadoFab` (Nuevo presupuesto, Nuevo cliente y Clientes, porque Filtros lo pone el fragmento genérico). |
| `src/main/resources/static/js/presupuestos.js` | Solo si hace falta: al abrir el panel, recalcular el ancho de Select2 si se ve mal. No cambiar el resto. |
| `src/test/java/.../controllers/PresupuestoTemplatesTest.java` | Ampliar (ver la sección "Pruebas"). |
| `src/test/resources/templates/test/listado-plegable-demo.html` | **Nuevo** (opcional, recomendado): una página mínima que incluye el fragmento dos veces con ids distintos, para el test de reutilización. |

### dev-backend / dev-bd
No aplica. El contador se calcula en la plantilla y el controlador ya da `filtro`, `page`, `presupuestos`, `clientes` y `estados`. Si dev-frontend prefiere un método `FiltroPresupuesto.getNumeroFiltrosActivos()`, se pide como subtarea pequeña de dev-backend con su test unitario. No es necesario.

## Pruebas
Las pruebas de plantilla van en `PresupuestoTemplatesTest`: motor Thymeleaf con `LayoutDialect` y `Java8TimeDialect`, sin contexto Spring. Son las mismas que ya existen; no necesitan H2.
1. **Ampliar `listarPintaFilasBadgesFiltrosYPaginador`.** Su filtro tiene 4 activos: cliente, estado, desde y número. Debe comprobar:
   - todas las aserciones actuales, que deben seguir pasando: filas, badges, importe, fecha del filtro, opción seleccionada, URL del paginador con filtros, `/presupuestos/2/duplicar`, PDF, mensajes y `presupuestos.js`;
   - el panel con la clase `abierto` y el botón con `aria-expanded="true"`, el texto "Ocultar filtros" y el contador `>4<`;
   - la tabla `id="tablaPresupuestos"` con `data-dt="auto"` y `data-dt-paging="false"`;
   - `thead class="table-dark"` y `class="all"` en Acciones;
   - `data-mobile-fab="static"`;
   - que se cargan `/css/listado-plegable.css` y `/js/listado-plegable.js`.
2. **Nuevo `listarSinFiltrosLlegaPlegado`.** Con `new FiltroPresupuesto()`:
   - el panel sin `abierto`, `aria-expanded="false"`, "Mostrar filtros" y sin contador;
   - `id="filtrosPresupuestos"` y `method="get"` siguen ahí.
3. **Nuevo `listarNumeroEnBlancoNoCuentaComoFiltro`.** Con un filtro con solo `numero = "   "`: plegado, sin contador.
4. **Nuevo `listarAccesosIgualesEnBarraYFab`.**
   - "Nuevo presupuesto", "Filtros"/"Mostrar filtros", "Nuevo cliente" y "Clientes" aparecen en la barra y en el FAB, con `href="/presupuestos/form"`, `href="/form"` y `href="/listar"`.
   - No aparecen "Galería" ni "Crear Material".
   - El FAB usa `listado-fab` y no `fab-wrapper`.
5. **Ajustar `listarVacioMuestraAviso`.**
   - Sustituir `assertFalse(html.contains("tabla-presupuestos table"))` por `assertFalse(html.contains("id=\"tablaPresupuestos\""))`.
   - Comprobar que se pintan la barra y el FAB.
   - Con 1 página, no se pinta `class="pagination"`.
6. **`listarYVerUsanElDatoDelServidorParaElNombre`**: debe seguir pasando sin cambios.
7. **Nuevo `fragmentoListadoPlegableEsReutilizable`** (con la plantilla de test opcional): al incluirlo dos veces con `id` "a" y "b", aparecen `a-panel`/`b-panel`, `a-toggle`/`b-toggle` y `a-fab`/`b-fab`, y ningún id se repite.
8. Ejecutar la suite completa con `mvn -B -ntp test`. Revisión manual con Playwright a 390 px y 1600 px:
   - abrir y cerrar filtros, desde la barra y desde el FAB;
   - Select2 y el datepicker dentro del panel desplegado;
   - paginar con filtros;
   - Duplicar.

   Adjuntar capturas en el PR.

## Riesgos y dudas
- **D1, D2 y D3 son decisiones provisionales, confirmables por Juanma.** Ninguna bloquea. Si Juanma pide el mismo comportamiento en todos los listados, se reutiliza el fragmento pantalla a pantalla dentro de #138, no en este PR.
- **Búsqueda de DataTables solo en la página actual.** Con la paginación del servidor, la caja "Buscar" de DataTables filtra únicamente las filas visibles, igual que en facturas. Lo mismo pasa con la ordenación por columnas. Para buscar en todo el listado están los filtros del servidor. Duda para Juanma, que no bloquea: ¿ocultar el buscador de DataTables en este listado (`searching:false` vía atributo) para no confundir? Provisionalmente se deja, como en facturas.
- **FAB del layout.** `initDynamicMobileFAB` borra todo `.fab-wrapper` si alguna barra no es `static`. El fragmento usa `listado-fab` y la barra `data-mobile-fab="static"`; si alguien quita ese atributo, aparecerán dos FAB.
- **Doble jQuery (#138).** `header.html` y `left_side.html` cargan jQuery de nuevo después de jQuery UI. El JS nuevo usa DOM nativo para no depender de ello, y el datepicker sigue con el `noConflict` de `presupuestos.js`. **No se arregla aquí.**
- **Navegación SPA.** No hay enlaces `ajax-link` en las plantillas, pero el layout carga `#contentFragment` con `.load(url + " #contentFragment")`, que **no ejecuta los `<script>`** de la página. La delegación sobre `document` funciona solo si `listado-plegable.js` ya se cargó antes. Si en el futuro se navega por SPA hasta presupuestos desde otra pantalla, haría falta cargarlo en el layout (está fuera de alcance porque no se toca el layout compartido). Lo mismo pasa hoy con `presupuestos.js`.
- **Accesibilidad del panel plegado.** Sin `visibility:hidden` tras cerrar, el teclado podría entrar en campos invisibles. Está cubierto en el criterio 3.

## Notas de área (en lugar de `frontend.md` y `backend.md`, que no se tocan en este PR)
- **Frontend:**
  - Nuevo fragmento `fragmentos/listado-plegable.html` (`botonFiltros`, `fab`) con `static/css/listado-plegable.css` y `static/js/listado-plegable.js`. Es el patrón previsto para los listados con filtros plegables.
  - `presupuesto/listar.html` pasa al esqueleto común de facturas y pedidos.
  - `presupuesto/fragmentos.html` añade `accesosListadoFab(parte)` (`'antes'`: Nuevo presupuesto; `'despues'`: Nuevo cliente y Clientes).
  - Variante elegida del FAB (implementación): `fab(id, etiqueta, activos, antes, despues)`; "Filtros" queda entre las dos expresiones de fragmento (`~{}` si una está vacía). Documentado en el comentario de `fragmentos/listado-plegable.html`.
  - El texto del botón va en `<span data-filtros-texto>` (el JS solo cambia ese texto; icono y contador se conservan). Durante la animación el panel lleva la clase `animando`.
  - En ≤ 575.98 px el listado reduce el padding de `card-body` y de la celda de acciones para que Número + Acciones (3 botones de 45×45) quepan a 390 px sin scroll horizontal.
  - Visto en la revisión, **previo y fuera de alcance**: el desplegable de bootstrap-datepicker se pinta fuera de pantalla (~2000 px de ancho, anclado al `body`), igual con la plantilla anterior; parece un choque de CSS global con las tablas del datepicker. Propuesto para #138.
  - Cuando se cierre el bloque de #138, el jefe de proyecto pasará estas notas a `docs/proyecto/frontend.md`.
- **Backend:** sin cambios.
