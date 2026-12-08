# P-126 · SMS de pedido terminado: activar/desactivar y texto editable por empresa (issue #126)

## Objetivo
Cada taller decide desde Configuración si sus clientes reciben un SMS cuando el pedido pasa a "Fin" y qué dice ese SMS. El taller ve en cada pedido si el SMS se envió, falló, no se pudo enviar o estaba desactivado. La forma de guardar los mensajes se diseña para reutilizarla después en los WhatsApp de P-122 y P-117.

## Situación actual (código real)
- `src/main/java/com/bolsadeideas/springboot/app/controllers/PedidoController.java`
  - `actualizarPedidoExistente(...)` (línea ~476). En la línea 497, si `estado` es "Fin" y `!getEnviadoSms()`, llama a `enviarSms(pedido)` antes de `pedidoService.save`.
  - `enviarSms(Pedido)` (línea 509) monta el texto fijo `"Su pedido: " + npedido + " ha sido finalizado. Gracias por su confianza, puede pasar a recoger cuando pueda!"`, hace `new AppSms()` (sin inyección, así que no se puede simular en tests) y lo envía a `cliente.getTelefono()` **sin comprobar si el teléfono está vacío**. Si la respuesta es 200, pone `enviadoSms=true`, `estadoEnvioSms="Mensaje: 200 OK"` y `fechaEnvioSms`. Si no, pone `estadoEnvioSms="Error en el envío: <código>"` y deja `enviadoSms=false`, así que se reintenta cada vez que se guarda el pedido.
  - El guardado (`POST /pedidos/form`) responde con **JSON** (`success`, `info`, `npedido`, `clienteId`, `tieneArchivos`). El flash que añade `actualizarPedidoExistente` no le llega al usuario: lo que se vea tiene que ir en el JSON.
  - Solo se envía al **actualizar**. Un pedido creado directamente en "Fin" no manda SMS (se mantiene igual).
- `src/main/java/com/bolsadeideas/springboot/app/apisms/AppSms.java` ya es `@Service`. Su método es `sendMessage(String to, String text)` y devuelve `ResponseEntity<String>`: un 500 si hay una excepción. **La credencial de Infobip y el remitente están escritos en el código** (ver Riesgos, T-001). Esta tarea no toca esa clase.
- `src/main/java/com/bolsadeideas/springboot/app/models/entity/Pedido.java` tiene los campos `enviadoSms` (Boolean, por defecto false), `fechaEnvioSms` y `estadoEnvioSms` (String) y `empresa` (`empresa_id`, `@Filter tenantFilter`).
- Ninguna plantilla muestra hoy el estado del SMS (`pedido/pedidover.html` y `pedido/pedidoform.html` no lo pintan).
- Configuración:
  - `controllers/ConfiguracionController.java` (`GET /configuracion`) solo devuelve la vista.
  - `templates/configuracion/configuracion.html` tiene las pestañas Servicios, Metales, Subgrupos y Estados, que cargan por AJAX desde `ConfiguracionRestController` (`/api/configuracion/**`).
- Seguridad (`SecurityConfig.java`): `/configuracion` y `/api/**` están abiertos a **cualquier usuario autenticado que no sea superadmin**, sin exigir ADMIN. El rol ADMIN ya se usa en `/empresa/perfil/**`, `/inventario/**`, etc. En el menú (`admin/shared/left_side.html:215` y `admin/shared/header.html:96`) "Personalizar Opciones" no está limitado a ADMIN.
- `Empresa` tiene `nombre`, `nombreFiscal` y `telefono`. `Cliente` tiene `nombre`, `apellido` y `telefono`.
- `models/entity/workshop/ContactPreference` (WHATSAPP/TELEFONO/CORREO) **no se usa en ninguna entidad ni pantalla**: no hay preferencia de contacto guardada que respetar.
- Esquema: `ddl-auto=update` en `application.properties` y `application-prod.properties`. Sin Flyway. Los scripts de referencia de `src/main/resources/db/migration/` se aplican a mano. El último es `V1006__notificaciones_por_empresa.sql`, así que **el siguiente es `V1007__`** (en `bd.md` pone "V1006" por error: dev-bd debe corregirlo).

