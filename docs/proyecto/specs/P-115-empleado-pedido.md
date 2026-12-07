# P-115 — Empleado del pedido: usuarios reales de la empresa (issue #115, backlog T-007)

## Objetivo
En el formulario de pedido, el campo "Empleado" debe ofrecer los usuarios de la propia empresa (nunca de otra) y venir con el usuario que ha iniciado sesión preseleccionado. Los pedidos antiguos que guardan otro nombre, como "Anselmo", se tienen que seguir viendo y no deben perder ese valor al guardarse.

## Situación actual (verificada en el código)

| Sitio | Qué hace hoy |
|---|---|
| `src/main/java/com/bolsadeideas/springboot/app/models/entity/Pedido.java:68` | `private String empleado;`. Es texto libre, sin FK a `users`. |
| `controllers/PedidoController.java:315-335` (`GET /pedidos/form`) | `pedido.setEmpleado(obtenerNombreEmpleadoLogueado())` y `model.put("empleadoLogueado", ...)`. |
| `controllers/PedidoController.java:345-372` (`GET /pedidos/form/{clienteId}`) | Hace lo mismo que el anterior. |
| `controllers/PedidoController.java:379-445` (`GET /pedidos/copiar/{id}`) | Hace lo mismo y además marca `esCopia`. |
| `controllers/PedidoController.java:1093-1180` (`/pedidos/formEditar/{id}`) | En la **línea 1137** está `List<String> empleado = List.of("Anselmo"); // TODO` y `model.put("empleado", empleado)`. **Ninguna plantilla usa ese atributo**, así que es código muerto. |
| `controllers/PedidoController.java:736-742` `obtenerNombreEmpleadoLogueado()` | Devuelve `CustomUserDetails.getNombreCompleto()`, es decir, "nombre apellido", solo "nombre" o, si no hay nombre, el `username`. **Este es el texto que se guarda hoy en `pedido.empleado`.** |
| `controllers/PedidoController.java:557-660` `POST /pedidos/form` | Creación: `empleado` llega dentro del `@ModelAttribute Pedido` (`@SessionAttributes("pedido")`) y **no se valida en servidor**. Edición: el `@RequestParam empleado` se pasa a `actualizarPedidoExistente` (línea 476, `setEmpleado` en la 491) **sin validar**. |
| `templates/pedido/pedidoform.html:359-380` | Pedido nuevo o copia: `<input readonly th:value="${empleadoLogueado}">`. Pedido existente: `<input type="text" th:value="${pedido.empleado}">`, que es **texto libre editable**. |
| `templates/pedido/pedidover.html:716-717` | Solo muestra `${pedido.empleado}` y no necesita cambios. |
| `RestPedidoController` | No usa `empleado` (comprobado con grep) y queda fuera del alcance. Los informes `.jrxml` tampoco lo usan. |

Usuario logueado y empresa:
- `models/service/CustomUserDetails.java` expone `getEmpresaId()` y `getNombreCompleto()`.
- `util/TenantContext.requireTenant()` devuelve la empresa del hilo actual o lanza `AccessDeniedException`. Es el patrón que ya usan `UserService.deleteUserById` y `PedidoServiceImpl.empresaActual()`.

Usuarios por empresa:
- `models/dao/UserRepository.java` tiene `findByEmpresaId(empresaId)`, que trae roles con fetch join pero **no filtra por activos**, y `findActiveUsersByEmpresa(empresaId, Pageable)`, que filtra `active = true` pero va paginado y sin roles.
- `User` tiene `active` (boolean), `status` (`UserStatus`: `PENDIENTE_ACTIVACION`, `ACTIVO`, `BLOQUEADO`), `nombre`, `apellido`, `username` y `roles`.
- Roles existentes: `ROLE_SUPER_ADMIN`, `ROLE_ADMIN` y `ROLE_USER`. `UserController:60,95,121` ya excluye `ROLE_SUPER_ADMIN` en los listados de empresa.

## Alcance
**Entra:**
- Lista de empleados de la empresa en crear, crear con cliente, copiar y editar pedido.
- Preselección del usuario logueado.
- Conservar valores históricos.
- Validación en servidor del valor recibido.
- Tests.

