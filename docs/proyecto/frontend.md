# Frontend

_Generado del código el 2026-12-07; actualizado el 2026-12-17 (P-138 bloque 1). Lo mantiene `dev-frontend`._

## Plantillas (`src/main/resources/templates/`)

- `admin/`: header.html left_side.html file_script.html footer.html style.html dashboard.html dashboard_gestion.html admin_layout.html 
- `albaran/`: plantilla-items.html form.html listarAlbaranes.html ver.html autocomplete-productos.html 
- `balance/`: ver.html 
- `citas/`: form.html listar.html 
- `configuracion/`: configuracion.html 
- `empresa/`: perfil.html 
- `factura/`: plantilla-items.html form.html listarFacturaCon.html ver.html listarFactura.html 
- `gestor/`: form.html 
- `inventario/`: dashboard.html formCompra.html compras.html 
- `metodo/`: listarMetodo.html metodoForm.html 
- `notificaciones/`: notifications.html 
- `pedido/`: pedidofotolistar.html pedidolistar.html pedidoform.html pedidover.html fragmentos.html (P-138)
- `presupuesto/`: listar.html form.html ver.html plantilla-lineas.html fragmentos.html (P-117)
- `produccion/`: historialLote.html formCerrarOrden.html listar.html formOrden.html 
- `productos/`: materialForm.html listarMaterial.html 
- `proveedor/`: proveedorForm.html listarProveedor.html 
- `roles/`: roles.html 
- `soporte/`: listar.html 
- `superadmin/`: incidencia_detalle.html dashboard.html sistema.html ingresos.html empresas.html incidencias.html empresa_nueva.html empresa_editar.html gastos.html empresa_detalle.html 
- `suscripcion/`: vencida.html 
- `user/`: profile.html list_users.html create_user_with_role.html assign_role.html 
- `workshop/`: checklist-detail.html checklist.html 
- raíz: activar_cuenta.html form.html listar.html login.html modal_fragment.html paginator-nav.html setup-totp.html signup.html ver.html verify-totp.html verify_2fa.html 

- `fragmentos/`: avisos.html (P-145) listado-plegable.html (P-136) pantalla.html (P-138)

Layout de administración: `admin/admin_layout.html`.

## Guía de estilo y accesos rápidos (P-138)

Inventario de pantallas y bloques: `docs/proyecto/specs/P-138-mismo-aspecto.md`. Referencia visual: `factura/listarFactura.html` y, ya con las piezas comunes, `pedido/pedidolistar.html`. **Toda pantalla nueva o tocada sigue esta guía.**

### Esqueleto común
```html
<div layout:fragment="content">
  <div class="container-fluid px-2 px-md-3 listado-comun">      <!-- listado-comun solo en listados -->
    <section class="content-header">
      <div class="card">
        <div th:replace="fragmentos/pantalla :: cabecera('fa-list', 'Listado de …')"></div>
        <div class="toolbar …"> accesos rápidos </div>
        <div class="card-body">
          <div th:replace="fragmentos/avisos :: avisosFlash"></div>
          filtros (listados) · tabla / contenido
        </div>
        <div class="listado-paginador d-flex justify-content-end px-3 pb-3" th:if="${page != null and page.totalPaginas > 1}">
          <nav th:replace="paginator-nav :: paginator"></nav>
        </div>
      </div>
    </section>
    FAB (solo si la barra es data-mobile-fab="static")
  </div>
</div>
```
- **Tarjeta, cabecera, barra y FAB** ya tienen estilo global en `/css/style.css` (`.card`, `.card-header` en degradado azul y mayúsculas, `.toolbar`, `.fab-*`). **No copiarlos** en el `<style>` de la plantilla. La cabecera, con `fragmentos/pantalla :: cabecera(icono, titulo)` (sin `bg-primary`).
- **Listados**: cargar `<link rel="stylesheet" th:href="@{/css/listados.css}"/>` y poner `listado-comun` en el contenedor: tabla con scroll horizontal, celdas `nowrap`, panel de filtros gris (`.listado-filtros-cuerpo`), paginador (`.listado-paginador`) y botones de fila (`.accion-listado`). Las reglas llevan `.listado-comun` delante porque `/css/style.css` se vuelve a cargar después de la página (`header.html`/`left_side.html`) y su `.btn` ganaría.
- **Tablas**: `table table-striped table-bordered datatable w-100`, cabecera `thead.table-dark`, `<th scope="col">` en las nuevas. DataTables en castellano (`window.DATATABLES_ES`, ver Convenciones). **Una sola paginación, a la derecha**: o la de DataTables (lista completa en el cliente) o la del servidor con `data-dt-paging="false"` y `.listado-paginador`, nunca las dos.
- **Columnas que nunca se ocultan**: casillas y Acciones con `class="all"` (`data-priority="1"` en HTML; `className: "all"` en columnas de JS). Las que identifican la fila (nº, cliente) con `responsivePriority` bajo.
- **Textos de la tabla pintada con JS**: como texto (`render: $.fn.dataTable.render.text()` o escapando), nunca como HTML.

### Accesos rápidos
Solo los de la pantalla, **los mismos en escritorio y en móvil**, en este orden:
1. **Crear** lo que se lista (listado) — verde.
2. **Filtros** (listados con filtros).
3. **Listado hermano** (p. ej. Pedidos ↔ Galería, Pendientes ↔ Contabilizadas).
4. **Ficha relacionada** (volver al listado desde una ficha o formulario; ficha del cliente desde el pedido; ficha del pedido desde su formulario o checklist).
5. **Acciones de la ficha**: editar, copiar, imprimir, enviar…
6. Ayuda/tutorial, al final (`ml-auto`).

No se ponen accesos a secciones sin relación (p. ej. «Crear material» en pedidos, «Galería» en clientes). Cada acceso condicionado con `sec:authorize` según P-134 2b (doble salvaguarda `!hasRole('SUPER_ADMIN') and (hasRole('ADMIN') or hasAuthority('SECCION_X_NIVEL'))`); el servidor decide igualmente.

**Dos formas de tener el mismo acceso en móvil:**
- **Fichas y formularios (por defecto): FAB dinámico.** Barra `<div class="toolbar">` **sin** `data-mobile-fab="static"`: `initDynamicMobileFAB` del layout oculta la barra en móvil y crea el FAB con los mismos enlaces (mismo icono y texto). Requisitos: cada acceso con icono `<i>` y texto; los `<button>` con `id` (el FAB los pulsa por id); colores del FAB según la clase (`btn-outline-success` o texto «Nuevo» → verde, `info`/«Galería» → azul claro, `warning` → amarillo, `danger` → rojo, resto azul). Ejemplos: `pedido/pedidover.html`, `pedido/pedidoform.html`, `workshop/checklist*.html`.
- **Listados con filtros plegables: FAB propio** de `fragmentos/listado-plegable :: fab` con la barra `data-mobile-fab="static"` (si no, el layout crea otro FAB). Los accesos se declaran en un fragmento de la sección con dos versiones (barra y FAB) para no copiarlos: p. ej. `pedido/fragmentos :: accesosBarra(actual, idFiltros)` y `accesosFab(parte, actual, idFiltros)`. Ejemplos: `pedido/pedidolistar.html`, `pedido/pedidofotolistar.html`, `presupuesto/listar.html`, `tiendaonline/listado.html`.
- **No** dejar un `<div class="fab-wrapper">` propio junto a una barra sin `static`: el layout lo borra (código muerto).

