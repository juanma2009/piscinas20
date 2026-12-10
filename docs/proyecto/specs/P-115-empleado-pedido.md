# P-115: asignar el pedido a un joyero de la empresa (issue #115, backlog T-007)

## Objetivo
Al crear o editar un pedido, quien lo da de alta (jefe de taller o dependienta) **asigna el pedido a un joyero** eligiéndolo en un desplegable con los usuarios activos de su empresa. Por defecto aparece seleccionado el usuario que ha iniciado sesión. Los pedidos antiguos conservan el nombre que tenían, como "Anselmo". El pedido guarda también **quién** es el joyero asignado (su id de usuario), para que #121 pueda filtrar "mis pedidos" sin depender del nombre.

## Decisiones de Juanma (comentario del issue #115)
- **P1 (aceptada):** desplegable con los usuarios de la empresa y el usuario logueado preseleccionado, también en las altas. Desaparece el campo de solo lectura.
- **P2 (aceptada):** cuentan todos los usuarios activos de la empresa, salvo el superadmin.
- **Aclaración:** el campo sirve para asignar el pedido a un joyero. Las restricciones por rol (solo jefe de taller o tienda crean pedidos; cada joyero ve solo sus pedidos asignados) van en **#121 Roles**. #115 no espera a #121, pero debe dejarlo **preparado para filtrar por empleado asignado**.

## Decisión del analista: guardar el id del usuario asignado
**Sí, se guarda.** Se añade una columna nueva y opcional, `pedido.empleado_usuario_id`, además del texto `pedido.empleado` que ya existe. Motivos:
- Filtrar por nombre no sirve para #121: dos usuarios pueden llamarse igual, un usuario puede cambiar de nombre y el texto no distingue entre empresas.
- La columna admite valores vacíos, así que los pedidos actuales siguen funcionando. Su texto `empleado` no se toca, de modo que "Anselmo" se sigue viendo y se muestra como "(histórico)" en la edición.
- Es una columna `Long` simple, sin relación JPA con `User`. `RestPedidoController` devuelve `Page<Pedido>` en JSON, y una relación con `User` serializaría un proxy de Hibernate y datos del usuario, incluida la contraseña cifrada. Con un `Long` en el JSON solo aparece un número.
- El texto `empleado` se sigue rellenando con el nombre visible del joyero en el momento de la asignación. `pedidover.html`, los listados y los informes no cambian.
- Script: **`V1016__pedido_empleado_usuario.sql`**. Se ha añadido a las reservas de `docs/proyecto/bd.md`.

## Situación actual (verificada en el código, rama `claude/beautiful-edison-cw8l5e`)
Rutas Java relativas a `src/main/java/com/bolsadeideas/springboot/app/`.

| Sitio | Qué hace hoy |
|---|---|
| `models/entity/Pedido.java:68` | `private String empleado;`: texto libre, sin id de usuario. La entidad usa `@Data` (Lombok, línea 16), tabla `PEDIDO`, y lleva `@Filter tenantFilter` (línea 22). |
| `controllers/PedidoController.java:316-338` (`GET /pedidos/form`) | En las líneas 323-324 hace `pedido.setEmpleado(obtenerNombreEmpleadoLogueado())` y en la 330 añade `model.put("empleadoLogueado", ...)`. |
| `controllers/PedidoController.java:347-374` (`GET /pedidos/form/{clienteId}`) | Hace lo mismo en las líneas 360-361 y 367. |
| `controllers/PedidoController.java:381-~440` (`GET /pedidos/copiar/{id}`) | Hace lo mismo en las líneas 406-407 y 415. La copia no hereda el empleado del original. |
| `controllers/PedidoController.java:482-514` `actualizarPedidoExistente(...)` | Recibe `String empleado` y en la línea 497 hace `setEmpleado(empleado)` **sin validar**. |
| `controllers/PedidoController.java:536-~680` `POST /pedidos/form` (`guardar`) | En la línea 553 recibe `@RequestParam empleado`. En una edición (líneas 600-604) lo pasa a `actualizarPedidoExistente`. En un alta (línea 632, `guardarNuevoPedido`) el valor llega por binding sobre el `Pedido` en sesión (`@SessionAttributes`, línea 50). **No se valida nada en servidor.** |
| `controllers/PedidoController.java:728-734` `obtenerNombreEmpleadoLogueado()` | Devuelve `CustomUserDetails.getNombreCompleto()` (`models/service/CustomUserDetails.java:56-63`): "nombre apellido", solo "nombre" o, si no hay nombre, el `username`. |
| `controllers/PedidoController.java:1086-~1150` (`/pedidos/formEditar/{id}`) | En las **líneas 1128-1130** están `List<String> empleado = List.of("Anselmo"); //TODO` y `model.put("empleado", empleado)`. **Ninguna plantilla usa ese atributo.** En las líneas 1094 y 1098 redirige a `redirect:pedido/listar`, sin barra; es deuda aparte y queda fuera de alcance. |
| `templates/pedido/pedidoform.html:361-382` | En pedido nuevo o copia, `<input readonly th:value="${empleadoLogueado}">` (líneas 366-376). En pedido existente, `<input type="text" name="empleado">`, que es texto libre (líneas 378-380). |
| `templates/pedido/pedidoform.html:1672-1760` | El JS copia todas las claves del `FormData` salvo `files`, así que un campo nuevo se envía solo. En la línea 1867, cuando la respuesta es 400, prepara un mensaje genérico que no lee `error` de la respuesta JSON, y **no lo muestra**: el `alert` de la línea 1889 está comentado y solo se rehabilita el botón. |
| `templates/pedido/pedidover.html:716-717` | Solo muestra `${pedido.empleado}`. No cambia. |
| `models/service/PedidoServiceImpl.java:214, 525` | `new Pedido()` en `obtenerUltimoNumeroPedido` y `crearPedidoTemporal`. No asignan empleado y no cambian. |

