# P-134 — Arreglar la página de Roles (issue #134, prerrequisito de #121 y continuación de #115)

## Objetivo
Que exista una pantalla de Roles que funcione: que se puedan crear, editar, activar o desactivar y eliminar roles escribiendo el nombre en lenguaje normal ("Tienda"), y que esos roles se puedan asignar a los usuarios. Al terminar deben quedar creados los roles **Administrador**, **Tienda** y **Taller** que necesita #121, sin que ningún usuario actual pierda el acceso.

## Situación actual: por qué la página no funciona (verificado en el código)
Rutas relativas a `src/main/java/com/bolsadeideas/springboot/app/` y a `src/main/resources/`.

| # | Sitio | Problema |
|---|---|---|
| C1 | `util/AccessModeFilter.java:23-27` y `application.properties:6` | **Causa principal.** La instancia de empresas arranca con `app.access-mode=${APP_ACCESS_MODE:company}`. En modo `company`, el filtro responde **404** a cualquier ruta que empiece por `/admin/roles`. En modo `superadmin` (`application-superadmin.properties:3`), `isSuperadminPath` (líneas 35-43) solo deja pasar `/superadmin/**`, así que `/admin/roles` también da **404**. La página solo se puede abrir en modo `combined`, que no se usa en producción. |
| C2 | `SecurityConfig.java:41` frente a `templates/admin/shared/left_side.html:193` y `:214-219` | Aunque se quitara C1, sigue habiendo un desajuste. Seguridad exige `SUPER_ADMIN` para `/admin/roles/**`, pero el enlace "Roles" está dentro del menú "Administración", que solo se muestra con `hasRole('ADMIN') and !hasRole('SUPER_ADMIN')`. El administrador ve el enlace y recibe 403; el superadministrador puede entrar pero no ve el enlace. |
| C3 | `SecurityConfig.java:42` | El patrón `/roles/**` no corresponde a ningún controlador (nadie mapea `/roles`). Es código muerto. |
| C4 | `controllers/RoleController.java:27-36` | El rol se enlaza directamente sobre la entidad (`@ModelAttribute Role`). `@Valid` no sirve de nada porque `Role` no tiene anotaciones de validación. El `nombre` se guarda tal cual se escribe: "Tienda" se guarda sin `ROLE_`, y `User.getGrantedAuthorities()` (`models/entity/User.java:93-95`) lo convierte en una autoridad que `hasRole('TIENDA')` nunca reconoce. No se comprueba que el nombre sea único, aunque `RoleRepository.existsByNombre` (`models/dao/RoleRepository.java:18`) existe y no se usa. |
| C5 | `RoleController.java:34` | `successMessage` se mete en el `Model` justo antes de un `redirect:`, así que se pierde. No se usan *flash attributes*. |
| C6 | `RoleController.java:38-52` | `update` permite **renombrar cualquier rol**, también `ROLE_ADMIN` y `ROLE_SUPER_ADMIN`. Ese nombre está escrito tal cual en `AltaEmpresaService.java:51-52`, `SuperAdminController.java:101,140,166,204`, `UserController.java:60,95,121,138,166,196,241,282,334,358`, `HibernateFilterAspect.java:30`, `TenantFilter.java:55`, `SecurityConfig.java:109`, `CustomUserDetailsService.java:51` y `AdminDashboardController.java:29`. Renombrarlo deja la aplicación sin administradores. |
| C7 | `RoleController.java:54-59` | `deleteById` no comprueba nada. Si el rol tiene usuarios, salta la FK de `user_roles` y el usuario ve un error 500. Además deja borrar los roles del sistema. |
| C8 | `models/entity/Role.java:14` (`@Data`) y `:33-34` | `@ManyToMany(mappedBy="roles", fetch = EAGER) List<User> users`. Listar los roles carga **todos los usuarios de todas las empresas**, porque la colección no pasa por el `tenantFilter`. `@Data` genera un `hashCode` que depende de esa lista mutable, y los roles se guardan en el `HashSet<Role>` de `User.roles`. Ningún código usa `getUsers()` (comprobado con grep). |
| C9 | `models/entity/Role.java:23` y `:30` | `nombre` no tiene restricción `unique` ni longitud. El campo `estado` se guarda pero **no se tiene en cuenta**: `User.getGrantedAuthorities()` (`User.java:93-95`) concede todos los roles, estén activos o no. |
| C10 | `models/service/UserService.java:61-66` | Si falta `ROLE_ADMIN`, lo crea con `estado=false` (valor por defecto del `boolean`). Es muy probable que en producción haya roles del sistema con `estado=false`. Si se aplica "rol inactivo = sin permisos" sin corregir antes esos datos, **los administradores se quedan sin acceso**. |
| C11 | `templates/roles/roles.html` | Fallos de la plantilla:<br>- Línea 4: usa `layout:decorator`, que está obsoleto.<br>- Líneas 72-92: hay un `<form>` dentro de `<tr>` que abarca varias `<td>`, lo que es HTML inválido. El navegador saca el form de la tabla y, con DataTables Responsive, los campos acaban fuera del formulario.<br>- Línea 93: usa `confirm()`.<br>- Línea 34: el placeholder es `ROLE_USER`.<br>- Línea 113: los scripts solo se inicializan en `$(document).ready`, no en la navegación por AJAX.<br>- Línea 23: el acceso rápido "Usuarios" apunta a `/users`, que no existe en la instancia de superadministración.<br>- No sigue el aspecto común (cabecera en degradado, columna de acciones `all`, botones con `title`/`aria-label`). |
| C12 | `controllers/UserRegistrationRestController.java:80` | Alta de usuario desde `templates/user/create_user_with_role.html:168` (`/api/users/crear-pendiente`): **solo acepta `ROLE_USER` y `ROLE_ADMIN`**. Si se elige cualquier rol nuevo (Tienda, Taller), responde "Rol no permitido". |
| C13 | `UserController.java:179, 213, 224, 254, 332` | La ficha de usuario (`templates/user/profile.html:93`) ofrece `roleRepository.findAll()`, que incluye `ROLE_SUPER_ADMIN` y los roles inactivos. El guardado rechaza el superadmin (línea 241), pero la opción aparece. Las plantillas muestran `role.nombre`, es decir, el código técnico. |