### Colores de las acciones
| Color | Uso | Ejemplos |
|---|---|---|
| `success` (verde) | crear, generar, enviar, activar | Nuevo pedido, Nuevo cliente, Generar factura, Enviar al gestor |
| `primary` (azul) | ver, editar, navegar | Ver, Editar, Pedidos, Clientes, Ficha del cliente |
| `info` (azul claro) | vista hermana o copia | Galería, Copiar |
| `warning` (amarillo) | desactivar, pausar | Desactivar rol |
| `danger` (rojo) | eliminar, dar de baja; orden de taller (`fa-fire`, se mantiene) | Eliminar, Abrir orden |
| `secondary`/`dark` | menú «Más acciones», deshabilitado, checklist | ⋮, Ya facturado, Checklist |

- **Barra**: `btn btn-outline-<color> btn-sm` con icono y texto (`fragmentos/pantalla :: accesoBarra`).
- **Filas**: `btn btn-outline-<color> btn-sm accion-listado` con solo icono, `title` y `aria-label`; 45×45 px en <576 px. Los atajos que también están en «Más acciones» llevan `accion-listado-extra` y no se muestran en móvil. Sin `btn-link`.
- **Confirmaciones y avisos**: `mostrarConfirmacion(titulo, cuerpo)` (promesa) y `mostrarMensaje(titulo, cuerpo, tipo)`; **nunca** `confirm()`/`alert()`. El cuerpo se pinta con `.html()`: escapar los datos. Para enlaces que confirman, `data-*` con los datos escapados y un manejador delegado (ejemplo: `a[data-pedido-confirmar]` en `pedido/pedidolistar.html`). Errores AJAX: si la respuesta es HTML o 401, «Sesión caducada»; si no, error genérico (nunca solo `console.error`).

### Fragmentos comunes (P-138)
- `fragmentos/pantalla :: cabecera(icono, titulo)`: `div.card-header` con `<i class="fas <icono> mr-2">` y el título escapado.
- `fragmentos/pantalla :: accesoBarra(href, icono, texto, color, id)`: `<a class="btn btn-outline-<color> btn-sm">` con icono, texto y `title`. Para condicionarlo por permisos, envolverlo en `<th:block sec:authorize="…">` (el `th:replace` se procesa antes que `sec:authorize`/`th:if` del mismo elemento).
- `fragmentos/pantalla :: accesoFab(href, icono, texto, color, id)`: el mismo acceso como `div.fab-item-container` (etiqueta + botón redondo `bg-<color>`), para los FAB propios.
- `pedido/fragmentos :: accesosBarra(actual, idFiltros)` / `accesosFab(parte, actual, idFiltros)`: accesos de los dos listados de pedidos (`actual` = `'listado'` o `'galeria'`).
- `/css/listados.css`: estilos comunes de listado (ver arriba).

### Pendiente en otros bloques (no tocado en el bloque 1)
- **Doble carga de jQuery** (aprobada por Juanma): `admin/shared/header.html` y `left_side.html` vuelven a cargar jQuery 3.5.1 después de jQuery UI; `sortable`, `autocomplete` y slick no funcionan (en Playwright salen `$(...).slick is not a function` y `$(...).sortable is not a function` en todas las páginas). Además `pedido/pedidover.html` y `pedido/pedidoform.html` cargan su propio jQuery (de `ajax.googleapis.com`, que la CSP bloquea) y jQuery UI. Se arregla en el bloque 5 (layout).
- `/css/style.css` fuerza `overflow: visible !important` en `.card`, `.card-body` y `.dataTables_scrollBody` (para los desplegables): las tablas más anchas que la tarjeta se salen de ella en vez de hacer scroll. Revisar con la doble carga.

## Pantallas con cambios recientes

### P-138 bloque 1 · Pedidos y trabajos (issue #138)
- **`pedido/pedidolistar.html`**: cabecera común; barra `static` + FAB de `listado-plegable` con `pedido/fragmentos` (Nuevo pedido · Filtros · Galería · Nuevo cliente · Clientes; se quitó «Crear material»). Filtros en `#pedidosFiltros-panel` (cerrado; tras buscar por AJAX se pliega con `ListadoPlegable.alternar`). Tabla: columnas de texto con `render.text()`, Nº pedido y Cliente con `responsivePriority` 1 y 2, Acciones `className: "all text-center"`. Acciones de fila `btn-outline-*` `accion-listado` (Ver azul, Editar azul, Generar factura verde, ya facturado gris deshabilitado, ⋮ gris); en móvil solo Ver y ⋮. «Dar de baja»/«Reactivar» con `mostrarConfirmacion` (enlace con `data-pedido-confirmar` y `data-ref`/`data-cliente`/`data-numero` escapados; manejador delegado `click.pedidos`). Errores de carga (DataTables `ajax.error`), búsqueda y tipos de pieza con `mostrarMensaje` (sesión caducada si la respuesta es HTML o 401). Sin el `<style>` copiado ni AdminLTE/Font Awesome/`table.css` de la página.
- **`pedido/pedidofotolistar.html`** (galería): cabecera común; barra `static` + FAB con los mismos accesos (Nuevo pedido · Filtros · Pedidos · Nuevo cliente · Clientes), ahora con permisos (antes se veían sin permiso). Filtros en `#galeriaFiltros-panel`: sin resultados se abren al cargar (como antes). Se quitó el CSS de FAB/filtros copiado y el FAB propio muerto. Las tarjetas que añade el scroll infinito escapan los datos.
- **`pedido/pedidover.html`**: cabecera común; barra (FAB dinámico): Pedidos · Ficha del cliente (`/ver/{id}`, `SECCION_CLIENTES_VER`) · Editar · Copiar · Checklist · Abrir orden (sigue `hasRole('ADMIN')`) · tutorial (`#pedidoVerBtnTutorial`). Se quitaron Galería, Clientes y Nuevo cliente.
- **`pedido/pedidoform.html`**: cabecera común con `${titulo}`; barra: Pedidos · Ficha del pedido y Checklist (solo al editar). Se quitaron Galería, Clientes y Nuevo pedido.
- **`workshop/checklist.html`**: Ficha del pedido · Pedidos (se quitaron Galería, Clientes, Nuevo pedido). **`workshop/checklist-detail.html`**: Volver al checklist · Ficha del pedido · Pedidos.
- Prueba: `controllers/PedidosAspectoTemplateTest` (barra = FAB por rol en listado y galería, accesos de ficha por rol, formulario y checklist en el fuente, sin `confirm(`/`alert(`, Acciones `all`, sin `btn-link`). `ListadosPermisosTemplateTest`: el Administrador ya no tiene «Crear material» en pedidos.


