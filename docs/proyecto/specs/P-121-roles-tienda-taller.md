# P-121 — Roles Administrador, Tienda y Taller (issue #121)

> **Depende de #196** (P-134 fase 2c, rama `daily/2026-12-17-P134c`, sin fusionar). Las dos fases de esta spec tocan ficheros que cambia #196 (`ReglasGestionUsuarios.java`, `UserController.java`, `roles/permisos.html`, `user/list_users.html`). No se abre ningún PR de P-121 hasta que #196 esté en `master`; la rama sale de `origin/master` después de esa fusión.
>
> Se construye **sobre el modelo de permisos de P-134** (`SeccionApp`, tabla `permisos_rol` de `V1012`, `ReglasAcceso`, `PermisoRolService`, `VistaPermisosAdvice`). No se crea ningún mecanismo de permisos paralelo. Spec previa: `docs/proyecto/specs/P-134-roles.md` (F2.11 lista lo que queda para #121).

Prefijos: `java/` = `src/main/java/com/bolsadeideas/springboot/app/`, `res/` = `src/main/resources/`, `tpl/` = `src/main/resources/templates/`, `test/` = `src/test/java/com/bolsadeideas/springboot/app/`. Líneas verificadas contra `origin/daily/2026-12-17-P134c` (`14ef2a2`, que es `master` `caa814c` + #196).

## Objetivo
Que cada persona del taller trabaje con su rol: el **Administrador** (jefe del taller) lo ve todo; la **Tienda** (dependienta) atiende clientes y crea trabajos; el **Taller** (joyero) solo ve y trabaja **los pedidos que tiene asignados**, sin ver los de otros joyeros ni por el menú ni escribiendo la URL. Los usuarios que hoy son «Usuario (antiguo)» pasan a Tienda sin quedarse sin acceso a lo que usan.

## Qué ya está hecho (P-134) y qué falta
| Petición del issue #121 | Estado | Dónde |
|---|---|---|
| Existen Administrador, Tienda y Taller y se asignan desde Usuarios | **Hecho** | `V1011`, `RoleSeeder`, `RoleService.asignables()` (fase 1) |
| Menú por rol; URL y API rechazan lo no permitido | **Hecho** | `ReglasAcceso`, `left_side.html` (fases 2a y 2b) |
| Tienda: Clientes, Trabajos (+ Presupuestos, Facturas, Citas por D3c) | **Hecho** (datos iniciales de `V1012`) | `V1012__permisos_rol.sql`, `RoleSeeder.PERMISOS_INICIALES` |
| Taller: Trabajos ver + modificar, sin crear ni dar de baja; sin Panel | **Hecho** | `V1012`, `ReglasAcceso` (P1: borrar = Crear) |
| Clientes «solo ver detalles» (sin crear, editar ni eliminar) | **Hecho** como casilla «Ver» sin «Crear / modificar» | `ReglasAcceso` + botones de la 2b |
| T-014: `/configuracion` abierto a cualquiera | **Hecho en la 2a** (`/configuracion/**` exige `SECCION_CONFIGURACION_VER`); falta el test explícito y cerrar T-014 | Fase 2 de esta spec |
| **Taller solo ve sus pedidos asignados** (listado, ficha, API, fotos, checklist…) | **Falta** | **Fase 1** |
| Albaranes y Balance solo para el Administrador | **Falta**: hoy van dentro de la sección `FACTURAS` («Facturas y albaranes»), así que Tienda y Usuario (antiguo) entran por URL | **Fase 2** |
| Paso de los usuarios `ROLE_USER` a Tienda (o Taller) | **Falta** (D5 de P-134 lo dejó para #121) | **Fase 2** |
| Condiciones `hasRole('ADMIN')` dentro de Trabajos (C20 de P-134) | **Falta revisar** | Fase 1 |

## Situación actual relevante (verificada)
| # | Sitio | Hecho |
|---|---|---|
| S1 | `java/models/entity/Pedido.java:76-77` | `empleadoUsuarioId` (`Long`, nullable) desde P-115; índice `idx_pedido_empresa_empleado (empresa_id, empleado_usuario_id)` en `V1016`. Pedidos antiguos con nombre ambiguo o desconocido tienen la columna a `NULL`. |
| S2 | `java/models/service/PedidoServiceImpl.java` | El aislamiento por empresa es **explícito** en cada consulta (`empresaActual()`, línea 560): `findOne` :80, `findAll()` :52, `buscarPedidos` (Criteria, predicado de empresa :112 y :170), `findAllPedidos` :222/:228, `getPedidosById` :263, `getTotalPedidos` :275, `findAllByCliente` :255, `findAllByClienteIds` :295, `findPedidoByIdClienteAndFinalizados` :246, `count` :92, `findAll(Pageable)` :482, `generateJasperPrint` :487, `findByNpedido` :556. |
| S3 | `java/models/service/ClienteServiceImpl.java:190` | `findPedidoById` (lo usan `PedidoController.ver` :222 y `WorkshopController` :33 y :69). |
| S4 | `java/controllers/PedidoController.java` | Rutas que reciben un pedido por id: `ver` :222, `cargarImagenes` :244, `api/archivos/{id}` :260, `copiar` :380, `eliminarFoto/{id}` :457 y `/{fileId}` :1060, `guardar` :536 (edición :608), `reactivar` :792, `eliminar` :821, `formEditar` :1095, `pedidos/form/{c}/{p}` :1199, `cloudinary-signature` :1212, `guardar-archivos` :1225, `subir-archivos` :1266, `ver/fotos/{fileId}` :139. Listados: `listarPedidos` :172 (pasa `clientes = clienteService.findAll()` al modelo en las líneas 192, 211, 953 y 1027), `listarFotosPedidos` :203, `buscar` :860, `buscarFoto` :977, `buscarFoto/json` :1374, `report` :1167. |
| S5 | `java/controllers/RestPedidoController.java` | `listarPedidos` :56 y `buscar` :123 (los usa `tpl/pedido/pedidolistar.html:541,633`), `listarPedidosClientes` :89 (pestaña Pedidos de la ficha de cliente). `java/controllers/PedidoFotoRestController.java:37` usa `buscarPedidos`. |
| S6 | `java/models/service/workshop/WorkshopServiceImpl.java:358` | `exigirPedidoPropio(npedido)` comprueba solo la empresa; lo usan checklist y ítems (:244, :276). |
| S7 | `java/controllers/ComentarioController.java:18,24` + `java/models/service/ComentarioService.java:16-22` | **Sin ninguna comprobación de empresa**: `GET /api/comentarios/pedido/{npedido}` devuelve comentarios de pedidos de otra empresa y `POST` guarda un `Comentario` con cualquier pedido. Ninguna plantilla lo llama hoy (grep), pero la ruta está abierta a la sección Trabajos. Fuga entre empresas existente: se corrige aquí. |
| S8 | `java/models/service/ArchivoAdjuntoService.java:60-66` | `puedeVerNombre`/`puedeVerDrive` comprueban solo la empresa. |
| S9 | `java/models/service/CustomUserDetails.java` | No guarda el id del usuario (P-115 lo evitó comparando `username`). Las sesiones viven en memoria del dyno (`spring-session-core` sin almacén), así que añadir un campo no rompe sesiones: un despliegue obliga a todos a volver a entrar (P-134 F2.5). |
| S10 | `java/models/service/PermisoRolService.java:54-85` (`autoridadesDe`) | Unión de las casillas de los roles activos; `ROLE_ADMIN` recibe `SeccionApp.todasLasAutoridades()` sin leer la tabla. |
| S11 | `java/models/service/ReglasGestionUsuarios.java:64,113` (#196) | Un no administrador gestiona a otro solo si `propias.containsAll(seccionesDe(objetivo))`. Cualquier autoridad **restrictiva** nueva rompería esta comparación (ver R6). |
| S12 | `java/models/service/EmpleadoPedidoService.java:51` | `asignablesEmpresaActual()`: todos los usuarios activos de la empresa salvo superadmin. `docs/proyecto/backend.md:95` deja a #121 «limitarlo a los joyeros». |
| S13 | `java/util/ReglasAcceso.java:278` y `java/models/entity/SeccionApp.java:25` | `FACTURAS` incluye `/albaranes/**`, `/balance/**` y `/api/albaran/**`. Ni Albaranes ni Balance tienen enlace en el menú ni en ninguna plantilla fuera de `tpl/albaran/` (grep): solo se llega por URL. |
| S14 | `tpl/pedido/pedidover.html:624-627` | «Abrir Orden» (`/produccion/nueva?pedidoId=`) con `sec:authorize="hasRole('ADMIN')"`; la ruta exige `SECCION_INVENTARIO_CREAR`. `tpl/pedido/pedidolistar.html:215,223` y `pedidofotolistar.html:480` (filtro «Dados de baja») y `PedidoController.java:180-183` siguen con «solo Administrador»: **se mantienen** (ver dados de baja es de administración). |
| S15 | `V1012` / `RoleSeeder` | `ROLE_USER`: Panel V; Clientes, Trabajos, Presupuestos y Facturas V/C/M. `ROLE_TIENDA`: Clientes, Trabajos, Presupuestos, Facturas y Citas V/C/M (sin Panel). `ROLE_TALLER`: Trabajos V+M. |

**Aislamiento por empresa.** El filtro del joyero se aplica **además** del filtro de empresa, nunca en su lugar: todas las consultas siguen llevando `empresaActual()`. El usuario asignado se compara por id (`empleado_usuario_id`), y el id del usuario sale **siempre de la sesión**, nunca de la petición. La migración de `ROLE_USER` cambia roles (configuración global) de usuarios de todas las empresas, pero no mueve datos entre empresas.

---

# FASE 1 — «Solo sus trabajos asignados» (PR 1, script `V1022`)

## Diseño
1. **Casilla nueva en Trabajos: «Solo sus trabajos»** (alcance). Columna `permisos_rol.solo_asignados boolean NOT NULL DEFAULT false`, solo significativa en `TRABAJOS` (en las demás secciones se guarda siempre `false`). Se marca para `ROLE_TALLER` en `V1022` y en `RoleSeeder`. El superadministrador la puede marcar en cualquier rol (p. ej. un rol propio «Aprendiz»). Alternativa descartada: atar el filtro al código `ROLE_TALLER` (no sería configurable y rompería el principio «todo por casillas» de P-134).
2. **Autoridad `SECCION_TRABAJOS_SOLO_ASIGNADOS`**, calculada al iniciar sesión (D6) en `PermisoRolService.autoridadesDe`: se añade **solo si** el usuario tiene `SECCION_TRABAJOS_VER` y **todas** las filas de Trabajos con `ver = true` de sus roles activos tienen `solo_asignados = true`. La unión de permisos sigue siendo «gana el más amplio»: un usuario Taller + Tienda ve todos los pedidos. `ROLE_ADMIN` nunca la recibe (y `todasLasAutoridades()` no la incluye).
3. **Id del usuario en sesión**: `CustomUserDetails` gana `usuarioId` (lo rellena `CustomUserDetailsService`, construcción en la línea 71).
4. **Componente único `java/models/service/AlcancePedidos.java`** (`@Component`, sin estado): `Optional<Long> empleadoRestringido()` devuelve el id del usuario si la autenticación tiene `SECCION_TRABAJOS_SOLO_ASIGNADOS` y no `ROLE_ADMIN`; vacío en otro caso. Si la autoridad está pero no se puede saber el id (principal sin `usuarioId`, p. ej. `@WithMockUser`), busca por `username` + empresa de la sesión; si aun así no hay id, **no devuelve ningún pedido** (falla cerrado). `boolean puedeVer(Pedido p)` = sin restricción, o `p.getEmpleadoUsuarioId()` igual al id. `void exigirVisible(Pedido p)`.
5. **Dónde se aplica: en la capa de servicio** (como `empresaActual()`), no en cada controlador, para que ninguna ruta nueva se lo salte:
   - Consultas de listado/búsqueda de `PedidoServiceImpl` (S2): añadir el predicado `empleadoUsuarioId = :id` cuando `empleadoRestringido()` no está vacío (variantes de `PedidoDao` con `AndEmpleadoUsuarioId`, o `Specification`; lo elige dev-backend). Pedidos con `empleado_usuario_id NULL` **no** los ve un usuario restringido.
   - Cargas por id (`findOne`, `findByNpedido`, `ClienteServiceImpl.findPedidoById`): si el pedido no es visible, devuelven `null` **igual que si fuera de otra empresa**, así cada pantalla responde como hoy ante un pedido inexistente (redirección con «El pedido no existe», 404 en API). Nunca se revela que existe.
   - `WorkshopServiceImpl.exigirPedidoPropio` (S6): además de la empresa, `alcancePedidos.puedeVer`.
   - `ArchivoAdjuntoService` (S8): `findArchivosAdjuntosByPedidoId`, `puedeVerNombre` y `puedeVerDrive` solo devuelven/aceptan adjuntos de pedidos visibles.
   - `ComentarioService` (S7): leer y crear exigen pedido de la empresa **y** visible; el pedido del comentario se carga por id con `findOne` (nunca el objeto enlazado del cuerpo). Corrige también la fuga entre empresas.
   - `generateJasperPrint` (`POST /pedidos/report`): mismo filtro.
   - `PedidoController` (S4: `listar`, `listarFotos`, `buscar`, `buscarFoto`, líneas 192, 211, 953 y 1027): para un usuario restringido, `clientes` = solo los clientes de sus pedidos visibles (el desplegable de filtro no debe listar todos los clientes del taller).
6. **Joyero del pedido para un usuario restringido**: en la edición no puede reasignar el pedido. El campo «Joyero asignado» se pinta de solo lectura y el servidor rechaza un `empleadoUsuarioId` distinto del actual con `EmpleadoNoValidoException("No puedes reasignar el pedido a otro joyero")` (400 con mensaje visible, mecanismo de P-115), sin guardar nada.
7. **Desplegable de joyeros** (S12, pregunta P5): `asignablesEmpresaActual()` lista los usuarios activos de la empresa con algún rol activo que tenga Trabajos con «Solo sus trabajos» (los joyeros) **más** los Administradores. Si la empresa todavía no tiene ningún joyero, se comporta como hoy (todos los activos) para no dejar el campo vacío antes de asignar roles. Preselección en alta: el logueado si está en la lista; si no (una dependienta), «— Selecciona joyero —» y es obligatorio elegir (`MSG_SELECCIONA`). Un pedido existente cuyo joyero ya no está en la lista conserva su opción como «(histórico)» (regla de P-115).
8. **Filtro «Joyero» en el listado** para quien **no** está restringido (Administrador, Tienda): desplegable con los joyeros y la opción «Sin joyero asignado», para que el Administrador encuentre los pedidos antiguos que ningún joyero verá y los asigne. Parámetro nuevo `empleadoUsuarioId` (número o `sin`) en `POST /api/pedido/buscar` y `GET /api/pedidos/fotos`; un usuario restringido que lo envíe se ignora (manda su propio id).
9. **`ReglasGestionUsuarios` (#196)**: la comparación «permisos incluidos» excluye `SECCION_TRABAJOS_SOLO_ASIGNADOS` (es una restricción, no un permiso) y añade: si el actor la tiene y el destino (o el rol a asignar) tiene `SECCION_TRABAJOS_VER` **sin** ella, el destino está «por encima» (un joyero con Usuarios no puede darse a sí mismo ni a otro la vista de todos los pedidos). Sin este cambio, una Tienda con Usuarios no podría editar a ningún Taller.
10. **Pantalla de casillas** (`/superadmin/roles/{id}/permisos`): en la fila Trabajos, cuarta casilla «Solo sus trabajos» (debajo de las tres actuales en móvil). Marcarla marca «Ver»; desmarcar «Ver» la desmarca. Ayuda: «Solo verá los pedidos en los que figure como joyero asignado». Resumen de `roles.html`: «Trabajos (solo los suyos)».
11. **`pedidover.html:624` «Abrir Orden»**: condición `P(INVENTARIO_CREAR)` de la 2b en lugar de `hasRole('ADMIN')` (la ruta ya exige esa autoridad). El resto de S14 no cambia.

## Alcance de la fase 1
**Entra:** columna y casilla «Solo sus trabajos», autoridad, `usuarioId` en sesión, `AlcancePedidos` aplicado en servicios (listados, búsquedas, fotos, ficha, edición, checklist, adjuntos, comentarios, PDF), bloqueo de reasignación, desplegable de joyeros, filtro «Joyero / Sin asignar», ajuste de `ReglasGestionUsuarios`, «Abrir Orden», tests.

**No entra:** Panel y estadísticas con datos de un joyero (ningún rol inicial restringido tiene Panel; si se le marca a un rol restringido verá agregados de toda la empresa, ver riesgos); facturas, presupuestos y citas filtrados por joyero; notificaciones por joyero; aplicar cambios sin volver a entrar (D6).

## Criterios de aceptación de la fase 1
1. `V1022` añade `permisos_rol.solo_asignados` y lo pone a `true` en la fila `TRABAJOS` de `ROLE_TALLER`; ejecutarlo dos veces no cambia nada; no toca otras filas, `roles` ni `user_roles`. `RoleSeeder` siembra lo mismo en H2.
2. Un usuario Taller recibe al iniciar sesión `SECCION_TRABAJOS_VER`, `SECCION_TRABAJOS_MODIFICAR` y `SECCION_TRABAJOS_SOLO_ASIGNADOS`; un usuario con Taller **y** Tienda no recibe `SOLO_ASIGNADOS`; un Administrador nunca la recibe.
3. Con dos joyeros J1 y J2 de la empresa A, y pedidos P1 (de J1), P2 (de J2) y P3 (sin joyero): J1 ve **solo P1** en `/pedidos/listarPedidos` (`GET /api/pedido/listarPedidos`, `POST /api/pedido/buscar`), en la galería (`/pedidos/listarFotosPedidos`, `POST /pedidos/buscarFoto`, `GET /pedidos/buscarFoto/json`, `GET /api/pedidos/fotos`) y en el PDF `POST /pedidos/report`; los totales (`recordsTotal`) cuentan solo P1.
4. J1 **no puede abrir P2 ni P3 por URL**: `GET /pedidos/ver/{P2}`, `/pedidos/formEditar/{P2}`, `/workshop/checklist/{P2}` redirigen al listado con «El pedido no existe» (como un pedido de otra empresa); `GET /pedidos/cargarImagenes/{P2}` y `/pedidos/api/archivos/{P2}` devuelven lista vacía o 404; `GET /api/workshop/orders/{P2}/checklists`, `PATCH /api/workshop/checklist-items/{ítem de P2}` y `GET /api/comentarios/pedido/{P2}` dan 403 o 404 sin datos; `GET /pedidos/ver/fotos/{fichero de P2}` da 404; `POST /pedidos/form` editando P2 no guarda nada (403/404); `GET /pedidos/cloudinary-signature/{P2}`, `POST /pedidos/guardar-archivos/{P2}` y `/subir-archivos/{P2}` dan 404.
5. J1 sí puede ver, editar (sin cambiar el joyero), rellenar el checklist, subir fotos y comentar P1.
6. Si J1 envía en `POST /pedidos/form` un `empleadoUsuarioId` distinto (J2) al editar P1, recibe 400 «No puedes reasignar el pedido a otro joyero» y P1 sigue siendo suyo. En el formulario el campo es de solo lectura.
7. El desplegable de filtro de clientes del listado de J1 solo contiene los clientes de sus pedidos.
8. Tienda y Administrador siguen viendo **todos** los pedidos de su empresa (P1, P2, P3), con el filtro «Joyero» (J1, J2, «Sin joyero asignado») que funciona en listado y galería. Un usuario restringido que envía `empleadoUsuarioId` en la búsqueda sigue viendo solo los suyos.
9. Nadie ve pedidos, comentarios, adjuntos ni checklists de **otra empresa**, tampoco por `/api/comentarios` (corrige S7): `GET /api/comentarios/pedido/{pedido de B}` desde A → 403/404 sin datos; `POST /api/comentarios` con un pedido de B → rechazado sin guardar.
10. La ficha de un cliente (si un rol restringido tuviera Clientes) muestra en la pestaña Pedidos (`/api/pedido/listarPedidosClientes`) solo los pedidos visibles para ese usuario.
11. El desplegable «Joyero asignado» del alta lista a los joyeros (roles con «Solo sus trabajos») y a los Administradores; si la empresa no tiene joyeros, a todos los activos como hoy. Una dependienta (Tienda) debe elegir joyero (no se preselecciona ella).
12. En `/superadmin/roles/{id}/permisos`, Trabajos tiene la casilla «Solo sus trabajos» con `label` asociado; guardar la persiste (normalizada: implica Ver; en otras secciones siempre `false`); Taller aparece marcado; el resumen de `roles.html` dice «Trabajos (solo los suyos)». Administrador sigue bloqueado.
13. `ReglasGestionUsuarios`: una Tienda con Usuarios·Modificar **puede** editar a un Taller; un Taller al que se le marque Usuarios·Modificar **no puede** asignar Tienda ni editar a una Tienda (tendrían la vista de todos los pedidos).
14. «Abrir Orden» en `pedidover.html` aparece con `SECCION_INVENTARIO_CREAR` (y para el Administrador), no para Taller ni Tienda.
15. Sin cambios para Administrador, Tienda y Usuario (antiguo) en lo que ven y hacen (salvo el filtro «Joyero» nuevo y el desplegable de joyeros del criterio 11). Siguen en verde los tests de P-134 y P-115.
16. CI en verde (`mvn -B -ntp test`).

## Reparto de la fase 1
Orden: **dev-bd** (medio día) → **dev-backend-seguridad** → **dev-frontend-listados** en cuanto estén la autoridad y el parámetro `empleadoUsuarioId` de búsqueda.

### dev-bd
- **Nuevo** `res/db/migration/V1022__permisos_solo_asignados.sql` (número libre hoy: `V1021` está reservado para P-119 F2 en `docs/proyecto/dailies/2026-12-11.md`; comprobar con `git ls-tree` en todas las ramas al empezar). Idempotente, PostgreSQL 16, sin `BEGIN/COMMIT` (Flyway, fase release): `ALTER TABLE permisos_rol ADD COLUMN IF NOT EXISTS solo_asignados boolean NOT NULL DEFAULT false;` + `UPDATE permisos_rol p SET solo_asignados = true FROM roles r WHERE r.id = p.role_id AND r.nombre = 'ROLE_TALLER' AND p.seccion = 'TRABAJOS' AND p.solo_asignados = false;` + consulta de comprobación comentada. **Nota:** la segunda ejecución vuelve a marcarla si el superadministrador la hubiera desmarcado; Flyway solo lo ejecuta una vez, pero dejarlo escrito en el script.
- `java/models/entity/PermisoRol.java`: campo `soloAsignados` (`columnDefinition = "boolean default false"`, `nullable = false`).
- `java/models/service/RoleSeeder.java`: `PermisoInicial` con `soloAsignados`; Taller/Trabajos a `true` (solo al sembrar un rol sin filas, como hasta ahora).
- Tests: ampliar `test/models/service/PermisoRolSeederJpaTest.java` (Taller con `solo_asignados`; coherencia seeder ↔ `V1022`).
- `docs/proyecto/bd.md`: columna nueva, `V1022` en la lista y siguiente número libre.

### dev-backend-seguridad
- `java/models/entity/SeccionApp.java`: atributo `admiteSoloAsignados` (solo `TRABAJOS`) y `authoritySoloAsignados()`; `todasLasAutoridades()` **no** la incluye.
- `java/models/service/PermisoRolService.java` (+ `IPermisoRolService`): regla del diseño 2 en `autoridadesDe`; `permisosDe`/`guardar` con la cuarta casilla (normalización: implica Ver; `false` fuera de Trabajos); `seccionesConVer` o un método nuevo para el resumen «solo los suyos». `java/models/dto/FilaPermiso.java` y `PermisosRolForm.FilaPermisoForm`: campo `soloAsignados`. `java/controllers/PermisoRolController.java`: pasarlo.
- `java/models/service/CustomUserDetails.java` + `CustomUserDetailsService.java:71`: `usuarioId`.
- **Nuevo** `java/models/service/AlcancePedidos.java`.
- `java/models/service/PedidoServiceImpl.java` (todas las consultas de S2), `java/models/dao/PedidoDao.java` (variantes con `empleadoUsuarioId` o `Specification`), `java/models/service/ClienteServiceImpl.java:190`, `java/models/service/workshop/WorkshopServiceImpl.java:358`, `java/models/service/ArchivoAdjuntoService.java`, `java/models/service/ComentarioService.java` (+ `ComentarioController` solo si hace falta para devolver 403/404).
- `java/controllers/PedidoController.java`: `clientes` del listado y galería (diseño 5); `RestPedidoController.buscar` y `PedidoFotoRestController.buscarFotos`: parámetro `empleadoUsuarioId` (diseño 8).
- `java/models/service/EmpleadoPedidoService.java`: `asignablesEmpresaActual()` (diseño 7) y `validarYAsignarEnEdicion` (diseño 6).
- `java/models/service/ReglasGestionUsuarios.java` (diseño 9).
- Atributo de modelo `empleadoRestringido` (boolean) para las plantillas: en `VistaPermisosAdvice` (sin beans: a partir de las autoridades) o en `PedidoController`.
- `docs/proyecto/backend.md` (sección «Joyero asignado» y modelo de permisos) y `docs/proyecto/arquitectura.md` (alcance por joyero además de empresa).

### dev-frontend-listados
- `tpl/roles/permisos.html`: cuarta casilla en Trabajos (accesible, 45×45 px en móvil, sin scroll horizontal a 390 px), JS de «implica Ver», ayuda. `tpl/roles/roles.html`: resumen «Trabajos (solo los suyos)».
- `tpl/pedido/pedidoform.html` (fragmento `campoEmpleado`, :364-380): solo lectura si `empleadoRestringido`; opción «— Selecciona joyero —» obligatoria según criterio 11.
- `tpl/pedido/pedidolistar.html` y `tpl/pedido/pedidofotolistar.html`: filtro «Joyero» (con «Sin joyero asignado») oculto si `empleadoRestringido`; enviarlo en las peticiones AJAX de búsqueda.
- `tpl/pedido/pedidover.html:624`: «Abrir Orden» con `P(INVENTARIO_CREAR)`.
- Revisión con Playwright a 390 y 1600 px con Administrador, Tienda y un Taller (listado, galería, ficha, edición). `docs/proyecto/frontend.md`.

## Pruebas de la fase 1 (JUnit 5, H2 en memoria, `src/test/resources/application.properties`)
1. **Ampliar** `test/models/service/PermisoRolServiceTest.java`: autoridad `SOLO_ASIGNADOS` para Taller; Taller + Tienda sin ella; Administrador sin ella; normalización de la casilla en `guardar`.
2. **Nuevo** `test/models/service/AlcancePedidosTest.java` (sin Spring, `SecurityContextHolder`): restringido con `usuarioId`, sin `usuarioId` (busca por username), sin id posible (falla cerrado), Administrador con la autoridad por error (no restringido).
3. **Nuevo** `test/models/service/PedidoAlcanceJpaTest.java` (`@DataJpaTest` o `@SpringBootTest` con H2, patrón de `TenantIsolationJpaTest`): datos de los criterios 3, 7, 8 y 9 (empresas A y B, J1, J2, P1-P3); comprueba cada método de `PedidoServiceImpl` de S2, `ClienteServiceImpl.findPedidoById`, `ArchivoAdjuntoService`, `ComentarioService` y `WorkshopServiceImpl` como J1, como Tienda y como usuario de B.
4. **Nuevo** `test/controllers/PedidoJoyeroAccesoTest.java` (`@SpringBootTest` + MockMvc con `SecurityConfig` y `TenantFilter` reales, patrón de `UserGestionNoAdminTest` de #196): **todas las rutas del criterio 4** como J1 sobre P2 (sin datos de P2 en la respuesta) y sobre P1 (200); criterio 6; el test del issue «un joyero no puede abrir por URL un pedido de otro».
5. **Ampliar** `test/models/service/EmpleadoPedidoServiceTest.java` (criterio 11 y bloqueo de reasignación) y `test/controllers/PedidoEmpleadoControllerTest.java`.
6. **Ampliar** `test/models/service/ReglasGestionUsuariosTest.java` (criterio 13).
7. **Ampliar** `test/controllers/PermisoRolControllerTest.java`, `test/controllers/PermisosRolTemplateTest.java` (casilla con `label`), `test/controllers/ListadosPermisosTemplateTest.java` (filtro «Joyero» oculto para Taller; «Abrir Orden»), `test/controllers/PedidoFormEmpleadoTemplateTest.java` (solo lectura).
8. Comprobar en verde: `SeccionSecurityTest`, `ReglasAccesoTest`, `ReglasAccesoCoberturaTest`, `PedidoGuardarPermisoTest`, `TenantIsolationJpaTest`, `CustomUserDetailsServiceModeTest`, `CustomUserDetailsServicePermisosTest`, `UserGestionNoAdminTest`.

Iterar: `mvn test -Dtest=PermisoRolServiceTest,AlcancePedidosTest,PedidoAlcanceJpaTest,PedidoJoyeroAccesoTest,EmpleadoPedidoServiceTest,PedidoEmpleadoControllerTest,ReglasGestionUsuariosTest,PermisoRolControllerTest,PermisosRolTemplateTest,ListadosPermisosTemplateTest,PedidoFormEmpleadoTemplateTest,PermisoRolSeederJpaTest`. Completo: `mvn -B -ntp test`.

---

# FASE 2 — Migración de «Usuario (antiguo)», Albaranes/Balance y T-014 (PR 2, script `V1023`)

Se puede programar en paralelo a la fase 1 (ficheros casi disjuntos), pero se **fusiona después** y solo con la respuesta de Juanma a P1 y P2 (cambia el acceso de usuarios reales).

## Diseño
1. **Albaranes y Balance, solo Administrador** (issue: «quitar listar albaranes y el menú de balances»; tabla del issue: solo Administrador). En `ReglasAcceso`, `/albaranes/**`, `/api/albaran/**` y `/balance/**` pasan de la sección `FACTURAS` a la lista 2 «Solo Administrador» (línea 235). `SeccionApp.FACTURAS` se renombra visiblemente a «Facturas» (el código `FACTURAS` **no cambia**: se persiste por nombre). No hay enlaces que quitar (S13). Alternativa (si Juanma la prefiere en P2): sección nueva `ALBARANES` («Albaranes y balance», `VER_Y_EDITAR`) configurable por casillas; supondría un valor más en el enum, filas en `V1023`/seeder y una fila más en la pantalla.
2. **Migración `ROLE_USER` → `ROLE_TIENDA`** (`V1023`), solo para usuarios de empresa:
   - Copia de seguridad: tabla `p121_user_roles_previos (user_id bigint, role_id bigint, migrado_en timestamp default now(), PRIMARY KEY (user_id, role_id))` con las filas actuales de `user_roles` de `ROLE_USER` (`ON CONFLICT DO NOTHING`). Permite deshacerlo a mano.
   - Usuarios con `ROLE_USER` y **sin** `ROLE_ADMIN` ni `ROLE_TIENDA`: se les añade `ROLE_TIENDA`.
   - Se borra `ROLE_USER` de `user_roles` para todos (quien tenía `ROLE_ADMIN` conserva su acceso completo).
   - No toca `roles` (Usuario (antiguo) sigue existiendo, `sistema = true`, sus filas de `permisos_rol` intactas) ni a usuarios sin `ROLE_USER`. Idempotente: la segunda ejecución no encuentra filas de `ROLE_USER`.
   - Consulta de diagnóstico comentada al principio (cuántos usuarios por empresa pasarán a Tienda) y de comprobación al final.
   - Ningún usuario pasa a Taller automáticamente: no hay forma fiable de saber quién es joyero (el `empleado_usuario_id` de los pedidos lo tiene también la dependienta que los creó, preselección de P-115). El Administrador de cada taller los cambia a Taller en `/users` (P1).
3. **«Usuario (antiguo)» deja de ser asignable**: `RoleService.asignables()` excluye `ROLE_USER` (además de `ROLE_SUPER_ADMIN`); `validarAsignables` lo rechaza en el alta y en la ficha. Sigue visible en `/superadmin/roles` (con 0 usuarios) y no se puede borrar (D7).
4. **Qué cambia para los usuarios migrados** (lo debe ver Juanma en P1): ganan **Citas**; pierden el **Panel** (Juanma decidió en P-134 que Tienda empieza sin Panel) y **Albaranes/Balance**. Si quiere que conserven el Panel, basta marcar Panel a Tienda en la pantalla de casillas (sin código) — propuesta en P3.
5. **T-014**: ya resuelto por la 2a (`/configuracion/**`, `/metodo/**`, `/gestor/**` exigen `SECCION_CONFIGURACION_VER`). Se añaden las aserciones explícitas y se propone cerrar T-014 en el backlog (lo hace el jefe de proyecto).

## Criterios de aceptación de la fase 2
1. Tienda, Taller y Usuario (antiguo) reciben **403** en `GET /albaranes/listarAlbaranes`, `GET /balance/listarBalance`, `GET /api/albaran/VerAlbaranFinalizado/1` y `POST /albaranes/buscar`; el Administrador, 200. Tienda sigue con 200 y escritura en `/facturas/**`.
2. La sección se muestra como «Facturas» en la pantalla de casillas y en el resumen de roles; las filas existentes de `permisos_rol` con `seccion = 'FACTURAS'` siguen valiendo.
3. Tras `V1023`: ningún usuario tiene `ROLE_USER`; cada usuario que lo tenía sin `ROLE_ADMIN` tiene `ROLE_TIENDA`; los que tenían `ROLE_ADMIN` siguen con él; `p121_user_roles_previos` contiene exactamente las filas quitadas. Ejecutarlo dos veces no cambia nada. Ningún usuario de una empresa cambia de empresa ni gana `ROLE_ADMIN`.
4. Un usuario migrado entra (tras volver a iniciar sesión) en `/listar`, `/pedidos/listarPedidos`, `/presupuestos/listar`, `/facturas/listarFacturasSinContabilizar` y `/citas/listar`, y puede crear pedidos y clientes.
5. El alta (`/users/new`, `/api/users/crear-pendiente`, `/register`) y la ficha de usuario no ofrecen «Usuario (antiguo)» y rechazan su id por POST directo (400 o mensaje, nunca 500).
6. `/configuracion`, `/metodo/form` y `/gestor` dan 403 a Tienda, Taller y Usuario (antiguo), y 200 al Administrador (T-014).
7. Tests de la fase 2 y CI en verde.

## Reparto de la fase 2
### dev-bd
- **Nuevo** `res/db/migration/V1023__migrar_usuario_antiguo_a_tienda.sql` (diseño 2). Probarlo dos veces en un PostgreSQL 16 temporal con: usuario solo `ROLE_USER`; `ROLE_USER` + `ROLE_ADMIN`; `ROLE_USER` + `ROLE_TIENDA`; sin `ROLE_USER`. Anotar en el PR el md5 de `user_roles` tras la segunda pasada.
- Test: **nuevo** `test/models/service/MigracionUsuarioAntiguoJpaTest.java` que ejecute las sentencias del script contra H2 si son compatibles; si no, documentarlo en el PR y cubrir la lógica con la prueba manual en PostgreSQL.
- `docs/proyecto/bd.md`: `V1023`, tabla `p121_user_roles_previos` (y cómo deshacer: reinsertar desde ella y borrar los `ROLE_TIENDA` añadidos ese día).

### dev-backend-seguridad
- `java/util/ReglasAcceso.java`: rutas de Albaranes y Balance a «Solo Administrador» y fuera de `FACTURAS` (línea 278).
- `java/models/entity/SeccionApp.java:25`: nombre visible «Facturas».
- `java/models/service/RoleService.java:96` (`asignables`) y `validarAsignables`: excluir `ROLE_USER`.
- Tests: ampliar `test/util/ReglasAccesoTest.java` (criterios 1 y 6), `test/controllers/SeccionSecurityTest.java` (criterios 1 y 6 por rol), `test/models/service/RoleServiceTest.java` (criterio 5), `test/controllers/UserRegistrationRestControllerTest.java` (`ROLE_USER` → 400); `ReglasAccesoCoberturaTest` sigue en verde.
- `docs/proyecto/backend.md`.

### dev-frontend-listados
- Sin pantallas nuevas. Comprobar que `tpl/roles/permisos.html`, `tpl/roles/roles.html` y los selectores de rol (`tpl/user/create_user_with_role.html`, `tpl/user/profile.html`) muestran «Facturas» y no ofrecen «Usuario (antiguo)»; ajustar `RolesTemplatesTest`/`PermisosRolTemplateTest` si comprueban el texto «Facturas y albaranes».
- Playwright a 390 y 1600 px con un usuario migrado (menú, listados y alta de pedido). `docs/proyecto/frontend.md` si cambia algo.

## Pruebas de la fase 2
Iterar: `mvn test -Dtest=ReglasAccesoTest,ReglasAccesoCoberturaTest,SeccionSecurityTest,RoleServiceTest,UserRegistrationRestControllerTest,UserRolesAsignablesTest,MigracionUsuarioAntiguoJpaTest,RolesTemplatesTest,PermisosRolTemplateTest`. Completo: `mvn -B -ntp test`.

## Para el PR de la fase 2 (orden en producción)
1. Juanma ha respondido P1 y P2 (o acepta las propuestas).
2. Ejecutar la consulta de diagnóstico de `V1023` en Heroku (solo lectura) y enseñarle el recuento por empresa.
3. Desplegar (Flyway aplica `V1023` en la fase release). Todos vuelven a iniciar sesión (sesiones en memoria).
4. Comprobar el login de un Administrador y de un usuario migrado. Pedir a cada Administrador que pase a Taller a sus joyeros en `/users`.

---

## Riesgos
- **Pedidos sin joyero** (S1): un pedido antiguo con `empleado_usuario_id NULL` no lo ve ningún joyero restringido. Mitigación: filtro «Sin joyero asignado» del Administrador (fase 1, diseño 8) y consulta de comprobación de `V1016`. Avisarlo en el PR.
- **Rutas que se salten el filtro**: el filtro va en servicios, pero un controlador que use `PedidoDao` directamente o `findById` de Spring Data se lo saltaría. El test 4 de la fase 1 recorre todas las rutas de S4/S5/S6/S7 y `ReglasAccesoCoberturaTest` obliga a clasificar rutas nuevas; en revisión, buscar `pedidoDao.` y `findById(` fuera de `PedidoServiceImpl`.
- **Panel / estadísticas con rol restringido**: si el superadministrador marca Panel a un rol con «Solo sus trabajos», ese usuario verá agregados de toda la empresa. Ningún rol inicial lo tiene; la pantalla de casillas debería avisarlo (aviso en línea, como `#avisoTrabajosSinModificar`).
- **Ficha de cliente para un rol restringido con Clientes** (si Juanma responde «sí» a P4): las pestañas Facturas, Presupuestos y Citas (endpoints de apoyo) muestran los de **todo el cliente**, no solo los de sus pedidos; la de Pedidos sí se filtra (criterio 10).
- **Cambio de acceso de usuarios reales** (fase 2): ganan Citas y pierden Panel y Albaranes/Balance. Reversible con `p121_user_roles_previos`, pero hay que comunicarlo. Por eso la fase 2 no se fusiona sin respuesta (o visto bueno a las propuestas).
- **D6**: tras marcar o desmarcar «Solo sus trabajos» o cambiar el rol de un usuario, el efecto llega en su siguiente inicio de sesión. Para el despliegue no importa (todos vuelven a entrar).
- **Conflictos**: #196 toca `UserController`, `ReglasGestionUsuarios`, `permisos.html`, `list_users.html`; esperar a su fusión. Al empezar, `git diff --name-only origin/master...origin/<rama>` de los PR abiertos sobre `PedidoController.java`, `pedidolistar.html`, `pedidoform.html`, `PedidoServiceImpl.java` (P-126, P-117, P-133 los han tocado antes).
- **Números de script**: `V1022` y `V1023` libres hoy (`V1018`, `V1021` reservados para P-119; `V1010`, `V1014`-`V1015` para P-133/P-118). Confirmarlo al empezar cada fase.
- **Compilación en la nube**: las sesiones en la nube no compilan con jitpack bloqueado (T-009); la referencia es el CI de GitHub Actions.

## Dependencias
- **Depende de #196** (P-134 fase 2c): ambas fases.
- Usa P-115 (`empleado_usuario_id`, `V1016` aplicado en Heroku: el backlog aún lo marca como «falta confirmar»; **confirmarlo antes de desplegar la fase 1**, si no la columna no tendrá FK ni índice ni relleno de pedidos antiguos).
- Cierra T-014 (fase 2, criterio 6).

## Bloqueos
- **Fase 1: sin bloqueos** una vez fusionado #196 (P5 y P6 se aplican con la propuesta por defecto).
- **Fase 2: se puede programar, pero no fusionar sin respuesta de Juanma a P1 y P2** (o su visto bueno explícito a las propuestas), porque cambia el acceso de usuarios reales.

## Preguntas para Juanma
| # | Pregunta | Propuesta por defecto |
|---|---|---|
| P1 | Los usuarios que hoy son «Usuario (antiguo)» (`ROLE_USER`), ¿pasan todos a **Tienda**? (Tu frase «personal tienda: el resto que tiene hasta ahora».) Los joyeros los cambiaría después a Taller el Administrador de cada taller desde Usuarios. | **Sí, todos a Tienda**; ninguno pasa a Taller automáticamente. Se guarda copia para poder deshacerlo. |
| P2 | **Albaranes y Balance**: ¿solo el Administrador (como pone tu tabla) o una sección con casillas que se pueda dar a otros roles? | **Solo Administrador** (no tienen enlace en el menú; si un día hacen falta para otro rol, se convierten en sección). |
| P3 | Al pasar a Tienda, esos usuarios **pierden el Panel** (dashboard), porque decidiste que Tienda empieza sin él, y **ganan Citas**. ¿Les damos el Panel a todas las Tiendas? | **No**: Tienda sin Panel, como decidiste en #134. Si lo quieres, se marca la casilla Panel de Tienda en la pantalla de roles, sin programar. |
| P4 | En el issue el Taller lista clientes y ve su ficha («solo ver detalles»), pero en #134 dijiste «Taller: solo Trabajos». ¿Le damos **Clientes (solo ver)** al joyero? Ojo: vería todos los clientes del taller y, en su ficha, sus facturas, presupuestos y citas. | **No** (lo último que decidiste: Taller solo Trabajos). Si lo quieres, se marca «Ver» en Clientes para Taller en la pantalla de roles, sin programar. |
| P5 | En el desplegable «Joyero asignado» del pedido, ¿salen solo los **joyeros** (rol Taller) y los **Administradores**, o todos los usuarios como ahora? ¿Y la dependienta debe elegir joyero siempre al crear (sin preseleccionarse a sí misma)? | **Joyeros + Administradores**, y la dependienta **elige** siempre (no se preselecciona). Mientras una empresa no tenga joyeros, salen todos como hoy. |
| P6 | ¿Puede el joyero **cambiar el joyero asignado** de un pedido suyo (pasárselo a un compañero)? | **No**: solo el Administrador o la Tienda reasignan. El joyero lo ve en solo lectura. |
| P7 | Pedidos antiguos **sin joyero asignado** (los que no se pudieron emparejar por nombre): ningún joyero los verá. ¿Te vale con un filtro «Sin joyero asignado» en el listado para que el Administrador los reparta? | **Sí**, filtro en el listado y la galería para Administrador y Tienda. |