## Diseño (genérico, implementación solo del SMS de pedido terminado)
- **Entidad nueva `PlantillaMensaje`** en la tabla `plantillas_mensaje`, una fila por empresa y tipo de mensaje:
  - `id`
  - `empresa_id` (FK a `empresas`, obligatoria)
  - `tipo` (enum `TipoMensaje`, `@Enumerated(STRING)`, longitud 50). De momento solo tiene `SMS_PEDIDO_TERMINADO`; P-122 y P-117 añadirán `WHATSAPP_...`.
  - `activa` (boolean, no nulo)
  - `texto` (varchar 1000, **nulo = usar el texto por defecto**)
  - `fecha_modificacion`
  - Restricción única `(empresa_id, tipo)` y `@Filter tenantFilter` como en `Pedido`.
- `TipoMensaje` lleva el canal (SMS/WHATSAPP), el texto por defecto y si está activo por defecto. Para `SMS_PEDIDO_TERMINADO`:
  - canal SMS, activo por defecto **true**
  - texto por defecto: `Su pedido: {pedido} ha sido finalizado. Gracias por su confianza, puede pasar a recoger cuando pueda!`, que es exactamente el mensaje de hoy.
- **Si no hay fila, se toman los valores por defecto.** Así los talleres que ya existen siguen exactamente como hoy, sin migrar datos.
- Marcadores:

  | Marcador | Se sustituye por |
  |---|---|
  | `{cliente}` | `nombre + " " + apellido` del cliente, sin nulos |
  | `{pedido}` | `npedido`, igual que hoy |
  | `{taller}` | `nombreFiscal` de la empresa; si está vacío, `nombre` |
  | `{telefonoTaller}` | `telefono` de la empresa; vacío si es nulo |

  Un marcador desconocido se deja tal cual.
- Estados del envío. Se guardan en `estadoEnvioSms` como texto normalizado. La columna no cambia:

  | Estado | Cuándo | `enviadoSms` | `fechaEnvioSms` |
  |---|---|---|---|
  | `ENVIADO` | Infobip responde 200 | true | fecha del envío |
  | `ERROR: <código HTTP>` | Infobip no responde 200 | false (se reintenta al volver a guardar, como hoy) | sin cambios |
  | `SIN_TELEFONO` | El cliente no tiene teléfono o está en blanco. No se llama a Infobip | false | sin cambios |
  | `DESACTIVADO` | La opción está desactivada en la empresa. No se llama a Infobip | false | sin cambios |
  | nulo | El pedido nunca llegó a "Fin" | — | — |

  En pantalla, los valores antiguos (`Mensaje: 200 OK`, `Error en el envío: ...`) se interpretan así: `enviadoSms=true` → "Enviado", y un texto que empiece por `Error` → "Error".

## Fases
- **Fase 1 (este PR, tamaño S; no necesita decisiones de Juanma):**
  - interruptor por empresa en Configuración (solo ADMIN)
  - entidad y servicio genéricos de plantillas
  - envío a través de un servicio inyectable
  - estados normalizados
  - aviso cuando el cliente no tiene teléfono
  - estado visible en la ficha del pedido
  - tests con Infobip simulado

  El texto sigue siendo el de hoy, aunque ya se genera con la plantilla y los marcadores.
- **Fase 2 (otro PR, tamaño S; se empieza cuando se fusione la fase 1 y Juanma confirme las dudas no bloqueantes):**
  - editor del texto en Configuración: marcadores, vista previa, contador de caracteres con aviso por encima de 160 y botón "Restaurar por defecto"
  - casilla por cliente "No quiere recibir SMS"
  - estado del SMS en el listado de pedidos (opcional)

## Alcance
**Entra (fase 1):** todo lo del apartado "Reparto · Fase 1".

