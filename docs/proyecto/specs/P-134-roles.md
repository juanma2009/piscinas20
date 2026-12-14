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
