# Frontend

_Generado del código el 2026-12-07; actualizado el 2026-12-08 (P-126). Lo mantiene `dev-frontend`._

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
- `pedido/`: pedidofotolistar.html pedidolistar.html pedidoform.html pedidover.html 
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

Layout de administración: `admin/admin_layout.html`.

## Pantallas con cambios recientes

### P-126 fase 1 · SMS de pedido terminado (issue #126)
- `configuracion/configuracion.html`: pestaña **"Mensajes al cliente"** (`#mensajesCliente`), visible solo con `sec:authorize="hasRole('ADMIN')"` (la plantilla declara `xmlns:sec`). Contiene el `custom-switch` `#smsTerminadoActiva` ("Enviar SMS al cliente cuando el pedido esté terminado") y el texto actual del SMS en solo lectura (`#smsTerminadoTexto`).
  - JS en el propio bloque `layout:fragment="script"`: `initMensajesCliente()` se llama desde `$(document).ready` (también se ejecuta si la página llega por AJAX) y no hace nada si la pestaña no existe (usuario sin ADMIN).
  - Carga con `GET /api/configuracion/mensajes/SMS_PEDIDO_TERMINADO` y guarda con `PUT` (`{"activa": bool}`, JSON). Resultado con `mostrarMensaje` (`success`/`danger`); si falla el PUT, el interruptor vuelve a su valor anterior. 403 → "Solo un administrador puede cambiar esta opción"; 400 → se muestra el `error` del JSON.
  - Sesión caducada: si la respuesta es HTML (login) no se inyecta; al cargar se redirige a `/login?error=session_expired` y al guardar se avisa con `mostrarMensaje`.
  - Fase 2 (pendiente): editor del texto, marcadores, vista previa, contador y "Restaurar por defecto".
- `pedido/pedidoform.html`: si la respuesta de `POST /pedidos/form` trae `aviso` (SMS no enviado por falta de teléfono o error), se guarda en `avisoGuardadoPedido` y `mostrarModalOpciones` muestra primero `mostrarMensaje('Aviso', ..., 'warning')` (texto escapado); al cerrarlo aparece el modal de opciones de siempre. El flujo de éxito no cambia.
- `pedido/pedidover.html`: bloque **"SMS al cliente"** (`#pedidoVerEstadoSms`) junto a "Estado del Pedido", con badge según `${pedido.estadoSmsClave}`: `ENVIADO` verde (+ `fechaEnvioSms` en `dd/MM/yyyy`; la columna es DATE, sin hora), `ERROR` rojo, `SIN_TELEFONO` amarillo, `DESACTIVADO` y `NO_ENVIADO` gris. El texto sale de `${pedido.estadoSmsTexto}` (método `@Transient` de `Pedido`).

## JavaScript y CSS (`src/main/resources/static/`)

- js: albaranlistar.js app.js bootstrap-datepicker.es-PE.min.js bootstrap-datepicker.js bootstrap-datepicker.min.js bootstrap.min.js demo.js factura-items.js google-drive-connect.js jquery-3.3.1.min.js jquery-ui.min.js jquery.slimscroll.min.js pages pedidolistar.js popper.min.js region.js select2.full.min.js 
- css: `css/`, `style.css`, `stylePage.css`; `shared.js`

## Convenciones

- Rutas de plantilla sin barra inicial (Heroku/Linux).
- Scripts de página compatibles con la navegación SPA por AJAX.
- Modales `mostrarMensaje` / `mostrarConfirmacion` en vez de `alert`/`confirm`.
- Detectar sesión caducada en respuestas AJAX.
- Avisos flash (`error`, `warning`, `success`, `info`): `admin/admin_layout.html` no los pinta, así que cada plantilla que reciba un redirect con flash debe incluirlos con `<div th:if="${error}" class="alert alert-danger" role="alert" th:text="${error}"></div>` (y `alert-warning`/`role="alert"`, `alert-success`/`role="status"`, `alert-info`/`role="status"`). Ejemplos: `factura/ver.html`, `factura/listarFacturaCon.html`, `albaran/form.html` (P-116).
