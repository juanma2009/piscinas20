# P-134 — Roles y permisos por sección (issue #134, prerrequisito de #121 y continuación de #115)

## Objetivo
Que el superadministrador pueda gestionar desde su panel los roles de todos los talleres (Administrador, Tienda, Taller y los que cree, como "Contable") y marcar, para cada rol y cada sección del menú, si puede **Ver** y si puede **Crear / modificar**. Los administradores de cada taller asignan esos roles a sus usuarios. Sin "Ver", la sección no aparece en el menú y su URL da acceso denegado. Ningún usuario actual pierde el acceso.

Se entrega en **dos fases, cada una en su propio PR**:
- **Fase 1:** la página de roles funciona, con los roles del sistema y los personalizados. Script `V1011`.
- **Fase 2:** la tabla de permisos por sección, con el menú y la seguridad leyendo esos permisos. Script `V1012`.

## Decisiones de Juanma (comentario del issue #134, 2026-12-09)
| # | Decisión | Dónde se aplica |
|---|---|---|
| D1 | Solo el **superadministrador** gestiona los roles y sus permisos. El administrador de cada taller **asigna** los roles a sus usuarios. | Fases 1 y 2 |
| D2 | Roles **comunes a todos los talleres** (sin `empresa_id`). | Fase 1 |
| D3a | Por cada sección del menú, casillas **"Ver"** y **"Crear / modificar"**. Sin "Ver", la sección no aparece en el menú y su URL da acceso denegado. | Fase 2 |
| D3b | Los permisos se marcan una vez y valen para **todos los talleres**. | Fase 2 |
| D3c | Permisos iniciales: **Administrador**, todo; **Tienda**, Trabajos, Clientes, Presupuestos, Facturas y Citas; **Taller** (joyero), solo Trabajos, y solo sus pedidos asignados (#121). | Fase 2 (`V1012` y seeder) |
| D3d | Se pueden **crear otros roles** (p. ej. "Contable") y configurarlos con las mismas casillas. | Fase 1 (crear) y fase 2 (casillas) |
| D4 | "Administrador" es el `ROLE_ADMIN` actual; solo cambia el nombre que se ve. | Fase 1 |
| D5 | Los usuarios con `ROLE_USER` no se tocan; se ven como "Usuario (antiguo)". Su paso a Tienda o Taller va en #121. | Fases 1 y 2 |
| D6 | Al desactivar un rol, sus usuarios pierden los permisos **en el siguiente inicio de sesión**. Por coherencia, lo mismo vale para los cambios de casillas. | Fases 1 y 2 |
| D7 | No se pueden borrar ni desactivar: Superadministrador, Administrador, Tienda, Taller y Usuario (antiguo). | Fase 1 |

Reparto con #121: **#121 se queda con** el filtro "solo mis pedidos" del joyero y con la migración de los usuarios `ROLE_USER` a Tienda o Taller. Todo lo que es "qué secciones ve cada rol" pasa a esta issue (fase 2).

## Situación actual (verificado en el código de `origin/master` `cf84dc4`, 2026-12-11, tras #147 y el refuerzo del 2FA)
Rutas relativas a `src/main/java/com/bolsadeideas/springboot/app/` y a `src/main/resources/`.

### Página de roles (se arregla en la fase 1)
| # | Sitio | Problema |
|---|---|---|
| C1 | `util/AccessModeFilter.java:23-26` y `application.properties:6` | **Causa principal.** La instancia de empresas arranca con `app.access-mode=${APP_ACCESS_MODE:company}`. En modo `company`, el filtro responde **404** a cualquier ruta que empiece por `/admin/roles`. En modo `superadmin` (`application-superadmin.properties:3`), `isSuperadminPath` (líneas 35-44) solo deja pasar `/superadmin/**`, así que `/admin/roles` también da **404**. La página solo se puede abrir en modo `combined`, que no se usa en producción. |
| C2 | `SecurityConfig.java:42` frente a `templates/admin/shared/left_side.html:193` y `:214-219` | Seguridad exige `SUPER_ADMIN` para `/admin/roles/**`, pero el enlace "Roles" está en el menú "Administración" de empresa, que solo se muestra con `hasRole('ADMIN') and !hasRole('SUPER_ADMIN')`. El administrador ve el enlace y recibe 403; el superadministrador puede entrar pero no ve el enlace. |
| C3 | `SecurityConfig.java:43` | El patrón `/roles/**` no corresponde a ningún controlador. Es código muerto. |
| C4 | `controllers/RoleController.java:27-36` | El rol se enlaza directamente sobre la entidad (`@ModelAttribute Role`) y `@Valid` no valida nada. El `nombre` se guarda tal cual: "Tienda" se guarda sin `ROLE_` y `hasRole('TIENDA')` nunca lo reconoce. No se comprueba que sea único, aunque `RoleRepository.existsByNombre` (`models/dao/RoleRepository.java:18`) existe. |
| C5 | `RoleController.java:34` | `successMessage` se mete en el `Model` antes de un `redirect:` y se pierde. |
| C6 | `RoleController.java:38-52` | `update` permite **renombrar cualquier rol**, también `ROLE_ADMIN` y `ROLE_SUPER_ADMIN`, cuyos códigos están escritos en `AltaEmpresaService.java:51-52`, `SuperAdminController.java:101,140,166,204`, `UserController.java:60,95,121,139,167,197,242,283,335,359`, `HibernateFilterAspect.java:30`, `TenantFilter.java:55`, `SecurityConfig.java:112`, `CustomUserDetailsService.java:51` y `AdminDashboardController.java:29`. Renombrarlo deja la aplicación sin administradores. |
| C7 | `RoleController.java:54-59` | `deleteById` no comprueba nada: con usuarios asignados salta la FK de `user_roles` (error 500) y deja borrar los roles del sistema. |
| C8 | `models/entity/Role.java:14` (`@Data`) y `:33-34` | `@ManyToMany(mappedBy="roles", fetch = EAGER) List<User> users` carga **todos los usuarios de todas las empresas** (la colección no pasa por `tenantFilter`). `@Data` genera un `hashCode` que depende de esa lista y los roles viven en el `HashSet<Role>` de `User.roles`. Nadie usa `getUsers()`. |
| C9 | `models/entity/Role.java:23` y `:30` | `nombre` sin `unique` ni longitud. `estado` no se tiene en cuenta: `User.getGrantedAuthorities()` (`User.java:93-95`) concede todos los roles, activos o no. |
| C10 | `models/service/UserService.java:61-66` | Si falta `ROLE_ADMIN`, lo crea con `estado=false`. Es probable que en producción haya roles del sistema con `estado=false`. Si se aplica "rol inactivo = sin permisos" sin corregirlo antes, **los administradores se quedan sin acceso**. |
| C11 | `templates/roles/roles.html` | `layout:decorator` obsoleto (línea 4); `<form>` dentro de `<tr>` (líneas 72-92, HTML inválido); `confirm()` (línea 93); placeholder `ROLE_USER` (línea 34); scripts solo en `$(document).ready` (línea 113); acceso rápido a `/users` (línea 23), que no existe en la instancia de superadministración; no sigue el aspecto común. |
| C12 | `models/service/InvitacionUsuarioService.java:94-101` (llamado desde `controllers/UserRegistrationRestController.java:46`; tras #147 la validación ya no está en el controlador) | El alta (`/api/users/crear-pendiente`, desde `templates/user/create_user_with_role.html:175`) **solo acepta `ROLE_USER` y `ROLE_ADMIN`** (línea 97): cualquier otro rol da "Rol no permitido para un usuario de empresa" (400). |
| C13 | `UserController.java:180, 214, 225, 255, 333` (y `:85`, error del alta antigua `/register`) | La ficha de usuario (`templates/user/profile.html:93`) ofrece `roleRepository.findAll()`, con `ROLE_SUPER_ADMIN` y los roles inactivos, y muestra el código técnico. |

### Seguridad por secciones (se rehace en la fase 2)
| # | Sitio | Problema o condicionante |
|---|---|---|
| C14 | `SecurityConfig.java:37-54` | Las reglas son por rol y no coinciden con el menú: `/citas/**` exige `ADMIN` (línea 53) pero el enlace "Taller / Citas" se muestra a todos (`left_side.html:124`); `/configuracion`, `/gestor`, `/materiales`, `/proveedor`, `/metodo`, `/albaranes` y `/balance` caen en `anyRequest()` (línea 54) y los abre cualquier usuario autenticado aunque el menú los oculte. `/admin/dashboard-gestion/**` solo admite `ADMIN` y `USER` (línea 38): un usuario solo con `ROLE_TIENDA` recibe 403. |
| C15 | `OrdenProduccionController.java:29`, `CitaController.java:24`, `InventarioController.java:35`, `AdminDashboardController.java:29`, `RestCitaController.java:19`, `GestorController.java:24` (`@Secured`), `ChecklistAdminController.java:19` (`@PreAuthorize`) | **No hacen nada**: no hay `@EnableGlobalMethodSecurity` en el proyecto (comprobado con grep). La protección real es solo la de URL de `SecurityConfig`. Si alguien activara la seguridad de métodos, estas anotaciones contradirían los permisos por sección. |
| C16 | `controllers/ClienteController.java:82-215` | Clientes **no tiene prefijo**: usa `/`, `/listar`, `/form`, `/form/{id}`, `/ver/{id}`, `/eliminar/{id}`, `/buscar`, `/uploads/**` y `/fotos/**` en la raíz. Además, `/listar` es la página de entrada tras el login (`SecurityConfig.java:58` y `:113`) y el logo del menú (`left_side.html:32`). Un rol sin "Ver" en Clientes (Taller) recibiría 403 nada más entrar. |
| C17 | Varios controladores | "Crear / modificar" **no se puede decidir solo por el método HTTP**: hay GET que modifican o abren formularios de alta (`/eliminar/{id}` en Clientes, Pedidos, Facturas, Albaranes, Citas, Materiales, Proveedores y Métodos; `/pedidos/copiar/{id}`, `/pedidos/reactivar/{id}`, `/pedidos/eliminarFoto/{fileId}`, `/produccion/{id}/cerrar`) y POST que solo leen (`/buscar`, `/buscarCon`, `/buscarFoto`, `/report`, `/api/pedido/buscar`). |
| C18 | `controllers/ConfiguracionRestController.java:31-156`, `RestClienteController.java:23-46` | Endpoints **compartidos**: los formularios de pedidos, presupuestos y facturas leen `/api/configuracion/{servicios,metales,subgrupos,estados}` y `/api/cliente/**`. Si se atan solo a "Configuración" o "Clientes", Tienda o Taller no podrían rellenar un pedido. |
| C19 | `models/service/CustomUserDetailsService.java:65` | Es el **único sitio** donde se construyen las autoridades del usuario (`user.getGrantedAuthorities()`). Las autoridades quedan en la sesión hasta el siguiente login, lo que encaja con D6. |
| C20 | `templates/pedido/pedidolistar.html:214-222`, `pedidofotolistar.html:480`, `pedidover.html:624` | Usan `hasRole('ADMIN')` para mostrar filtros y el botón de borrar. Son reglas de "qué ve el administrador dentro de Trabajos" que tocan el filtro de #121: **no se cambian aquí**. |

**Aislamiento por empresa.** Roles y permisos son **configuración global** del producto (D2, D3b), no datos de negocio de un taller: las tablas `roles` y `permisos_rol` no llevan `empresa_id` ni `@Filter tenantFilter`, y solo se escriben desde la instancia `superadmin`. En la instancia de empresas solo se **leen** al iniciar sesión. Ninguna consulta nueva devuelve usuarios ni datos de otra empresa: el único dato cruzado es el **número** de usuarios por rol, visible solo para el superadministrador. La asignación de roles sigue limitada a la propia empresa (`UserController.usuarioDeEmpresa(...)`, `UserRepository.findByIdAndEmpresaId`), que no cambia.

---

# FASE 1 — Página de roles funcionando (PR 1, script `V1011`)

## Alcance de la fase 1
**Entra**
- Que la página se pueda abrir: ruta `/superadmin/roles`, seguridad, filtro de modo de acceso y menú (C1-C3).
- Alta con código técnico generado, edición del nombre visible y la descripción, activar/desactivar y eliminar con protecciones (C4-C7).
- **Roles personalizados** (D3d): se crean desde la misma página con cualquier nombre ("Contable"). En esta fase no tienen permisos propios (ver riesgos).
- Modelo `Role` saneado y datos iniciales de los cinco roles del sistema (C8-C10).
- Rol inactivo = sin autoridades (C9, D6).
- Plantilla nueva con el aspecto común (C11).
- Asignar cualquier rol activo (salvo superadministrador) desde el alta y la ficha de usuario, con el nombre visible (C12-C13).

**No entra en la fase 1**: las casillas de permisos, el menú y las reglas por sección (fase 2); el filtro de pedidos del joyero y la migración de `ROLE_USER` (#121); roles por empresa.

### Reglas de la fase 1
- **R1.** La página pasa a **`/superadmin/roles`** (D1).
- **R2.** El **código técnico** (`ROLE_X`) se genera al crear el rol y **no cambia nunca**, aunque se edite el nombre visible.
- **R3.** Roles del sistema (`sistema = true`), no eliminables ni desactivables (D7): `ROLE_SUPER_ADMIN`, `ROLE_ADMIN`, `ROLE_TIENDA`, `ROLE_TALLER` y `ROLE_USER`. Su nombre visible y su descripción sí se editan. `ROLE_SUPER_ADMIN` **no aparece** en la página ni en las listas de asignación.

## Criterios de aceptación de la fase 1
1. Con la instancia de superadministración (`app.access-mode=superadmin`), un `SUPER_ADMIN` abre `GET /superadmin/roles` y recibe 200. El enlace "Roles" aparece en su menú (`left_side.html`, bloque `hasRole('SUPER_ADMIN')`).
2. `GET /superadmin/roles` responde 403 a `ADMIN` o `USER`, y un anónimo va a `/login`. En la instancia `company` responde 404 (`AccessModeFilter`). El enlace "Roles" **no aparece** en el menú "Administración" de las empresas (ver "Plan de hoy": este punto concreto puede ir en un commit posterior a la fusión de #157).
3. `GET /admin/roles` devuelve 404 en las dos instancias. `SecurityConfig` deja de tener `/admin/roles/**` y `/roles/**`.
4. Al crear un rol con nombre visible "Tienda" se guarda `nombre = ROLE_TIENDA` y `etiqueta = Tienda`. "Personal de taller" → `ROLE_PERSONAL_DE_TALLER`; "Joyería" → `ROLE_JOYERIA`; "Contable" → `ROLE_CONTABLE`. La normalización pasa a mayúsculas, quita tildes y diéresis, convierte la ñ en N, cambia espacios y guiones por `_`, elimina el resto de caracteres y colapsa los `_` repetidos. Si se escribe el prefijo (`ROLE_tienda`), no se duplica.
5. No se puede crear un rol cuyo código ya exista (ignorando mayúsculas y tildes), ni uno con nombre visible vacío o que quede vacío al normalizarlo. Mensaje claro, nunca 500. En base de datos hay `UNIQUE` sobre `roles.nombre`.
6. Al editar se cambian el nombre visible, la descripción y el estado, **nunca el código**: un parámetro `nombre` en el POST se ignora.
7. Un rol del sistema no se puede desactivar ni eliminar, ni por POST directo (se rechaza con mensaje). Su nombre visible y descripción sí se editan.
8. Un rol con usuarios no se puede eliminar: "No se puede eliminar: lo tienen N usuarios". Nunca error de FK ni 500. Un rol personalizado sin usuarios se elimina.
9. Tras crear, editar, eliminar o un error de negocio, la página vuelve al listado con el mensaje visible (*flash attributes*). Confirmaciones con `mostrarConfirmacion` y avisos con `mostrarMensaje`; ningún `confirm()` ni `alert()`.
10. Un usuario con un rol desactivado no recibe esa autoridad: `User.getGrantedAuthorities()` solo devuelve los roles con `estado = true`. El cambio se nota en su **siguiente inicio de sesión** (D6). Los roles del sistema quedan activos tras `V1011` y el seeder, así que nadie pierde el acceso.
11. En el alta (`/users/new` → `/api/users/crear-pendiente`) y la ficha de usuario (`/user/profile` y edición de otro usuario), el administrador ve y puede asignar **todos los roles activos salvo `ROLE_SUPER_ADMIN`**, incluidos los personalizados, por su nombre visible. Asignar `ROLE_SUPER_ADMIN` o un rol inactivo por POST directo se rechaza.
12. Tras desplegar existen, activos, con `sistema = true` y sin duplicar: `ROLE_ADMIN` "Administrador", `ROLE_TIENDA` "Tienda", `ROLE_TALLER` "Taller", `ROLE_USER` "Usuario (antiguo)" y `ROLE_SUPER_ADMIN` "Superadministrador". Lo garantizan `V1011` y el seeder (idempotentes). `user_roles` no cambia.
13. La pantalla sigue el aspecto común y funciona igual con navegación AJAX que con carga completa.
14. La página muestra el aviso "Los permisos por sección se configurarán en la siguiente versión; hasta entonces, un rol nuevo no da acceso a nada que no tenga ya un usuario normal" (se quita en la fase 2).
15. Tests de la sección "Pruebas de la fase 1" y CI en verde.

## Reparto de la fase 1

### dev-bd (fase 1)
1. **`models/entity/Role.java`**:
   - Sustituir `@Data` por `@Getter @Setter`, con `equals`/`hashCode` basados en `id`.
   - `nombre`: `@Column(length = 50, unique = true, nullable = false)` (código técnico `ROLE_X`).
   - Nuevo `etiqueta`: `@Column(length = 60)` (nombre visible).
   - Nuevo `sistema`: `@Column(nullable = false, columnDefinition = "boolean default false")`.
   - `estado`: `columnDefinition = "boolean default true"` **e inicializado en Java** (`private boolean estado = true;`). Imprescindible: tests existentes crean roles con `new Role()` sin `setEstado(true)` (`CustomUserDetailsServiceModeTest.java:42-43`, `EmpleadoPedidoServiceTest.java:64-65`) y dejarían de recibir autoridades con el filtro del criterio 10.
   - **Eliminar** la relación inversa `users` (C8).
   - Método `getNombreVisible()`: `etiqueta` o, si está vacía, `nombre` sin `ROLE_`.
   - Quitar el `import ...Transactional` sin uso.
2. **`models/dao/RoleRepository.java`**: `Optional<Role> findByNombreIgnoreCase(String)`; `List<Role> findByEstadoTrueAndNombreNotOrderByEtiquetaAsc(String excluido)` (asignables); `List<Role> findByNombreNotOrderBySistemaDescEtiquetaAsc(String excluido)` (página). Se mantiene `findByNombre`.
3. **`models/dao/UserRepository.java`**: `long countByRoles_Id(Long roleId)` (recuento global a propósito; solo lo ve el superadministrador).
4. **Nuevo `src/main/resources/db/migration/V1011__roles_catalogo.sql`** (PostgreSQL, idempotente, se aplica a mano):
   - Consultas de diagnóstico al principio (comentadas para ejecutar antes): roles con `estado=false`, nombres sin `ROLE_`, duplicados por `upper(nombre)`.
   - `ALTER TABLE roles ADD COLUMN IF NOT EXISTS etiqueta varchar(60)` y `... sistema boolean NOT NULL DEFAULT false`.
   - `UPDATE roles SET nombre = 'ROLE_' || upper(nombre) WHERE nombre NOT LIKE 'ROLE\_%'` solo si no colisiona; si hay duplicados, el script se para (`DO $$ ... RAISE EXCEPTION`) para fusionarlos a mano reasignando `user_roles`.
   - `INSERT ... WHERE NOT EXISTS` de `ROLE_TIENDA` y `ROLE_TALLER`.
   - `UPDATE` de `etiqueta`, `sistema = true` y `estado = true` en los cinco roles del sistema (corrige C10).
   - `uk_roles_nombre UNIQUE (nombre)` solo si no existe.
   - **No tocar `user_roles`.**
5. Actualizar `docs/proyecto/bd.md`: columnas nuevas de `roles`, `V1011` y `V1012` reservado para la fase 2 (`V1010` sigue reservado por P-133/P-118).

### dev-backend (fase 1)
1. **Nuevo `models/service/RoleService.java`** (más interfaz `IRoleService` si se sigue el patrón):
   - `String generarCodigo(String etiqueta)` con `java.text.Normalizer` (estática o de paquete, testeable).
   - `List<Role> listarGestionables()` + número de usuarios por rol (`Map<Long, Long>` o DTO).
   - `List<Role> asignables()`: activos y sin `ROLE_SUPER_ADMIN`.
   - `Role crear(String etiqueta, String descripcion, boolean estado)`, `Role actualizar(Long id, String etiqueta, String descripcion, boolean estado)`, `void eliminar(Long id)`, con una excepción de negocio (p. ej. `RoleValidacionException`) para los criterios 5-8.
   - `Set<Role> validarAsignables(Collection<Long> ids)`: excepción si un id no existe, está inactivo o es `ROLE_SUPER_ADMIN`.
   - Constante `CODIGOS_SISTEMA` con los cinco códigos.
2. **Nuevo `models/service/RoleSeeder.java`** (`CommandLineRunner`, patrón de `models/service/workshop/ChecklistSeeder.java`): idempotente, hace lo mismo que `V1011` y no toca nada más. Cubre entornos nuevos y H2.
3. **`controllers/RoleController.java`**: `@RequestMapping("/superadmin/roles")`, usa `RoleService`; `GET` → `roles/roles`; `POST` (crear), `POST /update`, `POST /toggle` y `POST /delete` con un DTO **nuevo `models/dto/RoleForm.java`** (`id`, `etiqueta` `@NotBlank @Size(max=60)`, `descripcion` `@Size(max=255)`, `estado`). Nunca se enlaza la entidad (regla de P-117, Sonar S4684). Cada POST redirige con `RedirectAttributes.addFlashAttribute("successMessage"|"errorMessage", ...)`; las excepciones de negocio nunca dan 500.
4. **`SecurityConfig.java`**: quitar la línea 42 (`.antMatchers("/admin/roles/**").hasRole("SUPER_ADMIN")`) y `"/roles/**"` de la línea 43. `/superadmin/**` (línea 41) cubre la ruta nueva. No se tocan más reglas en esta fase (en particular, la línea 40 `/api/users/**` de #147 no cambia).
5. **`util/AccessModeFilter.java:23-24`**: quitar `|| path.startsWith("/admin/roles")` (la ruta deja de existir); en modo `superadmin` no hay cambios (`/superadmin/roles` ya pasa por `isSuperadminPath`, línea 40).
6. **`models/entity/User.java:93-95`**: `getGrantedAuthorities()` filtra `Role::isEstado`. Comprobar que `CustomUserDetailsService.java:51` sigue detectando al superadministrador.
7. **`models/service/UserService.java:61-66`**: si falta `ROLE_ADMIN`, crearlo con `estado = true`, `sistema = true`, `etiqueta = "Administrador"` (o delegar en el seeder).
8. **`models/service/InvitacionUsuarioService.java:94-101`** (no el controlador, que tras #147 solo delega): sustituir la lista blanca de la línea 97 por `roleService.validarAsignables(dto.getRoles())`, manteniendo `IllegalArgumentException` (el controlador ya la traduce a 400 vía `UserApiErrorAdvice`). Inyectar `IRoleService` por constructor (línea 46). `UserRegistrationRestController.java` **no se toca**.
9. **`controllers/UserController.java`**: las listas `rolesList` (líneas 59-60 `createUserForm`, 85 y 97-98 `/register`, 180 `GET /user/profile` de otro usuario, 214, 225 y 255 `POST /user/updateProfile`, 333 `prepareProfileModel`) pasan a `roleService.asignables()`; la validación de las líneas 94-100 (`/register`) y 239-244 (`updateProfile`) usa `validarAsignables`. No cambian `isAdmin`, `usuarioDeEmpresa` (línea 391) ni el listado `/users` (líneas 109-148, tocado por #147).
10. Actualizar `docs/proyecto/backend.md`.

### dev-frontend (fase 1)
1. **`templates/roles/roles.html`** (se rehace):
   - `layout:decorate="~{admin/admin_layout}"`. Aspecto común con `factura/listarFactura.html` de referencia: cabecera en degradado azul, icono `fa-user-shield`, título "GESTIÓN DE ROLES".
   - Acceso rápido "Nuevo rol" (`fa-plus`) en la barra de escritorio y en el `fab-menu` móvil; abre un **modal** con Nombre visible, Descripción y Activo, y una ayuda en vivo "Código: ROLE_CONTABLE" (solo informativa). Sin enlace a "Usuarios".
   - Tabla `table table-striped table-bordered datatable`, cabecera oscura, columnas Nombre, Código, Descripción, Usuarios, Estado (badge) y Acciones (`class="all"`, nunca `data-dt-control`). Paginación solo de DataTables, a la derecha.
   - **Sin `<form>` dentro de `<tr>`.** Botones `btn btn-outline-* btn-sm` con `title` y `aria-label` (45×45 px en móvil): Editar (modal con un único form; código en solo lectura), Activar/Desactivar (`mostrarConfirmacion`; oculto en roles del sistema), Eliminar (`mostrarConfirmacion`; oculto en roles del sistema y deshabilitado con `title` "Tiene N usuarios").
   - Badge "Sistema" en los roles del sistema. Mensajes con `mostrarMensaje`. CSRF en todos los forms. Inicialización también en carga AJAX (mecanismo de los commits a5a5742 y 4f5792b) sin registrar dos veces los manejadores. Aviso del criterio 14.
2. **`templates/admin/shared/left_side.html`** (fichero también tocado por #157; ver "Plan de hoy"): añadir `/superadmin/roles` (`fa-user-shield`) como línea nueva **justo después de la 255** ("Dar de alta empresa"), en el formato de una línea de las 253-258; y quitar "Roles" del menú de empresa (líneas 214-219) **solo cuando #157 esté fusionado**.
3. **Selectores de rol** (`templates/user/create_user_with_role.html:75-89`, `templates/user/profile.html:92-94`, badge de `templates/user/list_users.html:67-69`): mostrar `role.nombreVisible`, valor `role.id`; quitar la rama que pinta `ROLE_SUPER_ADMIN` (`create_user_with_role.html:83-88`). No tocar el script de `create_user_with_role.html:121-232` (`fetch` de la línea 175) ni la columna Estado y los botones de activación de `list_users.html` (#147). `templates/user/assign_role.html` no tiene controlador: no se toca.
4. Revisión con Playwright a 390 px y 1600 px frente a `superadmin/empresas.html`; actualizar `docs/proyecto/frontend.md`.

## Pruebas de la fase 1 (JUnit 5, H2 en memoria, `src/test/resources/application.properties`)
1. **Nuevo `src/test/java/.../models/service/RoleServiceTest.java`** (Mockito): `generarCodigo` ("Tienda", "Personal de taller", "Joyería", "Diseño" → `ROLE_DISENO`, "Contable", "ROLE_tienda"; "  --  " lanza excepción); `crear` duplicado no llama a `save`; `actualizar` no cambia `nombre` y no desactiva un rol del sistema; `eliminar` rechaza roles del sistema y roles con `countByRoles_Id = 2` (mensaje "2 usuarios", sin `delete`) y borra un rol libre; `validarAsignables` rechaza `ROLE_SUPER_ADMIN`, inactivos e inexistentes.
2. **Nuevo `src/test/java/.../models/entity/UserAuthoritiesTest.java`**: `ROLE_ADMIN` activo + `ROLE_TIENDA` inactivo → solo `ROLE_ADMIN`.
3. **Nuevo `src/test/java/.../models/service/RoleSeederJpaTest.java`** (`@DataJpaTest` + `@MockBean IUploadFileService`, patrón de `TenantIsolationJpaTest`): partiendo de `ROLE_ADMIN` con `estado=false` y un usuario asignado, dos ejecuciones del seeder → cinco roles sin duplicar, `ROLE_ADMIN` activo/sistema/"Administrador" y el usuario conserva el rol; un segundo `ROLE_TIENDA` falla por `UNIQUE`.
4. **Nuevo `src/test/java/.../controllers/RoleControllerTest.java`** (MockMvc *standalone*, patrón de `PresupuestoControllerBindingTest`): alta "Contable" → redirección y *flash* `successMessage`; duplicado → `errorMessage` sin 500; borrar en uso → `errorMessage`; `update` con `nombre=ROLE_HACK` no cambia el código.
5. **Nuevo `src/test/java/.../controllers/RoleSecurityTest.java`**: patrón exacto de `controllers/MensajesConfiguracionSecurityTest.java:34-46` (ya en master: `@WebMvcTest(controllers = RoleController.class)`, `@Import({SecurityConfig.class, TwoFactorVerificationService.class})`, `@MockBean` de `EmpresaRepository`, `UserRepository`, `UserService`, `TwoFactorMessageService`, `IUploadFileService`) más `@MockBean IRoleService` y `@TestPropertySource(properties = "app.access-mode=superadmin")`. `SUPER_ADMIN` → 200; `ADMIN` y `USER` → 403; anónimo → login. Si el *slice* no arranca, se documenta en el PR y se cubre el criterio 2 en `AccessModeFilterTest`. No basarse en `SpringBootDataJpaApplicationTests` (JUnit 4).
6. **Ampliar `src/test/java/.../util/AccessModeFilterTest.java`**: en `superadmin`, `/superadmin/roles` pasa; en `company`, `/superadmin/roles` y `/admin/roles` dan 404.
7. **Ampliar `src/test/java/.../controllers/UserRegistrationRestControllerTest.java`** (ya existe desde #147, `@SpringBootTest` + MockMvc; helper `rol(...)` en la línea 103): `crear-pendiente` con `ROLE_TALLER` activo o con un rol personalizado activo crea el usuario; con `ROLE_SUPER_ADMIN` o un rol inactivo responde 400. Y **nuevo `UserRolesAsignablesTest.java`** (patrón de `UserTenantAccessTest`) para `createUserForm` y `GET /user/profile` (usan `roleService.asignables()`).
8. Opcional (patrón de `FacturaListadoTemplatesTest`): `roles/roles.html` se renderiza con un rol del sistema y uno personalizado y no contiene `confirm(`.

Iterar: `mvn test -Dtest=RoleServiceTest,RoleControllerTest,RoleSecurityTest,RoleSeederJpaTest,UserAuthoritiesTest,AccessModeFilterTest,UserRolesAsignablesTest,UserRegistrationRestControllerTest,CustomUserDetailsServiceModeTest,UserListTemplateTest`.

---

# FASE 2 — Permisos por sección (PR 2, script `V1012`)

Requiere la fase 1 desplegada (códigos `ROLE_X` estables, `sistema`, `estado`).

> **Nota (2026-12-15):** este bloque es el diseño previo a las respuestas de la fase 2. Donde contradiga a la sección final **«Fase 2 — especificación detallada»** (tres casillas en Trabajos, sin filas para Administrador, estadísticas en Clientes, partición 2a/2b, scripts aplicados por Flyway), **manda la sección final**.

## Diseño

### 1. Catálogo de secciones: enum `SeccionApp`
Las secciones van en un **enum** (no en una tabla), porque cada una está atada a rutas del código: añadir una sección exige programar sus rutas igualmente. Cada valor lleva: código, nombre visible, icono, orden, URL de entrada, si admite "Crear / modificar", y sus patrones de URL. Catálogo inicial, en el orden del menú:

| Código | Nombre visible | Rutas de la sección ("Ver") | Rutas que exigen "Crear / modificar" (además de todo PUT/PATCH/DELETE y todo POST no listado como lectura) | POST de solo lectura | URL de entrada |
|---|---|---|---|---|---|
| `PANEL` | Panel (dashboard) | `/admin/dashboard-gestion/**`, `/api/pedido/estadisticas/**` | — (solo "Ver"; la casilla de modificar no existe) | — | `/admin/dashboard-gestion` |
| `CLIENTES` | Clientes | `/`, `/listar`, `/form`, `/form/**`, `/ver/**`, `/eliminar/**`, `/buscar`, `/uploads/**`, `/fotos/**`, `/api/cliente/**` | GET `/form`, `/form/**`, `/eliminar/**` | `/buscar` | `/listar` |
| `TRABAJOS` | Trabajos (pedidos y taller) | `/pedidos/**`, `/workshop/**`, `/api/pedido/**` (salvo estadísticas), `/api/pedidos/**`, `/api/workshop/**`, `/api/comentarios/**` | GET `/pedidos/form/**`, `/pedidos/formEditar/**`, `/pedidos/copiar/**`, `/pedidos/reactivar/**`, `/pedidos/eliminar/**`, `/pedidos/eliminarFoto/**`, `/pedidos/cloudinary-signature/**` | `/pedidos/buscar`, `/pedidos/buscarFoto`, `/pedidos/report`, `/api/pedido/buscar` | `/pedidos/listarPedidos` |
| `PRESUPUESTOS` | Presupuestos | `/presupuestos/**`, `/api/presupuesto/**` | GET `/presupuestos/form`, `/presupuestos/editar/**` | — | `/presupuestos/listar` |
| `FACTURAS` | Facturas y albaranes | `/facturas/**`, `/api/factura/**`, `/albaranes/**`, `/api/albaran/**`, `/balance/**` | GET `/facturas/form/**`, `/facturas/eliminar/**`, `/albaranes/form/**`, `/albaranes/eliminar/**` | `/facturas/buscar`, `/facturas/buscarCon`, `/albaranes/buscar`, `/albaranes/report` | `/facturas/listarFacturasSinContabilizar` |
| `CITAS` | Citas | `/citas/**`, `/api/citas/**` | GET `/citas/form`, `/citas/form/**`, `/citas/eliminar/**` | `/citas/buscar` | `/citas/listar` |
| `INVENTARIO` | Inventario y producción | `/inventario/**`, `/produccion/**`, `/materiales/**`, `/proveedor/**` | GET `/inventario/compras/nueva`, `/produccion/nueva`, `/produccion/*/cerrar`, `/materiales/form/**`, `/materiales/eliminar/**`, `/proveedor/form/**`, `/proveedor/eliminar/**` | `/materiales/buscar`, `/proveedor/buscar` | `/inventario` |
| `CONFIGURACION` | Configuración | `/configuracion/**`, `/api/configuracion/**`, `/metodo/**`, `/gestor/**`, `/empresa/perfil/**`, `/api/checklist-admin/**` | GET `/metodo/form/**`, `/metodo/eliminar/**` | — | `/configuracion` |
| `USUARIOS` | Usuarios | `/users/**`, `/register`, `/api/users/**` | GET `/users/new` | — | `/users` |

Notas:
- La tabla es el punto de partida verificado con los `@RequestMapping` actuales. dev-backend la confirma contra cada controlador; el test de cobertura (pruebas fase 2, punto 5) impide que quede una ruta sin clasificar.
- **Endpoints de apoyo (C18)**, que se evalúan **antes** que las secciones: `GET /api/cliente/**` exige "Ver" en `CLIENTES`, `TRABAJOS`, `PRESUPUESTOS`, `FACTURAS` o `CITAS`; `GET /api/configuracion/**` exige "Ver" en `TRABAJOS`, `PRESUPUESTOS`, `FACTURAS` o `CONFIGURACION`; `POST /pedidos/api/cliente-rapido` exige "Crear / modificar" en `TRABAJOS` (crea un cliente desde el pedido, como hoy).
- **Siempre permitidas** a cualquier usuario de empresa autenticado (no son secciones configurables): `/user/**` (Mi perfil; editar a otros sigue controlado por `isAdmin` en `UserController`), `/soporte/**`, `/notifications/**`, `/suscripcion/**`, `/api/session-ping`, `/api/google/**`, `/api/auth/**`, `/error`, `/verify_2fa`.
- Las agrupaciones (Albaranes y Balance en Facturas; Materiales, Proveedores y Producción en Inventario; Métodos, Gestor y Perfil fiscal en Configuración) siguen los grupos actuales del menú. Partir una sección más adelante es cambiar el enum y añadir filas en `permisos_rol`.

### 2. Datos: entidad `PermisoRol`
- Tabla `permisos_rol`: `id bigserial PK`, `role_id bigint NOT NULL FK roles(id) ON DELETE CASCADE`, `seccion varchar(30) NOT NULL` (nombre del enum, `@Enumerated(STRING)`), `ver boolean NOT NULL DEFAULT false`, `editar boolean NOT NULL DEFAULT false`, `UNIQUE (role_id, seccion)`. Sin `empresa_id` (D3b).
- **Denegar por defecto**: sin fila, o con `ver = false`, no hay acceso.
- **"Crear / modificar" implica "Ver"**: el servicio guarda `ver = true` si `editar = true`. En `PANEL`, `editar` siempre `false`.
- Un valor de `seccion` que ya no exista en el enum se ignora (con log `WARN`), sin romper el login.

### 3. Autoridades derivadas al iniciar sesión
- En `CustomUserDetailsService.loadUserByUsername` (C19), además de los `ROLE_X` activos, se añaden autoridades **`SECCION_<CODIGO>_VER`** y **`SECCION_<CODIGO>_EDITAR`** con la **unión** de los permisos de todos los roles **activos** del usuario.
- **`ROLE_ADMIN` activo recibe siempre todas** las autoridades de todas las secciones, **sin leer la tabla** (salvaguarda: ningún cambio de casillas puede dejar sin acceso a un administrador). En la pantalla, la fila de Administrador se ve marcada y bloqueada.
- `ROLE_SUPER_ADMIN` no recibe autoridades de sección (no entra en la instancia de empresas).
- Las autoridades se calculan **una vez por login** y viven en la sesión: los cambios de casillas y de estado del rol se aplican **en el siguiente inicio de sesión** (D6). No se invalida ninguna sesión.
- Alternativa descartada: un `PermissionEvaluator` o bean `@permisos` que consulte la base de datos en cada petición. Aplicaría los cambios al instante, pero contradice D6 y añade una consulta por petición.

### 4. Reglas en `SecurityConfig`
- Las reglas de las líneas 37 (`/empresa/perfil/**`), 38 (`/admin/dashboard-gestion/**`), 40 (`/api/users/**`, desde #147), 43 (`/users/**`, `/register`), 44 (`/workshop/**`, `/pedidos/**`), 48 (`/api/**` genérico, que pasa detrás de las secciones) y 51-53 (`/inventario`, `/produccion`, `/citas`) se **sustituyen** por reglas generadas recorriendo `SeccionApp.values()`. Orden obligatorio (gana la primera que coincide):
  1. Públicas y estáticos (sin cambios); `/superadmin/**` → `SUPER_ADMIN` (sin cambios).
  2. Siempre permitidas (lista anterior) → `isAuthenticated() and !hasRole('SUPER_ADMIN')`.
  3. Endpoints de apoyo → `hasAnyAuthority(...)` según la lista anterior.
  4. Por cada sección: POST de solo lectura → `SECCION_X_VER`; GET de escritura → `SECCION_X_EDITAR`; POST/PUT/PATCH/DELETE sobre sus rutas → `SECCION_X_EDITAR`; resto de sus rutas → `SECCION_X_VER`.
  5. `anyRequest()` → se mantiene `isAuthenticated() and !hasRole('SUPER_ADMIN')`; el test de cobertura garantiza que no queda ninguna ruta de negocio cayendo aquí.
- Las reglas usan solo `hasAuthority`/`hasAnyAuthority`: no hay atajos `hasRole('ADMIN')` (el administrador ya tiene todas las autoridades por el punto 3).
- **Página de entrada (C16)**: el `successHandler` (`SecurityConfig.java:103-115`) redirige a la URL de entrada de la **primera sección con "Ver"** en este orden: Clientes, Trabajos, Presupuestos, Facturas, Citas, Inventario, Panel, Configuración, Usuarios; si no tiene ninguna, a `/user/profile`. Así el administrador y la Tienda siguen entrando en `/listar` y el Taller entra en `/pedidos/listarPedidos`. El logo del menú (`left_side.html:32`) apunta a la misma URL (atributo de modelo o helper).
- Una petición denegada da **403** con la página de error actual; si es AJAX/API, 403 sin redirección.

### 5. Seguridad de métodos (C15)
Se **eliminan** las anotaciones `@Secured`/`@PreAuthorize` inertes de `OrdenProduccionController.java:29`, `CitaController.java:24`, `InventarioController.java:35`, `AdminDashboardController.java:29`, `RestCitaController.java:19`, `GestorController.java:24` y `ChecklistAdminController.java:19`. La fuente de verdad es la regla de URL por sección. No se activa `@EnableGlobalMethodSecurity` en este encargo.

### 6. Menú `left_side.html`
- Cada enlace de negocio pasa de `hasRole(...)` a `hasAuthority('SECCION_X_VER')`; los de alta ("Crear cliente", "Crear pedido", "Registrar Compra", "Nueva Orden", "Crear usuarios") a `hasAuthority('SECCION_X_EDITAR')`.
- Cada grupo desplegable se muestra con `hasAnyAuthority(...)` de sus hijos, para no dejar grupos vacíos (p. ej. el grupo "Pedidos" contiene Trabajos, Facturas y Presupuestos).
- "Mi perfil" y "Soporte" siguen visibles para todos los usuarios de empresa. El menú de superadministrador no cambia (salvo la fase 1).
- Fuera de alcance: botones dentro de cada pantalla. Solo se ocultan con `SECCION_X_EDITAR` los botones "Nuevo"/"Editar"/"Eliminar" de los **cinco listados principales** (`listar.html`, `pedido/pedidolistar.html`, `presupuesto` listado, `factura/listarFactura.html`, `cita` listado); el resto queda protegido por el servidor (403). Las condiciones `hasRole('ADMIN')` de C20 no se tocan (#121).

### 7. Pantalla de permisos (superadministrador)
- Desde cada fila de `/superadmin/roles`, botón "Permisos" (`fa-key`) → `GET /superadmin/roles/{id}/permisos`: tabla con una fila por sección (orden del enum) y dos casillas, "Ver" y "Crear / modificar". `POST /superadmin/roles/{id}/permisos` guarda todas las filas de una vez.
- En el navegador: marcar "Crear / modificar" marca "Ver"; desmarcar "Ver" desmarca "Crear / modificar". El servidor aplica la misma regla.
- **Administrador**: casillas marcadas y deshabilitadas, con el texto "El Administrador tiene siempre todos los permisos". Un POST sobre `ROLE_ADMIN` o `ROLE_SUPER_ADMIN` se rechaza.
- Aviso fijo: "Los cambios se aplican a todos los talleres cuando cada usuario vuelva a iniciar sesión".
- La columna "Usuarios" de la página de roles añade un resumen de secciones con "Ver" (p. ej. "Trabajos, Clientes, +3").
- Al crear un rol personalizado, el mensaje de éxito enlaza a su pantalla de permisos ("Rol creado. Ahora marca sus permisos").

### 8. Datos iniciales (`V1012` y seeder)
| Rol | Ver + Crear / modificar | Solo Ver |
|---|---|---|
| Administrador | Todas (filas informativas; el login no las lee) | Panel |
| Tienda | Trabajos, Clientes, Presupuestos, Facturas, Citas | — |
| Taller | Trabajos | — |
| Usuario (antiguo) | Clientes, Trabajos, Presupuestos, Facturas (lo que hoy ve en el menú y le deja la seguridad) | Panel |
| Roles personalizados existentes | Ninguna (el superadministrador las marca) | — |

"Usuario (antiguo)" conserva exactamente su acceso actual (D5): hoy no entra en Citas (`SecurityConfig.java:53`), Inventario ni Administración. Pendiente de confirmar en la pregunta 1 el Panel de Tienda y Taller, y en la pregunta 2 el "Crear / modificar".

## Alcance de la fase 2
**Entra**: enum `SeccionApp`, tabla y entidad `PermisoRol`, autoridades derivadas en el login, reglas de `SecurityConfig` por sección, página de entrada según permisos, limpieza de `@Secured`, menú por autoridades, botones de los cinco listados principales, pantalla de permisos del superadministrador, `V1012` y seeder, tests.

**No entra**: filtro "solo mis pedidos asignados" del joyero y migración de `ROLE_USER` (**#121**); permisos más finos que Ver / Crear-modificar (p. ej. "solo cambiar estado"); permisos por taller; aplicar cambios sin volver a iniciar sesión; ocultar botones fuera de los cinco listados principales.

## Criterios de aceptación de la fase 2
1. Existe `permisos_rol` con `UNIQUE (role_id, seccion)` y FK a `roles` con borrado en cascada; tras `V1012` y el seeder están los permisos iniciales de la tabla del punto 8, sin duplicados, y ejecutar ambos otra vez no cambia nada ni pisa casillas modificadas por el superadministrador (el seeder solo siembra un rol del sistema que **no tenga ninguna fila**).
2. `GET /superadmin/roles/{id}/permisos` muestra una fila por sección con "Ver" y "Crear / modificar"; guardar persiste las casillas. Con "Crear / modificar" sin "Ver", se guarda con "Ver". En `PANEL` no hay casilla de modificar.
3. La fila de Administrador aparece bloqueada; un `POST` de permisos sobre `ROLE_ADMIN` o `ROLE_SUPER_ADMIN` se rechaza con mensaje y sin 500. `/superadmin/roles/**` sigue siendo solo `SUPER_ADMIN` y da 404 en la instancia `company`.
4. Al iniciar sesión, un usuario recibe `SECCION_X_VER`/`SECCION_X_EDITAR` según la **unión** de los permisos de sus roles **activos**; un rol inactivo no aporta ninguna. Un usuario con `ROLE_ADMIN` activo recibe todas, aunque la tabla esté vacía.
5. Los cambios de casillas o de estado del rol **no afectan a sesiones abiertas** y se aplican en el siguiente login (D6).
6. Un usuario sin `SECCION_X_VER` recibe **403** en cualquier ruta de la sección X (incluidas sus API) y no ve sus enlaces en el menú. Con "Ver" pero sin "Crear / modificar": entra en los listados y fichas, puede usar los POST de solo lectura (`/buscar`, `/report`…), recibe 403 en los GET de escritura (`/form/**`, `/eliminar/**`, `/copiar/**`…) y en todo POST/PUT/PATCH/DELETE de la sección, y no ve los enlaces de alta del menú.
7. Con los permisos iniciales: **Tienda** entra en Clientes, Trabajos, Presupuestos, Facturas y Citas (y puede crear y modificar en ellas), y recibe 403 en `/inventario`, `/configuracion`, `/users` y `/admin/dashboard-gestion`; **Taller** entra en `/pedidos/listarPedidos` y `/workshop/**` y recibe 403 en `/listar`, `/facturas/**` y `/citas/**`; **Usuario (antiguo)** conserva el acceso que tenía; **Administrador** entra en todo.
8. Los endpoints de apoyo funcionan para quien rellena un formulario: un Taller con "Ver" en Trabajos obtiene 200 en `GET /api/cliente/listar` y `GET /api/configuracion/estados`, y 403 en `POST /api/configuracion/estados`.
9. Tras el login, cada usuario llega a la URL de entrada de su primera sección con "Ver" (Administrador y Tienda: `/listar`; Taller: `/pedidos/listarPedidos`); sin ninguna sección, a `/user/profile`. Nunca a una página que le dé 403.
10. Un rol personalizado "Contable" con "Ver" en Facturas y Panel: su usuario ve solo esos dos enlaces (más Mi perfil y Soporte), entra en `/facturas/listarFacturasSinContabilizar` y recibe 403 en `/facturas/form/1`.
11. En `SecurityConfig` no queda ninguna regla `hasRole` para rutas de negocio de empresa, y en el código no quedan `@Secured`/`@PreAuthorize` en controladores.
12. Ninguna ruta de controlador de la instancia de empresas queda sin clasificar (sección, apoyo o siempre permitida): lo comprueba un test.
13. Los botones Nuevo/Editar/Eliminar de los cinco listados principales se ocultan sin `SECCION_X_EDITAR`.
14. Las reglas de "solo mis pedidos" (#121) y las condiciones `hasRole('ADMIN')` de C20 siguen igual.
15. Tests de la sección "Pruebas de la fase 2" y CI en verde.

## Reparto de la fase 2

### dev-bd (fase 2)
1. **Nuevo `models/entity/PermisoRol.java`**: `id`, `@ManyToOne(fetch = LAZY) Role role`, `@Enumerated(STRING) @Column(length = 30) SeccionApp seccion`, `ver`, `editar`; `@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"role_id", "seccion"}))`. `@Getter @Setter`, `equals/hashCode` por `id`. Sin `@Filter` (configuración global).
2. **Nuevo `models/dao/PermisoRolRepository.java`**: `List<PermisoRol> findByRole_IdIn(Collection<Long> roleIds)` (login), `List<PermisoRol> findByRole_Id(Long roleId)` (pantalla), `boolean existsByRole_Id(Long)` (seeder), `void deleteByRole_Id(Long)` (borrado de rol en H2, donde `ddl-auto` no crea el `ON DELETE CASCADE`).
3. **Nuevo `src/main/resources/db/migration/V1012__permisos_rol.sql`** (PostgreSQL, idempotente, se aplica a mano **antes** de desplegar la fase 2): `CREATE TABLE IF NOT EXISTS permisos_rol (...)` con FK `ON DELETE CASCADE` y `UNIQUE`; `INSERT ... SELECT ... ON CONFLICT (role_id, seccion) DO NOTHING` con los permisos iniciales del punto 8, buscando los roles por `nombre`. No tocar `roles` ni `user_roles`. Consulta de comprobación final (recuento de filas por rol).
4. Actualizar `docs/proyecto/bd.md`: tabla `permisos_rol`, `V1012` y siguiente número libre.

### dev-backend (fase 2)
1. **Nuevo enum `security/SeccionApp.java`** (o en `models/`; decidir según la convención del paquete) con los datos de la tabla del punto 1, incluidas las listas de rutas, y métodos `authorityVer()`/`authorityEditar()` (`"SECCION_" + name() + "_VER"`).
2. **Nuevo `models/service/PermisoRolService.java`**: `Map<SeccionApp, PermisoRol> permisosDe(Long roleId)` (rellena las secciones sin fila como `false/false`), `void guardar(Long roleId, Map<SeccionApp, {ver, editar}>)` (rechaza `ROLE_ADMIN`/`ROLE_SUPER_ADMIN`; aplica "editar implica ver"; `PANEL` sin editar), `Set<GrantedAuthority> autoridadesDe(Collection<Role> rolesActivos)` (unión; `ROLE_ADMIN` = todas), `String urlEntrada(Collection<? extends GrantedAuthority>)`.
3. **`models/service/CustomUserDetailsService.java:65`**: autoridades = roles activos (fase 1) + `permisoRolService.autoridadesDe(...)`.
4. **`SecurityConfig.java`**: reglas del punto 4 generadas desde el enum; `successHandler` (líneas 103-115) con `urlEntrada(...)` para usuarios de empresa; el superadministrador sigue yendo a `/superadmin/dashboard`.
5. **Controladores**: eliminar las anotaciones del punto 5. `RoleController` (o un `PermisoRolController` nuevo bajo `/superadmin/roles/{id}/permisos`) con `GET` y `POST`, DTO `models/dto/PermisosRolForm.java` (lista de `{seccion, ver, editar}`), *flash attributes* y sin enlazar entidades. `RoleService.eliminar` borra antes los permisos del rol (`deleteByRole_Id`).
6. **`RoleSeeder`**: sembrar los permisos iniciales de los roles del sistema que no tengan ninguna fila.
7. Atributo de modelo global (`@ControllerAdvice`) `urlInicio` para el logo del menú.
8. Actualizar `docs/proyecto/backend.md` y `docs/proyecto/arquitectura.md` (modelo de seguridad por secciones).

### dev-frontend (fase 2)
1. **Nueva `templates/roles/permisos.html`** (aspecto común, `layout:decorate="~{admin/admin_layout}"`, icono `fa-key`, título "PERMISOS DE <ROL>"): tabla Sección / Ver / Crear-modificar con interruptores accesibles (`label` asociado, 45×45 px de zona táctil en móvil), fila de Administrador bloqueada, avisos del punto 7, botones Guardar y Volver. Inicialización también en carga AJAX.
2. **`templates/roles/roles.html`**: botón "Permisos" (`btn-outline-secondary`, `fa-key`, `title`/`aria-label`) en cada fila salvo superadministrador; resumen de secciones; quitar el aviso del criterio 14 de la fase 1.
3. **`templates/admin/shared/left_side.html`**: condiciones del punto 6, logo con `urlInicio`.
4. **Listados principales** (`templates/listar.html`, `templates/pedido/pedidolistar.html`, listado de presupuestos, `templates/factura/listarFactura.html`, listado de citas): `sec:authorize="hasAuthority('SECCION_X_EDITAR')"` en Nuevo/Editar/Eliminar (escritorio, `fab-menu` y filas). No tocar las condiciones de C20.
5. Revisión con Playwright a 390 px y 1600 px con un usuario de cada rol inicial (menú y pantalla de permisos); actualizar `docs/proyecto/frontend.md`.

## Pruebas de la fase 2 (JUnit 5, H2 en memoria, perfil de test)
1. **Nuevo `src/test/java/.../models/service/PermisoRolServiceTest.java`** (Mockito): unión de dos roles (Ver en A + Editar en B); rol inactivo no aporta; `ROLE_ADMIN` con tabla vacía recibe todas; "editar implica ver"; `PANEL` nunca `_EDITAR`; `guardar` sobre `ROLE_ADMIN` lanza excepción; sección desconocida ignorada; `urlEntrada` para Administrador, Tienda, Taller, "Contable" (Facturas) y un rol sin secciones (`/user/profile`).
2. **Nuevo `src/test/java/.../models/service/PermisoRolSeederJpaTest.java`** (`@DataJpaTest`): el seeder crea los permisos iniciales del punto 8; una segunda ejecución no duplica; si el superadministrador ha cambiado una casilla de Tienda, el seeder no la pisa; `UNIQUE (role_id, seccion)` rechaza un duplicado; borrar un rol personalizado sin usuarios borra sus permisos.
3. **Nuevo `src/test/java/.../models/service/CustomUserDetailsServicePermisosTest.java`**: un usuario Tienda recibe `ROLE_TIENDA` y las `SECCION_*` esperadas; con `ROLE_TIENDA` desactivado no recibe ninguna `SECCION_*`.
4. **Nuevo `src/test/java/.../SeccionSecurityTest.java`**: `@WebMvcTest` con `@Import(SecurityConfig.class)` y `app.access-mode=company`, controladores mínimos o `@MockBean` de servicios, usuarios con `@WithMockUser(authorities = {...})`. Casos: sin `SECCION_FACTURAS_VER` → 403 en `GET /facturas/listarFacturasSinContabilizar`; con `_VER` → 200 en el listado, 200 en `POST /facturas/buscar`, 403 en `GET /facturas/form/1`, `GET /facturas/eliminar/1` y `POST /facturas/form`; con `_EDITAR` → pasa; Taller (`SECCION_TRABAJOS_*`) → 403 en `/listar` y 200 en `GET /api/cliente/listar` y `GET /api/configuracion/estados`, 403 en `POST /api/configuracion/estados`; `/user/profile` y `/soporte` → 200 sin secciones. Si el *slice* no arranca por la configuración MVC, alternativa: test unitario de las reglas con `MockHttpServletRequest` contra el `FilterSecurityInterceptor`/`SecurityFilterChain` construido, documentado en el PR.
5. **Nuevo `src/test/java/.../SeccionCoberturaTest.java`**: recorre las rutas de `RequestMappingHandlerMapping` (o, si el contexto completo no arranca en CI, las anotaciones `@RequestMapping` de `controllers/` por reflexión) y comprueba que cada ruta de empresa casa con una sección, un endpoint de apoyo, la lista de siempre permitidas o `/superadmin/**` (criterio 12).
6. **Nuevo `src/test/java/.../controllers/PermisoRolControllerTest.java`** (MockMvc *standalone*): guardar casillas → *flash* `successMessage`; POST sobre `ROLE_ADMIN` → `errorMessage`, sin 500; el DTO con `editar=true, ver=false` llega al servicio y se guarda con `ver=true`.
7. **Ampliar `src/test/java/.../controllers/RoleSecurityTest.java`**: `/superadmin/roles/1/permisos` → 200 con `SUPER_ADMIN`, 403 con `ADMIN`.
8. Test de plantilla (patrón de `FacturaListadoTemplatesTest`): `left_side.html` con autoridades de Taller no contiene los enlaces `/listar`, `/facturas/` ni "Crear cliente"; con solo `_VER` en Clientes no contiene "Crear cliente".

Iterar: `mvn test -Dtest=PermisoRolServiceTest,PermisoRolSeederJpaTest,CustomUserDetailsServicePermisosTest,SeccionSecurityTest,SeccionCoberturaTest,PermisoRolControllerTest,RoleSecurityTest`. Completo: `mvn -B -ntp test`.

---

## Riesgos y dudas
- **No dejar sin acceso a los administradores** (el más importante):
  - Fase 1: aplicar `V1011` (o arrancar con el seeder) **antes** de desplegar el criterio 10, porque es probable que `ROLE_ADMIN` tenga `estado=false` (C10). Orden: diagnóstico → `V1011` → despliegue → comprobar login de un administrador.
  - Fase 2: `ROLE_ADMIN` recibe todas las autoridades **por código**, sin leer `permisos_rol`; su fila no se puede editar; `ROLE_ADMIN` no se puede desactivar (D7). Aunque la tabla esté vacía o mal configurada, el administrador entra en todo y puede trabajar.
  - Fase 2: si se despliega sin `V1012` ni seeder, Tienda, Taller y **Usuario (antiguo)** se quedarían sin secciones. El seeder corre al arrancar (y `ddl-auto=update` crea la tabla), pero el PR debe indicar aplicar `V1012` antes y comprobar con un usuario `ROLE_USER` que conserva su acceso.
- **Caché de permisos hasta el siguiente login (D6)**: quitar un permiso no echa a quien ya está dentro; si es urgente, el administrador puede desactivar al usuario o pedirle que cierre sesión. La pantalla de permisos lo avisa. Es la decisión de Juanma; aplicarlo al instante requeriría una consulta por petición o invalidar sesiones (fuera de alcance).
- **Entre la fase 1 y la fase 2**: Tienda, Taller y los roles personalizados se comportan como un usuario sin rol de administrador **excepto** que reciben 403 en el Panel (`SecurityConfig.java:38` solo admite `ADMIN` y `USER`) y en Citas. Recomendación: **no asignar Tienda, Taller ni roles personalizados a usuarios reales hasta desplegar la fase 2** (la migración de `ROLE_USER` ya está en #121, que debe ir después de la fase 2).
- **Taller ve todos los pedidos del taller** hasta que se haga #121: la fase 2 le da la sección Trabajos, pero el filtro "solo mis pedidos asignados" sigue en #121. Orden recomendado: fase 1 → fase 2 → #121.
- **Rutas sin prefijo de Clientes (C16) y GET que modifican (C17)**: el reparto Ver / Crear-modificar depende de listas de rutas; una ruta nueva mal clasificada podría quedar abierta. Lo mitiga el test de cobertura (criterio 12), que obliga a clasificar toda ruta nueva. Conviene, en un encargo aparte, pasar los borrados por GET a POST.
- **Endpoints compartidos (C18)**: si algún formulario usa otro endpoint de otra sección que no esté en la lista de apoyo, ese formulario fallará con 403 para roles sin esa sección. La revisión con Playwright por rol (dev-frontend fase 2, punto 5) debe recorrer el alta de pedido, presupuesto, factura y cita con Tienda y Taller.
- **Datos de producción**: si hay nombres de rol duplicados por `upper(nombre)` o sin prefijo (`ADMIN` y `ROLE_ADMIN`), `V1011` se para y hay que fusionarlos a mano; puede requerir que Juanma ejecute el SQL.
- **Compilación en la nube**: las sesiones en la nube no compilan (T-009); la referencia es el CI de GitHub Actions.
- **Bloqueos**: la fase 1 **no tiene bloqueos**. La fase 2 puede empezar con las propuestas de las preguntas siguientes; solo cambiarían filas de datos iniciales (`V1012`/seeder) o, en la pregunta 3, las comprobaciones de `UserController`.

## Preguntas para Juanma — respondidas (2026-12-09)
1. **Panel**: es una sección más, solo con "Ver". Tienda y Taller empiezan sin él; Tienda entra en Clientes y Taller en Trabajos. ✅
2. **Permisos iniciales**: Tienda tiene "Ver" y "Crear / modificar" en Trabajos, Clientes, Presupuestos, Facturas y Citas. **Trabajos tiene tres casillas: Ver, Crear y Modificar.** Taller tiene Ver y Modificar en Trabajos, sin Crear. Hay que ajustar `SeccionApp` (Trabajos con permiso `CREAR` aparte), los datos iniciales de V1012 y las reglas de `SecurityConfig` (alta de pedidos → `SECCION_TRABAJOS_CREAR`). ✅
3. **Usuarios**: se puede dar a otros roles, pero solo un Administrador puede dar o quitar el rol Administrador y modificar a otro administrador. ✅

---

# Plan de hoy (fase 1) — 2026-12-11

Rama `claude/p134-roles-f1` (worktree `/home/user/wt/p134`), desde `origin/master` `cf84dc4` (incluye #147 y el refuerzo del 2FA). Las líneas citadas en la fase 1 están revisadas contra ese commit. Prefijos: `java/` = `src/main/java/com/bolsadeideas/springboot/app/`, `res/` = `src/main/resources/`, `test/` = `src/test/java/com/bolsadeideas/springboot/app/`.

## Script SQL
**`V1011__roles_catalogo.sql` confirmado**: no existe en master ni en ninguna rama local o remota (comprobado con `git ls-tree` en todas). `V1012` queda reservado para la fase 2. Números en curso en otras ramas, que no se usan aquí: `V1008` (#153), `V1017` (P-145 1b), `V1019` (#157), `V1020` (ya en master).

## Ficheros de los PR abiertos (comprobado con `git diff --name-only origin/master...origin/<rama>`)
| PR / rama | Coincide con la fase 1 | Decisión |
|---|---|---|
| #157 `claude/p120-auditoria` | **`res/templates/admin/shared/left_side.html`** (añade "Auditoría" tras la línea 213 y tras la 258). No toca `AccessModeFilter.java` (solo añade `AccessModeFilterAuditoriaTest.java`), ni `SecurityConfig.java`, ni `login.html` de nuestro lado. También toca `test/config/TestConfig.java`. | Ver "Menú" abajo. No tocar `TestConfig.java`, `login.html` ni `AccessModeFilterAuditoriaTest.java`. |
| #153 `claude/p126-sms-fase2` | Ninguno (`PedidoController`, `Cliente`, `Pedido`, `configuracion.html`, `form.html`, `ver.html`…). | Sin acción. |
| #154 `claude/p130-informe-inventario` | Ninguno (`InventarioController`, `MaterialController`, `TenantIsolationJpaTest`…). | Solo se usa `TenantIsolationJpaTest` como **patrón**; no se modifica. |
| #151 `claude/p139-detalle-factura` | Ninguno (`FacturaController`, `admin_layout.html`…). | `roles.html` decora `admin/admin_layout` sin modificarlo. |
| #150 `claude/p136-listado-presupuestos` | Ninguno (`presupuesto/*`, `listado-plegable.*`). | Sin acción. |
| `claude/p145-correo-1b` (en curso, aún sin commits: está en `cf84dc4`) | Según `P-145-correo.md`, paso 1b: `CorreoService`, `EmailService`, `CorreoEnvio` + repositorio, `TwoFactorMessageService`, `AltaEmpresaService`, `GestorService`, `CitaController`, `V1017`, `bd.md`. Posible roce: **`InvitacionUsuarioService.java`** si 1b cambia el alta, y **`docs/proyecto/bd.md`** / `backend.md`. | La fase 1 solo cambia `InvitacionUsuarioService.java:94-101` (bloque de roles) y la inyección del constructor (línea 46). Avisar a dev-backend de P-145 1b de que no toque ese bloque. En `bd.md` y `backend.md`, añadir entradas nuevas sin reescribir las existentes. `AltaEmpresaService.java` **no se toca** en la fase 1 (solo se cita en C6). |

## Menú (`left_side.html`) — comprobado con `git merge-tree` contra `origin/claude/p120-auditoria`
- **Añadir** `<li class="nav-item"><a class="nav-link" th:href="@{/superadmin/roles}"><i class="fas fa-user-shield nav-icon"></i><p>Roles</p></a></li>` como línea nueva **justo después de la 255** ("Dar de alta empresa"): **sin conflicto** con #157.
- **No añadirlo después de la 258** ("Sistema e IP"): **conflicto** (#157 añade ahí "Auditoría").
- **Quitar el enlace de empresa (líneas 214-219)**: **conflicto** con #157 en cualquier variante probada (borrar 214-219, borrar 215-220 o solo cambiar el `th:href` de la 215), porque #157 inserta justo antes. Se **deja para después de fusionar #157**: si #157 se fusiona antes de abrir el PR de P-134, se hace en este PR tras `git rebase origin/master`; si no, va en un commit pequeño posterior. No hay regresión entretanto: ese enlace ya da 404 hoy en la instancia de empresas (C1). El criterio 2 queda cumplido en lo de seguridad (404/403) y el test de plantilla que lo comprueba se añade con ese commit.

## Reparto
Orden: **dev-bd** primero (la entidad `Role` es la base de todo); en cuanto esté `Role.java` con `getNombreVisible()`, **dev-backend-seguridad** y **dev-frontend** en paralelo.

### dev-bd
- `java/models/entity/Role.java` (dev-bd 1, con `estado = true` por defecto en Java).
- `java/models/dao/RoleRepository.java` (dev-bd 2).
- `java/models/dao/UserRepository.java`: solo añadir `countByRoles_Id` (dev-bd 3).
- **Nuevo** `res/db/migration/V1011__roles_catalogo.sql` (dev-bd 4).
- **Nuevo** `java/models/service/RoleSeeder.java` (dev-backend 2: lo hace dev-bd porque replica `V1011`).
- **Nuevo** `test/models/service/RoleSeederJpaTest.java` (pruebas 3).
- `docs/proyecto/bd.md` (dev-bd 5).

### dev-backend-seguridad
- **Nuevos** `java/models/service/IRoleService.java`, `java/models/service/RoleService.java`, `java/models/service/RoleValidacionException.java` (o en el paquete de excepciones si existe), `java/models/dto/RoleForm.java`.
- `java/controllers/RoleController.java` (se rehace en `/superadmin/roles`).
- `java/SecurityConfig.java`: solo líneas 42 y 43.
- `java/util/AccessModeFilter.java`: solo línea 24.
- `java/models/entity/User.java:93-95` (`getGrantedAuthorities` filtra roles activos).
- `java/models/service/UserService.java:61-66`.
- `java/models/service/InvitacionUsuarioService.java:46` y `:94-101`.
- `java/controllers/UserController.java`: líneas de dev-backend 9.
- Tests: **nuevos** `test/models/service/RoleServiceTest.java`, `test/models/entity/UserAuthoritiesTest.java`, `test/controllers/RoleControllerTest.java`, `test/controllers/RoleSecurityTest.java`, `test/controllers/UserRolesAsignablesTest.java`; **ampliar** `test/util/AccessModeFilterTest.java` y `test/controllers/UserRegistrationRestControllerTest.java`. Comprobar que siguen en verde `CustomUserDetailsServiceModeTest`, `AltaEmpresaServiceTest` y `UserListTemplateTest`.
- `docs/proyecto/backend.md`.

### dev-frontend
- `res/templates/roles/roles.html` (se rehace, dev-frontend 1).
- `res/templates/admin/shared/left_side.html`: **solo** la línea nueva tras la 255 (ver "Menú").
- `res/templates/user/create_user_with_role.html:75-89`, `res/templates/user/profile.html:92-94`, `res/templates/user/list_users.html:67-69`.
- Opcional: **nuevo** `test/controllers/RolesTemplatesTest.java` (pruebas 8).
- `docs/proyecto/frontend.md`.

## No tocar en la fase 1
`SuperAdminController.java`, `AltaEmpresaService.java`, `CustomUserDetailsService.java` (solo se comprueba la línea 51), `UserRegistrationRestController.java`, `UserApiErrorAdvice.java`, `TestConfig.java`, `login.html`, `admin_layout.html`, `assign_role.html`, las líneas 214-219 de `left_side.html` (hasta fusionar #157) y cualquier fichero de los PR de la tabla anterior.

## Para el PR
Indicar a Juanma el orden en producción: consultas de diagnóstico de `V1011` → `V1011` → despliegue → comprobar el login de un administrador. Recordar que no se deben asignar Tienda, Taller ni roles personalizados a usuarios reales hasta la fase 2. Sin bloqueos para empezar hoy.

---

# Fase 2 — especificación detallada (2026-12-15)

Revisada contra `origin/master` `ceeaccc` (fase 1 fusionada en el PR #160, más #157 auditoría, P-145 1b correo, P-118 F1 tienda online, P-166 Flyway y P-180 `/error`/`/version`). Prefijos: `java/` = `src/main/java/com/bolsadeideas/springboot/app/`, `res/` = `src/main/resources/`, `test/` = `src/test/java/com/bolsadeideas/springboot/app/`. Rama del análisis: `daily/2026-12-15-P134`.

## F2.0 Qué cambia respecto al diseño previo
| Tema | Antes | Ahora (manda) |
|---|---|---|
| Casillas | Ver y "Crear / modificar" en todas | Ver y "Crear / modificar" en todas **salvo Trabajos (Ver, Crear, Modificar)** y Panel (solo Ver). Respuesta 2 de Juanma. |
| Columnas | `ver`, `editar` | `ver`, `crear`, `modificar` (en las secciones de casilla única se guardan iguales). |
| Autoridades | `SECCION_X_VER`, `SECCION_X_EDITAR` | `SECCION_X_VER`, `SECCION_X_CREAR`, `SECCION_X_MODIFICAR`. |
| Administrador | Filas informativas en `permisos_rol` | **Sin filas**: el login le da todo por código y además cada regla admite `hasRole('ADMIN')`. |
| Estadísticas `/api/pedido/estadisticas/**` | Panel | **Clientes** (las usa la ficha del cliente, `templates/ver.html:335-415`, con `clienteId`). |
| `/api/configuracion/**` GET | Endpoint de apoyo | Solo **Configuración** (ningún formulario de pedido, presupuesto o factura lo llama; solo `configuracion/configuracion.html`). |
| Scripts | "Se aplica a mano" | **Los aplica Flyway en la fase release de Heroku** (P-166, `docs/proyecto/bd.md` «Migraciones automáticas»). `V1012` se ejecuta **antes** de que arranque Hibernate: debe crear la tabla. |
| Nuevas rutas desde el diseño previo | — | `/auditoria`, `/correo/envios`, `/api/correo/**`, `/tienda-online/**`, `/api/configuracion/mensajes/**`, `/facturas/contabilizar|enviar-gestor|reenviar-gestor`, `/presupuestos/{id}/estado|duplicar|eliminar`: clasificadas abajo. |

## F2.1 Migración: `V1012` está libre
`res/db/migration/` en master: `V1008`, `V1009`, `V1011`, `V1013`, `V1016`, `V1017`, `V1019`, `V1020` (y anteriores). **`V1012` no existe en master ni en ninguna rama remota** (comprobado con `git ls-tree` en todas) y `docs/proyecto/bd.md:105` la tiene reservada para P-134. Se usa **`V1012__permisos_rol.sql`**. Siguiente libre general sigue siendo `V1021`.

## F2.2 Partición en dos PR
La fase 2 completa toca seguridad, BD, login, ~10 controladores, menú, 6 plantillas y una pantalla nueva: demasiado para un PR revisable. Se parte en:
- **2a — BD + backend de seguridad (hoy).** Tabla y datos iniciales, autoridades en el login, reglas de `SecurityConfig` por sección, página de entrada, alta/edición de pedidos según Crear/Modificar, limpieza de `@Secured`. **Sin cambios visibles** para Administrador ni Usuario (antiguo).
- **2b — Menú + pantalla de casillas.** `left_side.html` por autoridades, pantalla de permisos en `/superadmin/roles`, botones de los listados, pestañas de la ficha del cliente, reglas de Usuarios para no administradores.

Entre 2a y 2b los permisos solo se cambian con SQL/seeder, y se mantiene la recomendación de **no asignar Tienda, Taller ni roles personalizados a usuarios reales** (verían enlaces del menú que les dan 403).

## F2.3 Modelo de datos (2a)
**Enum `java/models/entity/SeccionApp.java`** (se persiste por nombre). Atributos: `nombreVisible`, `icono` (Font Awesome), `urlEntrada`, `casillas` (enum interno `Casillas { SOLO_VER, VER_Y_EDITAR, VER_CREAR_MODIFICAR }`). Métodos `authorityVer()`, `authorityCrear()`, `authorityModificar()` → `"SECCION_" + name() + "_VER"` etc. Orden de declaración = orden del menú y de la pantalla.

| Código | Nombre visible | Casillas | URL de entrada | Icono |
|---|---|---|---|---|
| `PANEL` | Panel | `SOLO_VER` | `/admin/dashboard-gestion` | `fa-tachometer-alt` |
| `CLIENTES` | Clientes | `VER_Y_EDITAR` | `/listar` | `fa-users` |
| `TRABAJOS` | Trabajos | `VER_CREAR_MODIFICAR` | `/pedidos/listarPedidos` | `fa-gem` |
| `PRESUPUESTOS` | Presupuestos | `VER_Y_EDITAR` | `/presupuestos/listar` | `fa-file-signature` |
| `FACTURAS` | Facturas y albaranes | `VER_Y_EDITAR` | `/facturas/listarFacturasSinContabilizar` | `fa-file-invoice` |
| `CITAS` | Citas | `VER_Y_EDITAR` | `/citas/listar` | `fa-calendar-alt` |
| `INVENTARIO` | Inventario y producción | `VER_Y_EDITAR` | `/inventario` | `fa-boxes` |
| `CONFIGURACION` | Configuración | `VER_Y_EDITAR` | `/configuracion` | `fa-cogs` |
| `USUARIOS` | Usuarios | `VER_Y_EDITAR` | `/users` | `fa-user-friends` |

**Tabla `permisos_rol`** (entidad `java/models/entity/PermisoRol.java`, sin `empresa_id` ni `@Filter`: configuración global, D3b):

| Columna | Tipo | Notas |
|---|---|---|
| `id` | bigserial PK | `@GeneratedValue(IDENTITY)` |
| `role_id` | bigint NOT NULL, FK `fk_permisos_rol_role` → `roles(id)` **ON DELETE CASCADE** | `@ManyToOne(fetch = LAZY)` |
| `seccion` | varchar(30) NOT NULL | `@Enumerated(STRING)` |
| `ver`, `crear`, `modificar` | boolean NOT NULL DEFAULT false | |
| | `UNIQUE (role_id, seccion)` = `uk_permisos_rol_role_seccion` | también en `@Table(uniqueConstraints)` |

Reglas de normalización (en el servicio, nunca en la plantilla): `crear || modificar` ⇒ `ver = true`; en `VER_Y_EDITAR`, `crear = modificar = (crear || modificar)`; en `SOLO_VER`, `crear = modificar = false`. **Denegar por defecto**: sin fila o con `ver = false` no hay acceso. Un valor de `seccion` que ya no exista en el enum se ignora con `WARN` (el login no falla): por eso el repositorio lee con una consulta que no rompa al mapear (p. ej. leer `seccion` como `String` en una proyección, o `try/catch` por fila; dev-bd elige y lo prueba).

`PermisoRolRepository`: `List<PermisoRol> findByRole_IdIn(Collection<Long>)` (login), `List<PermisoRol> findByRole_Id(Long)` (2b), `boolean existsByRole_Id(Long)` (seeder), `void deleteByRole_Id(Long)` (borrado de rol en H2, donde `ddl-auto` no crea el `ON DELETE CASCADE`).

## F2.4 Permisos iniciales (`V1012` y `RoleSeeder`)
D3c + respuestas 1 y 2 de la fase 2. V = Ver, C = Crear, M = Modificar (en las secciones de casilla única, C y M van juntas: "Crear / modificar").

| Rol | Panel | Clientes | Trabajos | Presupuestos | Facturas | Citas | Inventario | Configuración | Usuarios |
|---|---|---|---|---|---|---|---|---|---|
| Administrador (`ROLE_ADMIN`) | todo por código, **sin filas** | | | | | | | | |
| Tienda (`ROLE_TIENDA`) | — | V C M | V C M | V C M | V C M | V C M | — | — | — |
| Taller (`ROLE_TALLER`) | — | — | **V M** (sin C) | — | — | — | — | — | — |
| Usuario (antiguo) (`ROLE_USER`) | V | V C M | V C M | V C M | V C M | — | — | — | — |
| Roles personalizados existentes | sin filas (el superadministrador las marca en 2b) | | | | | | | | |

"Usuario (antiguo)" reproduce lo que hoy le dejan el menú **y** la seguridad: Panel (`SecurityConfig.java:40`), Clientes, Trabajos, Presupuestos y Facturas (incluye Albaranes y Balance); **no** Citas (`SecurityConfig.java:54`), Inventario/Producción (`:52-53`) ni Administración. Pierde el acceso por URL tecleada a páginas que **no tiene en el menú** y que hoy caen en `anyRequest()` (`:55`): `/configuracion`, `/gestor` (su `@Secured` no hace nada), `/metodo`, `/materiales` y `/proveedor` (ver Pregunta P4).

**Siembra solo si el rol no tiene ninguna fila** (en `V1012` y en el seeder): así nunca se pisan casillas que el superadministrador haya cambiado, y un segundo despliegue no cambia nada.

## F2.5 Autoridades al iniciar sesión (2a)
- Nuevo `java/models/service/IPermisoRolService.java` + `PermisoRolService.java`: `Set<GrantedAuthority> autoridadesDe(Collection<Role> roles)`:
  - Solo cuenta roles con `estado = true` (coherente con `User.getGrantedAuthorities()`, `User.java:93-95`).
  - Si hay `ROLE_ADMIN` activo → las tres autoridades de **todas** las secciones (las de `SOLO_VER` solo `_VER`), **sin consultar la tabla**.
  - `ROLE_SUPER_ADMIN` → ninguna `SECCION_*`.
  - Resto → **unión** de las filas de todos sus roles activos (`findByRole_IdIn`), normalizadas (F2.3).
- `java/models/service/CustomUserDetailsService.java:65`: autoridades = `user.getGrantedAuthorities()` + `permisoRolService.autoridadesDe(user.getRoles())`. Inyección por campo como el resto de la clase (o constructor; si se pasa a constructor, ajustar `test/models/service/CustomUserDetailsServiceModeTest.java`).
- Se calculan **una vez por login** (D6). Las sesiones viven en memoria del dyno (`spring-session-core` sin almacén externo, `pom.xml:78`), así que el despliegue de 2a obliga a todos a volver a entrar: no quedan sesiones antiguas sin `SECCION_*`.
- Página de entrada: método **estático** `SeccionApp.urlEntrada(Collection<? extends GrantedAuthority>)` (estático para que `SecurityConfig` no dependa de beans nuevos y los `@WebMvcTest` existentes sigan arrancando): primera sección con `_VER` en este orden: Clientes, Trabajos, Presupuestos, Facturas, Citas, Inventario, Panel, Configuración, Usuarios; si ninguna, `/user/profile`. Lo usan:
  - `java/SecurityConfig.java:104-115` (`successHandler`): superadministrador → `/superadmin/dashboard` (sin cambios); resto → `urlEntrada`. Quitar `.defaultSuccessUrl("/listar", true)` de la línea 59 (lo sustituye el `successHandler`, que se registra después y ya manda).
  - `java/apisms/d2fa/TwoFactorController.java:158-162` (`destino`): misma regla.

## F2.6 Reglas de `SecurityConfig` (2a)
**Diseño:** nueva clase pura `java/util/ReglasAcceso.java` (sin Spring) que devuelve la **lista ordenada** de reglas `Regla(HttpMethod metodo /* null = cualquiera */, String[] patrones, String expresion)`. `SecurityConfig` la recorre con `.antMatchers(metodo, patrones).access(expresion)`. Los tests evalúan la misma lista con `AntPathMatcher` sin levantar contexto (F2.9). Expresión de sección: **`hasRole('ADMIN') or hasAuthority('SECCION_X_<NIVEL>')`** (doble salvaguarda: el administrador entra aunque el cálculo del login fallara) y, en apoyo, `hasRole('ADMIN') or hasAnyAuthority(...)`.

**Orden obligatorio** (gana la primera regla que casa):
1. Sin cambios: estáticos, `/login`, `/logout`, `/signup`, `/activar-cuenta**`, `/error`, `/version` (`SecurityConfig.java:34-37`), `/api/auth/**` y `/verify_2fa` (`permitAll`), `/superadmin/**` → `hasRole('SUPER_ADMIN')`.
2. **Solo Administrador** (`hasRole('ADMIN') and !hasRole('SUPER_ADMIN')`; no configurables en esta fase, ver P2): `/empresa/perfil/**`, `/api/configuracion/mensajes/**`, `/auditoria/**`, `/correo/**`, `/api/correo/**`, `/api/checklist-admin/**`, `/api/workshop/debug/**`, `/tienda-online/**`. Las comprobaciones internas que ya tienen (`AuditoriaController.java:46`, `CorreoEnvioViewController.java:19`, `CorreoEnvioRestController.java:46`, `TiendaOnlineAcceso.java:15-28`) **no se tocan**.
3. **Siempre permitidas** a usuarios de empresa (`isAuthenticated() and !hasRole('SUPER_ADMIN')`): `/user/**` (Mi perfil; editar a otros sigue controlado en `UserController`), `/soporte/**`, `/notifications/**`, `/api/session-ping`, `/api/google/**`, `/upload/**` (recurso de `MvcConfig.java:28`), `/clear-cookies`. `/suscripcion/**` sigue `authenticated()`.
4. **Endpoints de apoyo** (solo GET, `_VER` en cualquiera de las secciones indicadas):
   - `/api/cliente/**` → Clientes, Trabajos, Presupuestos, Facturas o Citas (lo usa `pedido/pedidoform.html:893,2073`).
   - Ficha del cliente (`templates/ver.html`, `templates/listar.html:196`): `/api/pedido/estadisticas/**` → Clientes; `/api/pedido/listarPedidosClientes`, `/api/pedido/listarPedidos`, `/api/pedido/listarPedidos/**` → Clientes o Trabajos; `/api/factura/listarPorCliente` → Clientes o Facturas; `/api/presupuesto/listarPorCliente` → Clientes o Presupuestos; `/api/citas/listarPorCliente` → Clientes o Citas (ver P3).
5. **Secciones**, en el orden de la tabla siguiente. Dentro de cada sección: primero las filas específicas, después `POST`/`PUT`/`PATCH`/`DELETE` sobre todos sus patrones → `_MODIFICAR`, y por último cualquier método sobre sus patrones → `_VER`.
6. `anyRequest()` → `isAuthenticated() and !hasRole('SUPER_ADMIN')` (sin cambios; el test de cobertura garantiza que ninguna ruta de controlador cae aquí sin estar en la lista 3).

| Sección | Patrones (Ver) | POST de solo lectura → `_VER` | → `_CREAR` | → `_MODIFICAR` (además de todo POST/PUT/PATCH/DELETE) |
|---|---|---|---|---|
| PANEL | `/admin/dashboard-gestion/**` | — | — | — (no hay escrituras) |
| CLIENTES | `/`, `/listar`, `/ver/**`, `/form`, `/form/**`, `/eliminar/**`, `/buscar`, `/uploads/**`, `/fotos/**` | `/buscar` | GET `/form` | GET `/form/**`, `/eliminar/**` |
| TRABAJOS | `/pedidos/**`, `/workshop/**`, `/api/pedido/**`, `/api/pedidos/**`, `/api/comentarios/**`, `/api/workshop/**` | `/pedidos/buscar`, `/pedidos/buscarFoto`, `/pedidos/report`, `/api/pedido/buscar` | GET `/pedidos/form`, `/pedidos/form/**`, `/pedidos/copiar/**`, **`/pedidos/eliminar/**`** (P1); POST `/pedidos/api/cliente-rapido` | GET `/pedidos/formEditar/**`, `/pedidos/pedidos/form/**` (redirección de edición, `PedidoController.java:1183`), `/pedidos/reactivar/**`, `/pedidos/eliminarFoto/**`, `/pedidos/cloudinary-signature/**`. **POST `/pedidos/form`** → `hasAnyAuthority(_CREAR, _MODIFICAR)` y el controlador decide (ver abajo) |
| PRESUPUESTOS | `/presupuestos/**`, `/api/presupuesto/**` | — | GET `/presupuestos/form` | GET `/presupuestos/editar/**` |
| FACTURAS | `/facturas/**`, `/albaranes/**`, `/balance/**`, `/api/factura/**`, `/api/albaran/**` | `/facturas/buscar`, `/facturas/buscarCon`, `/albaranes/buscar`, `/albaranes/report` | GET `/facturas/form/**`, `/albaranes/form/**` | GET `/facturas/eliminar/**`, `/albaranes/eliminar/**` |
| CITAS | `/citas/**`, `/api/citas/**` | `/citas/buscar` | GET `/citas/form`, `/citas/form/**` (después de la fila de editar) | GET `/citas/form/editar/**` (**antes** de `/citas/form/**`), `/citas/eliminar/**` |
| INVENTARIO | `/inventario/**`, `/produccion/**`, `/materiales/**`, `/proveedor/**` | `/materiales/buscar`, `/proveedor/buscar` | GET `/inventario/compras/nueva`, `/produccion/nueva`, `/materiales/form`, `/proveedor/form` | GET `/produccion/*/cerrar`, `/materiales/form/**`, `/materiales/eliminar/**`, `/proveedor/form/**`, `/proveedor/eliminar/**` |
| CONFIGURACION | `/configuracion/**`, `/api/configuracion/**`, `/metodo/**`, `/gestor/**` | — | GET `/metodo/form` | GET `/metodo/form/**`, `/metodo/eliminar/**` |
| USUARIOS | `/users/**`, `/register`, `/api/users/**` | — | GET `/users/new`; POST `/register`, `/api/users/crear-pendiente` | (resto de POST: `/users/deactivate/**`, `/api/users/*/reenviar-activacion`, `/api/users/*/enlace-activacion`) |

Notas de clasificación:
- En las secciones `VER_Y_EDITAR` `_CREAR` y `_MODIFICAR` siempre van juntas, así que su reparto solo importa en Trabajos; se clasifica igual en todas para poder separar casillas más adelante sin tocar reglas.
- Las filas de `_CREAR`/`_MODIFICAR` con GET van **antes** de la fila genérica `_VER` de la sección; las de POST de solo lectura, **antes** de la fila genérica de POST.
- `/pedidos/form` y `/pedidos/form/**` → `_CREAR` no casan con `/pedidos/formEditar/**` (patrón distinto) ni con `/pedidos/pedidos/form/**` (va antes, en `_MODIFICAR`).
- `/api/users/**` deja de ser "solo ADMIN" (regla de #147, `SecurityConfig.java:42`) y pasa a Usuarios: el Administrador sigue entrando; un no administrador solo podría si se le marca Usuarios (en 2a, solo por SQL). La regla de dar/quitar el rol Administrador ya está en `RoleService.comprobarCambioAdministrador` (`InvitacionUsuarioService.java:94`, `UserController.java:96,238`).
- Se borran las reglas por rol que sustituyen las secciones: `SecurityConfig.java:39-40`, `42`, `44-45`, `48-49` (pasan a las listas 2 y 4/5) y `52-54`.

**Alta frente a edición de pedidos** (Trabajos tiene dos casillas distintas y el mismo `POST /pedidos/form` sirve para ambas, `PedidoController.java:533`): nuevo `java/models/service/PermisosUsuario.java` (`@Component`, lee el `SecurityContext`): `boolean tiene(String authority)` (cierto también con `ROLE_ADMIN`) y `void exigir(String authority)` (lanza `AccessDeniedException` → 403, mismo mecanismo que `AuditoriaController.java:47`). En `PedidoController.guardar`, **antes de cualquier escritura**: si es alta (dev-backend confirma el criterio: `pedido.getId() == null` y `npedido == null`) → `exigir(TRABAJOS.authorityCrear())`; si es edición → `exigir(TRABAJOS.authorityModificar())`.

**Otros ajustes de 2a:**
- `PedidoController.java:224` y `:1189` redirigen a `/listar` cuando no encuentran el pedido: pasan a `/pedidos/listarPedidos` (el Taller no tiene Clientes y recibiría 403).
- `UserController.deactivateUser` (`UserController.java:151-156`): hoy lo protege la regla `hasRole('ADMIN')` de la URL; con Usuarios configurable, **un no administrador no puede dar de baja a un usuario con `ROLE_ADMIN`** (respuesta 3): `AccessDeniedException`/mensaje, sin cambiar nada. Las comprobaciones `isAdmin` de `UserController.java:139,167,197,295,369` **no se tocan en 2a** (siguen exigiendo administrador para editar a otros; se abren en 2b).
- Se eliminan las anotaciones inertes (no hay `@EnableGlobalMethodSecurity`; comprobado): `OrdenProduccionController.java:29`, `CitaController.java:24`, `InventarioController.java:43`, `AdminDashboardController.java:29`, `RestCitaController.java:19`, `GestorController.java:24` (`@Secured`) y `ChecklistAdminController.java:19` (`@PreAuthorize`), con sus `import`. La fuente de verdad es `ReglasAcceso`.
- Las condiciones `hasRole('ADMIN')` dentro de pantallas (`pedido/pedidover.html:624`, `configuracion/configuracion.html:50,55,69`, `user/profile.html:89`) y `PedidoController.java:177-180` **no cambian** (#121 / 2b).

## F2.7 Criterios de aceptación de 2a
1. `V1012__permisos_rol.sql` crea `permisos_rol` (columnas, FK con `ON DELETE CASCADE` y `UNIQUE` de F2.3) y siembra F2.4; ejecutarlo dos veces en PostgreSQL 16 no cambia nada; un rol que ya tenga alguna fila no se toca; no modifica `roles` ni `user_roles`.
2. Con H2 (tests) y en entornos nuevos, `RoleSeeder` deja los mismos permisos iniciales tras sembrar los roles; dos ejecuciones no duplican y no pisan una casilla cambiada.
3. Un usuario con `ROLE_ADMIN` activo recibe al iniciar sesión todas las `SECCION_*` aunque `permisos_rol` esté vacía, y entra en todas las rutas de negocio aunque su sesión no tuviera ninguna `SECCION_*`.
4. Un usuario recibe la **unión** de las autoridades de sus roles **activos**; un rol desactivado no aporta ninguna; un valor de `seccion` desconocido se ignora sin romper el login.
5. **Usuario (antiguo)** (`ROLE_USER`) conserva su acceso: 200 en `/listar`, `/pedidos/listarPedidos`, `/presupuestos/listar`, `/facturas/listarFacturasSinContabilizar`, `/albaranes/listarAlbaranes`, `/admin/dashboard-gestion`; puede crear y editar en esas secciones; sigue con 403 en `/citas/listar`, `/inventario`, `/users`, `/empresa/perfil`.
6. **Tienda**: 200 y escritura en Clientes, Trabajos, Presupuestos, Facturas y Citas; 403 en `/admin/dashboard-gestion`, `/inventario`, `/configuracion`, `/users`, `/auditoria`.
7. **Taller**: 200 en `/pedidos/listarPedidos`, `/pedidos/ver/1`, `/workshop/checklist/1`, `GET /pedidos/formEditar/1`, `PATCH /api/workshop/checklist-items/1`, `POST /api/comentarios`, `GET /api/cliente/listar`; **403** en `GET /pedidos/form`, `GET /pedidos/copiar/1`, `GET /pedidos/eliminar/1`, `POST /pedidos/api/cliente-rapido`, `/listar`, `/facturas/**`, `/citas/**`, `/presupuestos/**`; un `POST /pedidos/form` de **alta** da 403 y uno de **edición** pasa.
8. Con "Ver" sin escritura en una sección (p. ej. solo `SECCION_FACTURAS_VER`): 200 en el listado y en `POST /facturas/buscar`; 403 en `GET /facturas/form/1`, `GET /facturas/eliminar/1`, `POST /facturas/form`, `POST /facturas/contabilizar/1`.
9. Las rutas "solo Administrador" (F2.6 lista 2) siguen dando 403 a cualquier no administrador aunque tenga todas las `SECCION_*`; las "siempre permitidas" dan acceso a cualquier usuario de empresa sin `SECCION_*`.
10. Tras el login (y tras el 2FA) cada usuario llega a su URL de entrada: Administrador, Tienda y Usuario (antiguo) → `/listar`; Taller → `/pedidos/listarPedidos`; sin secciones → `/user/profile`; superadministrador → `/superadmin/dashboard`.
11. Un no administrador con Usuarios no puede dar de baja a un Administrador.
12. No quedan `@Secured`/`@PreAuthorize` en `java/controllers/`; en `SecurityConfig` no quedan `hasRole(...)` de rutas de negocio salvo `hasRole('ADMIN')` como alternativa en cada expresión, la lista "solo Administrador" y `/superadmin/**`.
13. Ninguna ruta de controlador de la instancia de empresas cae en `anyRequest()` sin estar en "siempre permitidas" (test de cobertura).
14. `/superadmin/**` y `AccessModeFilter` sin cambios (siguen en verde `RoleSecurityTest`, `RoleSecurityEmpresasTest`, `AccessModeFilterTest`, `AccessModeFilterAuditoriaTest`, `MensajesConfiguracionSecurityTest`, `AuditoriaSeguridadTest`, `TiendaOnlineSeguridadTest`, `CorreoEnvio*Test`, `VersionSeguridadTest`).
15. CI en verde (`mvn -B -ntp test`).

## F2.8 Reparto de 2a
Orden: **dev-bd** primero (enum y entidad son la base); en cuanto estén `SeccionApp` y `PermisoRolRepository`, **dev-backend-seguridad**. **dev-frontend-listados no interviene en 2a.**

### dev-bd
- **Nuevo** `java/models/entity/SeccionApp.java` (F2.3, con `urlEntrada(...)` estático y `Casillas`).
- **Nuevo** `java/models/entity/PermisoRol.java` (`@Getter @Setter`, `equals/hashCode` por `id` como `Role`).
- **Nuevo** `java/models/dao/PermisoRolRepository.java`.
- **Nuevo** `res/db/migration/V1012__permisos_rol.sql`: `CREATE TABLE IF NOT EXISTS` con los mismos nombres y tipos que la entidad; FK y `UNIQUE` dentro de `DO $$ ... IF NOT EXISTS (SELECT 1 FROM pg_constraint ...)` por si Hibernate creó antes la tabla sin ellos; `INSERT ... SELECT r.id, v.* FROM roles r JOIN (VALUES ...) v(nombre, seccion, ver, crear, modificar) ON r.nombre = v.nombre WHERE NOT EXISTS (SELECT 1 FROM permisos_rol p WHERE p.role_id = r.id) ON CONFLICT (role_id, seccion) DO NOTHING`; consulta de comprobación comentada al final. Sin `BEGIN/COMMIT`. Probarlo dos veces en PostgreSQL 16 temporal.
- `java/models/service/RoleSeeder.java`: tras los roles, sembrar F2.4 para cada rol del sistema sin filas (`existsByRole_Id`); constructor con `PermisoRolRepository`.
- Tests: **nuevo** `test/models/service/PermisoRolSeederJpaTest.java`; **ajustar** `test/models/service/RoleSeederJpaTest.java` (constructor).
- `docs/proyecto/bd.md`: tabla `permisos_rol`, `V1012` en la lista de scripts, quitar `V1012` de reservados.

### dev-backend-seguridad
- **Nuevos** `java/models/service/IPermisoRolService.java`, `java/models/service/PermisoRolService.java` (`autoridadesDe`), `java/models/service/PermisosUsuario.java`, `java/util/ReglasAcceso.java`.
- `java/SecurityConfig.java` (reglas desde `ReglasAcceso`, `successHandler`, quitar `defaultSuccessUrl`).
- `java/models/service/CustomUserDetailsService.java` (línea 65).
- `java/apisms/d2fa/TwoFactorController.java:158-162`.
- `java/controllers/PedidoController.java` (`guardar`, líneas 224 y 1189).
- `java/controllers/UserController.java` (`deactivateUser`).
- `java/models/service/RoleService.java` (`eliminar`: `permisoRolRepository.deleteByRole_Id` antes de borrar; constructor) y su test.
- Quitar anotaciones de los 7 controladores de F2.6.
- Tests de F2.9; `docs/proyecto/backend.md` y `docs/proyecto/arquitectura.md` (modelo de seguridad por secciones).

## F2.9 Pruebas de 2a (JUnit 5, H2, `src/test/resources/application.properties`)
1. **Nuevo** `test/models/service/PermisoRolServiceTest.java` (Mockito): unión de dos roles; rol inactivo no aporta; `ROLE_ADMIN` con tabla vacía recibe todas (y nunca `PANEL_CREAR/MODIFICAR`); normalización (`modificar` sin `ver` ⇒ `ver`; en `VER_Y_EDITAR`, `crear` ⇒ `modificar`); superadministrador sin `SECCION_*`; sección desconocida ignorada.
2. **Nuevo** `test/models/entity/SeccionAppTest.java`: `urlEntrada` para Administrador, Tienda, Taller, "Contable" (solo Facturas) y sin secciones.
3. **Nuevo** `test/util/ReglasAccesoTest.java` (sin Spring, `AntPathMatcher` sobre la lista ordenada): tabla parametrizada método+ruta → expresión esperada con todos los casos de los criterios 5-9 (incluidos `/citas/form/editar/1` → `_MODIFICAR`, `/pedidos/formEditar/1` → `_MODIFICAR`, `/api/pedido/estadisticas/anios` → apoyo Clientes, `/api/configuracion/mensajes/SMS` → solo Administrador).
4. **Nuevo** `test/util/ReglasAccesoCoberturaTest.java`: recorre por reflexión las clases `@Controller`/`@RestController` de `java/controllers/` (y `apisms/`), compone ruta de clase + método y método HTTP, y comprueba que cada ruta casa con una regla distinta de `anyRequest()` o está en "siempre permitidas"/`/superadmin/**`/públicas (criterio 13). Rutas con variables (`{id}`) se sustituyen por `1`.
5. **Nuevo** `test/controllers/SeccionSecurityTest.java`: `@WebMvcTest(controllers = SeccionStubController.class)` con un controlador de prueba en `test/` que responde 200 a `/**` (cualquier método), `@Import({SecurityConfig.class, TwoFactorVerificationService.class, SeccionStubController.class})`, `@TestPropertySource(properties = "app.access-mode=company")` y los `@MockBean` de `RoleSecurityEmpresasTest.java:34-39`. Usuarios con `@WithMockUser(authorities = {...})` para Usuario (antiguo), Tienda, Taller, solo-Ver Facturas y Administrador solo con `ROLE_ADMIN`: criterios 3, 5-9.
6. **Nuevo** `test/models/service/CustomUserDetailsServicePermisosTest.java` (patrón de `CustomUserDetailsServiceModeTest`): Tienda recibe `ROLE_TIENDA` + sus `SECCION_*`; con `ROLE_TIENDA` desactivado, ninguna.
7. **Nuevo** `test/models/service/PermisosUsuarioTest.java` y un test del alta/edición en `guardar` (MockMvc *standalone* de `PedidoController` si es viable; si no, test de la decisión extraída a un método de paquete y documentarlo en el PR).
8. **Ajustar** los tests que usan `user("x")`/`@WithMockUser` sin autoridades contra rutas de negocio con `SecurityConfig`: como mínimo `test/apisms/d2fa/TwoFactorWebFlowTest.java:122-125,159` (espera `/listar` y 200 en `/listar` con solo `ROLE_USER`: añadir `SECCION_CLIENTES_VER` al usuario o al mock de `loadUserByUsername`). Ejecutar la suite completa y listar en el PR cualquier otro ajuste.
9. Ampliar `test/controllers/UserTenantAccessTest.java` (o nuevo `UserBajaAdminTest.java`): no administrador con `SECCION_USUARIOS_MODIFICAR` no da de baja a un Administrador.

Iterar: `mvn test -Dtest=PermisoRolServiceTest,SeccionAppTest,ReglasAccesoTest,ReglasAccesoCoberturaTest,SeccionSecurityTest,CustomUserDetailsServicePermisosTest,PermisosUsuarioTest,PermisoRolSeederJpaTest,RoleSeederJpaTest,RoleServiceTest,TwoFactorWebFlowTest,CustomUserDetailsServiceModeTest`. Completo: `mvn -B -ntp test`.

## F2.10 Fase 2b (siguiente PR, resumen para planificar)
**dev-frontend-listados** (con apoyo de dev-backend-seguridad en los puntos marcados ⚙):
- `res/templates/admin/shared/left_side.html`: cada enlace de negocio con `hasAuthority('SECCION_X_VER')`; los de alta ("Crear cliente" `:66`, "Crear pedido" `:91`, "Registrar Compra" `:148`, "Nueva Orden" `:168`, "Crear usuarios" `:203`) con `_CREAR`; cada grupo con `hasAnyAuthority` de sus hijos (sin grupos vacíos); "Taller / Citas" (`:124`) pasa a `SECCION_CITAS_VER` (hoy lo ve quien recibe 403); Auditoría y Perfil fiscal siguen con `hasRole('ADMIN')`; logo (`:32`) con `urlInicio` ⚙ (`@ControllerAdvice` con `SeccionApp.urlEntrada`).
- ⚙ `RoleController`: `GET/POST /superadmin/roles/{id}/permisos`, DTO nuevo `java/models/dto/PermisosRolForm.java`, `PermisoRolService.permisosDe/guardar` (rechaza `ROLE_ADMIN` y `ROLE_SUPER_ADMIN`; normaliza F2.3), *flash attributes*.
- **Nueva** `res/templates/roles/permisos.html`: una fila por sección; dos casillas (Ver, Crear / modificar), **tres en Trabajos** (Ver, Crear, Modificar) y una en Panel; marcar Crear o Modificar marca Ver y desmarcar Ver desmarca las demás; Administrador bloqueado ("El Administrador tiene siempre todos los permisos"); aviso "Los cambios se aplican a todos los talleres cuando cada usuario vuelva a iniciar sesión".
- `res/templates/roles/roles.html`: botón "Permisos" (`fa-key`), resumen de secciones, quitar el aviso del criterio 14 de la fase 1.
- Botones Nuevo/Editar/Eliminar de `listar.html`, `pedido/pedidolistar.html` (Nuevo con `_CREAR`, Editar con `_MODIFICAR`), `presupuesto` listado, `factura/listarFactura.html`, `citas` listado; pestañas de `ver.html` según P3.
- ⚙ `UserController`: sustituir `isAdmin` (`:139,167,197,295,369`) por `SECCION_USUARIOS_MODIFICAR` para gestionar a otros, manteniendo que solo un Administrador modifica a otro Administrador o da/quita ese rol.
- Tests: `PermisoRolControllerTest`, ampliar `RoleSecurityTest` (`/superadmin/roles/1/permisos`), test de plantilla de `left_side.html` por autoridades, `RolesTemplatesTest`. Playwright a 390 y 1600 px con un usuario de cada rol.

## F2.11 Qué queda para #121
Filtro "solo mis pedidos asignados" del joyero (Taller); paso de los usuarios `ROLE_USER` a Tienda o Taller; las condiciones `hasRole('ADMIN')` dentro de Trabajos (`pedido/pedidover.html:624`, `PedidoController.java:177-180`). Orden recomendado: 2a → 2b → #121.

## F2.12 Riesgos
- **Administradores sin acceso**: imposible por diseño (autoridades por código + `hasRole('ADMIN')` en cada regla + `ROLE_ADMIN` no desactivable). Comprobar tras desplegar el login de un administrador.
- **Usuario (antiguo) pierde algo que usaba**: la tabla F2.4 replica menú + seguridad actuales; solo pierde URLs que no tiene en el menú (P4). Comprobar tras desplegar con un usuario `ROLE_USER` real: listado de clientes, ficha de cliente con sus pestañas, alta de pedido y factura.
- **Despliegue**: Flyway aplica `V1012` en la fase release antes de arrancar la versión nueva; si falla, Heroku no activa 2a y sigue la anterior. No hay paso manual salvo que el script se pare.
- **Rutas mal clasificadas** (rutas sin prefijo de Clientes, GET que borran): las cubre el test de cobertura y `ReglasAccesoTest`; conviene, aparte, pasar los borrados por GET a POST.
- **Ficha del cliente para roles parciales** (p. ej. "Contable" sin Clientes): las pestañas que llaman a secciones que no tiene darán 403 hasta 2b (ocultarlas). Sin impacto en los roles iniciales.
- **Entre 2a y 2b** Tienda y Taller ven enlaces del menú que les dan 403 (p. ej. Panel, Clientes para Taller): no asignarlos a usuarios reales hasta 2b.

## F2.13 Preguntas para Juanma (con propuesta segura; no bloquean 2a)
- **P1. Borrar un trabajo**: ¿cuenta como "Crear" o como "Modificar"? **Propuesta:** como "Crear" (el joyero, que solo modifica, no puede borrar pedidos). Cambiarlo es mover una línea en `ReglasAcceso`.
- **P2. Auditoría, Envíos de correo, Perfil fiscal, Mensajes al cliente (SMS/correo) y Tienda online**: ¿secciones con casillas o solo Administrador? **Propuesta:** solo Administrador en esta fase (como hoy); si alguna debe ser configurable se añade al enum más adelante.
- **P3. Ficha del cliente**: muestra pedidos, facturas, presupuestos, citas y estadísticas del cliente. ¿Quien ve Clientes ve esos resúmenes aunque no tenga esas secciones? **Propuesta:** sí, solo lectura (así Usuario (antiguo) conserva la pestaña de citas que hoy ve en la ficha). En 2b se puede cambiar a ocultar las pestañas.
- **P4. Usuario (antiguo)** dejará de poder abrir tecleando la URL `/configuracion`, `/gestor`, `/metodo`, `/materiales` y `/proveedor`, que hoy no tiene en el menú. **Propuesta:** aceptarlo (es lo coherente con el menú y con "sin Ver no hay acceso"). Si alguno lo usa, se le marca la sección en 2b.

---

# Fase 2b — especificación detallada (2026-12-16)

Revisada contra la rama de la 2a (`daily/2026-12-15-P134`, commit `545c09d`, PR #187 **sin fusionar**) y el informe de QA de #187. Rama del análisis: `daily/2026-12-16-P134b`. Prefijos: `java/` = `src/main/java/com/bolsadeideas/springboot/app/`, `res/` = `src/main/resources/`, `tpl/` = `src/main/resources/templates/`, `test/` = `src/test/java/com/bolsadeideas/springboot/app/`. **Manda sobre F2.10** donde difiera.

## F2b.0 Objetivo
Que cada usuario vea **solo** lo que puede usar: menú, botones de los listados y de las pantallas más usadas según sus permisos de sección, y que el superadministrador pueda **marcar las casillas** de cada rol desde `/superadmin/roles` sin SQL. Tras la 2b ya se pueden asignar Tienda, Taller y roles propios a usuarios reales.

## F2b.1 Decisiones aplicadas (P1–P5 sin respuesta de Juanma: se aplica la propuesta por defecto)
| Pregunta | Se aplica | Efecto en la 2b | Si Juanma dice otra cosa |
|---|---|---|---|
| P1 Borrar un trabajo = «Crear» | Sí (ya en `ReglasAcceso`) | «Dar de baja» de pedidos se oculta sin `SECCION_TRABAJOS_CREAR`. | Mover una línea en `ReglasAcceso` y cambiar la condición del botón. |
| P2 Auditoría, Envíos de correo, Perfil fiscal, Mensajes al cliente, Tienda online = solo Administrador | Sí | En el menú siguen con `hasRole('ADMIN')`; no salen en la pantalla de casillas. | Añadir valores a `SeccionApp` (encargo aparte). |
| P3 Quien ve Clientes ve en la ficha los resúmenes de pedidos, facturas, presupuestos y citas | Sí, solo lectura | Las **pestañas** de `ver.html` se quedan (sus datos vienen de endpoints de apoyo con `CLIENTES_VER`, nunca dan 403); se ocultan los **botones y enlaces** de dentro que llevan a otra sección sin permiso. | Ocultar cada pestaña con el `_VER` de su sección (mismo mecanismo, 4 condiciones). |
| P4 Usuario (antiguo) pierde `/configuracion`, `/gestor`, `/metodo`, `/materiales`, `/proveedor` | Sí, opción **(a)** del comentario de #187 | Se ocultan «Crear Material» y «Gestor»/«Revisar gestor» (observación 1 de QA). | Opción (b): marcarle Inventario o Configuración en la pantalla nueva (sin código). |
| P5 Adjuntar fotos a un pedido exige «Modificar» | Sí | En la pantalla de casillas, aviso si Trabajos tiene «Crear» sin «Modificar». | Reclasificar las rutas de fotos en `ReglasAcceso` (encargo aparte). |

Hay que **anotarlo en el PR** y en el issue #134: «Se aplican las propuestas por defecto de P1–P5».

## F2b.2 Alcance
**Entra (un solo PR):**
1. Menú lateral (`left_side.html`) y cabecera (`header.html`) según autoridades de sección; logo y marca con la URL de entrada del usuario.
2. Pantalla de casillas `/superadmin/roles/{id}/permisos` (GET y POST) y enlace desde `roles.html`, con resumen de secciones por rol.
3. Botones que darían 403 en los listados principales (Clientes, Trabajos, Presupuestos, Facturas pendientes y contabilizadas, Citas, Usuarios) y en las barras de `ver.html` (ficha del cliente), `pedido/pedidover.html`, `pedido/pedidoform.html` (barra y ventana «¿Qué deseas hacer ahora?») y `factura/ver.html` / `factura/detalle.html` (observaciones 1 y 4 de QA).
4. Foto del albarán por la ruta de Facturas (observación 2 de QA).
5. Rutas de alta con barra final (observación 3 de QA).

**No entra:**
- **Reglas de Usuarios para no administradores** (sustituir los `isAdmin` de `UserController.java:139,173,203,300,351,375`): pasa a **2c** (ver F2b.9). En la 2b, un no administrador con la sección Usuarios puede listar, dar de alta y dar de baja (como dejó la 2a); **editar a otros usuarios y cambiar sus contraseñas sigue siendo solo del Administrador**, y el botón «Editar usuario» se le oculta.
- Botones de otras pantallas de detalle o formularios no citados (inventario, producción, materiales, proveedores, albaranes, presupuesto/ver…): siguen protegidos por el servidor (403).
- Condiciones `hasRole('ADMIN')` de C20 / #121: `pedido/pedidover.html:624` («Abrir Orden»), `configuracion/configuracion.html:50,55,69`, `user/profile.html:89`, `PedidoController.java:177-180`. **No se tocan.**
- Aplicar cambios sin volver a iniciar sesión (D6), permisos por taller, auditoría de cambios de casillas.

## F2b.3 Cómo se decide en las plantillas (una sola convención)
- **HTML pintado por el servidor:** `sec:authorize` con la **misma doble salvaguarda que `ReglasAcceso.adminO`**:
  `sec:authorize="!hasRole('SUPER_ADMIN') and (hasRole('ADMIN') or hasAuthority('SECCION_X_NIVEL'))"`; para grupos, `hasAnyAuthority(...)`. Declarar `xmlns:sec="http://www.thymeleaf.org/extras/spring-security"` en cada plantilla tocada.
  Motivo: los tests de plantilla actuales (`FacturaListadoTemplatesTest`, `PresupuestoTemplatesTest`, `UserListTemplateTest`, `RolesTemplatesTest`…) usan un motor sin `SpringSecurityDialect`: el atributo no se procesa y los botones siguen saliendo, así que **no se rompen**.
- **Filas pintadas con JavaScript** (`pedido/pedidolistar.html:429-487`, `ver.html:463-680`, `listar.html:196-236`, `factura/detalle.html:343`): helper global `window.tienePermiso('TRABAJOS_MODIFICAR')` que lee `window.PERMISOS_SECCION`, inyectado una vez en `tpl/admin/admin_layout.html` (`<head>`, antes de los scripts de contenido):
  `<script th:inline="javascript">window.PERMISOS_SECCION = /*[[${permisosSeccion}]]*/ []; window.tienePermiso = function (p) { return (window.PERMISOS_SECCION || []).indexOf('SECCION_' + p) >= 0; };</script>`
  `permisosSeccion` lo añade el `@ControllerAdvice` nuevo (F2b.5). Sin el atributo (tests) vale `[]`.
- El JS **nunca** es la protección: el servidor ya da 403 (2a). Ocultar es solo para no ofrecer lo que no se puede hacer.

## F2b.4 Detalle por pantalla

### Menú `tpl/admin/shared/left_side.html`
Abreviatura: `P(X)` = `!hasRole('SUPER_ADMIN') and (hasRole('ADMIN') or hasAuthority('SECCION_X'))`; `PA(X,Y,…)` igual con `hasAnyAuthority`.

| Línea actual | Elemento | Condición nueva |
|---|---|---|
| `:32` logo | `th:href="@{/listar}"` | `th:href="@{${urlInicio ?: '/user/profile'}}"` (condición `!hasRole('SUPER_ADMIN')` igual) |
| `:48` Dashboard | `!hasRole('SUPER_ADMIN')` | `P(PANEL_VER)` |
| `:56` grupo Clientes | | `P(CLIENTES_VER)` |
| `:65` Crear cliente | | `P(CLIENTES_CREAR)` |
| `:81` grupo Pedidos | | `PA(TRABAJOS_VER, FACTURAS_VER, PRESUPUESTOS_VER)` |
| `:90` Crear pedido | | `P(TRABAJOS_CREAR)` |
| `:96`, `:102` Listar pedidos, Fotos | | `P(TRABAJOS_VER)` |
| `:108` Facturas | | `P(FACTURAS_VER)` |
| `:114` Presupuestos | | `P(PRESUPUESTOS_VER)` |
| `:124` Taller / Citas | `!hasRole('SUPER_ADMIN')` (hoy lo ve quien recibe 403) | `P(CITAS_VER)` |
| `:132` grupo Compras / Joyería | `hasRole('ADMIN') …` | `P(INVENTARIO_VER)`; hijos de consulta (`:141,153,161,175,181`) sin condición propia; «Registrar Compra» `:147` y «Nueva Orden» `:167` → `P(INVENTARIO_CREAR)` |
| `:193` grupo Administración | `hasRole('ADMIN') …` | `PA(USUARIOS_VER, CONFIGURACION_VER)` **o** `hasRole('ADMIN')` |
| `:202` Crear usuarios | | `P(USUARIOS_CREAR)` |
| `:208` Listar Usuario | | `P(USUARIOS_VER)` |
| `:214` Auditoría | | `hasRole('ADMIN') and !hasRole('SUPER_ADMIN')` (P2) |
| `:220` Personalizar Opciones, `:226` Gestor | | `P(CONFIGURACION_VER)` |
| `:236` Mi perfil, `:244` Soporte | | sin cambios (siempre visibles) |
| `:243` Perfil fiscal | | sin cambios (`hasRole('ADMIN')`, P2) |
| `:246-262` menú superadministrador | | sin cambios |

Regla: **ningún grupo desplegable queda vacío** (la condición del grupo es el `hasAnyAuthority` de sus hijos).

### Cabecera `tpl/admin/shared/header.html`
- `:51` marca «Taller Artesanal Joyería» `th:href="@{/}"` → `@{${urlInicio ?: '/'}}` (`/` es Clientes: el Taller recibía 403).
- `:96` «Personalizar Opciones» (`/configuracion`) → `P(CONFIGURACION_VER)`.

### Listados (los botones del FAB móvil se generan desde la barra con `initDynamicMobileFAB`; donde el FAB está escrito a mano, aplicar la misma condición)
| Plantilla | Botón | Condición |
|---|---|---|
| `tpl/listar.html` barra `:54-68` y FAB `:134-160` | Pedidos, Galería | `TRABAJOS_VER` |
| | **Crear Material** `:60` | `INVENTARIO_CREAR` (QA 1) |
| | Nuevo Pedido `:63` | `TRABAJOS_CREAR` |
| | Nuevo Cliente `:66`, `:138` | `CLIENTES_CREAR` |
| filas `:106-124` | Nuevo Pedido (`/pedidos/form/{id}`) | `TRABAJOS_CREAR` |
| | Editar Cliente | `CLIENTES_MODIFICAR` |
| ventana de pedidos del cliente (JS `:196-236`) | «Ver Pedido» | `tienePermiso('TRABAJOS_VER')` |
| `tpl/pedido/pedidolistar.html` barra `:121-137` y FAB `:255-290` | Clientes | `CLIENTES_VER` |
| | **Crear Material** `:128` | `INVENTARIO_CREAR` (QA 1) |
| | Nuevo Pedido `:131`, `:259` | `TRABAJOS_CREAR` |
| | Nuevo Cliente `:134`, `:273` | `CLIENTES_CREAR` |
| filas (JS `:429-487`) | Editar (`:436`, `:465`), Reactivar (`:486`) | `tienePermiso('TRABAJOS_MODIFICAR')` |
| | Copiar (`:458`), Dar de baja (`:477`, P1) | `tienePermiso('TRABAJOS_CREAR')` |
| | Generar Factura (`:442`, `:470`) | `tienePermiso('FACTURAS_CREAR')` |
| | Crear Orden (`:464`) | `tienePermiso('INVENTARIO_CREAR')` |
| | Programar Cita (`:466`) | `tienePermiso('CITAS_CREAR')` |
| `tpl/presupuesto/listar.html` `:46-55`, `:113`, `:145`; FAB `tpl/presupuesto/fragmentos.html:25-40` | Nuevo presupuesto, «Crear el primero» | `PRESUPUESTOS_CREAR` |
| | Nuevo cliente / Clientes | `CLIENTES_CREAR` / `CLIENTES_VER` |
| | Duplicar (POST) | `PRESUPUESTOS_MODIFICAR` |
| `tpl/factura/listarFactura.html` `:38`, `:70`, `:96` | Enviar al gestor (masivo y por fila) y las casillas de selección | `FACTURAS_MODIFICAR` |
| `tpl/factura/listarFacturaCon.html` `:63-66` | Reenviar al gestor | `FACTURAS_MODIFICAR` |
| `tpl/citas/listar.html` `:44-61`, `:129-165` | Nueva cita | `CITAS_CREAR` |
| | Pedidos, Galería, enlace al pedido `:142` | `TRABAJOS_VER` |
| | Clientes, enlace al cliente `:129` | `CLIENTES_VER` (sin permiso: nombre como texto) |
| | Proveedores, Materiales | `INVENTARIO_VER` |
| | Editar `:158`, Eliminar `:162` | `CITAS_MODIFICAR` |
| `tpl/user/list_users.html` `:32`, `:82-108` | Crear usuario | `USUARIOS_CREAR` |
| | Editar usuario (`/user/profile?userId=`) | `th:if="${isAdmin}"` (hasta 2c, `UserController` lo exige) |
| | Dar de baja | `USUARIOS_MODIFICAR`, y en filas de usuarios con `ROLE_ADMIN` solo si `isAdmin` (la 2a lo rechaza en el servidor) |

### Pantallas de detalle y formulario (observaciones de QA)
| Plantilla | Elemento | Condición |
|---|---|---|
| `tpl/ver.html` barra `:108-121` | Pedidos, Galería / Nuevo Cliente | `TRABAJOS_VER` / `CLIENTES_CREAR` |
| pestaña Presupuestos `:239` | Nuevo presupuesto | `PRESUPUESTOS_CREAR` |
| pestaña Citas (JS `:481`, `:499-500`) | enlace al pedido / Editar y Eliminar | `tienePermiso('TRABAJOS_VER')` / `tienePermiso('CITAS_MODIFICAR')` |
| pestaña Facturas (JS `:560`) | Ver factura | `tienePermiso('FACTURAS_VER')` |
| pestaña Presupuestos (JS `:606`, `:630-631`) | enlace al número, Ver, PDF | `tienePermiso('PRESUPUESTOS_VER')` (sin permiso: número como texto) |
| pestaña Pedidos (JS `:671-675`) | Generar Factura / Ver / Editar | `FACTURAS_CREAR` / `TRABAJOS_VER` / `TRABAJOS_MODIFICAR` |
| `tpl/pedido/pedidover.html` `:601-622` | Editar | `TRABAJOS_MODIFICAR` |
| | Copiar | `TRABAJOS_CREAR` |
| | Clientes / Nuevo Cliente | `CLIENTES_VER` / `CLIENTES_CREAR` |
| | «Abrir Orden» `:623-624` | **sin cambios** (C20/#121) |
| `tpl/pedido/pedidoform.html` barra `:250-265` | Clientes / Nuevo Pedido | `CLIENTES_VER` / `TRABAJOS_CREAR` |
| botón cliente rápido `:334` | abre `#modalNuevoCliente` | `TRABAJOS_CREAR` (la 2a exige Crear en `/pedidos/api/cliente-rapido`) |
| ventana tras guardar `:669-688` y JS `:1943-1961` | Crear Otro Pedido / Ir a Clientes / Crear Cita | `TRABAJOS_CREAR` / `CLIENTES_VER` / `CITAS_CREAR` (QA 4) |
| `tpl/factura/ver.html:20-25` | Pedidos / Cliente / **Gestor** | `TRABAJOS_VER` / `CLIENTES_VER` / `CONFIGURACION_VER` (QA 1) |
| | Contabilizar / Reenviar al gestor `:24` | `FACTURAS_MODIFICAR` |
| `tpl/factura/ver.html:177` | enlace «Revisar gestor» | `CONFIGURACION_VER`; sin permiso, texto «Pide al administrador que configure el gestor.» |
| `tpl/factura/detalle.html:343` (JS) | enlace «Revisar gestor» en el aviso | igual, con `tienePermiso('CONFIGURACION_VER')` |
| `tpl/albaran/ver.html:79` | foto `@{'/uploads/' + …}` | `@{'/albaranes/uploads/' + …}` (sirve `AlbaranController.java:82`, sección Facturas, `inline`) (QA 2) |

### Pantalla de casillas `tpl/roles/permisos.html` (nueva)
- `layout:decorate="~{admin/admin_layout}"`, tarjeta común, icono `fa-key`, título «PERMISOS DE <NOMBRE VISIBLE>»; barra con «Volver a roles» (`/superadmin/roles`).
- Aviso fijo (`alert-info`): «Los cambios se aplican a todos los talleres cuando cada usuario vuelva a iniciar sesión.»
- Tabla `#permisosTabla` (sin DataTables, una fila por `SeccionApp` en orden del enum): columnas Sección (icono + `nombreVisible`), Ver, Crear, Modificar.
  - `SOLO_VER` (Panel): solo «Ver»; en Crear/Modificar un «—».
  - `VER_Y_EDITAR`: «Ver» y **una** casilla «Crear / modificar» (`colspan=2`) que envía `filas[i].modificar`.
  - `VER_CREAR_MODIFICAR` (Trabajos): tres casillas.
  - Usuarios: ayuda pequeña bajo el nombre: «Editar a otros usuarios sigue reservado al Administrador.» (hasta 2c).
  - Cada casilla es `custom-control custom-switch` con `<label>` asociado (`for`), `aria-label` «Ver Clientes», etc.; zona táctil 45×45 px en <576 px; sin scroll horizontal a 390 px.
  - Campo oculto `filas[i].seccion` con el código. Casilla no marcada = no se envía = `false`.
- JS (idempotente, también en `ajaxComplete` como `roles.html`): marcar Crear o Modificar marca Ver; desmarcar Ver desmarca las demás de la fila. En Trabajos, si Crear está marcada y Modificar no, aviso en línea `#avisoTrabajosSinModificar`: «Sin «Modificar» podrá crear trabajos, pero no editarlos ni adjuntarles fotos.» (P5).
- **Administrador** (`ROLE_ADMIN`): todas las casillas marcadas y `disabled`, texto «El Administrador tiene siempre todos los permisos», sin botón Guardar ni `<form>`.
- Botones Guardar (`btn-primary`, `fa-save`) y Volver. Flash `successMessage`/`errorMessage` como en `roles.html` (`mostrarMensaje`).

### `tpl/roles/roles.html`
- Quitar el aviso `#rolesAvisoFase2` (`:44-48`).
- En cada fila, botón «Permisos» (`btn btn-outline-secondary btn-sm rol-accion`, `fa-key`, `title`/`aria-label` «Permisos de <rol>») → `/superadmin/roles/{id}/permisos`, en todos los roles listados (Administrador incluido: ve la pantalla bloqueada).
- Columna nueva «Permisos» (o bajo «Usuarios», a elección de frontend con `class="col-hide-mobile"`): resumen de secciones con Ver de `resumenPermisos.get(role.id)`: «Todas» para Administrador, «Ninguna» si vacío, y si hay más de 2: «Trabajos, Clientes, +3».

## F2b.5 Backend
- **`java/models/service/IPermisoRolService.java` / `PermisoRolService.java`**, métodos nuevos:
  - `List<FilaPermiso> permisosDe(Long roleId)`: una fila por `SeccionApp` (orden del enum), con las casillas guardadas **normalizadas** (`normalizar`, F2.3); sin fila → todo `false`; filas con `seccion == null` se ignoran. `FilaPermiso` = DTO de solo lectura (`seccion`, `ver`, `crear`, `modificar`) en `java/models/dto/`. Lanza `RoleValidacionException("El rol no existe.")` si no existe.
  - `void guardar(Long roleId, Map<SeccionApp, boolean[]> casillas)` (`@Transactional`): rechaza `ROLE_ADMIN` («El Administrador tiene siempre todos los permisos.») y `ROLE_SUPER_ADMIN` con `RoleValidacionException`; normaliza cada sección; **escribe una fila por cada sección del enum** (las no enviadas, a `false`): actualiza las existentes y crea las que falten. **Nunca borra filas** (QA 4: `RoleSeeder` vuelve a sembrar un rol del sistema que se quede sin ninguna). Un rol desactivado se puede editar.
  - `Map<Long, List<SeccionApp>> seccionesConVer(Collection<Role> roles)`: **una sola consulta** `findByRole_IdIn` (sin llamar con lista vacía); `ROLE_ADMIN` → todas sin consultar.
  - Extraer a un método estático compartido (p. ej. `SeccionApp.todasLasAutoridades()`) la lista que hoy construye `autoridadesDe` para el Administrador, y usarlo también en el advice.
- **Nuevo `java/controllers/PermisoRolController.java`** (`@Controller`, `@RequestMapping("/superadmin/roles/{id}/permisos")`, constructor con `IPermisoRolService` e `IRoleService`):
  - `GET` → modelo `role`, `filas`, `esAdministrador`, `titulo`; vista `roles/permisos`. Rol inexistente o superadministrador → `redirect:/superadmin/roles` con `errorMessage` (nunca 500).
  - `POST` con `@ModelAttribute PermisosRolForm form` (nuevo `java/models/dto/PermisosRolForm.java`: `List<FilaPermisoForm> filas` con `String seccion`, `Boolean ver/crear/modificar`; **no enlaza entidades**). Convierte con `SeccionApp.desdeCodigo` (códigos desconocidos se ignoran), `null` = `false`. Éxito → `redirect:/superadmin/roles/{id}/permisos` con `successMessage` «Permisos de <rol> guardados. Se aplican cuando cada usuario vuelva a iniciar sesión.»; `RoleValidacionException` → mismo destino (o el listado si el rol no existe) con `errorMessage`.
  - Seguridad: ya cubierta por `/superadmin/**` → `SUPER_ADMIN` (`ReglasAcceso`) y por `AccessModeFilter` (404 en la instancia `company`). CSRF por defecto. **Aislamiento por empresa:** `permisos_rol` y `roles` son configuración global (D3b, sin `empresa_id`); solo escribe el superadministrador; no hay consultas de datos de negocio.
- **`java/controllers/RoleController.java`**: inyectar `IPermisoRolService`; `mostrarRoles` añade `resumenPermisos` (`seccionesConVer`); `crearRol` con éxito redirige a `/superadmin/roles/{id}/permisos` con «Rol X creado. Ahora marca sus permisos.».
- **Nuevo `java/controllers/VistaPermisosAdvice.java`** (`@ControllerAdvice`, sin dependencias, métodos estáticos sobre el `SecurityContext`):
  - `@ModelAttribute("urlInicio")`: `ReglasAcceso.destinoTrasLogin(auth.getAuthorities())`; anónimo → `null`.
  - `@ModelAttribute("permisosSeccion")`: `List<String>` con las `SECCION_*` del usuario; con `ROLE_ADMIN` (y sin `SUPER_ADMIN`) → todas; superadministrador o anónimo → vacía.
  - Debe seguir arrancando en todos los `@WebMvcTest` existentes (por eso sin beans).
- **`java/util/ReglasAcceso.java`** (QA 3): añadir las variantes con barra final a las reglas de `_CREAR`: `/presupuestos/form/`, `/inventario/compras/nueva/`, `/produccion/nueva/`, `/users/new/`.

## F2b.6 Criterios de aceptación de 2b
1. **Menú por permisos.** Con las autoridades de login de cada rol inicial, `left_side.html` muestra: **Taller** → solo grupo Pedidos con «Listar pedidos» y «Fotos de pedidos» (sin «Crear pedido», Facturas ni Presupuestos), Mi perfil y Soporte; **Tienda** → Clientes, Pedidos (completo), Taller / Citas, Mi perfil, Soporte; sin Dashboard, Compras / Joyería ni Administración; **Usuario (antiguo)** → Dashboard, Clientes, Pedidos (completo), Mi perfil, Soporte; sin Taller / Citas; **Administrador** (solo `ROLE_ADMIN`, sin `SECCION_*`) → todo lo de hoy; **superadministrador** → solo su menú.
2. Ningún grupo del menú aparece vacío; con solo `SECCION_X_VER` no aparece ningún enlace de alta de la sección X.
3. Un rol «Contable» con Ver en Facturas y Panel ve solo Dashboard, Pedidos → Facturas, Mi perfil y Soporte.
4. El logo del menú y la marca de la cabecera llevan a la URL de entrada (Taller → `/pedidos/listarPedidos`; Tienda, Usuario (antiguo) y Administrador → `/listar`; sin secciones → `/user/profile`). «Personalizar Opciones» de la cabecera solo aparece con `CONFIGURACION_VER`.
5. **Pantalla de casillas.** `GET /superadmin/roles/{id}/permisos` muestra 9 filas en el orden del enum: Panel con una casilla, Trabajos con tres, el resto con dos; refleja lo guardado (Taller: Trabajos Ver y Modificar, sin Crear).
6. Guardar persiste las casillas normalizadas: «Crear / modificar» sin «Ver» se guarda con «Ver»; en una sección `VER_Y_EDITAR` crear y modificar quedan iguales; Panel nunca guarda crear/modificar. Tras guardar existe **una fila por sección** para ese rol (las desmarcadas, a `false`); no se borra ninguna; guardar dos veces lo mismo no cambia nada.
7. Si se desmarca todo en un rol del sistema (p. ej. Taller) y se reinicia la aplicación, `RoleSeeder` **no** vuelve a sembrarlo.
8. La pantalla de Administrador está bloqueada (sin formulario); un `POST` sobre `ROLE_ADMIN` o `ROLE_SUPER_ADMIN`, o sobre un id inexistente, vuelve con `errorMessage` y sin 500, sin cambiar la tabla. Un código de sección desconocido en el POST se ignora.
9. `/superadmin/roles/{id}/permisos` (GET y POST) da 200/302 a `SUPER_ADMIN`, 403 a `ADMIN` y a cualquier usuario de empresa, y 404 en la instancia `company`.
10. `roles.html`: sin el aviso de fase 2; botón «Permisos» en cada fila; resumen «Todas» para Administrador, las secciones con Ver para el resto («Ninguna» si no tiene). Crear un rol lleva a su pantalla de casillas con el mensaje «Ahora marca sus permisos».
11. **Botones de listados.** Con las autoridades de **Taller**, `pedidolistar.html` no muestra «Clientes», «Crear Material», «Nuevo Pedido» ni «Nuevo Cliente», y sus filas no ofrecen Copiar, Dar de baja, Generar Factura, Crear Orden ni Programar Cita (sí Ver, Editar y Checklist). Con **solo Ver** en Clientes, `listar.html` no muestra «Nuevo Cliente», «Editar Cliente» ni «Nuevo Pedido».
12. **Usuario (antiguo)** no ve «Crear Material» (`listar.html`, `pedidolistar.html`) ni «Gestor»/«Revisar gestor» (`factura/ver.html`, `factura/detalle.html`), y sigue viendo y pudiendo usar «Contabilizar y enviar al gestor» (QA 1).
13. Con solo Ver en Facturas, `listarFactura.html` y `listarFacturaCon.html` no muestran Enviar/Reenviar al gestor; con solo Ver en Citas, `citas/listar.html` no muestra Nueva cita, Editar ni Eliminar; con solo Ver en Presupuestos, `presupuesto/listar.html` no muestra Nuevo presupuesto ni Duplicar.
14. `list_users.html`: un no administrador con Usuarios no ve «Editar usuario» ni «Dar de baja» en filas de Administradores; sin `USUARIOS_CREAR` no ve «Crear usuario».
15. **Ficha del cliente (P3):** un usuario con Clientes ve todas las pestañas; sin `TRABAJOS_VER`/`_MODIFICAR`, `FACTURAS_VER`/`_CREAR`, `PRESUPUESTOS_VER`/`_CREAR` o `CITAS_MODIFICAR` no se pintan los botones y enlaces correspondientes (F2b.4).
16. **Formulario y ficha de pedido del Taller:** no ve «Clientes», «Nuevo Pedido», el botón de cliente rápido ni, tras guardar, «Crear Otro Pedido», «Ir a Clientes» ni «Crear Cita» (QA 4); en `pedidover.html` no ve Copiar, Clientes ni Nuevo Cliente. «Abrir Orden» sigue igual (C20).
17. La foto del albarán se carga desde `/albaranes/uploads/...` y un rol con Facturas sin Clientes la ve (QA 2).
18. `GET /presupuestos/form/`, `/inventario/compras/nueva/`, `/produccion/nueva/` y `/users/new/` exigen `_CREAR` (QA 3).
19. Para el **Administrador** no cambia nada visible respecto a hoy (mismos enlaces y botones), aunque su sesión no tenga `SECCION_*`.
20. Los tests de plantilla existentes siguen en verde sin cambios de aserciones (salvo el aviso de fase 2 de `RolesTemplatesTest`); CI en verde (`mvn -B -ntp test`).

## F2b.7 Reparto
Orden: **dev-backend-seguridad** primero con el advice (`urlInicio`, `permisosSeccion`) y la firma de `permisosDe`/`guardar`/`seccionesConVer` (medio día); en cuanto estén, **dev-frontend-listados** en paralelo. **dev-bd no interviene** (no hay script: la tabla y la siembra son de la 2a).

### dev-backend-seguridad
- `java/models/service/IPermisoRolService.java`, `java/models/service/PermisoRolService.java` (métodos de F2b.5).
- **Nuevos** `java/models/dto/FilaPermiso.java`, `java/models/dto/PermisosRolForm.java` (con `FilaPermisoForm` anidada o aparte).
- **Nuevo** `java/controllers/PermisoRolController.java`.
- `java/controllers/RoleController.java` (`resumenPermisos`, redirección tras crear).
- **Nuevo** `java/controllers/VistaPermisosAdvice.java`.
- `java/models/entity/SeccionApp.java` (método estático de todas las autoridades) y su uso en `PermisoRolService.autoridadesDe`.
- `java/util/ReglasAcceso.java` (barras finales, QA 3).
- Tests de F2b.8 puntos 1-5; `docs/proyecto/backend.md` (endpoints nuevos y advice).

### dev-frontend-listados
- **Nueva** `tpl/roles/permisos.html`; `tpl/roles/roles.html`.
- `tpl/admin/admin_layout.html` (script `PERMISOS_SECCION`/`tienePermiso` en `<head>`), `tpl/admin/shared/left_side.html`, `tpl/admin/shared/header.html`.
- Listados: `tpl/listar.html`, `tpl/pedido/pedidolistar.html`, `tpl/presupuesto/listar.html`, `tpl/presupuesto/fragmentos.html`, `tpl/factura/listarFactura.html`, `tpl/factura/listarFacturaCon.html`, `tpl/citas/listar.html`, `tpl/user/list_users.html`.
- Detalle y formularios (QA): `tpl/ver.html`, `tpl/pedido/pedidover.html` (sin tocar `:623-624`), `tpl/pedido/pedidoform.html`, `tpl/factura/ver.html`, `tpl/factura/detalle.html`, `tpl/albaran/ver.html`.
- Tests de F2b.8 puntos 6-8; revisión con Playwright (punto 9); `docs/proyecto/frontend.md`.
- **Prioridad si el PR crece:** menú + cabecera → pantalla de casillas + `roles.html` → observaciones de QA → listados → `ver.html`/`pedidover.html`. Lo que no quepa se anota en el PR y pasa a 2c (nunca la pantalla ni el menú).

## F2b.8 Pruebas (JUnit 5, H2 en memoria, `src/test/resources/application.properties`)
1. **Ampliar** `test/models/service/PermisoRolServiceTest.java` (Mockito): `permisosDe` con 9 filas en orden y faltantes a `false`; `guardar` normaliza (los tres casos de F2.3), crea las faltantes, actualiza las existentes y **nunca llama a `delete*`**; rechaza `ROLE_ADMIN`, `ROLE_SUPER_ADMIN` y id inexistente; `seccionesConVer` hace una sola consulta y da todas a `ROLE_ADMIN`.
2. **Ampliar** `test/models/service/PermisoRolSeederJpaTest.java` (`@DataJpaTest`): tras `guardar` con todo desmarcado en Taller, el seeder no lo vuelve a sembrar (criterio 7); guardar dos veces no duplica (`UNIQUE`).
3. **Nuevo** `test/controllers/PermisoRolControllerTest.java` (MockMvc *standalone*, patrón de `RoleControllerTest`): GET pasa `filas` y `esAdministrador`; POST con `filas[0].seccion=CLIENTES&filas[0].modificar=true` llega al servicio con `ver=true` normalizado o se delega y se comprueba el mapa; POST sobre Administrador → `errorMessage`, sin 500; sección desconocida ignorada; rol inexistente → listado con error.
4. **Ampliar** `test/controllers/RoleSecurityTest.java` y `RoleSecurityEmpresasTest.java`: `/superadmin/roles/1/permisos` GET/POST → `SUPER_ADMIN` pasa, `ADMIN` 403; instancia `company` → 404. **Ajustar** `test/controllers/RoleControllerTest.java` (constructor y redirección tras crear).
5. **Ampliar** `test/util/ReglasAccesoTest.java` (QA 3) y **nuevo** `test/controllers/VistaPermisosAdviceTest.java` (sin Spring, con `SecurityContextHolder`): `urlInicio` y `permisosSeccion` para Administrador sin `SECCION_*`, Taller, sin secciones, superadministrador y anónimo.
6. **Nuevo** `test/controllers/MenuPermisosTest.java`: `@WebMvcTest` con un controlador de prueba en `test/` que devuelve la vista `admin/shared/left_side` (mismo montaje que `SeccionSecurityTest`: `@Import(SecurityConfig…)`, `app.access-mode=company`, mismos `@MockBean`) y `@WithMockUser(authorities = …)` para Taller, Tienda, Usuario (antiguo), «Contable», solo-Ver Clientes, Administrador (solo `ROLE_ADMIN`) y superadministrador: criterios 1-4 comprobando la presencia/ausencia de `href`. Si el *slice* no procesa `sec:` (falta `SpringSecurityDialect`), alternativa: motor standalone con `SpringSecurityDialect` y un `StaticWebApplicationContext` con `DefaultWebSecurityExpressionHandler` en el `ServletContext`; documentarlo en el PR.
7. **Nuevo** `test/controllers/ListadosPermisosTemplateTest.java` con el mismo montaje que el punto 6: `listar.html`, `pedido/pedidolistar.html`, `factura/ver.html` (con `factura` simulada), `citas/listar.html` para Taller, Usuario (antiguo) y solo-Ver (criterios 11-13 y 16 en lo que se pinta en servidor). Para las filas JS basta comprobar que cada botón está envuelto en `tienePermiso('…')` (búsqueda de texto en la plantilla, patrón de `FacturaListadoTemplatesTest`).
8. **Ampliar** `test/controllers/RolesTemplatesTest.java` (sin aviso de fase 2, botón Permisos, resumen) y **nuevo** `test/controllers/PermisosRolTemplateTest.java` (motor standalone, patrón de `RolesTemplatesTest`): 9 filas, Panel una casilla, Trabajos tres, `label for` en cada casilla, Administrador sin `<form>` y con el texto de bloqueo, aviso de siguiente inicio de sesión, CSRF en el formulario.
9. **Playwright** a 390 y 1600 px con Administrador, Tienda, Taller y Usuario (antiguo): menú, barras de los listados, ficha de cliente con sus pestañas, alta/edición de pedido (Taller) y pantalla de casillas (superadministrador): sin desborde horizontal, sin enlaces que den 403.

Iterar: `mvn test -Dtest=PermisoRolServiceTest,PermisoRolSeederJpaTest,PermisoRolControllerTest,RoleControllerTest,RoleSecurityTest,RoleSecurityEmpresasTest,ReglasAccesoTest,ReglasAccesoCoberturaTest,VistaPermisosAdviceTest,MenuPermisosTest,ListadosPermisosTemplateTest,RolesTemplatesTest,PermisosRolTemplateTest,SeccionSecurityTest`. Completo: `mvn -B -ntp test`.

## F2b.9 Qué pasa a 2c (recomendación)
**Reglas de Usuarios para no administradores**: sustituir los `isAdmin` de `UserController` (`listUsers :139`, `showProfile :173-177`, `updateProfile :203-262`, `changePasswordAjax :300-304`, `verifyCurrentPassword :351`, `changePassword :375-378`) por `SECCION_USUARIOS_MODIFICAR`, manteniendo que solo un Administrador edita a otro Administrador, cambia su contraseña o da/quita ese rol (`RoleService.comprobarCambioAdministrador`), más `user/profile.html:89` y las acciones de activación de `list_users.html:87`.
Motivos para no meterlo en la 2b: son 6 métodos con efectos sensibles (cambiar la contraseña o los roles de otro usuario) que necesitan su propio juego de tests y revisión de seguridad; **ningún rol inicial tiene la sección Usuarios**, así que no hay regresión ni bloqueo; la 2b ya deja el comportamiento seguro (el servidor sigue exigiendo Administrador para editar a otros y el botón se oculta). Además `/user/**` es «siempre permitida» en `ReglasAcceso`: abrirlo bien exige comprobar empresa del usuario destino (`usuarioDeEmpresa`) en cada método. Esfuerzo estimado: un PR pequeño de dev-backend-seguridad + dos plantillas.

## F2b.10 Riesgos y dudas
- **Base del PR:** la rama sale de la de #187 (sin fusionar). Abrir el PR de 2b **contra `master` solo cuando #187 esté fusionado** (o como PR encadenado contra `daily/2026-12-15-P134`) y hacer `git rebase origin/master` antes; si #187 cambia en revisión (p. ej. Juanma elige la opción (b) de P4), revisar F2b.4 y los criterios 12.
- **Conflictos con otros PR abiertos** en `left_side.html`, `listar.html`, `pedidolistar.html`, `pedidoform.html`, `factura/ver.html`: comprobar al empezar con `git diff --name-only origin/master...origin/<rama>` de los PR abiertos y anotar en el PR.
- **Ocultar no es proteger:** si un botón se olvida, el servidor da 403 (2a); si se oculta de más, un usuario pierde un atajo. Por eso los criterios 1 y 19 (Administrador y Usuario (antiguo) sin cambios visibles salvo QA 1) y la revisión con Playwright por rol.
- **`window.tienePermiso` depende de `admin_layout`:** todas las plantillas tocadas lo decoran (comprobado: `layout:decorate`/`layout:decorator`). Una plantilla que se cargue por AJAX sin layout no tendría el helper: usar `typeof window.tienePermiso === 'function' && …` y, si no existe, **mostrar** el botón (el servidor decide).
- **Cambios de casillas y sesiones abiertas (D6):** se aplican en el siguiente login; la pantalla lo avisa. Quien necesite un efecto inmediato debe desactivar al usuario o pedirle que salga.
- **Usuarios entre 2b y 2c:** si el superadministrador marca Usuarios a un rol no administrador, ese usuario podrá listar, dar de alta y dar de baja (no a Administradores), pero no editar a otros. La pantalla lo indica en la fila de Usuarios.
- **Asignar roles a usuarios reales:** tras desplegar la 2b ya se pueden asignar Tienda y Taller. Taller sigue viendo **todos** los pedidos del taller hasta #121 (filtro «solo mis pedidos»): avisarlo a Juanma en el PR.
- **Sin bloqueos.** P1–P5 se aplican por defecto (F2b.1) y anotarlo en el PR; cualquier respuesta distinta solo cambia condiciones de plantilla o casillas, no la estructura.

---

# Fase 2c — especificación (2026-12-17)

Rama `daily/2026-12-17-P134c` desde `origin/master` (2a y 2b fusionadas). La escribe dev-backend-seguridad haciendo de analista porque F2b.9 solo daba la recomendación. **Manda sobre F2b.9** donde difiera. Es la última fase de #134: lo que queda (filtro «solo mis pedidos» del joyero y paso de `ROLE_USER` a Tienda o Taller) es de #121.

## F2c.0 Objetivo
Que un usuario que **no es Administrador** pero tiene la sección **Usuarios · Crear / modificar** pueda editar a los usuarios de su empresa (datos, roles y contraseña) **sin poder darse ni dar a otros más privilegios de los que tiene**, y que el botón «Editar usuario» salga según ese permiso.

## F2c.1 Reglas (propuesta conservadora aplicada)
- **R1. Quién gestiona a otros.** El Administrador, a cualquier usuario de su empresa (como hoy). Un no administrador, solo con `SECCION_USUARIOS_MODIFICAR`; con solo «Ver» o solo «Crear» no edita a nadie.
- **R2. A quién.** Un no administrador solo gestiona a usuarios de **su empresa** que **no** tienen `ROLE_ADMIN` ni `ROLE_SUPER_ADMIN` y cuyos permisos de sección (los de sus roles activos en `permisos_rol`) están **todos incluidos** en los del actor («nadie por encima de él»). Ejemplo: una Tienda con Usuarios no edita a un «Contable» con Facturas y Configuración si ella no tiene esas secciones.
- **R3. Qué roles asigna.** Un no administrador nunca asigna `ROLE_ADMIN` ni `ROLE_SUPER_ADMIN`, ni un rol con algún permiso de sección que él no tenga. Vale en la ficha (`/user/updateProfile`) y en el alta (`/register`, `/api/users/crear-pendiente`). Los desplegables solo ofrecen los roles que puede asignar.
- **R4. Sus propios roles.** Un no administrador **no cambia sus propios roles** (se ignoran si los envía) ni su verificación en dos pasos; sí sus datos (usuario, email, nombre, apellidos) y su contraseña con la actual, como hoy.
- **R5. Verificación en dos pasos de otros.** Solo la cambia el Administrador (la casilla no se muestra a un no administrador y el servidor la ignora).
- **R6. Contraseña de otros.** Quien puede gestionar a un usuario (R1+R2) le pone contraseña nueva sin conocer la anterior (como hace hoy el Administrador). Si no puede, 403 y no cambia nada (antes, con `userId` y sin ser Administrador, la petición se aplicaba en silencio a la **propia** cuenta).
- **R7. Enlaces de activación.** Reenviar o copiar el enlace de un usuario pendiente exige poder gestionarlo (R2): un no administrador **nunca** obtiene el enlace de un Administrador pendiente (con él podría poner su contraseña).
- **R8. Multiempresa.** El usuario destino se busca siempre con la empresa del usuario autenticado (`TenantContext`); si es de otra empresa, 403 (ficha y contraseñas) o 404 (API de activación), también para el Administrador.
- **R9. Dar de baja** sigue como dejó la 2a (no administrador con Usuarios da de baja a cualquiera salvo a un Administrador).
- **R10. Permisos del actor** = los de su sesión (se recalculan al iniciar sesión, D6). No se toca `SecurityConfig` ni `ReglasAcceso`: `/user/**` sigue «siempre permitida» y la decisión está en el controlador.

## F2c.2 Criterios de aceptación
1. Una Tienda con Usuarios·Modificar abre la ficha de un usuario de su empresa que está por debajo (`/user/profile?userId=`) y ve el selector de roles con solo los roles que puede asignar (sin Administrador ni roles por encima).
2. Esa Tienda guarda datos y roles de ese usuario y le cambia la contraseña (AJAX y formulario).
3. Esa Tienda no abre, no guarda ni cambia la contraseña de un Administrador: 403 y nada cambia.
4. Esa Tienda no edita a un usuario con permisos que ella no tiene: 403.
5. Esa Tienda no asigna el rol Administrador a nadie (ficha, `/register`, `/api/users/crear-pendiente`): mensaje de error y nada se guarda.
6. Esa Tienda no asigna un rol con permisos que ella no tiene: «No puedes asignar el rol X: tiene permisos que tú no tienes.» y nada se guarda.
7. Esa Tienda no reenvía ni copia el enlace de activación de un Administrador pendiente (403); sí el de un usuario por debajo.
8. Nadie (ni el Administrador) abre, guarda ni cambia la contraseña de un usuario de otra empresa: 403.
9. Un Taller sin la sección Usuarios (y un rol con solo Usuarios·Ver) no edita a otros usuarios ni cambia sus contraseñas: 403; sigue editando su propio perfil y no puede cambiarse sus roles.
10. El Administrador sigue editando a cualquier usuario de su empresa, sus roles, su 2FA y su contraseña.
11. En `/users` el botón «Editar usuario» (y reenviar/copiar enlace en los pendientes) sale solo en las filas que el usuario puede editar (la suya siempre).
12. En `/superadmin/roles/{id}/permisos` desaparece «Editar a otros usuarios sigue reservado al Administrador.»; la fila de Usuarios explica la regla R2.

## F2c.3 Preguntas para Juanma (no bloquean; se aplica la propuesta)
- **Pregunta para Juanma P2c-1.** ¿Un no administrador con Usuarios puede editar a un usuario que tiene **más** permisos que él (R2)? **Propuesta aplicada:** no (si pudiera cambiarle la contraseña, entraría con sus permisos).
- **Pregunta para Juanma P2c-2.** ¿Puede activar o quitar la verificación en dos pasos de otros (R5)? **Propuesta aplicada:** no, solo el Administrador.
- **Pregunta para Juanma P2c-3.** ¿Dar de baja debería seguir también R2 (no dar de baja a quien está por encima)? **Propuesta aplicada:** se deja como la 2a (solo protege a los Administradores); cambiarlo es una línea.