## Pantallas con cambios recientes

### P-115 · Joyero asignado en el formulario de pedido (issue #115)
- `pedido/pedidoform.html`, pestaña "Información general", primera fila (junto a Cliente, misma rejilla `col-md-4` > `form-group`): un único `<select id="empleadoUsuarioId" name="empleadoUsuarioId" class="form-control">` con la etiqueta **"Joyero asignado"** y la ayuda "Por defecto, el usuario en sesión", igual en alta, alta con cliente, copia y edición. Sustituye al input de solo lectura (`empleadoLogueado`, con candado) y al de texto libre `empleado`; ninguno de los dos atributos existe ya en el modelo y el formulario ya no envía `empleado`.
  - Las opciones salen de `${empleados}` (`List<OpcionEmpleado>`): `th:value="${o.id != null ? o.id : ''}"` (la opción vacía "— Selecciona joyero —" y el histórico sin usuario llevan `value=""`), `th:text` con el sufijo " (histórico)" si `historico`, y `th:selected="${o.seleccionada}"`. La plantilla no añade opciones propias: la vacía y las históricas las decide el servidor (`EmpleadoPedidoService`).
  - Sin Select2 (los demás `select` del bloque, Estado y Servicio, tampoco lo usan). El `div` lleva `th:fragment="campoEmpleado"` para poder probarlo aislado.
  - El JS de guardado construye los datos con `new FormData(this)` y copia todas las claves salvo `files`, así que el select se envía sin código adicional.
- Errores al guardar (`$.ajax` del submit, callback `error`): ahora se muestran siempre con `mostrarMensaje` (antes el `alert` estaba comentado y no se veía nada). En un 400 se usa como detalle el `error` del JSON (`"Empleado no válido para esta empresa"`, `"Selecciona el joyero asignado"`), escapado; si no viene, el texto genérico. Si la respuesta es la página de login (401, o 200 con HTML), se avisa "Sesión caducada" en lugar de un error genérico y no se inyecta nada. El botón Guardar se rehabilita.
- Prueba: `controllers/PedidoFormEmpleadoTemplateTest` (renderiza el fragmento `campoEmpleado` con opción vacía, histórica y seleccionada; comprueba en el fuente que no quedan `empleadoLogueado`, `name="empleado"` ni `alert(`, y que el 400 lee `error`).

### P-126 fase 1 · SMS de pedido terminado (issue #126)
- `configuracion/configuracion.html`: pestaña **"Mensajes al cliente"** (`#mensajesCliente`), visible solo con `sec:authorize="hasRole('ADMIN')"` (la plantilla declara `xmlns:sec`). Contiene el `custom-switch` `#smsTerminadoActiva` ("Enviar SMS al cliente cuando el pedido esté terminado") y el texto actual del SMS en solo lectura (`#smsTerminadoTexto`).
  - JS en el propio bloque `layout:fragment="script"`: `initMensajesCliente()` se llama desde `$(document).ready` (también se ejecuta si la página llega por AJAX) y no hace nada si la pestaña no existe (usuario sin ADMIN).
  - Carga con `GET /api/configuracion/mensajes/SMS_PEDIDO_TERMINADO` y guarda con `PUT` (`{"activa": bool}`, JSON). Resultado con `mostrarMensaje` (`success`/`danger`); si falla el PUT, el interruptor vuelve a su valor anterior. 403 → "Solo un administrador puede cambiar esta opción"; 400 → se muestra el `error` del JSON.
  - Sesión caducada: si la respuesta es HTML (login) no se inyecta; al cargar se redirige a `/login?error=session_expired` y al guardar se avisa con `mostrarMensaje`.
  - Fase 2 (pendiente): editor del texto, marcadores, vista previa, contador y "Restaurar por defecto".
- `pedido/pedidoform.html`: si la respuesta de `POST /pedidos/form` trae `aviso` (SMS no enviado por falta de teléfono o error), se guarda en `avisoGuardadoPedido` y `mostrarModalOpciones` muestra primero `mostrarMensaje('Aviso', ..., 'warning')` (texto escapado); al cerrarlo aparece el modal de opciones de siempre. El flujo de éxito no cambia.
- `pedido/pedidover.html`: bloque **"SMS al cliente"** (`#pedidoVerEstadoSms`) junto a "Estado del Pedido", con badge según `${pedido.estadoSmsClave}`: `ENVIADO` verde (+ `fechaEnvioSms` en `dd/MM/yyyy`; la columna es DATE, sin hora), `ERROR` rojo, `SIN_TELEFONO` amarillo, `DESACTIVADO` y `NO_ENVIADO` gris. El texto sale de `${pedido.estadoSmsTexto}` (método `@Transient` de `Pedido`).

### P-145 paso 1a · Alta de usuarios PENDIENTE y enlace de activación (issue de correo)
Spec: `docs/proyecto/specs/P-145-correo.md` (criterios 6-10). Endpoints en `backend.md`.
- **`user/create_user_with_role.html`** (`/users/new`): el formulario lleva `id="formCrearUsuario"`; el envío (`POST /api/users/crear-pendiente`, JSON + cabecera CSRF del `meta`) muestra el mensaje real del servidor con `mostrarMensaje`, siempre escapado:
  - 200 con `emailEnviado: true` → `success` con `message`.
  - 200 con `emailEnviado: false` → `warning`: "Usuario creado, pero el email no se pudo enviar. <motivo> Puedes reenviarlo o copiar el enlace desde la lista de usuarios."
  - 4xx/5xx con JSON → `danger` con `message`.
  - Respuesta que no es JSON (`Content-Type` sin `json` o cuerpo que empieza por `<`: página de login) → `warning` "Sesión caducada, vuelve a iniciar sesión."; no se inyecta nada.
  - "Fallo de conexión." solo cuando `fetch` no obtiene respuesta (red).
  - Se quitó el texto fijo "Usuario guardado en estado PENDIENTE…". El campo contraseña sigue oculto (la pone el usuario al activar). La casilla 2FA se lee bien (`th:field` envía `value="true"`, antes se comparaba con `'on'` y siempre salía `false`).
  - Sin `window.addEventListener('load')`: `submit` delegado en `document` (una sola vez, `window.__crearUsuarioInit`) y `prepararFormulario()` idempotente en DOM ready y `ajaxComplete`.
  - Barra: solo "Lista de usuarios" (antes Pedidos, Clientes, Nuevo pedido, Crear cliente: no tenían que ver con la pantalla).