Aislamiento por empresa: hoy los roles son **globales**. La tabla `roles` no tiene `empresa_id` y `Role` no tiene `@Filter`. Esta spec los mantiene globales (ver la pregunta 2). La asignación de roles sigue limitada a los usuarios de la propia empresa mediante `UserController.usuarioDeEmpresa(...)` y `UserRepository.findByIdAndEmpresaId`, que no cambian.

## Supuestos (se aplican si Juanma contesta "OK propuestas")
- **S1.** Solo el **superadministrador** gestiona el catálogo de roles, desde su panel (instancia `superadmin`). La página pasa a **`/superadmin/roles`**. El administrador de cada taller no ve la página, pero en la gestión de usuarios **asigna** los roles activos a sus usuarios.
- **S2.** Los roles son **comunes a todas las empresas** y no tienen `empresa_id`.
- **S3.** Los permisos de cada rol siguen **escritos en el código** (#121). En esta issue no hay casillas de permisos.
- **S4.** **Administrador** es el `ROLE_ADMIN` actual, al que solo se le da el nombre visible "Administrador". Se crean `ROLE_TIENDA` (Tienda) y `ROLE_TALLER` (Taller). `ROLE_USER` se mantiene con el nombre visible "Usuario (antiguo)" y sus usuarios no cambian: la migración a Tienda o Taller se decide en #121.
- **S5.** Un cambio de rol (activar o desactivar) afecta a cada usuario **la próxima vez que inicie sesión**.
- **S6.** El **código técnico** (`ROLE_X`) se genera al crear el rol y **no cambia nunca**, aunque se edite el nombre visible. Así no se rompen las reglas de seguridad ni las comprobaciones escritas en el código.
- **S7.** Roles del sistema, no editables en código ni estado y no eliminables: `ROLE_SUPER_ADMIN`, `ROLE_ADMIN`, `ROLE_USER`, `ROLE_TIENDA` y `ROLE_TALLER`. `ROLE_SUPER_ADMIN` **no aparece** en la página ni en las listas de asignación.

## Alcance
**Entra**
- Que la página se pueda abrir: ruta, seguridad, filtro de modo de acceso y menú (C1-C3).
- Alta con el código técnico generado, edición del nombre visible y la descripción, activar y desactivar, y eliminar con protecciones (C4-C7).
- Modelo `Role` saneado y datos iniciales de los roles (C8-C10).
- Que un rol inactivo no genere autoridades (C9).
- Plantilla nueva con el aspecto común (C11).
- Asignar cualquier rol activo (salvo el de superadministrador) desde el alta y la ficha de usuario, mostrando el nombre visible (C12-C13).
- Tests.

**No entra** (va en #121)
- Qué secciones y acciones permite cada rol: reglas de `SecurityConfig`, `sec:authorize` del menú y botones de los listados.
- Filtrar los pedidos del joyero por el empleado asignado.
- Migrar a los usuarios `ROLE_USER`.
- Permisos configurables desde la pantalla (casillas).
- Roles por empresa.

Nota importante para Juanma y para el jefe de proyecto: hasta que se haga #121, **Tienda y Taller tienen el mismo acceso que cualquier usuario no administrador**. Hoy la regla `anyRequest()` (`SecurityConfig.java:51`) deja entrar en clientes, pedidos y API a cualquier usuario autenticado. Esta issue solo crea los roles y la gestión.

## Criterios de aceptación
1. Con la instancia de superadministración (`app.access-mode=superadmin`), un usuario `SUPER_ADMIN` abre `GET /superadmin/roles` y recibe 200. El enlace "Roles" aparece en su menú (`left_side.html`, bloque `hasRole('SUPER_ADMIN')`).
2. `GET /superadmin/roles` responde 403 a un usuario `ADMIN` o `USER`, y un anónimo es redirigido a `/login`. En la instancia `company` responde 404 (lo hace `AccessModeFilter`). El enlace "Roles" **no aparece** en el menú "Administración" de las empresas.
3. `GET /admin/roles` ya no existe: devuelve 404 en las dos instancias. `SecurityConfig` deja de tener los patrones `/admin/roles/**` y `/roles/**`.
4. Al crear un rol con nombre visible "Tienda" se guarda `nombre = ROLE_TIENDA` y `etiqueta = Tienda`. "Personal de taller" se convierte en `ROLE_PERSONAL_DE_TALLER` y "Joyería" en `ROLE_JOYERIA`. La normalización pasa a mayúsculas, quita tildes y diéresis, convierte la ñ en N, cambia espacios y guiones por `_`, elimina el resto de caracteres y colapsa los `_` repetidos. Si alguien escribe el prefijo (`ROLE_tienda`), no se duplica.
5. No se puede crear un rol cuyo código ya exista (ignorando mayúsculas y tildes), ni uno con un nombre visible vacío o que se quede vacío al normalizarlo. El formulario muestra un mensaje claro y no da 500. En base de datos hay `UNIQUE` sobre `roles.nombre`.
6. Al editar se cambian el nombre visible, la descripción y el estado, pero **nunca el código**: aunque el POST traiga un parámetro `nombre`, se ignora.
7. Un rol del sistema (S7) no se puede desactivar ni eliminar. Su nombre visible y su descripción sí se pueden editar. Si se intenta por POST directo, se rechaza con un mensaje.
8. Un rol con usuarios asignados no se puede eliminar. El mensaje dice cuántos usuarios lo tienen ("No se puede eliminar: lo tienen N usuarios"). Nunca debe llegar a un error de FK ni a un 500.
9. Después de crear, editar, eliminar o recibir un error de negocio, la página vuelve al listado con el mensaje visible (*flash attributes*). Las confirmaciones usan `mostrarConfirmacion` y los avisos `mostrarMensaje`. No queda ningún `confirm()` ni `alert()` en la plantilla.
10. Un usuario con un rol desactivado no recibe esa autoridad: `User.getGrantedAuthorities()` solo devuelve los roles con `estado = true`. Los roles del sistema quedan activos tras la migración y el inicializador (criterio 12), así que ningún usuario actual pierde acceso.
11. En el alta de usuario (`/users/new` → `/api/users/crear-pendiente`) y en la ficha de usuario (`/user/profile`, `/user/edit/...`), el administrador de una empresa ve y puede asignar **todos los roles activos salvo `ROLE_SUPER_ADMIN`**, mostrados por su nombre visible. Asignar `ROLE_SUPER_ADMIN` o un rol inactivo por POST directo se rechaza.
12. Tras desplegar existen, activos y sin duplicar:
    - `ROLE_ADMIN` "Administrador";
    - `ROLE_TIENDA` "Tienda";
    - `ROLE_TALLER` "Taller";
    - `ROLE_USER` "Usuario (antiguo)";
    - `ROLE_SUPER_ADMIN` "Superadministrador".

    Lo garantizan el script SQL y el inicializador, que se puede ejecutar varias veces sin efecto. Las asignaciones de `user_roles` no cambian.
13. La pantalla sigue el aspecto común (ver dev-frontend) y funciona igual cuando se carga por navegación AJAX que cuando se carga completa.
14. Hay tests para cada punto de la sección "Pruebas" y el CI está en verde.

## Reparto

### dev-bd
1. **`models/entity/Role.java`**:
   - Sustituir `@Data` por `@Getter @Setter` y dejar `equals`/`hashCode` basados en `id` (o eliminar `hashCode`) para no depender de colecciones.
   - `nombre`: `@Column(length = 50, unique = true, nullable = false)`. Es el código técnico `ROLE_X`.
   - Nuevo `etiqueta`: `@Column(length = 60)`. Es el nombre visible.
   - Nuevo `sistema`: `@Column(nullable = false, columnDefinition = "boolean default false")`.
   - `estado`: añadir `columnDefinition = "boolean default true"`.
   - **Eliminar** la relación inversa `users` (C8; no tiene usos) o, como mínimo, pasarla a `LAZY` y quitarla de `toString`/`hashCode`.
   - Añadir el método `getNombreVisible()`, que devuelve `etiqueta` o, si está vacía, el `nombre` sin el prefijo `ROLE_`.
   - Quitar el `import org.springframework.transaction.annotation.Transactional` que no se usa.
2. **`models/dao/RoleRepository.java`**:
   - `Optional<Role> findByNombreIgnoreCase(String nombre)`.
   - `List<Role> findByEstadoTrueAndNombreNotOrderByEtiquetaAsc(String excluido)`, o una `@Query` equivalente, para los roles asignables.
   - `List<Role> findByNombreNotOrderBySistemaDescEtiquetaAsc(String excluido)` para la página.
   - Se mantiene `findByNombre`, que usan `UserService` y `AltaEmpresaService`.
   - `findByUsernameWithRoles` está duplicado en `UserRepository:43-44`: dejarlo tal cual, fuera de alcance.
3. **`models/dao/UserRepository.java`**: añadir `long countByRoles_Id(Long roleId)`. El recuento es global a propósito, porque el rol es global y lo usa solo el superadministrador. No se exponen datos de usuarios, solo el número.
4. **Nuevo `src/main/resources/db/migration/V1011__roles_catalogo.sql`** (PostgreSQL, se aplica a mano). V1010 queda reservado para la fase 2 de P-133; si el jefe de proyecto lo libera, se puede usar V1010. Pasos:
   - `ALTER TABLE roles ADD COLUMN IF NOT EXISTS etiqueta varchar(60)`.
   - `ALTER TABLE roles ADD COLUMN IF NOT EXISTS sistema boolean NOT NULL DEFAULT false`.
   - `UPDATE roles SET nombre = 'ROLE_' || upper(nombre) WHERE nombre NOT LIKE 'ROLE\_%'`, solo si no colisiona. Antes, **consulta de diagnóstico** de nombres sin prefijo y de duplicados por `upper(nombre)`. Si hay duplicados, el script se para y se avisa, para fusionarlos a mano reasignando `user_roles`.
   - `INSERT ... WHERE NOT EXISTS` de `ROLE_TIENDA` y `ROLE_TALLER`.
   - `UPDATE` de `etiqueta`, `sistema = true` y `estado = true` en los cinco roles del sistema (corrige C10).
   - `ALTER TABLE roles ADD CONSTRAINT uk_roles_nombre UNIQUE (nombre)`, solo si no existe.
   - **No tocar `user_roles`.**
   - En el PR, indicar que hay que ejecutarlo **antes** de desplegar el criterio 10.
5. Actualizar `docs/proyecto/bd.md`: columnas nuevas de `roles`, script V1011 y siguiente número libre.

### dev-backend
1. **Nuevo `models/service/RoleService.java`**, junto con su interfaz si se sigue el patrón `I...Service`. Contiene:
   - `String generarCodigo(String etiqueta)`: normalización del criterio 4 con `java.text.Normalizer`. Debe ser estática o de paquete para poder testearla.
   - `List<Role> listarGestionables()`: todos menos `ROLE_SUPER_ADMIN`, con el número de usuarios de cada uno (DTO o `Map<Long, Long>`).
   - `List<Role> asignables()`: activos y sin `ROLE_SUPER_ADMIN`.
   - `Role crear(String etiqueta, String descripcion, boolean estado)`: aplica el criterio 5 y lanza una excepción de negocio, por ejemplo `RoleValidacionException`.
   - `Role actualizar(Long id, String etiqueta, String descripcion, boolean estado)`: el código no cambia nunca (criterio 6) y en los roles del sistema no deja desactivar (criterio 7).
   - `void eliminar(Long id)`: rechaza los roles del sistema y los que tienen `countByRoles_Id > 0` (criterios 7 y 8).
   - `Set<Role> validarAsignables(Collection<Long> ids)`: lanza una excepción si algún id no existe, está inactivo o es `ROLE_SUPER_ADMIN`.
   - Constante con la lista de códigos del sistema (S7).
2. **Nuevo inicializador `models/service/RoleSeeder.java`** (`CommandLineRunner`, como `models/service/workshop/ChecklistSeeder.java`). Es idempotente y hace lo mismo que el script: crea los roles que falten, pone `sistema`, `estado` y `etiqueta` en los cinco roles del sistema, y no toca nada más. Sirve para entornos nuevos y para H2 en los tests.
3. **`controllers/RoleController.java`**:
   - Pasa a `@RequestMapping("/superadmin/roles")` (S1) y usa `RoleService`, no el repositorio.
   - `GET` → `roles/roles` con `roles`, `usuariosPorRol` y un `RoleForm` vacío.
   - `POST` (crear), `POST /update` y `POST /delete` usan un DTO **nuevo `models/dto/RoleForm.java`** (`id`, `etiqueta` con `@NotBlank @Size(max=60)`, `descripcion` con `@Size(max=255)`, `estado`). Nunca se enlaza la entidad (misma regla que P-117, Sonar S4684).
   - Cada POST redirige al `GET` con `RedirectAttributes.addFlashAttribute("successMessage"|"errorMessage", ...)` (C5).
   - Las excepciones de negocio se convierten en `errorMessage` y nunca en un 500.
4. **`SecurityConfig.java`**: eliminar `.antMatchers("/admin/roles/**").hasRole("SUPER_ADMIN")` (línea 41) y quitar `"/roles/**"` de la línea 42. La nueva ruta queda cubierta por `/superadmin/**` (línea 40). No se tocan más reglas (#121).
5. **`util/AccessModeFilter.java`**: mantener el bloqueo de `/admin/roles` en modo `company` (línea 24) por si queda algún enlace antiguo, o quitarlo, porque la ruta ya no existe y daría 404 igualmente. En modo `superadmin` no hace falta cambiar nada (`/superadmin/` ya está permitido).
6. **`models/entity/User.java:93-95`**: `getGrantedAuthorities()` filtra `Role::isEstado` (criterio 10). Revisar que `CustomUserDetailsService.java:51` siga detectando al superadministrador, que está activo por el seeder.
7. **`models/service/UserService.java:61-66`**: si falta `ROLE_ADMIN`, crearlo con `estado = true`, `sistema = true` y `etiqueta = "Administrador"`, o usar el seeder y lanzar una excepción como hace `AltaEmpresaService:52`.
8. **`controllers/UserRegistrationRestController.java:77-85`**: sustituir la lista blanca `ROLE_USER`/`ROLE_ADMIN` por `roleService.validarAsignables(dto.getRoles())` (C12).
9. **`controllers/UserController.java`**:
   - En las líneas 59-60, 85, 97-98, 179, 213, 224, 254 y 332, todas las listas `rolesList` pasan a `roleService.asignables()` (C13).
   - En las líneas 94-100 y 238-243, la validación usa `roleService.validarAsignables(...)`.
   - No se cambian las comprobaciones `isAdmin` ni el aislamiento por empresa (`usuarioDeEmpresa`).
10. Actualizar `docs/proyecto/backend.md`: `RoleController` pasa a `/superadmin/roles`, y se añaden `RoleService` y `RoleSeeder`.

### dev-frontend
1. **`templates/roles/roles.html`** (se rehace):
   - `layout:decorate="~{admin/admin_layout}"`, sin barra inicial.
   - Aspecto común, con `factura/listarFactura.html` como referencia: tarjeta con cabecera en degradado azul, icono `fa-user-shield` y título "GESTIÓN DE ROLES".
   - Barra de herramientas visible solo en escritorio. El único acceso rápido es "Nuevo rol" (`fa-plus`), que abre un **modal** de alta con Nombre visible, Descripción y Activo. En móvil, el mismo acceso con el mismo icono y texto en el `fab-menu`.
   - Se quita el enlace "Usuarios", porque `/users` no existe en la instancia de superadministración.
   - Debajo del campo de nombre, un texto de ayuda que muestra en vivo el código que se generará ("Código: ROLE_TIENDA"). Es solo informativo: el código real lo genera el servidor.
   - Tabla `table table-striped table-bordered datatable` con cabecera oscura y columnas Nombre, Código, Descripción, Usuarios, Estado (badge Activo/Inactivo) y Acciones. Acciones lleva `class="all"` y nunca `data-dt-control`.
   - La paginación la hace solo DataTables, a la derecha, porque son pocas filas y el servidor no pagina.
   - **Sin `<form>` dentro de `<tr>`** (C11). Cada fila tiene estos botones `btn btn-outline-* btn-sm` con `title` y `aria-label`, de 45×45 px en móvil:
     - Editar (azul, `fa-edit`): abre un modal de edición con un único form `POST /superadmin/roles/update`. El código se muestra en solo lectura.
     - Activar/Desactivar (verde/amarillo): POST con confirmación `mostrarConfirmacion`. Se oculta en los roles del sistema.
     - Eliminar (rojo, `fa-trash-alt`): `mostrarConfirmacion` y POST `/superadmin/roles/delete`. Se oculta en los roles del sistema y se deshabilita, con el `title` "Tiene N usuarios", si el rol tiene usuarios. El servidor también lo valida.
   - Los roles del sistema llevan un badge "Sistema".
   - Los mensajes `successMessage`/`errorMessage` se muestran con `mostrarMensaje`, o con el alert actual pero sin perderse.
   - Todos los forms llevan el token CSRF (`th:action` lo añade).
   - Los scripts se inicializan también en la carga AJAX, con el mismo mecanismo que usan las pantallas de los commits a5a5742 y 4f5792b, y sin registrar dos veces los manejadores.
   - IDs únicos.
2. **`templates/admin/shared/left_side.html`**:
   - Quitar el enlace "Roles" del menú "Administración" de empresa (líneas 214-219).
   - Añadir `<li><a th:href="@{/superadmin/roles}"><i class="fas fa-user-shield nav-icon"></i><p>Roles</p></a></li>` en el menú del superadministrador (líneas 252-258).
3. **Selectores de rol al asignar** (`templates/user/create_user_with_role.html:86-99`, `templates/user/profile.html:92-94`): mostrar `role.nombreVisible` como texto y mantener `role.id` como valor. Quitar de `create_user_with_role.html:95-97` la rama que pinta `ROLE_SUPER_ADMIN`, porque ya no llega en la lista. En `templates/user/list_users.html:65`, mostrar `role.nombreVisible`. `templates/user/assign_role.html:36` no tiene controlador que la use (comprobado con grep): no se toca.
4. Revisar con Playwright a 390 px y a 1600 px, compararla con `superadmin/empresas.html` y actualizar `docs/proyecto/frontend.md`.

## Pruebas (JUnit 5, H2 en memoria, `src/test/resources/application.properties`)
1. **Nuevo `src/test/java/.../models/service/RoleServiceTest.java`** (Mockito):
   - `generarCodigo`:
     - "Tienda" → `ROLE_TIENDA`;
     - "Personal de taller" → `ROLE_PERSONAL_DE_TALLER`;
     - "Joyería" → `ROLE_JOYERIA`;
     - "Diseño" → `ROLE_DISENO`;
     - "ROLE_tienda" → `ROLE_TIENDA`;
     - "  --  " lanza una excepción.
   - `crear` con un código existente lanza la excepción de negocio y no llama a `save`.
   - `actualizar` no cambia `nombre`.
   - `actualizar` con `estado=false` sobre un rol del sistema lanza una excepción.
   - `eliminar`:
     - de un rol del sistema lanza una excepción;
     - de un rol con `countByRoles_Id = 2` lanza una excepción con "2 usuarios" y no llama a `delete`;
     - de un rol libre llama a `delete`.
   - `validarAsignables` rechaza `ROLE_SUPER_ADMIN`, los roles inactivos y los ids inexistentes.
2. **Nuevo `src/test/java/.../models/entity/UserAuthoritiesTest.java`**: un usuario con `ROLE_ADMIN` activo y `ROLE_TIENDA` inactivo solo recibe la autoridad `ROLE_ADMIN` (criterio 10).
3. **Nuevo `src/test/java/.../models/service/RoleSeederJpaTest.java`** (`@DataJpaTest` con `@MockBean IUploadFileService`, patrón de `TenantIsolationJpaTest`):
   - Partiendo de `ROLE_ADMIN` con `estado=false` y un usuario asignado, ejecutar el seeder dos veces.
   - Resultado: cinco roles sin duplicados; `ROLE_ADMIN` activo, `sistema=true` y con etiqueta "Administrador"; el usuario conserva el rol.
   - Insertar un segundo `ROLE_TIENDA` falla por la restricción `UNIQUE`.
4. **Nuevo `src/test/java/.../controllers/RoleControllerTest.java`** (MockMvc *standalone*, patrón de `PresupuestoControllerBindingTest`):
   - `POST /superadmin/roles` con `etiqueta=Tienda` → redirección a `/superadmin/roles` y *flash* `successMessage`.
   - Con un duplicado → *flash* `errorMessage` y no hay 500.
   - `POST /delete` de un rol en uso → *flash* `errorMessage`.
   - Un POST con `nombre=ROLE_HACK` en `update` no cambia el código (se verifica el argumento pasado al servicio).
5. **Nuevo `src/test/java/.../controllers/RoleSecurityTest.java`**: `@WebMvcTest(RoleController.class)` + `@Import(SecurityConfig.class)` + `@TestPropertySource(properties = "app.access-mode=superadmin")`, con `@MockBean` de `RoleService`, `EmpresaRepository`, `UserRepository` y de lo que pida el arranque de `TwoFactorAuthenticationFilter`. Casos:
   - `@WithMockUser(roles="SUPER_ADMIN")` → 200 en `GET /superadmin/roles`.
   - `roles="ADMIN"` → 403.
   - `roles="USER"` → 403.
   - Anónimo → redirección a login.

   Si el *slice* no arranca por dependencias de `MvcConfig` u otros `WebMvcConfigurer`, el desarrollador lo documenta en el PR y deja al menos el test del criterio 2 en `AccessModeFilterTest`. **No** hay que basarse en `SpringBootDataJpaApplicationTests`: es JUnit 4 (`org.junit.Test`) y con la configuración actual de Surefire probablemente no se ejecuta.
6. **Ampliar `src/test/java/.../util/AccessModeFilterTest.java`**:
   - En modo `superadmin`, `/superadmin/roles` pasa.
   - En modo `company`, `/superadmin/roles` y `/admin/roles` dan 404.
7. **Ampliar o crear `src/test/java/.../controllers/UserRolesAsignablesTest.java`** (Mockito, patrón de `UserTenantAccessTest`):
   - `createUserForm` pone en `rolesList` el resultado de `roleService.asignables()`.
   - `UserRegistrationRestController.crearPendiente` con un id de `ROLE_TALLER` activo crea el usuario con ese rol.
   - Con `ROLE_SUPER_ADMIN` o un rol inactivo responde 400.
8. Si el jefe de proyecto añade un test de plantillas (patrón de `FacturaListadoTemplatesTest`), comprobar que `roles/roles.html` se renderiza con un rol del sistema y uno normal, y que no contiene `confirm(`.

Ejecución: `mvn -B -ntp test`. Para iterar: `mvn test -Dtest=RoleServiceTest,RoleControllerTest,RoleSecurityTest,RoleSeederJpaTest,UserAuthoritiesTest,AccessModeFilterTest`.

## Riesgos y dudas
- **Datos de producción (C10):**
  - Lo más delicado es aplicar el criterio 10 sin haber activado antes los roles del sistema. El orden obligatorio es: script V1011 (o seeder), después despliegue y después comprobar que se puede entrar con un administrador.
  - En el PR hay que incluir las consultas de diagnóstico: roles con `estado=false`, nombres sin `ROLE_` y duplicados.
  - Si hay nombres duplicados, la restricción `UNIQUE` no se puede crear y habrá que fusionarlos a mano. Ese paso puede requerir que Juanma ejecute el SQL.
- **Roles nuevos sin permisos:** un rol creado desde la página, distinto de los cinco del sistema, no da ningún permiso específico. Un usuario que solo tenga ese rol entra hoy como cualquier no administrador (por `anyRequest`). Lo corrige #121. La página puede mostrar un aviso ("Los permisos de cada rol se configuran en el código").
- **`ROLE_USER` sin prefijo u otros nombres antiguos:** `UserController.java:138,196,282,334,358` acepta `ADMIN` y `ROLE_ADMIN`, señal de que pudo haber roles sin prefijo. El script normaliza a `ROLE_`. Si existía `ADMIN` además de `ROLE_ADMIN`, hay que fusionarlos a mano.
- **Sesiones abiertas:** las autoridades se calculan al iniciar sesión (S5), así que desactivar un rol no expulsa a quien ya está dentro.
- **Compilación en la nube:** las sesiones en la nube no compilan (T-009), así que la referencia es el CI de GitHub Actions.
- **Orden respecto a #121:** esta issue deja preparados los códigos `ROLE_TIENDA` y `ROLE_TALLER` para que #121 use `hasRole('TIENDA')` y `hasRole('TALLER')` en `SecurityConfig` y en el menú.
- No hay bloqueos técnicos. Si Juanma no acepta S1/S2 (por ejemplo, si quiere roles por empresa), cambian el modelo de datos (`empresa_id` y `@Filter` en `Role`) y la seguridad, y hay que rehacer esta spec antes de empezar.

## Preguntas para Juanma
1. **¿Quién gestiona los roles?** Propuesta: solo tú, como superadministrador, desde tu panel (Roles en el menú de superadmin). El administrador de cada taller no ve la página, pero asigna los roles a sus usuarios desde la gestión de usuarios.
2. **¿Roles comunes o por taller?** Propuesta: comunes a todas las empresas (Administrador, Tienda, Taller). Ningún taller puede inventarse los suyos.
3. **¿Casillas de permisos por sección en la pantalla?** Propuesta: no. Los permisos de los tres roles quedan fijados en el código en #121, que es mucho menos trabajo. Si más adelante hace falta, se hace como encargo aparte.
4. **¿"Administrador" es el rol de administrador actual?** Propuesta: sí. Se le cambia solo el nombre que se ve, y se crean nuevos únicamente Tienda y Taller.
5. **Usuarios que hoy tienen el rol "usuario" normal:** propuesta: en este encargo no se tocan (se verá como "Usuario (antiguo)"). Se decide en #121 si pasan a Tienda o a Taller.
6. **Al desactivar un rol:** propuesta: los usuarios que lo tienen pierden esos permisos la próxima vez que inicien sesión, no al instante.
7. **Roles que no se pueden borrar ni desactivar:** propuesta: Superadministrador, Administrador, Tienda, Taller y Usuario (antiguo). Sí se puede cambiar su descripción y el nombre que se ve.