Usuarios y empresa:
- `models/dao/UserRepository.java`. `findByEmpresaId` (líneas 27-28) trae empresa y roles, pero **no filtra los activos**. `findActiveUsersByEmpresa` (líneas 42-43) está paginado y no trae roles. No hay ninguna consulta que encaje sin cambios.
- `models/entity/User.java`. Tabla `users` con `@Filter tenantFilter` (línea 21). Campos: `active` (línea 34), `status` (`UserStatus`, `EnumType.STRING`, por defecto `ACTIVO`, líneas 52-54), `nombre`, `apellido`, `username`, `empresa` (LAZY, líneas 56-58) y `roles` (EAGER, `user_roles`, líneas 63-67).
- `util/TenantContext.java`. `requireTenant()` lanza `AccessDeniedException` si no hay empresa. Es el patrón que ya usan `UserService` (líneas 107 y 113) y `PedidoServiceImpl.empresaActual()`.
- `CustomUserDetails` **no expone el id del usuario**. Se crea en `models/service/CustomUserDetailsService.java:60`. Para saber qué usuario ha iniciado sesión se compara `username` (`auth.getName()`) con la lista de usuarios de la empresa, así que no hace falta tocar el principal. Hay `spring-session-core` en el `pom.xml` y cambiar una clase que se guarda en la sesión es arriesgado.
- `UserController:60,95,121,241` ya excluye `ROLE_SUPER_ADMIN` de los listados de empresa.
- `spring.jpa.open-in-view=false` y `ddl-auto=update` en `application.properties`. En los tests se usa `create-drop` (`src/test/resources/application.properties:11`).

## Alcance
**Entra:**
- La columna `empleado_usuario_id`, su script V1016 y el relleno de los pedidos existentes cuando se puede hacer sin ambigüedad.
- Un desplegable de joyeros (usuarios activos de la empresa) en alta, alta con cliente, copia y edición, con preselección.
- Conservar los valores históricos.
- Validación en servidor.
- Mostrar en el formulario el mensaje de error que devuelve el servidor.
- Tests.

**No entra:** se deja para #121 o como deuda aparte.
- Roles nuevos (joyero, jefe de taller, tienda).
- Restringir quién crea pedidos.
- Filtrar listados por joyero asignado: #121 usará la columna y el índice que se crean aquí.
- Cambiar `pedidover.html`, los listados, `RestPedidoController` o los informes `.jrxml`.
- Los `redirect:pedido/listar` sin barra de `editar()`.

## Reglas de comportamiento
- **R1. Joyeros asignables** de la empresa `TenantContext.requireTenant()`. Son los usuarios con:
  - `empresa.id` igual al de la empresa del usuario;
  - `active = true`;
  - `status` igual a `ACTIVO` o `null`;
  - sin el rol `ROLE_SUPER_ADMIN`.

  Valen `ROLE_ADMIN` y `ROLE_USER`. Esta regla se calcula en un único método de servicio, para que #121 pueda limitarla a los joyeros cambiando solo ese punto.