- **`user/list_users.html`** (`/users`): con el esqueleto común (tarjeta, barra, tabla oscura).
  - Columna **"Estado"**: badge `badge-success` "Activo", `badge-warning` "Pendiente de activación" (`PENDIENTE_ACTIVACION`) o `badge-danger` "Bloqueado".
  - En las filas PENDIENTE y solo con `isAdmin`: botones `btn-outline-success` `fa-paper-plane` "Reenviar enlace de activación" (`.js-reenviar-activacion`) y `btn-outline-primary` `fa-link` "Copiar enlace de activación" (`.js-copiar-activacion`), con `data-user-id`, `title` y `aria-label`.
  - Los dos piden confirmación con `mostrarConfirmacion` (avisan de que el enlace anterior, también el del email, deja de valer) y llaman por `fetch` POST con CSRF a `/api/users/{id}/reenviar-activacion` y `/api/users/{id}/enlace-activacion`.
  - Reenviar: `success` con `message`, o `warning` con `message` + `motivo` si `emailEnviado: false`.
  - Copiar: `navigator.clipboard.writeText` (solo en contexto seguro) y `mostrarMensaje` "Enlace copiado"; si el portapapeles falla, modal `#modalEnlaceActivacion` con `<input readonly id="campoEnlaceActivacion">` ya seleccionado para copiar a mano (se vacía al cerrar). El enlace no se guarda en `localStorage` ni se escribe en la consola.
  - Errores (400/403/404/409/500) con su `message` en `danger`; HTML de login → "Sesión caducada"; sin respuesta → "Fallo de conexión.".
  - "Dar de baja" pasa a `btn-outline-danger` y confirma con `mostrarConfirmacion` (antes `confirm()`).
  - Acciones con clase `usuario-accion` (45×45 px en <576 px); la columna Acciones lleva `class="all" data-priority="1"`.
  - **Paginación**: el controlador pagina en el servidor (6 por página) y la lista no tenía paginador (los usuarios a partir del 7.º no se veían). Ahora `data-dt-paging="false"` y un único `paginator-nav :: paginator` a la derecha (`.usuarios-paginador`), solo si hay más de una página.
  - Barra: solo "Crear usuario" (antes Pedidos, Galería, Clientes); en móvil sale en el FAB dinámico con el mismo icono y texto.
  - JS en el fragmento `script`, con eventos delegados en `document` y protegido contra doble registro (`window.__usuariosListaInit`).
- **Navegación AJAX**: el cargador `a.ajax-link` de `admin_layout` usa `$.load(url + " #contentFragment")`, que **no ejecuta** los `<script>` de la página cargada (y ningún enlace usa hoy `ajax-link`). Por eso los scripts de estas dos pantallas no dependen de `load`/ids capturados al arrancar: si el script ya está en la página, sigue funcionando con contenido sustituido por AJAX.
- Prueba: `controllers/UserListTemplateTest` (badge y botones solo en la fila pendiente y solo con `isAdmin`, columna Acciones `all`, `data-dt-paging="false"`, una sola paginación a la derecha con 14 usuarios y ninguna con una página; en el fuente: endpoints, `navigator.clipboard`, campo de copia, sin `alert(`/`confirm(`/`localStorage`/`console.`, el alta lee `emailEnviado`/`motivo`, "Fallo de conexión" una sola vez y sin `load`).

## JavaScript y CSS (`src/main/resources/static/`)

- js: albaranlistar.js app.js bootstrap-datepicker.es-PE.min.js bootstrap-datepicker.js bootstrap-datepicker.min.js bootstrap.min.js demo.js factura-items.js google-drive-connect.js jquery-3.3.1.min.js jquery-ui.min.js jquery.slimscroll.min.js pages pedidolistar.js popper.min.js presupuesto-lineas.js presupuestos.js region.js select2.full.min.js 
- css: `css/` (`listado-plegable.css` P-136, `listados.css` P-138), `style.css`, `stylePage.css`; `shared.js`

## Convenciones

- Rutas de plantilla sin barra inicial (Heroku/Linux).
- Scripts de página compatibles con la navegación SPA por AJAX.
- Modales `mostrarMensaje` / `mostrarConfirmacion` en vez de `alert`/`confirm`.
- Detectar sesión caducada en respuestas AJAX.
- **DataTables en castellano** (P-133): los textos es-ES de DataTables 1.13 / Responsive 2.5 están en `window.DATATABLES_ES`, definido una sola vez en `admin/shared/file_script.html` (incluido por `admin_layout`, antes del fragmento `script` y de cualquier página cargada por AJAX) y usado en `$.fn.dataTable.defaults.language`. No usar `language: { url: "//cdn.datatables.net/plug-ins/..." }`: la CSP (`connect-src`) bloquea esa descarga y la tabla se queda en inglés ("Search:", "Show N entries", "Previous/Next"). Las tablas con configuración propia heredan los defaults o ponen `language: window.DATATABLES_ES || {}` (así lo hacen `configuracion/configuracion.html`, `pedido/pedidolistar.html` y `ver.html`). El paginador del servidor (`paginator-nav.html`) ya está en castellano: "Primera", «, », "Última".
- Avisos flash (`error`, `warning`, `success`, `info`): `admin/admin_layout.html` no los pinta, así que cada plantilla que reciba un redirect con flash debe incluirlos con `<div th:if="${error}" class="alert alert-danger" role="alert" th:text="${error}"></div>` (y `alert-warning`/`role="alert"`, `alert-success`/`role="status"`, `alert-info`/`role="status"`). En plantillas nuevas, para `success`/`info` y avisos informativos usar `<output class="d-block alert alert-success">` (rol `status` implícito; lo pide SonarCloud; `d-block` porque `<output>` es inline), como en `presupuesto/*.html`. Ejemplos: `factura/ver.html`, `factura/listarFacturaCon.html`, `albaran/form.html` (P-116).

