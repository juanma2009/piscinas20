# P-138 · Mismo aspecto en todas las pantallas y accesos rápidos coherentes (issue #138)

_Inventario hecho por `dev-frontend` (Diego) el 2026-12-17 sobre `origin/master` 028e29c. Lo puede completar el analista._

## Objetivo
Que todas las pantallas de administración tengan el mismo aspecto (tarjeta, cabecera, barra, tabla, botones, colores, iconos) y que sus accesos rápidos sean **los de esa pantalla**, los mismos en escritorio (barra) y en móvil (botón flotante, FAB). Sin cambios de comportamiento ni de datos. La guía de estilo está en `docs/proyecto/frontend.md`, sección «Guía de estilo y accesos rápidos (P-138)».

Decisiones de Juanma (2026-12-09, comentario del issue): plan por bloques **aprobado**; arreglar la doble carga de jQuery del layout (`admin/shared/header.html` y `left_side.html`) **aprobado**, dentro de este encargo; DataTables en castellano en todas las tablas (ya hecho en P-133/PR #137, aquí se comprueba que no vuelve el inglés).

## Referencia
`factura/listarFactura.html` (PR #137): tarjeta con cabecera en degradado azul y título en mayúsculas; barra en escritorio y FAB en móvil con los mismos accesos; una sola paginación a la derecha; acciones `btn-outline-*` de 45×45 px en móvil; columnas de casillas y de acciones que nunca se ocultan (`class="all"`).

> Nota: la propia referencia aún usa `confirm()` nativo en «Enviar al gestor» (barra y fila). Se corrige en el bloque 3 (facturas).

## Leyenda de la tabla
- **Tipo**: L = listado, F = formulario, V = ficha/vista, P = panel, C = configuración.
- **Falta** (respecto a la referencia): `cab` cabecera propia o sin el patrón común; `barra` accesos que no son de la pantalla o en distinto orden/estilo; `fab` FAB distinto de la barra, FAB propio muerto (el layout borra `.fab-wrapper`) o sin FAB; `pag` doble paginación o paginación no alineada a la derecha; `acc` acciones de fila con `btn-link`/colores distintos o columna de acciones que se oculta en móvil; `nat` `confirm()`/`alert()` nativos; `css` CSS de tarjeta/barra/tabla copiado en la plantilla; `cdn` librerías cargadas otra vez en la página (jQuery, Font Awesome…).
- **Accesos propuestos**: en el orden de la barra (el FAB los muestra igual). «Filtros» solo en listados con filtros.

## Inventario por bloques

### Bloque 1 · Pedidos y trabajos (este PR)
| Plantilla | Tipo | Falta | Accesos propuestos (aplicados) |
|---|---|---|---|
| `pedido/pedidolistar.html` | L | cab, barra (Crear material), fab (FAB propio muerto: lo sustituía el dinámico), acc (`btn-link`; Acciones se ocultaba en móvil), nat (`confirm()` en Dar de baja/Reactivar), css, cdn (AdminLTE de jsDelivr bloqueado por la CSP, Font Awesome duplicado, `../css/table.css` inexistente) | Nuevo pedido · Filtros · Galería · Nuevo cliente · Clientes |
| `pedido/pedidofotolistar.html` (galería) | L | cab, barra (sin permisos: Nuevo pedido/Clientes/Nuevo cliente se veían sin permiso), fab (propio muerto), css (FAB y filtros copiados), cdn (Font Awesome de jsDelivr) | Nuevo pedido · Filtros · Pedidos · Nuevo cliente · Clientes |
| `pedido/pedidover.html` (ficha) | V | cab, barra (Galería, Clientes, Nuevo cliente no son de la ficha; falta volver a la ficha del cliente), cdn (jQuery 3.5.1 de googleapis —bloqueado por la CSP—, jQuery UI, Font Awesome 6) | Pedidos · Ficha del cliente · Editar · Copiar · Checklist · Abrir orden · ¿Cómo pasarlo a taller? |
| `pedido/pedidoform.html` | F | cab, barra (Galería, Clientes, Nuevo pedido), cdn (jQuery, jQuery UI, dos Font Awesome), modal `#modalNuevoCliente` **duplicado** (ids repetidos) | Pedidos · Ficha del pedido (al editar) · Checklist (al editar) |
| `workshop/checklist.html` | V | barra (Galería, Clientes, Nuevo pedido) | Ficha del pedido · Pedidos |
| `workshop/checklist-detail.html` | V | — (solo nombres) | Volver al checklist · Ficha del pedido · Pedidos |
| `produccion/listar.html` | L | barra («Gestión del Taller» es un tutorial), sin datatable común | Nueva orden · Lotes · Inventario (se hará en el bloque 4, inventario) |
| `produccion/formOrden.html`, `formCerrarOrden.html`, `historialLote.html` | F/V | nat (`formOrden`), css | Órdenes · Inventario (bloque 4) |

### Bloque 2 · Clientes, proveedores y productos
| Plantilla | Tipo | Falta | Accesos propuestos |
|---|---|---|---|
| `listar.html` (clientes) | L | barra (Galería, Crear material), fab dinámico, acc, css | Nuevo cliente · Filtros · Pedidos |
| `ver.html` (ficha del cliente) | V | barra (Galería, Clientes, Nuevo cliente), nat (1), varias tablas con su propio JS | Clientes · Editar · Nuevo pedido · Nuevo presupuesto · Nueva cita |
| `form.html` (cliente) | F | barra (Pedidos, Galería, Nuevo pedido) | Clientes · Ficha del cliente (al editar) |
| `proveedor/listarProveedor.html` | L | barra (Pedidos, Galería, Clientes, Crear material), nat (1), css | Nuevo proveedor · Filtros · Materiales · Compras |
| `proveedor/proveedorForm.html` | F | sin barra | Proveedores |
| `productos/listarMaterial.html` | L | barra (Pedidos, Galería, Clientes, Proveedores), nat (1), css | Nuevo material · Filtros · Proveedores · Compras |
| `productos/materialForm.html` | F | barra (Pedidos, Galería, Clientes) | Materiales · Inventario |

### Bloque 3 · Facturas, albaranes y presupuestos
| Plantilla | Tipo | Falta | Accesos propuestos |
|---|---|---|---|
| `factura/listarFactura.html` | L | nat (2 `confirm()`: Enviar al gestor) | Contabilizadas · Enviar al gestor · Filtros (sin cambio) |
| `factura/listarFacturaCon.html` | L | nat (1), fab dinámico (no `static`) | Pendientes · Filtros |
| `factura/detalle.html` / `factura/ver.html` | V | barra larga (Pedidos, Gestor), revisar que es la misma en las dos | Facturas · Pedido · Cliente · Imprimir PDF · Enviar al gestor |
| `factura/form.html` | F | cab, sin barra | Facturas · Pedido |
| `albaran/listarAlbaranes.html` | L | barra solo Filtros, pag (comprobar una sola) | Nuevo albarán · Filtros · Facturas |
| `albaran/form.html`, `albaran/ver.html` | F/V | `ver` sin barra | Albaranes · Pedido |
| `presupuesto/listar.html` | L | colores: «Nuevo cliente» en azul (la guía lo pone en verde) | sin cambio (ya sigue P-136) |
| `presupuesto/ver.html`, `presupuesto/form.html` | V/F | `form` sin cabecera común | Presupuestos · Cliente |

### Bloque 4 · Inventario y compras
| Plantilla | Tipo | Falta | Accesos propuestos |
|---|---|---|---|
| `inventario/dashboard.html` | P | sin barra, `btn-link` (4), nat (1) | Nueva compra · Compras · Materiales · Órdenes |
| `inventario/compras.html` | L | barra («Dashboard»), datatable | Nueva compra · Filtros · Inventario · Proveedores |
| `inventario/formCompra.html` | F | barra | Compras · Inventario |
| `produccion/*` | L/F/V | ver bloque 1 | ver bloque 1 |
| `balance/ver.html` | V | barra (Pedidos, Clientes no son del balance) | Inventario · Órdenes |
| `metodo/listarMetodo.html`, `metodoForm.html` | L/F | nat (1), sin FAB `static` | Nuevo método de pago · Configuración |

### Bloque 5 · Citas, notificaciones, usuarios, roles y administración
| Plantilla | Tipo | Falta | Accesos propuestos |
|---|---|---|---|
| `citas/listar.html` | L | barra (Pedidos, Galería, Clientes, Proveedores, Inventario), nat (1) | Nueva cita · Filtros · Clientes |
| `citas/form.html` | F | barra (Pedidos, Galería, Proveedores, Inventario) | Citas |
| `notificaciones/notifications.html` | L | barra (Pedidos, Clientes) | Marcar todas como leídas · Configuración |
| `user/list_users.html`, `user/create_user_with_role.html` | L/F | ya siguen el patrón (P-145) | sin cambio |
| `user/profile.html` | V | barra (Pedidos, Galería, Clientes) | Usuarios (si es admin) |
| `user/assign_role.html` | F | — | Usuarios |
| `roles/roles.html`, `roles/permisos.html` | L/F | ya siguen el patrón | sin cambio |
| `configuracion/configuracion.html` | C | barra (Galería, Clientes, Nuevo cliente) | ninguno o «Envíos de correo» |
| `correo/envios.html` | L | ya sigue el patrón | sin cambio |
| `auditoria/listar.html` + `auditoria/fragmentos.html` | L | revisar cabecera | Filtros |
| `empresa/perfil.html`, `gestor/form.html`, `soporte/listar.html` | F/L | sin barra | Volver (según pantalla) |
| `superadmin/*` (10 pantallas) | L/V/F | sin barra común, tarjetas propias | Empresas · Nueva empresa · Incidencias (según pantalla) |
| `tiendaonline/*` | L/F | ya siguen P-136 | sin cambio |
| **Layout** `admin/shared/header.html`, `left_side.html`, `admin/admin_layout.html` | — | doble carga de jQuery (rompe `sortable`/`autocomplete`/slick); `style.css` cargado tres veces; `.card, .dataTables_scrollBody { overflow: visible !important }` hace que las tablas anchas se salgan de la tarjeta | aprobado por Juanma; va en este bloque |

Pantallas fuera del layout de administración (no se tocan en P-138): `login.html`, `signup.html`, `activar_cuenta.html`, `setup-totp.html`, `verify-totp.html`, `verify_2fa.html`, `suscripcion/vencida.html`, `admin/dashboard*.html` (paneles con Chart.js, se revisan aparte).

## Preguntas para Juanma
1. **Accesos quitados en pedidos (bloque 1).** Se han quitado por no ser de la pantalla: «Crear material» del listado de pedidos; «Galería», «Clientes» y «Nuevo cliente» de la ficha del pedido (sustituidos por «Ficha del cliente»); «Galería», «Clientes» y «Nuevo pedido» del formulario; «Galería», «Clientes» y «Nuevo pedido (para este cliente)» del checklist. ¿Quieres recuperar alguno?
2. **«Nuevo cliente» y «Clientes» en los listados de pedidos y galería**: se han dejado, igual que en presupuestos (P-136), porque el cliente es la ficha relacionada. ¿Te sirven ahí?
3. **«Abrir orden» en la ficha del pedido** sigue solo para el Administrador (`hasRole('ADMIN')`), mientras que «Crear orden» del listado usa el permiso «Inventario: crear». ¿Lo igualamos al permiso (cambio de comportamiento para Tienda/Taller con ese permiso)?
4. **Atajos de fila en el móvil (listado de pedidos)**: en móvil cada fila muestra «Ver» y «Más acciones»; «Editar» y «Generar factura» siguen dentro de «Más acciones». Así cabe el nº de pedido al lado. ¿Bien así?
5. **Formulario de pedido**: el modal «Crear cliente rápido» está **dos veces** en la plantilla (mismos ids). Arreglarlo cambia qué modal se abre. ¿Lo corregimos en un encargo aparte?