**No entra:**
- Preferencia de contacto del cliente (`ContactPreference`): pasa a P-122.
- Envío por WhatsApp o por email.
- Cambiar la credencial o el remitente de `AppSms` (T-001).
- Normalizar el formato del teléfono a internacional.
- Enviar SMS al crear un pedido directamente en "Fin".
- Reenvío manual del SMS.
- Restringir a ADMIN las pestañas que ya existen en Configuración (Servicios, Metales…), que corresponde a P-121.
- Roles nuevos (P-121).

## Criterios de aceptación
### Fase 1
1. En `/configuracion`, un usuario con rol ADMIN ve la pestaña "Mensajes al cliente" con el interruptor "Enviar SMS al cliente cuando el pedido esté terminado". Un usuario sin rol ADMIN no ve la pestaña.
2. `GET /api/configuracion/mensajes/SMS_PEDIDO_TERMINADO` y `PUT` del mismo recurso devuelven **403** a un usuario autenticado sin ADMIN, y 200 a un ADMIN.
3. El cambio se guarda **por empresa**: si la empresa A lo desactiva, la empresa B sigue activada. Una empresa no puede leer ni modificar la plantilla de otra: la consulta filtra por la empresa del usuario autenticado (`TenantContext`) y nunca por un id que llegue en la petición.
4. En una empresa sin fila guardada, el interruptor aparece **activado** y el pedido que pasa a "Fin" envía el SMS como hoy, con el mismo texto.
5. Con la opción **desactivada**, guardar un pedido en "Fin" no llama a `AppSms.sendMessage` y deja `enviadoSms=false`, `estadoEnvioSms="DESACTIVADO"` y el pedido guardado.
6. Con la opción **activada**, si Infobip devuelve 200, el pedido queda `enviadoSms=true`, `estadoEnvioSms="ENVIADO"` y con `fechaEnvioSms`. Si se vuelve a guardar en "Fin", **no** se llama otra vez a `sendMessage` (sin duplicados).
7. Activada y con Infobip devolviendo un código distinto de 200: `estadoEnvioSms="ERROR: <código>"` y `enviadoSms=false`. El pedido se guarda igualmente.
8. Activada y con el teléfono del cliente nulo o en blanco: no se llama a `sendMessage`, `estadoEnvioSms="SIN_TELEFONO"`, el pedido se guarda y la respuesta JSON de `POST /pedidos/form` incluye `"aviso": "El pedido se ha guardado, pero no se ha enviado el SMS: el cliente no tiene teléfono."`. El formulario la muestra con `mostrarMensaje(..., 'warning')`.
9. Si el envío da error, la respuesta JSON incluye `"aviso": "El pedido se ha guardado, pero el SMS no se pudo enviar."` y se muestra igual que en el criterio 8.
10. En `pedido/pedidover.html` aparece "SMS al cliente" con uno de estos valores: Enviado (con fecha dd/MM/yyyy HH:mm), No enviado, Error, Sin teléfono o Desactivado. Los pedidos antiguos se interpretan como se indica en el Diseño.
11. El texto enviado se genera a partir de la plantilla con los marcadores. Sin personalizar, es idéntico al de hoy.
12. En los logs solo aparecen el id del pedido, el id de la empresa y el código HTTP, nunca el teléfono ni el texto del SMS (convención de P-116).
13. El CI (`.github/workflows/ci.yml`) termina en verde.

### Fase 2
14. Un ADMIN puede editar el texto en la pestaña "Mensajes al cliente". Se muestran los marcadores disponibles, una vista previa con datos de ejemplo y el nombre y teléfono reales del taller, y un contador de caracteres que muestra un aviso en amarillo si el texto pasa de 160.
15. "Restaurar por defecto" deja `texto` a nulo y el SMS vuelve a ser el de hoy.
16. Se rechaza un texto vacío o de más de 1000 caracteres (400 con mensaje).
17. En la ficha del cliente hay una casilla "No enviar SMS a este cliente" (por defecto, sin marcar). Si está marcada, no se envía y el estado queda `DESACTIVADO_CLIENTE` ("Desactivado por el cliente").

## Reparto · Fase 1