- **Permisos por sección en las plantillas (P-134 2b).** Lo que el rol no puede usar no se muestra; el bloqueo real lo hace el servidor (403, `ReglasAcceso`).
  - HTML pintado por el servidor: `sec:authorize` con la **doble salvaguarda** de `ReglasAcceso.adminO`: `sec:authorize="!hasRole('SUPER_ADMIN') and (hasRole('ADMIN') or hasAuthority('SECCION_X_NIVEL'))"` (grupos: `hasAnyAuthority('SECCION_A_VER', 'SECCION_B_VER')`). El Administrador no tiene `SECCION_*` en su sesión: por eso el `hasRole('ADMIN')`. Declarar `xmlns:sec="http://www.thymeleaf.org/extras/spring-security"` en la plantilla. Si sin permiso debe quedar un texto (p. ej. el nombre del cliente sin enlace), pintar la alternativa con la condición negada `sec:authorize="!(…)"`. Un grupo del menú lleva el `hasAnyAuthority` de sus hijos (nunca queda vacío).
  - HTML pintado con JS: `window.tienePermiso('TRABAJOS_MODIFICAR')` (sin el prefijo `SECCION_`), definido en el `<head>` de `admin/admin_layout.html` a partir de `window.PERMISOS_SECCION` (modelo `permisosSeccion` de `VistaPermisosAdvice`; el Administrador recibe todas, el superadministrador ninguna). Usar siempre `typeof window.tienePermiso !== 'function' || window.tienePermiso('X')`: si la página se carga sin layout, se muestra el botón y decide el servidor. Ejemplos: `pedido/pedidolistar.html` (`puede(...)`), `ver.html` (`puedeEnFicha(...)`), `listar.html`, `factura/detalle.html`.
  - Logo del menú y marca de la cabecera: `th:href="@{${urlInicio ?: '/user/profile'}}"` (modelo `urlInicio`, la misma página de entrada que tras el login).
  - Reservado al Administrador (P2: Auditoría, Perfil fiscal…): `hasRole('ADMIN') and !hasRole('SUPER_ADMIN')`. Editar a otros usuarios sigue con `th:if="${isAdmin}"` hasta la fase 2c.

## Presupuestos (P-117 fase 1)

Spec: `docs/proyecto/specs/P-117-presupuestos.md`. Endpoints y atributos de modelo: `backend.md`, sección "Presupuestos (P-117 fase 1)".

### Pantallas
- **Menú**: entrada "Presupuestos" (`fas fa-file-signature`) justo después de "Facturas" en `admin/shared/left_side.html`, a `/presupuestos/listar`.
- **`presupuesto/listar.html`** (`GET /presupuestos/listar`): filtros por GET (`cliente` con Select2, `estado` con todos los valores de `EstadoPresupuesto` incluido Caducado, `desde`/`hasta` con bootstrap-datepicker en `dd/mm/aaaa`, `numero`); "Limpiar filtros" vuelve a `/presupuestos/listar`. Tabla: número (enlace a ver), fecha, cliente, total con IVA, badge de estado, validez (en naranja si está caducado) y acciones Ver, PDF (`target="_blank"`) y Duplicar (POST). Paginador `paginator-nav :: paginator` con la URL de `PageRender`, que conserva los filtros. Estado vacío con botón "Crear el primero".
- **`presupuesto/form.html`** (alta y edición): cliente (Select2; cada opción lleva `data-empresa`), pedido opcional (se recarga por AJAX al cambiar de cliente), fecha de emisión y validez (`input type="date"`), IVA 21/10/4, "IRPF %" (solo visible y habilitado si el cliente es empresa; al cambiar a particular se vacía y se deshabilita, así que no se envía), concepto, observaciones y condiciones. Tabla de líneas editable (concepto de solo lectura, cantidad, precio sin IVA, descuento %, importe, quitar) y buscador de productos del catálogo que añade una línea: no hay línea libre. Totales en vivo (base, IVA, retención, "TOTAL" o "TOTAL A PAGAR" si hay retención), solo orientativos: el servidor recalcula. Errores del servidor (`errores`) en una lista arriba y marcados por campo (cliente, fechas, IVA, IRPF, pedido) y por fila (`Línea N: ...` pinta la fila en rojo). Aviso de `avisoEnviado` al editar un ENVIADO. El `id` oculto solo va en edición.
- **`presupuesto/ver.html`**: cabecera con número y badge; barra de acciones (`data-mobile-fab="static"`): Imprimir/PDF (`target="_blank"`), Editar (si `puedeEditar`), Duplicar (POST), un botón POST `/presupuestos/{id}/estado` por cada valor de `transiciones` (`BORRADOR` se rotula "Reabrir"; Reabrir y Rechazar piden confirmación) y Eliminar (si `puedeEliminar`, con `mostrarConfirmacion`). Datos del cliente (NIF solo si es empresa), fechas, pedido asociado, líneas (de `lineas`, no de `presupuesto.items`), observaciones, condiciones y totales con "Retención IRPF (x %)" y "TOTAL A PAGAR" si hay retención. Aviso si está caducado y aviso de solo lectura en ACEPTADO/RECHAZADO. Lugar reservado para "Enviar por email" (fase 2) y SMS/WhatsApp (fase 3).
- **Ficha del cliente (`ver.html`)**: pestaña "Presupuestos" (`#presupuestosCliente`) con DataTable cargado al abrir la pestaña desde `GET /api/presupuesto/listarPorCliente?clienteId=` (`dataSrc: data`; número, fecha, concepto, total, badge de estado, validez, Ver y PDF) y botón "Nuevo presupuesto" a `/presupuestos/form?clienteId=`. Si la respuesta es la página de login avisa con `mostrarMensaje`.

### Fragmentos
- `presupuesto/plantilla-lineas.html :: fila(linea, conError)`: fila de línea con los campos `linea_producto[]` (oculto, obligatorio), `linea_concepto[]` (solo lectura; el servidor lo ignora), `linea_cantidad[]`, `linea_precio[]`, `linea_descuento[]`. La usan las filas guardadas del formulario y la `<template id="plantillaLineaPresupuesto">` que clona el JS (el contenido de `<template>` no se envía).
- Los ficheros de fragmentos llevan `lang="es"` y `<title>` (no afecta al render; lo pide SonarCloud). Todas las tablas tienen `<th scope="col">`, también la plantilla de líneas y la tabla de presupuestos de la ficha del cliente.
- `presupuesto/fragmentos.html`: `badgeEstado(estado)` (Borrador gris, Enviado azul, Aceptado verde, Rechazado rojo, Caducado naranja con icono de reloj) y `nombreCliente(c)` (empresa: solo el nombre; particular: nombre y apellido).