- **R2. Nombre visible** (`User.getNombreVisible()`). Sigue la misma regla que `CustomUserDetails.getNombreCompleto()`, para que los pedidos que ya están guardados con el usuario logueado sigan coincidiendo. Las opciones se ordenan alfabéticamente sin distinguir mayúsculas. Si dos usuarios tienen el mismo nombre visible, la etiqueta pasa a ser "Nombre (username)", pero en `pedido.empleado` se guarda solo el nombre visible.
- **R3. Valor que se envía.** El `<select>` se llama `empleadoUsuarioId` y el `value` de cada opción es el **id del usuario**. El campo de texto `empleado` deja de enviarse: el servidor lo rellena siempre.
- **R4. Preselección:**
  - **Alta, alta con cliente y copia:** el usuario logueado si es asignable. Si no lo es (por ejemplo, el superadmin), sale seleccionada una primera opción vacía, "— Selecciona joyero —".
  - **Edición:**
    - si el pedido tiene `empleadoUsuarioId` y ese usuario es asignable, sale seleccionado;
    - si tiene `empleadoUsuarioId` de un usuario que ya no es asignable (bloqueado, inactivo o de baja), se añade al principio una opción con `value` igual a ese id y la etiqueta "`<pedido.empleado>` (histórico)", seleccionada;
    - si no tiene id pero sí texto (por ejemplo, "Anselmo"), se añade al principio una opción con **`value=""`** y la etiqueta "Anselmo (histórico)", seleccionada;
    - si no tiene ni id ni texto, sale seleccionado el usuario logueado si es asignable.
- **R5. Validación en el alta** (también en la copia), en `POST /pedidos/form` sin `npedido` existente. Lo que llega por binding sobre el `Pedido` en sesión **no se tiene en cuenta**: el servidor fija siempre los dos campos.
  - Si `empleadoUsuarioId` está vacío, se asigna el usuario logueado si es asignable. Si no lo es, se responde `400` con `{"error": "Selecciona el joyero asignado"}`.
  - Si `empleadoUsuarioId` es el id de un usuario asignable de la empresa, se guardan `empleadoUsuarioId` y `empleado = getNombreVisible()`.
  - Con cualquier otro valor (id de otra empresa, inexistente, bloqueado o que no es numérico) se responde `400` con `{"error": "Empleado no válido para esta empresa"}` y no se crea nada.
- **R6. Validación en la edición.** Se valida **antes** de cambiar ningún campo de `pedidoExistente`.
  - Si `empleadoUsuarioId` está vacío, se conservan `empleado` y `empleadoUsuarioId` tal como estaban. Es el caso del histórico "Anselmo".
  - Si coincide con el `empleadoUsuarioId` que ya tenía el pedido, se conservan los dos campos sin cambios, aunque ese usuario ya no sea asignable.
  - Si es el id de un usuario asignable de la empresa, se guardan el id y el nombre visible.
  - Con cualquier otro valor se responde `400` con `{"error": "Empleado no válido para esta empresa"}`, el pedido no se modifica y no se envía SMS.
- **R7. Preparado para #121.**
  - Todos los pedidos que se crean o reasignan a partir de ahora tienen `empleado_usuario_id`.
  - Los antiguos se rellenan en V1016 cuando el nombre coincide sin ambigüedad.
  - Existe un índice `(empresa_id, empleado_usuario_id)`.
  - #121 solo tendrá que añadir la consulta en `PedidoDao`.

## Criterios de aceptación
1. La tabla `pedido` tiene la columna `empleado_usuario_id BIGINT NULL` con FK a `users(id)` `ON DELETE SET NULL` y el índice `(empresa_id, empleado_usuario_id)`. `V1016__pedido_empleado_usuario.sql` se puede ejecutar dos veces sin error.
2. V1016 rellena `empleado_usuario_id` solo en los pedidos donde se cumplen tres condiciones:
   - todavía no tienen valor;
   - su `empleado` coincide (sin espacios a los lados) con el nombre visible de **exactamente un** usuario;
   - ese usuario es de la **misma empresa** que el pedido.

   En los demás casos, como "Anselmo" o nombres ambiguos, la columna se queda vacía y el texto `empleado` no se modifica.