**No entra:**
- Convertir `pedido.empleado` en FK a `users` o migrar los datos existentes.
- Cambiar `pedidover.html`, el listado o los informes.
- Los otros fallos de `editar()`, como `redirect:pedido/listar` sin barra. Se pueden anotar como deuda aparte.

## Comportamiento por defecto (supuestos; se avanza con ellos salvo que Juanma diga otra cosa)
- **S1. Quién cuenta como empleado:** todos los usuarios de la empresa del usuario logueado (`empresa.id = TenantContext.requireTenant()`) que cumplan tres condiciones:
  - `active = true`;
  - `status` es `ACTIVO` o `null` (filas antiguas sin valor);
  - no tienen el rol `ROLE_SUPER_ADMIN`.

  `ROLE_ADMIN` y `ROLE_USER` cuentan los dos. Los usuarios bloqueados o pendientes de activación no aparecen.
- **S2. Texto visible y texto guardado:** son el mismo String, con la misma regla que `CustomUserDetails.getNombreCompleto()`: "nombre apellido", solo "nombre", o `username` si no hay nombre. Así los pedidos ya guardados con el usuario logueado siguen coincidiendo. No cambia el tipo de la columna. Opciones ordenadas alfabéticamente (sin distinguir mayúsculas) y sin duplicados.
- **S3. Preselección:**
  - Pedido nuevo, con cliente o copia: el usuario logueado.
  - Edición: el valor guardado en el pedido. Si está vacío o es `null`, el usuario logueado. *No se sobrescribe el responsable al editar.*
- **S4. Valores históricos:** si el valor guardado (p. ej. "Anselmo") no está en la lista, se añade como opción extra **al principio**, seleccionada, con la etiqueta "Anselmo (histórico)". El `value` es exactamente "Anselmo", así que al guardar sin tocar nada el valor se mantiene.
- **S5. Pedido nuevo:** el campo pasa a ser un `<select>` editable con el logueado preseleccionado. Hoy es de solo lectura, por eso se pregunta en P1. Si Juanma prefiere solo lectura en altas, se mantiene el input readonly actual y el select solo se usa en edición.
- **S6. Validación en servidor (`POST /pedidos/form`):**
  - Alta: si `empleado` viene vacío o no pertenece a la lista de la empresa, se guarda el nombre del usuario logueado y se registra un `log.warn`.
  - Edición: se acepta si está en la lista o si es igual al valor que ya tenía el pedido. En cualquier otro caso se responde `400` con `{"error": "Empleado no válido para esta empresa"}` y no se guarda nada.
  - Así no se pueden inyectar nombres de otra empresa ni texto libre.

## Criterios de aceptación
1. En `GET /pedidos/form`, `/pedidos/form/{clienteId}`, `/pedidos/copiar/{id}` y `/pedidos/formEditar/{id}`, el modelo contiene `empleados` (`List<String>`) solo con los nombres visibles de usuarios de la empresa del usuario logueado que cumplen S1. Con dos empresas A y B, un usuario de A nunca ve nombres de usuarios de B.
2. La lista no incluye usuarios con `active = false`, con `status` `BLOQUEADO` o `PENDIENTE_ACTIVACION`, ni usuarios con `ROLE_SUPER_ADMIN`.
3. En las altas (las tres rutas de creación), `pedido.empleado` vale el nombre visible del usuario logueado y en el HTML esa opción sale `selected`.
4. En edición de un pedido con `empleado = "Anselmo"` (que no es usuario de la empresa), la lista incluye "Anselmo", que sale seleccionado. Al guardar sin cambios, el pedido conserva "Anselmo".
5. En edición de un pedido con `empleado` `null` o vacío, sale seleccionado el usuario logueado.
6. `POST /pedidos/form` de edición con un `empleado` que no está en la lista ni coincide con el valor previo devuelve 400 y no modifica el pedido. En un alta con un valor ajeno se guarda el usuario logueado.
7. El atributo `List.of("Anselmo")` y su TODO desaparecen de `PedidoController`. No queda ningún literal "Anselmo" en `src/main`.
8. `pedidover.html` sigue mostrando `pedido.empleado` sin cambios.
9. `mvn test` pasa en local (H2) y el CI de GitHub Actions (`.github/workflows/ci.yml`) termina en verde.

## Reparto

