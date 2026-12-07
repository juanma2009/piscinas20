# Frontend

_Generado del código el 2026-12-07. Lo mantiene `dev-frontend`._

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

## JavaScript y CSS (`src/main/resources/static/`)

- js: albaranlistar.js app.js bootstrap-datepicker.es-PE.min.js bootstrap-datepicker.js bootstrap-datepicker.min.js bootstrap.min.js demo.js factura-items.js google-drive-connect.js jquery-3.3.1.min.js jquery-ui.min.js jquery.slimscroll.min.js pages pedidolistar.js popper.min.js region.js select2.full.min.js 
- css: `css/`, `style.css`, `stylePage.css`; `shared.js`

## Convenciones

- Rutas de plantilla sin barra inicial (Heroku/Linux).
- Scripts de página compatibles con la navegación SPA por AJAX.
- Modales `mostrarMensaje` / `mostrarConfirmacion` en vez de `alert`/`confirm`.
- Detectar sesión caducada en respuestas AJAX.
- Avisos flash (`error`, `warning`, `success`, `info`): `admin/admin_layout.html` no los pinta, así que cada plantilla que reciba un redirect con flash debe incluirlos con `<div th:if="${error}" class="alert alert-danger" role="alert" th:text="${error}"></div>` (y `alert-warning`/`role="alert"`, `alert-success`/`role="status"`, `alert-info`/`role="status"`). Ejemplos: `factura/ver.html`, `factura/listarFacturaCon.html`, `albaran/form.html` (P-116).