3. En `GET /pedidos/form`, `/pedidos/form/{clienteId}`, `/pedidos/copiar/{id}` y `/pedidos/formEditar/{id}`, el modelo incluye `empleados` (lista de opciones) **solo con usuarios de la empresa del usuario logueado** que cumplen R1. Con dos empresas A y B, un usuario de A nunca ve usuarios de B.
4. La lista no incluye usuarios con `active = false`, con `status` `BLOQUEADO` o `PENDIENTE_ACTIVACION`, ni con `ROLE_SUPER_ADMIN`. Sí incluye usuarios con `ROLE_ADMIN`, con `ROLE_USER` y con `status = null`.
5. En las tres altas, la opción del usuario logueado sale seleccionada. Si se guarda sin tocar el campo, el pedido queda con `empleado_usuario_id` igual al id del usuario logueado y `empleado` igual a su nombre visible.
6. En un alta se puede elegir otro joyero de la empresa. El pedido se guarda con el id y el nombre de ese joyero.
7. En un `POST /pedidos/form` (alta o edición) con `empleadoUsuarioId` de un usuario de **otra empresa**, el servidor responde 400 con `"Empleado no válido para esta empresa"` y no llama a `pedidoService.save`. En una edición, el pedido sigue igual.
8. En la edición de un pedido antiguo con `empleado = "Anselmo"` y `empleado_usuario_id` vacío, aparece la opción "Anselmo (histórico)" seleccionada y con `value=""`. Si se guarda sin cambios, el pedido sigue con `empleado = "Anselmo"` y `empleado_usuario_id` vacío.
9. En la edición de un pedido asignado a un usuario que después se ha bloqueado, aparece "`<nombre>` (histórico)" seleccionado. Si se guarda sin cambios, se conservan el id y el nombre.
10. En la edición de un pedido sin empleado, sale seleccionado el usuario logueado.
11. Cuando el servidor responde 400, el formulario muestra el texto de `error` de la respuesta (por ejemplo, "Empleado no válido para esta empresa") en el modal `mostrarMensaje`, no el mensaje genérico.
12. Desaparecen `List.of("Anselmo")`, su TODO y `model.put("empleado", ...)` de `PedidoController`. No queda ningún literal "Anselmo" en `src/main`.
13. `pedidover.html` sigue mostrando `pedido.empleado` sin cambios. El JSON de `RestPedidoController` solo añade el campo numérico `empleadoUsuarioId`.
14. `mvn test` pasa en local (H2) y el CI de GitHub Actions (`.github/workflows/ci.yml`) termina en verde.

## Reparto

### dev-bd
1. **`src/main/resources/db/migration/V1016__pedido_empleado_usuario.sql`** (nuevo, idempotente, para PostgreSQL). Se aplica a mano en producción: hay que indicarlo en el PR. Debe hacer lo siguiente:
   - Añadir la columna `empleado_usuario_id BIGINT NULL` a `pedido` (`ADD COLUMN IF NOT EXISTS`).
   - Añadir la FK con nombre `fk_pedido_empleado_usuario` a `users(id)` `ON DELETE SET NULL`, creándola solo si no existe. `UserService.deleteUserById` no debe fallar por tener pedidos asignados.
   - Crear el índice `idx_pedido_empresa_empleado` sobre `(empresa_id, empleado_usuario_id)` (`IF NOT EXISTS`).
   - Rellenar los pedidos existentes según el criterio 2. El nombre visible se calcula en SQL con la misma regla que R2:
     - si `nombre` no está en blanco y `apellido` tampoco, `nombre || ' ' || apellido`;
     - si solo hay `nombre`, `nombre`;
     - si no hay nombre, `username`.

     Se compara con `trim(pedido.empleado)` y se filtra por `u.empresa_id = p.empresa_id`. Solo se actualiza cuando hay una única coincidencia, y siempre con `WHERE p.empleado_usuario_id IS NULL`. En el relleno **sí** entran usuarios inactivos o bloqueados: el pedido sigue siendo suyo, aunque en el formulario salga como "(histórico)".
   - Al principio, un comentario: "P-115 / #115. Preparado para #121: filtrar pedidos por joyero asignado".
2. **`models/entity/Pedido.java`**: junto a `empleado` (línea 68), añadir `@Column(name = "empleado_usuario_id") private Long empleadoUsuarioId;`. Es un `Long` simple, sin `@ManyToOne` (ver "Decisión"). Lombok `@Data` genera los accesores.
3. **`docs/proyecto/bd.md`**:
   - mover V1016 de "Reservados" a la lista de scripts cuando se fusione;
   - documentar la columna en el apartado de `PEDIDO`, o crear el apartado si no existe;
   - añadir el test nuevo a "Tests de datos".