### dev-bd
- Nuevo `src/main/java/com/bolsadeideas/springboot/app/models/entity/PlantillaMensaje.java`, con la tabla y la restricción única descritas en el Diseño.
- Nuevo `src/main/java/com/bolsadeideas/springboot/app/models/entity/TipoMensaje.java`, el enum con canal, texto por defecto y si está activo por defecto.
- Nuevo `src/main/java/com/bolsadeideas/springboot/app/models/dao/PlantillaMensajeRepository.java` con `Optional<PlantillaMensaje> findByEmpresaIdAndTipo(Long empresaId, TipoMensaje tipo)`.
- Nuevo script de referencia `src/main/resources/db/migration/V1007__plantillas_mensaje.sql` para PostgreSQL: `CREATE TABLE IF NOT EXISTS plantillas_mensaje (...)`, `UNIQUE (empresa_id, tipo)` e índice por `empresa_id`.
  - Con `ddl-auto=update`, Hibernate crea la tabla en Heroku, pero el script deja constancia de la restricción única y del índice.
  - No hace falta migrar datos: si no hay fila, se aplican los valores por defecto.
  - Hay que indicar en el PR que el script se aplica a mano.
- Actualizar `docs/proyecto/bd.md`: entidad, repositorio, script y siguiente número libre `V1008__`.

### dev-backend
- Nuevo `src/main/java/com/bolsadeideas/springboot/app/models/service/PlantillaMensajeService.java` con estos métodos:
  - `obtener(Long empresaId, TipoMensaje tipo)`: devuelve la fila o un objeto con los valores por defecto, sin guardarlo.
  - `cambiarActiva(Long empresaId, TipoMensaje tipo, boolean activa)`: crea la fila si no existe.
  - `String renderizar(String plantilla, Map<String,String> valores)`.
  - `String textoEfectivo(PlantillaMensaje p)`.
- Nuevo `src/main/java/com/bolsadeideas/springboot/app/models/service/AvisoPedidoTerminadoService.java`:
  - Recibe por constructor `AppSms`, `PlantillaMensajeService` y `EmpresaRepository`.
  - `ResultadoSms notificarSiProcede(Pedido p)` aplica la lógica de la tabla de estados y **no guarda** el pedido (lo guarda el controlador).
  - Devuelve un enum o registro con el estado y el aviso que se mostrará al usuario, o nulo.
  - Usa la empresa del propio pedido (`p.getEmpresa().getId()`). Si `TenantContext` está definido y no coincide, no envía y registra `log.warn`.
  - Si el pedido ya tiene `enviadoSms=true`, no hace nada.
- `controllers/PedidoController.java`:
  - Quitar `enviarSms` y `new AppSms()`, y el import de `AppSms` si deja de usarse.
  - Inyectar `AvisoPedidoTerminadoService`.
  - En `actualizarPedidoExistente`, sustituir la línea 497 por la llamada al servicio, usando `Boolean.TRUE.equals(getEnviadoSms())` para evitar un NPE con filas antiguas que tengan nulo.
  - `actualizarPedidoExistente` debe devolver el aviso (o nulo). `guardar` lo añade al JSON con `response.put("aviso", ...)` solo si no es nulo.
- Nuevo `src/main/java/com/bolsadeideas/springboot/app/controllers/MensajesConfiguracionRestController.java` en `/api/configuracion/mensajes`:
  - `GET /{tipo}` → `{tipo, activa, texto, textoPorDefecto, personalizado}`.
  - `PUT /{tipo}` con `{activa}` → 200.
  - La empresa sale de `TenantContext.requireTenant()`.
  - Un `tipo` desconocido devuelve 400.
- `SecurityConfig.java`: añadir `.antMatchers("/api/configuracion/mensajes/**").hasRole("ADMIN")` **antes** de `.antMatchers("/api/**")` (línea 45). El orden importa.
- Actualizar `docs/proyecto/backend.md`: controlador, servicios y deuda de `AppSms`.