### JavaScript
- `static/js/presupuestos.js` (`window.Presupuestos`): utilidades comunes (`getJSON` con detección de sesión caducada: estado 401, `Content-Type` HTML o cuerpo que empieza por `<`; `numero` admite coma o punto; `round2` HALF_UP; `euros` en formato `1.234,56`; `mensaje`/`confirmar` sobre `mostrarMensaje`/`mostrarConfirmacion`), inicialización de los filtros del listado y confirmación de los formularios `form.js-confirmar` (delegada en `document`). `Presupuestos.init(root)` es idempotente; se llama al cargar el script y en `ajaxComplete` para la navegación SPA.
- `static/js/presupuesto-lineas.js` (requiere `presupuestos.js`; no reutiliza `factura-items.js`): líneas, cálculo en vivo con la fórmula de S5, IRPF según `data-empresa`, pedidos del cliente (`GET /presupuestos/pedidos-cliente/{id}`), buscador de productos (`GET /presupuestos/cargar-productos/{term}`, mínimo 2 caracteres, sin `/` en el término; desplegable propio con ratón y teclado, Enter no envía el formulario) y validación previa al envío con los mismos mensajes que el servidor.
- Librerías: Select2 4.0.13 local (`/admin/plugins/select2`, con `i18n/es.js`); bootstrap-datepicker 1.7.1 local (`/js/bootstrap-datepicker.min.js` + `es-PE`) y su CSS también local (`/css/bootstrap-datepicker3.standalone.min.css`, copiada del paquete npm 1.7.1, cuyo JS es idéntico byte a byte al de `static/js`), sin CDN ni SRI. Se usa `$.fn.datepicker.noConflict()` y se guarda como `$.fn.bootstrapDP`.
- **Aviso sobre el layout**: `admin/shared/header.html` y `left_side.html` vuelven a cargar jQuery 3.5.1 después de jQuery UI, así que en las páginas de administración `$.fn.autocomplete`, `$.fn.sortable` y el datepicker de jQuery UI no están disponibles. Por eso el buscador de productos no usa jQuery UI.

### Pruebas
- `src/test/java/.../controllers/PresupuestoTemplatesTest.java`: procesa `presupuesto/listar`, `form`, `ver` y la ficha del cliente con el layout (Thymeleaf + Layout Dialect + Java 8 Time, sin contexto de Spring) y comprueba badges, filtros y paginador, IRPF solo empresa, nombres de campos, errores por línea, transiciones/Reabrir/Eliminar y la pestaña del cliente.


## Facturas: totales y listados (P-133 fase 1)

Spec: `docs/proyecto/specs/P-133-facturas.md`. Importes de `Factura` (dev-bd, `bd.md`): `baseImponible` = suma de las líneas; `totalAPagar` = total guardado o, si es null, base + IVA − retención redondeado a 2 decimales (HALF_UP); `total` es el valor guardado (puede ser null en facturas antiguas); `subTotal` está obsoleto. **En plantillas no usar `factura.total` ni `factura.subTotal` para pintar importes.**

### Pantallas
- **`factura/listarFactura.html`** (sin contabilizar) y **`factura/listarFacturaCon.html`** (contabilizadas): la columna "Total" pinta `factura.totalAPagar` (`#numbers.formatDecimal(..., 0, 'DEFAULT', 2, 'DEFAULT')` + " €"). Antes pintaba `subTotal`, que fuera de transacción lanzaba `LazyInitializationException` y cortaba la fila (sin Total ni acciones); el backend carga ahora las líneas en el servicio.
- **Paginación, casillas y acciones de los dos listados (P-20261209-1)**:
  - **Una sola paginación, la del servidor** (10 por página, más recientes primero), dentro de `<div class="factura-paginador d-flex justify-content-end px-3 pb-3">` (alineada a la derecha, `flex-wrap` en móvil). Solo se pinta si hay más de una página (`page.totalPaginas > 1`); con una sola página no hay paginador. `paginator-nav.html` no cambia. Las tablas (`#tablaFacturas`, `#tablaFacturasContabilizadas`) llevan `data-dt-paging="false"`: DataTables no pagina ni pinta "Mostrar N registros"/"Mostrando X de Y" (sí el buscador, que filtra la página actual). Antes DataTables paginaba de 5 en 5 la página del servidor y, además de la doble paginación, las casillas de las filas 6-10 no estaban en el DOM y no se enviaban. **Atributo nuevo (opt-in) de `initAutoDataTables`** (`admin/shared/file_script.html`): `data-dt-paging="false"` en una tabla `data-dt="auto"` → `paging: false`, `info: false`, `lengthChange: false` y sin `scrollY` (la página del servidor trae pocas filas; el `45vh` de móvil cortaba la lista con scroll interno). Las demás tablas `data-dt="auto"` no cambian (comprobado con Playwright).
  - **Casillas de "Enviar al gestor"** (`#seleccionarTodas`, `name="facturaIds"` dentro de `#formEnviarGestor`): desaparecían en pantallas ≤1400px porque `#tablaFacturas` tenía `data-dt-control="0"` y `initAutoDataTables` convertía la columna 0 en la columna de control de Responsive. Se quitó; los `<th>` de casillas y de Acciones llevan `class="all" data-priority="1"` (Responsive nunca los oculta, en ninguno de los dos listados). En móvil Responsive pone el desplegable de detalle (modo inline) en la primera celda, junto a la casilla: el script de la página para la propagación del clic en `.factura-selector` para que marcar la casilla no abra el detalle (pulsar en el resto de la celda sí lo abre).
  - **Acciones con el mismo estilo**: Ver `btn btn-outline-primary btn-sm`, Enviar/Reenviar al gestor `btn btn-outline-success btn-sm`, con `title` y `aria-label`, y clase `factura-accion` (45×45 px y icono más grande en <576px). `listarFacturaCon.html` tiene ahora los mismos estilos de tarjeta, barra y tabla (`nowrap`) que `listarFactura.html`.
- **`factura/form.html` en modo vista** (`modoVista`): "Base Imponible" (`#subtotal_calc`) = `factura.baseImponible`; "Retención IRPF" (`#irpf_calc`, solo `clienteEmpresa`) = base × `retencionIrpf` / 100 con `BigDecimal` y `RoundingMode.HALF_UP` a 2 decimales, igual que `FacturaFiscalService` (antes salía siempre 0.00); "TOTAL" (`#gran_total`) = `factura.totalAPagar` (no falla con `total` null). El cálculo en vivo del modo creación (`factura-items.js`) no cambia.
- **`factura/ver.html`** (plantilla sin uso en la app, la cubre `FacturaVerTemplateTest`): base imponible con `factura.baseImponible` y total a pagar con `factura.totalAPagar` (ya no depende de `totalConImpuestos`).
- **Ficha del cliente (`ver.html`, pestaña de facturas `#tableAlbaran`)**: columna "N° Factura" con `nfactura` del JSON de `GET /api/factura/listarPorCliente` (si viene vacío, el `id`), escapada; "Total" con `subTotal` (el backend lo rellena con `getTotalAPagar()`) en formato `1234,56 €`; solo la acción "Ver" (se quitó "Editar", que apuntaba a `/facturas/formEditar/{id}`, ruta inexistente: una factura emitida no se edita). Orden inicial por fecha descendente. Si la respuesta AJAX es la página de login (401, `Content-Type` HTML o cuerpo que empieza por `<`) avisa con `mostrarMensaje` en vez de pintarla.