4. Revisar la consulta nueva de `UserRepository` (la escribe dev-backend).

### dev-backend
1. **`models/dao/UserRepository.java`**: añadir `List<User> findAsignablesByEmpresaId(Long empresaId)` con `@Query`. Usa `SELECT DISTINCT` con `LEFT JOIN FETCH u.roles` y filtra:
   - `u.empresa.id = :empresaId`;
   - `u.active = true`;
   - `u.status` `null` o `ACTIVO`.

   El filtro por empresa va **explícito** en la consulta y no depende de `tenantFilter`. La exclusión del superadmin se hace en el servicio.
2. **`models/entity/User.java`**: añadir `@Transient public String getNombreVisible()` con la regla R2. Opcional: que `CustomUserDetails.getNombreCompleto()` reutilice la misma lógica, con un método estático compartido, para que no se desincronicen.
3. **`models/dto/OpcionEmpleado.java`** (nuevo). Clase simple o `record`, porque el proyecto usa Java 17. Campos:
   - `Long id`: `null` solo en el histórico sin usuario;
   - `String etiqueta`;
   - `boolean historico`;
   - `boolean seleccionada`.
4. **`models/service/EmpleadoPedidoService.java`** (nuevo, `@Service`). Es el único punto con la lógica de R1-R6, para que #121 la cambie en un solo sitio. Métodos propuestos:
   - `List<User> asignablesEmpresaActual()`: usa `TenantContext.requireTenant()` y `findAsignablesByEmpresaId`, excluye a quien tiene `ROLE_SUPER_ADMIN` y ordena según R2.
   - `List<OpcionEmpleado> opcionesParaAlta(String usernameLogueado)` y `List<OpcionEmpleado> opcionesParaEdicion(Pedido pedido, String usernameLogueado)`: R2 (etiquetas de nombres repetidos) y R4.
   - `void asignarEnAlta(Pedido pedido, String empleadoUsuarioIdRecibido, String usernameLogueado)`: R5. Si el valor no es válido, lanza una excepción propia (por ejemplo, `EmpleadoNoValidoException`, un `RuntimeException` con el mensaje para el usuario).
   - `void validarYAsignarEnEdicion(Pedido existente, String empleadoUsuarioIdRecibido)`: R6. Lanza la misma excepción **antes de tocar** el pedido.
   - El id recibido llega como `String` y se convierte de forma segura: si no es numérico, se rechaza. El nombre del usuario logueado se obtiene de `SecurityContextHolder` (`auth.getName()`).
5. **`controllers/PedidoController.java`**:
   - Inyectar `EmpleadoPedidoService` junto al resto de `@Autowired` (líneas 54-88).
   - Altas (líneas 323-324, 360-361 y 406-407): sustituir `setEmpleado(obtenerNombreEmpleadoLogueado())` por `model.put("empleados", empleadoPedidoService.opcionesParaAlta(...))`. **Se elimina `empleadoLogueado`** (líneas 330, 367 y 415), porque la plantilla deja de usarlo. Hay que comprobarlo con un grep en `templates/`. En la copia no se hereda el empleado del original: se mantiene el comportamiento actual de "alta = usuario logueado".
   - `editar()`: sustituir las **líneas 1128-1130** por `model.put("empleados", empleadoPedidoService.opcionesParaEdicion(pedido, ...))`.
   - `guardar()`:
     - cambiar `@RequestParam(name = "empleado")` (línea 553) por `@RequestParam(name = "empleadoUsuarioId", required = false) String empleadoUsuarioId`;
     - en una edición, llamar a `validarYAsignarEnEdicion(pedidoExistente, empleadoUsuarioId)` **antes** de `actualizarPedidoExistente` (líneas 600-604);
     - en un alta, llamar a `asignarEnAlta(pedido, empleadoUsuarioId, ...)` antes de `guardarNuevoPedido` (línea 632);
     - capturar `EmpleadoNoValidoException` y devolver `ResponseEntity.badRequest().body(Map.of("error", e.getMessage()))`. Tiene que capturarse antes del `catch` genérico del método, para que no acabe como 500.
   - `actualizarPedidoExistente` (líneas 482 y 497): quitar el parámetro `empleado` y la línea `setEmpleado`.
   - `obtenerNombreEmpleadoLogueado()` (líneas 728-734): eliminarlo si deja de usarse.