### dev-frontend
- `templates/configuracion/configuracion.html`:
  - Nueva pestaña "Mensajes al cliente" (`<li>` y `tab-pane` con `sec:authorize="hasRole('ADMIN')"`). Hace falta el namespace `xmlns:sec`, como en `admin/shared/left_side.html`.
  - Contiene un `custom-switch` de Bootstrap 4 con el texto "Enviar SMS al cliente cuando el pedido esté terminado" y una nota con el texto actual del mensaje.
  - El interruptor se carga con `GET` y se guarda con `PUT` por AJAX. Se usa el mismo mecanismo CSRF que el resto de llamadas de la página y `mostrarMensaje` para el resultado.
  - El script debe funcionar con la navegación SPA.
- `templates/pedido/pedidoform.html`, en el `success` del guardado (~línea 1761): si `response.aviso`, `mostrarMensaje('Aviso', response.aviso, 'warning')`.
- `templates/pedido/pedidover.html`: junto a "Estado del Pedido" (~línea 720), un bloque "SMS al cliente" con un badge según el estado (Enviado en verde con fecha, Error en rojo, Sin teléfono en amarillo, Desactivado en gris, No enviado en gris). Recomendado: que la etiqueta la calcule un método `@Transient getEstadoSmsTexto()` en `Pedido` (lo hace dev-backend) para no repetir la lógica en Thymeleaf.
- Actualizar `docs/proyecto/frontend.md`.

## Reparto · Fase 2 (resumen; se detallará al empezarla)
- **dev-bd:** `clientes.no_recibir_sms` (boolean, por defecto false) en `Cliente.java` y script `V1008__cliente_no_recibir_sms.sql` (`ADD COLUMN IF NOT EXISTS ... DEFAULT false`).
- **dev-backend:**
  - `PUT /{tipo}` acepta `texto` con validación de vacío y máximo 1000.
  - `POST /{tipo}/restaurar` pone el texto a nulo.
  - `AvisoPedidoTerminadoService` comprueba la casilla del cliente.
  - `ClienteController` guarda la casilla.
- **dev-frontend:**
  - Editor en la pestaña con chips de marcadores, vista previa en JS (los mismos 4 marcadores), contador con aviso por encima de 160 y botón restaurar.
  - Casilla en `templates/form.html` (formulario de cliente).

## Pruebas (JUnit 5, Mockito, H2 con perfil `test`)
- **Nuevo** `src/test/java/com/bolsadeideas/springboot/app/models/service/AvisoPedidoTerminadoServiceTest.java`, test unitario con `mock(AppSms.class)` (nunca se llama a Infobip de verdad) que sigue el patrón de `AltaEmpresaServiceTest`:
  - desactivada → `verify(appSms, never()).sendMessage(...)` y estado `DESACTIVADO` (criterio 5)
  - sin fila → se envía con el texto por defecto exacto (criterios 4 y 11)
  - activada y 200 → `ENVIADO`, fecha rellena; con `enviadoSms` ya a true no se vuelve a llamar (criterio 6)
  - activada y 500 → `ERROR: 500` y aviso (criterios 7 y 9)
  - teléfono nulo y teléfono `"  "` → `SIN_TELEFONO`, sin llamar a `sendMessage` y con aviso (criterio 8)
- **Nuevo** `src/test/java/com/bolsadeideas/springboot/app/models/service/PlantillaMensajeServiceTest.java`:
  - renderizado de los 4 marcadores, nulos y marcador desconocido
  - `obtener` sin fila devuelve los valores por defecto
  - `cambiarActiva` crea la fila y después la actualiza
- **Nuevo** `src/test/java/com/bolsadeideas/springboot/app/models/dao/PlantillaMensajeJpaTest.java` (`@DataJpaTest`, como `TenantIsolationJpaTest`):
  - dos empresas, cada una con su fila, y `findByEmpresaIdAndTipo` solo devuelve la suya (criterio 3)
  - la restricción única impide dos filas del mismo tipo para la misma empresa