### Pruebas
- `src/test/java/.../controllers/FacturaListadoTemplatesTest.java`: procesa `factura/listarFactura` y `factura/listarFacturaCon` con el layout y dos facturas (una con `total` null, base 100, IVA 21 €, IRPF 15 % → "106,00 €"; otra sin líneas con `total` 121,0 → "121,00 €") y comprueba el Total y las acciones (Ver, Enviar al gestor / Reenviar) en ambas filas; y las líneas de totales de `factura/form.html` en modo vista (base 100,00, retención 15,00, total 106,00; redondeo HALF_UP 10,30 × 15 % → 1,55; total guardado 121,00). P-20261209-1: casillas `facturaIds` en cada fila dentro de `#formEnviarGestor` y `#seleccionarTodas`; columnas de casillas y Acciones con `class="all"`; sin `data-dt-control` en `#tablaFacturas`; `data-dt-paging="false"` en las dos tablas; con 25 facturas (3 páginas) un único `ul.pagination` dentro de `.factura-paginador.d-flex.justify-content-end` y, con una sola página, ninguno; acciones `btn-outline-*` con `factura-accion` en los dos listados y sin `btn-link`.
- P-133 (DataTables en castellano): `fileScriptDefineLosTextosDeDataTablesEnCastellanoSinCdn` (sin `cdn.datatables.net/plug-ins`, define "Buscar:", "Siguiente", "Anterior", "Mostrar _MENU_ registros"… antes de los defaults), `ningunaPlantillaNiScriptPropioCargaTraduccionesDeDataTablesDelCdn` (recorre `templates/**/*.html` y `static/js/**/*.js`: sin `plug-ins` del CDN ni `language: { url: ... }`) y `paginadorDelServidorEnCastellano`.

## Roles (P-134 fase 1)

Spec: `docs/proyecto/specs/P-134-roles.md`. Endpoints y modelo: `backend.md`.

### Pantallas
- **`roles/roles.html`** (`GET /superadmin/roles`, solo superadministrador): tarjeta "GESTIÓN DE ROLES" (`fa-user-shield`) con el esqueleto de `factura/listarFactura.html`; acceso rápido "Nuevo rol" en la barra (`#rolesBtnNuevo`) y en el FAB móvil propio (`#rolesFabMain`/`#rolesFabNuevo`, barra con `data-mobile-fab="static"`). Tabla `#rolesTabla` (`data-dt="auto"`, paginación de DataTables): Nombre (+ badge "Sistema") y Acciones con `class="all"`, Código, Descripción, Usuarios (de `usuariosPorRol`), Estado. Acciones `rol-accion` (45×45 px en móvil): Editar (azul, siempre), Activar/Desactivar (verde/amarillo) y Eliminar (rojo; deshabilitado con `title` "Tiene N usuarios") solo en roles que no son del sistema (`role.sistema` o código ADMIN/TIENDA/TALLER/USER). Sin `<form>` en la tabla: toggle y borrado envían `#rolesFormToggle`/`#rolesFormEliminar` tras `mostrarConfirmacion` (nombres escapados). Modales `#rolesModalNuevo` (etiqueta, descripción, casilla `estado` `value=true` + `_estado`, ayuda en vivo "Código: ROLE_X" con el mismo cálculo que `RoleService.generarCodigo`) y `#rolesModalEditar` (un solo form; código en solo lectura y no enviado; en roles del sistema la casilla y su `_estado` se ocultan y deshabilitan, así el estado no cambia). Flash `successMessage`/`errorMessage` con `mostrarMensaje` (la caja queda visible si no hay JS). Columna «Permisos» (`col-hide-mobile`, de `resumenPermisos`: «Todas» para Administrador, «Ninguna» si no tiene, hasta dos nombres y «+N» con la lista completa en `title`) y botón «Permisos» (`fa-key`, `js-rol-permisos`) en todas las filas, Administrador incluido (P-134 2b; el aviso de fase 2 se quitó). Manejadores delegados en `document` registrados una sola vez (`window.__rolesPaginaManejadores`); `init()` idempotente también en `ajaxComplete`.
- **`roles/permisos.html`** (P-134 2b, `GET/POST /superadmin/roles/{id}/permisos`, modelo `role`, `filas` (`List<FilaPermiso>`: `seccion`, `ver`, `crear`, `modificar`), `esAdministrador`, `titulo`): tarjeta «PERMISOS DE <ROL>» (`fa-key`), «Volver a roles», aviso fijo `#permisosAvisoSesion` («se aplican… cuando cada usuario vuelva a iniciar sesión»). Tabla `#permisosTabla` sin DataTables, una fila `tr.js-permiso-fila[data-seccion][data-casillas]` por `SeccionApp` en el orden del enum: `SOLO_VER` (Panel) solo «Ver» y «—»; `VER_Y_EDITAR` «Ver» y una casilla «Crear / modificar» (`colspan=2`, envía `filas[i].modificar`); `VER_CREAR_MODIFICAR` (Trabajos) tres casillas. Casillas `custom-switch` con `id` `permiso_<SECCION>_<ver|crear|modificar>`, `label for`, `aria-label` («Ver Clientes») y zona táctil de 45×45 px en <576 px; campo oculto `filas[i].seccion`; casilla sin marcar = no se envía. El `<form id="permisosForm">` va vacío fuera de la tabla y las casillas se asocian con `form="permisosForm"`. JS idempotente (`window.__permisosRolManejadores`, `init` también en `ajaxComplete`): marcar Crear/Modificar marca Ver; desmarcar Ver desmarca la fila; aviso `#avisoTrabajosSinModificar` (P5). Administrador: todas marcadas y `disabled`, sin `name`, sin formulario ni Guardar, texto «El Administrador tiene siempre todos los permisos». Flash con `mostrarMensaje` (`js-permisos-flash`).
- **Menú**: "Roles" (`/superadmin/roles`) en "Administración" del superadministrador, tras "Dar de alta empresa".
- **Usuarios**: `user/create_user_with_role.html` y `user/profile.html` pintan `role.nombreVisible` (valor `role.id`) de `rolesList` (asignables; ya no hay rama para `ROLE_SUPER_ADMIN`); el badge de `user/list_users.html` pinta `nombreVisible` con el código en `title`.