6. **`docs/proyecto/backend.md:180`**: quitar "Empleado fijo 'Anselmo' en `PedidoController` (T-007)" de la deuda y documentar `EmpleadoPedidoService` en la sección de servicios. Indicar que es el punto que #121 debe ampliar.

### dev-frontend
1. **`templates/pedido/pedidoform.html:361-382`**: sustituir los dos `<input>` por **un único** `<select id="empleadoUsuarioId" name="empleadoUsuarioId" class="form-control">`, igual en alta, copia y edición, con etiqueta "Joyero asignado".
   - Cada opción se construye a partir de `${empleados}`:
     - `th:value`: el `id`, o la cadena vacía si `id` es `null`. Hay que forzar `''` de forma explícita, para que el HTML lleve `value=""` y el navegador no envíe la etiqueta como valor;
     - `th:text`: la `etiqueta`, con el sufijo " (histórico)" si `historico`;
     - `th:selected`: `seleccionada`.
   - La opción vacía "— Selecciona joyero —" la incluye el servidor en la lista solo cuando corresponde (R4). La plantilla no la añade.
   - Texto de ayuda: "Por defecto, el usuario en sesión".
   - Quitar el icono de candado y el estilo de solo lectura.
   - Si en esta pantalla se aplica Select2 a los `select`, comprobar que también se inicializa al cargar la página por AJAX (navegación SPA).
2. **Mismo fichero, manejo de errores del `$.ajax` (líneas ~1852-1890):** hoy el error no se muestra, porque el `alert` de la línea 1889 está comentado. Hay que mostrar `errorMessage` y `detalleError` con `mostrarMensaje`. En el 400, si la respuesta JSON trae `error`, se usa ese texto como detalle; si no, se mantiene el genérico. Nunca `alert()`.
3. **Aspecto común** (regla de `.claude/agents/dev-frontend.md`): el campo va en la misma fila y con la misma rejilla (`col-md-4 form-group`) que "Nº Pedido". En esta tarea no se cambian ni la barra de herramientas ni los accesos rápidos del formulario. Revisar con Playwright a 390 px y a 1600 px que el desplegable no se desborda en móvil y que se ve igual que los otros `select` del bloque "Información general".
4. **`docs/proyecto/frontend.md`**: anotar el cambio del campo empleado en el formulario de pedido.

## Pruebas (JUnit 5, H2 en memoria, `src/test/resources/application.properties`)
Rutas relativas a `src/test/java/com/bolsadeideas/springboot/app/`.

1. **Nuevo `models/dao/UserAsignablesJpaTest.java`**: `@DataJpaTest` siguiendo el patrón de `models/service/TenantIsolationJpaTest.java` (con los mismos `@MockBean`). Los roles se crean con `RoleRepository`.
   - **Escenario:**
     - empresas A y B;
     - en A: un usuario activo `ROLE_USER`, un `ROLE_ADMIN`, uno con `active=false`, uno `BLOQUEADO`, uno `PENDIENTE_ACTIVACION` y uno con `status=null`;
     - en B: un usuario activo.
   - **Comprobar:**
     - `findAsignablesByEmpresaId(A)` devuelve exactamente el activo, el admin y el de `status=null` de A;
     - `findAsignablesByEmpresaId(B)` no contiene ningún usuario de A, y al revés (**aislamiento por empresa**).
   - **Persistencia de `Pedido`:**
     - un `Pedido` con `empleadoUsuarioId` se guarda y se relee con el mismo valor;
     - un `Pedido` antiguo con `empleado="Anselmo"` y sin id se relee **sin cambios** (valor histórico conservado).