- **Nuevo** `src/test/java/com/bolsadeideas/springboot/app/controllers/MensajesConfiguracionRestControllerTest.java`:
  - unitario con `TenantContext.setCurrentTenant`, como `SoporteControllerTest`: el PUT cambia la fila de la empresa del contexto y no la de otra
  - además, si la configuración de tests lo permite, un MockMvc con `@WithMockUser(roles="USER")` que espera 403 y otro con `roles="ADMIN"` que espera 200 (criterio 2). Si levantar el contexto web con seguridad no es viable en H2, se deja anotado y se comprueba a mano.
- Comprobación manual en la revisión:
  - pedido a "Fin" con la opción desactivada
  - cliente sin teléfono (debe salir el aviso)
  - ficha del pedido con el estado

## Riesgos y dudas

### Bloquean la implementación
- **Fase 1: ninguna.** Todas las dudas abiertas se resuelven con valores por defecto que mantienen el comportamiento de hoy (ver abajo).
- **Fase 2: ninguna bloqueante**, pero conviene que Juanma confirme los puntos 1 y 4 de la lista siguiente antes de empezarla, porque cambian lo que ve el cliente final.

### No bloquean: se resuelven con un valor por defecto (que Juanma puede cambiar después)
1. **(a) Opción del taller y también por cliente:** la fase 1 hace el interruptor general y la fase 2 la casilla por cliente, que es lo que propone Juanma en el issue. Por defecto, todos los clientes reciben SMS.
2. **(b) Preferencia de contacto del cliente (`ContactPreference`):** fuera de alcance. El enum no está ligado a ningún cliente, así que no hay nada que respetar todavía. Se resuelve en P-122 (WhatsApp) con la plantilla genérica de esta tarea.
3. **(c) Valor por defecto para talleres existentes y nuevos: activado**, como ahora. Como el valor por defecto se aplica cuando no hay fila, cambiarlo luego es una línea en `TipoMensaje`.
4. **Número del pedido en `{pedido}`:** hoy el SMS usa `npedido` (id global) y la ficha también muestra `npedido`, pero el formulario de alta muestra `numeroEmpresa`. Se mantiene `npedido`, como hoy. Si Juanma prefiere el número por empresa, es un cambio de una línea.
5. **Permisos:** solo ADMIN puede cambiar la opción, según la seguridad actual (`hasRole("ADMIN")`). El resto de `/configuracion` sigue abierto a cualquier usuario autenticado, como hoy. Restringirlo corresponde a P-121.
6. **Al reactivar la opción**, los pedidos que ya están en "Fin" con estado `DESACTIVADO` enviarán el SMS **la próxima vez que alguien los guarde** (la regla de hoy es "Fin y no enviado"). Si Juanma no lo quiere, la alternativa es enviar solo en el cambio de estado a "Fin". Se propone mantener la regla actual.

### Riesgos técnicos
- **Credencial de Infobip y remitente escritos en `AppSms.java`.** No se copian aquí y esta tarea no los toca. Ya está registrado en T-001 (Bloqueado: necesita a Juanma para rotar la clave y pasarla a una variable de entorno, p. ej. `INFOBIP_API_KEY`). Al inyectar `AppSms` como bean no cambia nada de esto.
- **Longitud del SMS:** con tildes, `ñ` u otros caracteres fuera de GSM-7, el límite por SMS baja de 160 a 70 caracteres y el coste sube. El contador de la fase 2 avisa por encima de 160, como pide Juanma. Se puede valorar avisar también si hay caracteres no GSM (propuesta, no incluida).
- **Formato del teléfono:** se envía tal cual está guardado. Los teléfonos sin prefijo internacional pueden fallar en Infobip y quedarían como `ERROR`, que ahora al menos se ve en la ficha.
- **El guardado responde con `success: true` aunque falle `pedidoService.save`** (el error va a un flash que no se muestra). Es un problema anterior a esta tarea. Se propone como tarea aparte y no se corrige aquí para que el PR siga siendo pequeño.
- El script `V1007__plantillas_mensaje.sql` se aplica a mano en producción. Si no se aplica, `ddl-auto=update` crea la tabla igualmente, pero sin la restricción única si Hibernate no la genera. dev-bd debe declararla en `@Table(uniqueConstraints=...)` para que también la cree Hibernate.