### dev-bd
No hace falta nada: no hay cambio de esquema y `pedidos.empleado` sigue siendo `varchar`. No hay script en `src/main/resources/db/migration/`. Solo tiene que revisar la consulta nueva de `UserRepository`.

### dev-backend
1. **`models/dao/UserRepository.java`**: añadir
   ```java
   @Query("SELECT DISTINCT u FROM User u LEFT JOIN FETCH u.roles " +
          "WHERE u.empresa.id = :empresaId AND u.active = true " +
          "AND (u.status IS NULL OR u.status = com.bolsadeideas.springboot.app.models.entity.UserStatus.ACTIVO)")
   List<User> findActivosByEmpresaId(@Param("empresaId") Long empresaId);
   ```
   El filtro por empresa va explícito en la consulta y no depende del filtro Hibernate `tenantFilter`.
2. **`models/entity/User.java`**: añadir `@Transient public String getNombreVisible()` con la misma regla que `CustomUserDetails.getNombreCompleto()` (nombre + apellido, solo nombre o username). Opcional: que `getNombreCompleto()` use la misma lógica para que no se desincronicen.
3. **`models/service/UserService.java`**: añadir `@Transactional(readOnly = true) public List<String> nombresEmpleadosEmpresaActual()`, que hace lo siguiente:
   - obtiene la empresa con `TenantContext.requireTenant()`;
   - llama a `findActivosByEmpresaId`;
   - excluye a quien tenga `ROLE_SUPER_ADMIN`;
   - mapea a `getNombreVisible()`;
   - quita duplicados y ordena con `String.CASE_INSENSITIVE_ORDER`.
4. **`controllers/PedidoController.java`**:
   - Inyectar `UserService` con `@Autowired private UserService userService;` junto al resto (líneas 55-86).
   - Crear un método auxiliar de paquete (testeable) `static List<String> construirOpcionesEmpleado(List<String> empresa, String logueado, String actual)`. Parte de la lista de la empresa, garantiza que `logueado` esté incluido y, si `actual` no está vacío ni en la lista, lo inserta al principio (S4).
   - Crear un método privado `agregarEmpleadosAModelo(Map<String,Object> model, String valorActual)` que ponga `empleados`, `empleadoSeleccionado` y `empleadosHistoricos` (lista con el valor histórico, si lo hay, para que la plantilla añada el sufijo "(histórico)").
   - Llamarlo en `crear()` (líneas ~321-328), `crear(clienteId)` (~358-365), `copiarPedido()` (~404-413) con `valorActual = nombreEmpleado`, y en `editar()` sustituyendo las **líneas 1136-1138** por `agregarEmpleadosAModelo(model, pedido.getEmpleado())`, con preselección según S3.
   - Mantener `empleadoLogueado` en el modelo, porque lo usa la plantilla.
   - En `guardar()` (líneas 557-660) aplicar S6. Edición: antes de `actualizarPedidoExistente(...)` (línea ~614), validar `empleado` contra `nombresEmpleadosEmpresaActual()` o `pedidoExistente.getEmpleado()`. Alta: antes de `guardarNuevoPedido(pedido, flash)` (línea ~640), normalizar `pedido.getEmpleado()`.
5. Actualizar `docs/proyecto/backend.md:91`, que menciona T-007, cuando esté resuelto.

### dev-frontend
**`templates/pedido/pedidoform.html:359-380`**: sustituir los dos `<input>` por un único `<select id="empleado" name="empleado" class="form-control">`:
```html
<option th:each="e : ${empleados}" th:value="${e}"
        th:text="${#lists.contains(empleadosHistoricos, e)} ? ${e + ' (histórico)'} : ${e}"
        th:selected="${e == empleadoSeleccionado}"></option>
```
- Debe funcionar igual en alta, copia y edición. Si se confirma la variante readonly de S5, en alta se conserva el input actual.
- Hay que revisar que el JS del formulario que envía por AJAX (`FormData`) siga recogiendo `name="empleado"` y que, si se aplica Select2 a los `select` del formulario, este no rompa.
- El texto de ayuda pasa a ser "Por defecto, el usuario en sesión".