2. **Nuevo `models/service/EmpleadoPedidoServiceTest.java`**: test unitario con Mockito y `ReflectionTestUtils`, siguiendo el patrón de `controllers/UserTenantAccessTest.java`. En `@AfterEach` limpiar `TenantContext` y `SecurityContextHolder`.
   - **Aislamiento:** con `TenantContext.setCurrentTenant(1L)`, `verify(repo).findAsignablesByEmpresaId(1L)`. Sin tenant lanza `AccessDeniedException`.
   - **Lista:** excluye `ROLE_SUPER_ADMIN`; nombre visible con apellido, sin apellido y sin nombre (cae al `username`); orden alfabético; nombres repetidos con "(username)" en la etiqueta.
   - **Opciones de alta:** sale seleccionado el usuario logueado. Si el logueado no es asignable, sale la opción vacía seleccionada.
   - **Opciones de edición:**
     - "Anselmo" sin id da una opción histórica con `id null` seleccionada;
     - un id de usuario bloqueado da una opción histórica con ese id;
     - un pedido sin empleado deja seleccionado el usuario logueado.
   - **`asignarEnAlta`:**
     - valor vacío: queda el usuario logueado;
     - id válido: se guardan el id y el nombre;
     - **id de un usuario de otra empresa** (no lo devuelve el repositorio mockeado para la empresa 1): lanza excepción;
     - valor no numérico: lanza excepción;
     - lo que trae `pedido.empleado` por binding se ignora.
   - **`validarYAsignarEnEdicion`:**
     - valor vacío: conserva "Anselmo" y el id vacío;
     - mismo id previo de un usuario bloqueado: lo conserva;
     - id de otra empresa: lanza excepción y el pedido no cambia (se comprueban los dos campos después de la excepción).
3. **Nuevo `controllers/PedidoEmpleadoControllerTest.java`**: test unitario con Mockito, inyectando los mocks con `ReflectionTestUtils`.
   - `editar(id, model, flash)` con un pedido "Anselmo": el modelo contiene `empleados`, no contiene la clave `empleado` y no hay ningún literal "Anselmo" que venga del controlador.
   - `guardar(...)` en una edición, con `EmpleadoNoValidoException` lanzada por el servicio mockeado: responde 400 con `error`, sin llamar a `pedidoService.save` ni a `avisoPedidoTerminadoService.notificarSiProcede`.
   - `guardar(...)` en un alta con un id ajeno: responde 400 y no llama a `pedidoService.save`.
   - Los parámetros que no se usan se pasan como `null`.
4. **Opcional, recomendado: `controllers/PedidoFormEmpleadoTemplateTest.java`**, siguiendo el patrón de `controllers/PresupuestoTemplatesTest.java`. Renderiza el fragmento del campo y comprueba `value=""` en la opción histórica sin id y `selected` en la opción correcta. Si montar todo el modelo de `pedidoform.html` es demasiado costoso, dev-frontend lo sustituye por la revisión con Playwright y lo dice en su informe.

Ejecución: `mvn test`. Para iterar: `mvn test -Dtest=UserAsignablesJpaTest,EmpleadoPedidoServiceTest,PedidoEmpleadoControllerTest`.

## Riesgos y dudas
- **Relleno de V1016 incompleto:** los pedidos con nombres ambiguos o de personas que nunca fueron usuarios, como "Anselmo", se quedan sin id. Cuando #121 filtre "mis pedidos", el joyero no los verá hasta que alguien los reasigne editándolos. Es aceptable, pero #121 debería ofrecer al jefe de taller una vista de "pedidos sin joyero asignado". Se anota para #121 y no bloquea.
- **Usuarios renombrados:** el texto `empleado` guarda el nombre que tenía el joyero al asignarle el pedido. El filtro de #121 irá por id, así que no se ve afectado.
- **`@SessionAttributes("pedido")`:** en las altas, el binding puede rellenar `empleado` y `empleadoUsuarioId` con lo que envíe el cliente. Por eso R5 obliga a que el servidor fije siempre los dos campos.
- **Orden de la validación en edición:** si se valida después de `actualizarPedidoExistente`, la entidad ya está modificada y además se podría haber enviado el SMS de "Fin". La validación debe ir antes de cualquier setter (R6).
- **Aislamiento:** la consulta filtra por `empresa.id` de forma explícita. No hay que usar `userRepository.findAll()` ni el id que envía el cliente sin comprobarlo contra la lista de la empresa.
- **Despliegue:** `ddl-auto=update` crea la columna, pero no la FK con `ON DELETE SET NULL`, el índice ni el relleno. Hay que ejecutar V1016 a mano en producción **antes o justo después** del despliegue. Sin la FK con `SET NULL` no se rompe nada, pero tampoco hay integridad referencial.
- **Compilación en la nube:** las sesiones en la nube no compilan (T-009), así que el CI de GitHub Actions es la verificación de referencia.
- **Preguntas para Juanma:** ninguna. Todas las decisiones abiertas se resuelven con R1-R7.