### Pruebas
- `RolesTemplatesTest` (`@WebMvcTest` con la SecurityConfig real, layout, dialecto de seguridad y CSRF; modelo real del controlador): filas, badge Sistema, recuento, acciones según sistema/usuarios, formularios fuera de la tabla con `_csrf`, sin aviso de fase 2, botón Permisos y resumen (2b), enlace del menú y flash escapados.
- `PermisosRolTemplateTest` (P-134 2b, mismo montaje): 9 filas en orden, casillas por tipo, `label for`, lo guardado marcado, CSRF, Administrador sin formulario, menú del superadministrador, flash escapado.
- `MenuPermisosTest` y `ListadosPermisosTemplateTest` (P-134 2b, `@WebMvcTest` con la SecurityConfig real, `VistaPermisosAdvice` y un controlador de prueba): menú, logo y cabecera por rol (Administrador, Tienda, Taller, Usuario (antiguo), «Contable», solo Ver, sin secciones) y botones de `listar`, `pedidolistar`, `citas/listar`, `factura/ver`; las filas pintadas con JS se comprueban buscando su `tienePermiso` en la plantilla.
- `UserRolesTemplatesTest` (MockMvc standalone + Thymeleaf): selectores del alta y la ficha con nombre visible. `UserListTemplateTest.badgeDeRolConNombreVisible`.

## Tienda online, gestión (P-118 F1)

Spec: `docs/proyecto/specs/P-118-web-clientes.md`. Solo Administrador de empresa (lo exige `TiendaOnlineAcceso` en el controlador). **Sin enlace en el menú** (`left_side.html` no se toca; la sección se abre por `/tienda-online/joyas`).

### Pantallas (`templates/tiendaonline/`)
- **`listado.html`** (`joyas` Page, `preciosDesde`, `filtro`, `categorias`, `sinMetales`): aspecto del listado de pedidos con filtros plegables y FAB de `fragmentos/listado-plegable.html` (`botonFiltros`/`fab` con id `tiendaFiltros`; filtros: categoría, estado Publicada/Borrador, referencia o nombre). Tabla `datatable` (`data-dt-paging="false"`) con referencia, nombre, categoría, "Precio desde", estado y acciones Editar/Eliminar. Paginación propia del servidor (conserva los filtros). Aviso si no hay metales configurados.
- **`form.html`** (`joya` TiendaJoyaForm, `categorias`, `sinMetales`, `joyaId`, `fotos`, `ejemplosPrecio`): datos, precio base, orden, publicada, una fila por metal (casilla + suplemento, que se deshabilita si no se admite), bicolor con su suplemento, nombre de la medida, obligatoriedad y medidas como etiquetas (`name="medidas"` repetido), errores por campo con `#fields`. Precios de ejemplo al editar. El bloque de fotos solo existe al editar.
- **`eliminar.html`**: confirmación con `POST` (el nombre se pinta con `th:text`).
- **`fragmentos.html`**: `accesoNueva` (acceso "Nueva joya" del FAB).

### JavaScript
- `static/js/tienda-joya-form.js` (`window.TiendaJoyaForm.init`, idempotente, se relanza en `ajaxComplete`): suplemento solo si el metal se admite, bloque bicolor visible según la casilla, medidas (Enter añade, sin duplicados, nunca envía el formulario) y validación previa con `mostrarMensaje`.
- `static/js/tienda-fotos.js` (`window.TiendaFotos.init`): contenedor `#tiendaFotos` con `data-url`, `data-csrf-header`, `data-csrf-token`. Subida múltiple (`fotos[]`), borrar (con `mostrarConfirmacion`), hacer principal y reordenar con botones anterior/siguiente (sirven en móvil; sin arrastrar). Valida en cliente hasta 6 fotos, JPEG/PNG/WebP y 10 MB. Los errores del servidor (`{"message"}`) y la sesión caducada (respuesta que no es JSON) salen por `mostrarMensaje`; si `pasadaABorrador`, desmarca "Publicada" y avisa. Todo el DOM se construye con `textContent`.

### Pruebas
- `TiendaOnlineTemplatesTest` (`@WebMvcTest` con la `SecurityConfig` real y usuario ADMIN con `CustomUserDetails`): listado (filas, precio, escape de HTML, filtros, FAB, aviso sin metales), listado vacío, formulario nuevo (sin fotos) y de edición (gestor de fotos con CSRF) y confirmación de borrado.
- Revisado con Playwright a 390 y 1600 px (sin desborde horizontal; subida, tipo no válido, borrado con confirmación y medidas con la API simulada).

### P-145 paso 1b · Avisos de correo en citas y pantalla "Envíos de correo"
- **Fragmento `fragmentos/avisos.html :: avisosFlash`** (nuevo, reutilizable): pinta los atributos flash/modelo `error` (rojo), `warning` (amarillo), `success` (verde) e `info` (azul) como `alert-dismissible` con icono, en ese orden, texto escapado (`th:text`) y sin cierre automático. Uso: `<div th:replace="fragmentos/avisos :: avisosFlash"></div>` al principio del `card-body`. Si no hay ningún aviso no pinta nada. Usarlo en las pantallas nuevas en lugar de copiar los `div.alert`.
- **`citas/listar.html`**: incluye `avisosFlash`. Tras crear/editar una cita (`redirect:/citas/listar`) se ve el `success` y, si el correo de la cita falló, el `warning` que deja `CitaController` ("La cita se ha guardado, pero el email de confirmación no se pudo enviar. <motivo>"). También el `error` de "La cita no existe".
- **`correo/envios.html`** (nueva, `GET /correo/envios`, `CorreoEnvioViewController`): solo ADMIN de la empresa (403 para el resto y para SUPER_ADMIN; la API repite la comprobación). Tarjeta común, barra con "Configuración" y "Actualizar" (en móvil, en el FAB dinámico). La tabla `table table-striped table-bordered datatable` (sin `data-dt="auto"`: la pinta el JS) se rellena con `GET /api/correo/envios?page=N`: Fecha, Tipo (`tipoTexto`), Destinatario (ya enmascarado) y Resultado con badge (Enviado verde, Error rojo, Sin configurar amarillo) y el `error` en pequeño debajo. Paginación propia del servidor, una sola, a la derecha (Primera/«/5 números/»/Última; en móvil sin Primera/Última y botones de 45 px). En móvil Fecha y Tipo se ocultan y van bajo el destinatario (sin scroll horizontal a 390 px).
  - Datos del servidor siempre con `textContent` (nunca en `innerHTML`). 403 → aviso rojo con el `message`; respuesta no JSON o redirigida → "Sesión caducada, vuelve a iniciar sesión."; fallo de `fetch` → "Fallo de conexión…"; lista vacía → "Todavía no hay envíos de correo registrados."
  - Eventos delegados en `document` con guarda `window.__correoEnviosInit` (navegación AJAX).
  - **Sin enlace todavía** desde Configuración ni el menú (PR #153, #157 y P-134 abiertos): se accede por URL hasta que se añada.
- Pruebas: `controllers/CorreoEnviosTemplateTest` (avisos en citas escapados y en orden; aspecto común y una sola paginación; el script usa la API, badges, mensajes y delegación, sin `alert`/`confirm`/`console`) y `controllers/CorreoEnvioViewControllerTest` (ADMIN 200 con el layout completo, USER y SUPER_ADMIN 403, sin sesión al login).