## Pruebas (JUnit 5, H2 en memoria, `src/test/resources/application.properties`)
1. **Nuevo `src/test/java/com/bolsadeideas/springboot/app/models/dao/UserEmpleadosJpaTest.java`**: `@DataJpaTest` con `@MockBean IUploadFileService`, siguiendo el patrón de `models/service/TenantIsolationJpaTest.java`. Escenario:
   - Empresas A y B.
   - En A, un usuario activo, uno con `active=false`, uno `BLOQUEADO` y uno con `status=null`.
   - En B, un usuario activo.

   Comprobar que `findActivosByEmpresaId(A)` devuelve solo el activo y el `null` de A, y que `findActivosByEmpresaId(B)` no contiene ningún usuario de A (aislamiento). Los roles se crean con `RoleRepository`.
2. **Nuevo `src/test/java/com/bolsadeideas/springboot/app/models/service/UserServiceEmpleadosTest.java`**: test unitario con Mockito y `ReflectionTestUtils`, siguiendo el patrón de `controllers/UserTenantAccessTest.java`.
   - Con `TenantContext.setCurrentTenant(1L)`, verificar `verify(repo).findActivosByEmpresaId(1L)`.
   - Excluye `ROLE_SUPER_ADMIN`.
   - Nombre visible correcto: con apellido, sin apellido y sin nombre (cae al `username`).
   - Orden alfabético y sin duplicados.
   - Sin tenant lanza `AccessDeniedException`.
   - `@AfterEach TenantContext.clear()`.
3. **Nuevo `src/test/java/com/bolsadeideas/springboot/app/controllers/PedidoEmpleadoTest.java`**: test unitario con Mockito.
   - `construirOpcionesEmpleado`:
     - el valor histórico "Anselmo" se añade;
     - no se duplica si ya existe;
     - un `null` o vacío no añade nada;
     - el logueado siempre aparece.
   - `editar(id, model, flash)` con `pedidoService.findPedidoById` mockeado y un pedido con `empleado="Anselmo"`: el modelo tiene `empleados` con "Anselmo" y `empleadoSeleccionado = "Anselmo"`.
   - `crear(model, flash)`: requiere un `SecurityContextHolder` con `CustomUserDetails` de la empresa 1, más los mocks de `clienteService`, `proveedorService` y `pedidoService.obtenerUltimoNumeroPedido()`. Hay que comprobar que `empleadoSeleccionado` es el logueado y que `userService` se ha llamado con la empresa 1.
   - Limpiar `SecurityContextHolder` y `TenantContext` en `@AfterEach`.
   - Opcional: un test de `guardar()` para el 400 de S6, si montar los parámetros resulta asumible. Si no, mover la validación a un método de paquete `resolverEmpleado(...)` y testearlo directamente.

Ejecución: `mvn test` (y `mvn test -Dtest=PedidoEmpleadoTest,UserServiceEmpleadosTest,UserEmpleadosJpaTest` para iterar).

## Riesgos
- **Nombres duplicados:** dos usuarios con el mismo "nombre apellido" darían un único String ambiguo. Se acepta porque el dato ya era texto, y se quitan duplicados de la lista. La solución de fondo (guardar `user_id`) queda fuera del alcance.
- **Renombrados:** si un usuario cambia de nombre, sus pedidos antiguos muestran el nombre anterior como "(histórico)". Es el comportamiento esperado.
- **`@SessionAttributes("pedido")`:** en las altas el valor llega por binding sobre el objeto en sesión, por eso la normalización de S6 es obligatoria para no confiar en el cliente.
- **Filtro de tenant:** la consulta filtra por `empresa.id` de forma explícita y no depende de `HibernateFilterAspect`. No hay que usar `findAll()` de usuarios.
- **Compilación en la nube:** las sesiones en la nube no compilan (T-009, bloqueado), así que el CI de GitHub Actions es la verificación de referencia.

## Preguntas para Juanma
(Ninguna bloquea: se avanza con los supuestos S1-S6.)
- **P1. Alta de pedido:** ¿el empleado debe poder cambiarse al crear el pedido (desplegable con tu usuario preseleccionado, supuesto S5) o debe seguir fijado en solo lectura al usuario que ha iniciado sesión, de modo que solo se pueda cambiar al editar?
- **P2. Quién cuenta como empleado:** ¿valen todos los usuarios activos de la empresa, administradores incluidos (supuesto S1), o solo los de un rol o puesto concreto? `User.puesto` existe, pero hoy no tiene valores normalizados.
