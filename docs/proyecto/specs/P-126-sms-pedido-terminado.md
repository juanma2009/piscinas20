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
- **Fase 2 (otro PR, tamaño S; fase 1 fusionada en el PR #131 y dudas respondidas por Juanma el 2026-12-09):**
  - editor del texto en Configuración: marcadores, vista previa, contador de caracteres con aviso por encima de 160 y botón "Restaurar por defecto"
  - casilla por cliente "No quiere recibir SMS"
  - `{pedido}` = número por empresa
  - envío solo en la transición a "Fin"
  - (el estado del SMS en el listado de pedidos queda fuera)

## Alcance
**Entra (fase 1):** todo lo del apartado "Reparto · Fase 1".

**Entra (fase 2):** todo lo del apartado "Reparto · Fase 2". Lo que no entra está en "Fuera de alcance de la fase 2".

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
Decisiones de Juanma (comentario del issue, 2026-12-09): `{pedido}` es el **número del pedido por empresa** (`numeroEmpresa`) y el SMS se envía **solo en el momento en que el pedido pasa a "Fin"**.

**Texto editable (Configuración → "Mensajes al cliente", solo ADMIN)**

14. La tarjeta "SMS de pedido terminado" muestra un `textarea` editable (deja de ser de solo lectura), cargado con el texto efectivo (`texto` del GET), y debajo los cuatro marcadores como botones: `{cliente}`, `{pedido}`, `{taller}` y `{telefonoTaller}`. Al pulsar un marcador, se inserta en la posición del cursor.
15. Hay una vista previa que se actualiza mientras se escribe. Sustituye los marcadores con los valores de ejemplo que devuelve el GET (`ejemplo`): cliente "María García", pedido "125", y el nombre y teléfono **reales** del taller del usuario. Un marcador desconocido se ve tal cual en la vista previa, igual que en el envío real.
16. Un contador muestra "N / 160 caracteres", calculado sobre la **vista previa** (lo que se envía de verdad). Si pasa de 160, el contador se pone en amarillo (`text-warning`) con el texto "Más de 160 caracteres: se cobrará como 2 SMS o más". El aviso no impide guardar. *(Provisional, confirmable por Juanma: contar sobre la vista previa y no sobre el texto con marcadores, porque el nombre del cliente cambia la longitud real; la nota lo explica.)*
17. Si el texto contiene un marcador desconocido (por ejemplo `{nombre}`), aparece un aviso en amarillo, "El marcador {nombre} no existe y se enviará tal cual". No impide guardar. *(Provisional, confirmable por Juanma.)*
18. El botón "Guardar texto" hace `PUT /api/configuracion/mensajes/SMS_PEDIDO_TERMINADO` con `{"texto": "..."}`. Se guarda **por empresa**: el texto de la empresa A no cambia el de la empresa B. La respuesta tiene la misma forma que el GET y la pantalla muestra `mostrarMensaje('Guardado', ..., 'success')`.
19. Validación en el servidor: un texto vacío o solo con espacios devuelve **400** `{"error": "El texto del SMS no puede estar vacío"}`, y uno de más de 1000 caracteres devuelve **400** `{"error": "El texto del SMS no puede superar los 1000 caracteres"}`. En ambos casos no se modifica la fila. El formulario muestra el error con `mostrarMensaje(..., 'danger')` y además limita el `textarea` con `maxlength="1000"`.
20. Si el texto guardado (sin espacios a los lados) es igual al texto por defecto, se guarda `texto = null` (`personalizado=false`). *(Provisional, confirmable por Juanma: así, si más adelante cambia el texto por defecto, también les llega a esos talleres.)*
21. El botón "Restaurar por defecto" pide confirmación y hace `POST /api/configuracion/mensajes/SMS_PEDIDO_TERMINADO/restaurar`. Deja `texto = null` sin tocar `activa`, devuelve la misma forma que el GET (`personalizado=false`, `texto` = el texto por defecto) y el siguiente SMS vuelve a ser el de siempre. El botón solo se habilita si `personalizado` es true.
22. El PUT sigue aceptando `{"activa": true|false}` (fase 1) y ahora también `{"texto": ...}`, o los dos a la vez. Un cuerpo sin `activa` ni `texto` devuelve 400. `activa` que no sea booleano devuelve 400, como en la fase 1. Cambiar solo `activa` no toca `texto`, y al revés.
23. `GET`, `PUT` y `POST .../restaurar` devuelven **403** a un usuario sin ADMIN. Ya lo cubre la regla de `SecurityConfig` de la fase 1 (`/api/configuracion/mensajes/**`), así que **no hay que tocar `SecurityConfig`**. La empresa sale siempre de `TenantContext.requireTenant()` y nunca de la petición: un `empresaId` en el cuerpo se ignora.

**Marcador `{pedido}`**

24. `{pedido}` se sustituye por `numeroEmpresa` del pedido. Si es nulo (pedidos antiguos sin numerar), se usa `npedido`, con la misma regla que `PresupuestoController` (línea 418). El texto por defecto no cambia de redacción, pero los SMS nuevos llevarán el número por empresa. Los logs siguen usando `npedido` (id técnico).

**Envío solo en la transición a "Fin"**

25. El SMS solo se intenta cuando el estado **anterior** del pedido no era "Fin" (comparación sin distinguir mayúsculas; un anterior nulo cuenta como "no Fin") y el **nuevo** sí lo es. Volver a guardar un pedido que ya estaba en "Fin" **no** llama a `AppSms.sendMessage`, sea cual sea su `estadoEnvioSms` (`ERROR`, `DESACTIVADO`, `SIN_TELEFONO`, `DESACTIVADO_CLIENTE` o nulo), y **no modifica** `enviadoSms`, `estadoEnvioSms` ni `fechaEnvioSms`. Tampoco se devuelve `aviso` en el JSON.
26. Se mantiene la protección contra duplicados: si `enviadoSms` es true, no se envía aunque el pedido haya salido de "Fin" y vuelva a entrar (Fin → Pendiente → Fin). Si `enviadoSms` es false (error, desactivado, sin teléfono…) y el pedido sale de "Fin" y vuelve a entrar, **sí** se intenta de nuevo: es la única forma de reintentar. *(Provisional, confirmable por Juanma: con la nueva regla desaparece el reintento automático tras un `ERROR` que había en la fase 1.)*
27. Crear un pedido directamente en "Fin" sigue sin enviar SMS, como en la fase 1. *(Provisional, confirmable por Juanma: en sentido estricto es "pasar a Fin", pero cambiarlo afecta a `guardarNuevoPedido` y queda fuera de este PR.)*

**Casilla por cliente**

28. El formulario de cliente (`templates/form.html`, alta y edición) tiene una casilla "No enviar SMS a este cliente", **sin marcar** por defecto en clientes nuevos y existentes. Se guarda en `clientes.no_recibir_sms`. Al desmarcarla y guardar, queda en `false` (el `th:field` de checkbox genera el `_noRecibirSms` oculto).
29. La ficha del cliente (`templates/ver.html`) muestra la fila "SMS de aviso" con "Sí" o "No (el cliente no quiere SMS)".
30. Con la opción del taller **activada** y la casilla del cliente **marcada**, al pasar el pedido a "Fin" no se llama a `sendMessage`. El pedido queda `enviadoSms=false` y `estadoEnvioSms="DESACTIVADO_CLIENTE"`, se guarda y **no** se devuelve `aviso` (es una decisión del cliente, no un fallo). En la ficha del pedido se ve un badge gris con el texto "Desactivado por el cliente".
31. Orden de comprobación: transición a Fin → ya enviado → empresa del pedido o tenant → **opción del taller** (`DESACTIVADO`) → **casilla del cliente** (`DESACTIVADO_CLIENTE`) → teléfono (`SIN_TELEFONO`) → envío. Si el taller lo tiene desactivado, prevalece `DESACTIVADO`.
32. Los logs siguen sin teléfono ni texto del SMS: solo id del pedido, id de la empresa y código HTTP o estado.
33. El CI termina en verde.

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

## Reparto · Fase 2 (rama `claude/p126-sms-fase2`; orden: dev-bd → dev-backend → dev-frontend)

Base: `origin/master` 90e9d2e, con la fase 1 ya fusionada (PR #131). Ficheros que **no** se tocan, para no chocar con PR abiertos (#147, #139, #136): `SecurityConfig.java`, `UserController.java`, `templates/user/*`, `templates/factura/*`, `templates/presupuesto/*`, `admin_layout.html`, los `.properties` y `docs/proyecto/backlog.md`, `estado.md`, `bd.md`, `backend.md` y `frontend.md`. Las notas para esos documentos de área están al final de esta spec y las pasará el jefe de proyecto cuando se fusionen los PR que los tocan.

### dev-bd
- `src/main/java/com/bolsadeideas/springboot/app/models/entity/Cliente.java`: campo nuevo
  ```
  @Column(name = "no_recibir_sms", nullable = false, columnDefinition = "boolean default false")
  private boolean noRecibirSms = false;
  ```
  - Va con `boolean` primitivo y `columnDefinition` con `default false` para que `ddl-auto=update` pueda añadir la columna `NOT NULL` en Heroku aunque haya filas. `@Data` genera `isNoRecibirSms()` y `setNoRecibirSms()`.
  - Hay que comprobar que `ClienteServiceImplStubsTest` y `TenantIsolationJpaTest` siguen pasando en H2.
- Nuevo `src/main/resources/db/migration/V1008__cliente_no_recibir_sms.sql` (número reservado en `bd.md`), idempotente, para PostgreSQL:
  ```
  ALTER TABLE clientes ADD COLUMN IF NOT EXISTS no_recibir_sms BOOLEAN NOT NULL DEFAULT false;
  ```
  - Cabecera de comentario como en `V1007__plantillas_mensaje.sql`: P-126 fase 2, sin Flyway, se aplica a mano y no hay que migrar datos.
- `plantillas_mensaje` no cambia: `texto VARCHAR(1000)` nulo ya existe desde la fase 1.

### dev-backend
- `models/service/PlantillaMensajeService.java`:
  - Nuevo `PlantillaMensaje cambiarTexto(Long empresaId, TipoMensaje tipo, String texto)`:
    - valida con `IllegalArgumentException` (mensajes del criterio 19)
    - aplica `trim`; si el resultado es igual a `tipo.getTextoPorDefecto()`, guarda null (criterio 20)
    - si no hay fila, la crea con `activa = tipo.isActivoPorDefecto()`
    - `fechaModificacion` ya la pone la entidad con `@PrePersist`/`@PreUpdate`, no hay que tocarla
    - en el log solo `tipo`, `empresaId` y la longitud, nunca el texto
  - Nuevo `PlantillaMensaje restaurarTexto(Long empresaId, TipoMensaje tipo)`: pone `texto = null`. Si no hay fila, devuelve `obtener(...)` sin crear ninguna.
  - Constantes públicas `List<String> MARCADORES` (los 4) y `String MARCADOR_EJEMPLO_*` para el GET.
- `controllers/MensajesConfiguracionRestController.java`:
  - `PUT /{tipo}` acepta `activa` y/o `texto` (criterio 22). Si llegan los dos, se aplican en el mismo método.
    - Recomendado: un único método de servicio `guardar(empresaId, tipo, Boolean activa, String texto)` con `@Transactional`, para no hacer dos escrituras.
    - Una `IllegalArgumentException` se convierte en 400 `{"error": msg}`.
  - Nuevo `POST /{tipo}/restaurar` (criterio 21).
  - `aJson` añade:
    - `"marcadores": ["cliente","pedido","taller","telefonoTaller"]`
    - `"ejemplo": {"cliente":"María García","pedido":"125","taller":<nombreFiscal o nombre>,"telefonoTaller":<telefono o "">}`
    - El taller se lee con `EmpresaRepository.findById(TenantContext.requireTenant())`, nunca con un id de la petición. Hay que añadir `EmpresaRepository` al constructor y actualizar los `@MockBean` del test de seguridad (ya existe).
  - Para no repetir la regla nombreFiscal/nombre, se recomienda mover el cálculo de `{taller}` y `{telefonoTaller}` a un método estático o de paquete de `PlantillaMensajeService` (`valoresTaller(Empresa)`) que usen el controlador y `AvisoPedidoTerminadoService.valores(...)`.
- `models/service/AvisoPedidoTerminadoService.java`:
  - La firma pasa a `ResultadoSms notificarSiProcede(Pedido pedido, String estadoAnterior)`. Si `estadoAnterior` es "Fin" (`equalsIgnoreCase`), devuelve `NO_APLICA` sin tocar el pedido (criterio 25). Se elimina la firma de un argumento, que solo usa `PedidoController`.
  - Nueva constante `ESTADO_DESACTIVADO_CLIENTE = "DESACTIVADO_CLIENTE"` y valor `ResultadoSms.DESACTIVADO_CLIENTE(null)`. Se comprueba `cliente.isNoRecibirSms()` en el orden del criterio 31.
  - En `valores(...)`, `{pedido}` = `numeroEmpresa`, o `npedido` si es nulo (criterio 24).
- `controllers/PedidoController.java`, en `actualizarPedidoExistente` (línea ~476):
  - guardar `String estadoAnterior = pedidoExistente.getEstado();` **antes** de `pedidoExistente.setEstado(estado)` (línea 480)
  - pasarlo a `notificarSiProcede(pedidoExistente, estadoAnterior)` (línea 497)
  - no hay más cambios en el controlador: el `aviso` del JSON ya está hecho.
- `models/entity/Pedido.java`:
  - `getEstadoSmsClave()` reconoce `"DESACTIVADO_CLIENTE"`, comprobándolo **antes** que `DESACTIVADO`, aunque ya usa `equals`
  - `getEstadoSmsTexto()` devuelve "Desactivado por el cliente".
- `controllers/ClienteController.java`: no necesita cambios de código. `guardar` enlaza `@Valid Cliente` con `@SessionAttributes("cliente")`, así que el `th:field` de la casilla basta. Solo hay que comprobar en el test (abajo) que se guarda la casilla y no se pierde en una edición.
  - Hay otra creación de clientes en `PedidoController` (línea ~294, alta rápida desde el pedido), que se queda con el valor por defecto `false`. No se añade la casilla ahí.

### dev-frontend
- `src/main/resources/templates/configuracion/configuracion.html`, pestaña `#mensajesCliente` (líneas ~63–90 y script ~289–380):
  - `#smsTerminadoTexto` pasa a ser editable (quitar `readonly` y `bg-light`; `maxlength="1000"`, `rows="4"`)
  - debajo, botones `btn-outline-secondary btn-sm` para cada marcador de `data.marcadores`, que insertan `{marcador}` en el cursor
  - caja "Vista previa" (`<div class="border rounded p-2 bg-light small" id="smsTerminadoPreview">`) que se rellena con `.text()`, **nunca con `.html()`**, para evitar XSS con el texto del usuario
  - contador `#smsTerminadoContador` con aviso por encima de 160 (criterio 16) y aviso de marcador desconocido (criterio 17)
  - botones "Guardar texto" (`PUT {texto}`) y "Restaurar por defecto" (`POST .../restaurar`, con `confirm(...)`; habilitado solo si `personalizado`)
  - un indicador "Personalizado" o "Texto por defecto"
  - mismo CSRF y `mostrarMensaje` que el interruptor de la fase 1; los 400 muestran `xhr.responseJSON.error` (ya existe `mensajeErrorSms`)
  - la vista previa en JS usa la misma regex que el servidor (`/\{([A-Za-z]+)\}/g`) y deja tal cual los marcadores desconocidos
  - funciona con la navegación SPA: se inicializa dentro de `initMensajesCliente()`, que ya existe
  - el interruptor de la fase 1 se queda como está (su `PUT {activa}` no toca el texto)
- `src/main/resources/templates/form.html` (formulario de cliente): después de la fila de Email (línea ~140), un `custom-control custom-checkbox` con `th:field="*{noRecibirSms}"`, la etiqueta "No enviar SMS a este cliente" y la ayuda `small text-muted` "Si se marca, no recibirá el SMS de pedido terminado aunque el taller lo tenga activado".
- `src/main/resources/templates/ver.html` (ficha del cliente, línea ~176): fila "SMS de aviso" después de Teléfono (criterio 29).
- `src/main/resources/templates/pedido/pedidover.html` (línea ~728): no necesita cambios, porque `DESACTIVADO_CLIENTE` cae en `badge-secondary` y el texto sale de `estadoSmsTexto`. Solo hay que comprobarlo visualmente.

### Fuera de alcance de la fase 2
- Estado del SMS en el listado de pedidos (era opcional): se deja para otra tarea si Juanma lo pide.
- Aviso de caracteres fuera de GSM-7 (límite de 70).
- Reenvío manual del SMS.
- Casilla en el alta rápida de cliente desde el pedido.
- Cambios en `AppSms` (T-001).

## Pruebas (JUnit 5, Mockito, H2 con perfil `test`)
### Pruebas · Fase 1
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

### Pruebas · Fase 2
Se amplían los tests de la fase 1 (que ya existen) y se añade uno. Todos en H2 con el perfil `test` y con `AppSms` simulado (nunca se llama a Infobip).
- `src/test/java/com/bolsadeideas/springboot/app/models/service/AvisoPedidoTerminadoServiceTest.java` (se amplía y se adaptan **todas** las llamadas a la nueva firma con `estadoAnterior`):
  - **Transición:**
    - `"Pendiente"` → `"Fin"` envía
    - `estadoAnterior = null` → `"Fin"` envía
    - `"Fin"` → `"Fin"` con `estadoEnvioSms` a `ERROR: 500`, `DESACTIVADO`, `SIN_TELEFONO` y nulo: `verify(appSms, never())` y los tres campos del SMS sin cambios (criterio 25)
    - `"fin"` en minúsculas cuenta como Fin
  - **Duplicados:** `enviadoSms = true` y `"Pendiente"` → `"Fin"`: no se envía (criterio 26).
  - **Casilla del cliente** (criterios 30 y 31):
    - opción activa y `noRecibirSms = true`: sin `sendMessage`, `DESACTIVADO_CLIENTE` y `getAviso() == null`
    - opción desactivada y casilla marcada: `DESACTIVADO`
    - casilla marcada y sin teléfono: `DESACTIVADO_CLIENTE` (gana la casilla)
  - **Marcador `{pedido}`:** con `numeroEmpresa = 42` y `npedido = 9001`, el texto enviado (`ArgumentCaptor`) contiene "42" y no "9001". Con `numeroEmpresa = null`, contiene "9001" (criterio 24).
  - **Aislamiento:** el test de la fase 1 `usaLaConfiguracionDeLaEmpresaDelPedido` / `tenantDistintoDelDelPedidoNoEnvia` se mantiene con la nueva firma.
  - `estadosAntiguosSeInterpretan`: se añade `DESACTIVADO_CLIENTE` → clave `DESACTIVADO_CLIENTE` y texto "Desactivado por el cliente".
- `src/test/java/com/bolsadeideas/springboot/app/models/service/PlantillaMensajeServiceTest.java` (se amplía):
  - `cambiarTexto`:
    - crea la fila si no existe, con `activa` por defecto
    - actualiza si existe y no toca `activa`
    - vacío, espacios y 1001 caracteres lanzan `IllegalArgumentException` y no hay `save`
    - exactamente 1000 caracteres se acepta
    - un texto igual al de por defecto (con espacios a los lados) guarda null
  - `restaurarTexto` deja null y conserva `activa`; sin fila, no crea ninguna.
  - `renderizar` con los 4 marcadores juntos, repetidos y con uno desconocido.
- `src/test/java/com/bolsadeideas/springboot/app/models/dao/PlantillaMensajeJpaTest.java` (se amplía): la empresa A guarda un texto personalizado y la empresa B no tiene fila; `findByEmpresaIdAndTipo(B)` está vacío y el texto de A no aparece para B (aislamiento del texto, criterio 18).
- `src/test/java/com/bolsadeideas/springboot/app/controllers/MensajesConfiguracionRestControllerTest.java` (se amplía):
  - `PUT {texto}` con tenant 7 cambia la fila de la empresa 7 y no la de la 8
  - `PUT {texto, empresaId: 8}` ignora el `empresaId`
  - `PUT {}` → 400; `PUT {texto: ""}` → 400 con el mensaje; `PUT {texto: <1001 caracteres>}` → 400
  - `PUT {activa:false, texto:"x"}` aplica los dos
  - `POST restaurar` → `personalizado = false`
  - el GET incluye `marcadores` y `ejemplo.taller` con el nombre fiscal de la empresa **del contexto**, no de otra
  - el test de la fase 1 `putSinActivaDevuelve400` se adapta a "cuerpo sin activa ni texto → 400"
- `src/test/java/com/bolsadeideas/springboot/app/controllers/MensajesConfiguracionSecurityTest.java` (se amplía, **sin tocar `SecurityConfig`**): `POST .../restaurar` con `csrf()` da 403 con `roles="USER"` y 200 con `roles="ADMIN"`. Hay que añadir `@MockBean EmpresaRepository` si no está (ya está en la lista actual).
- **Nuevo** `src/test/java/com/bolsadeideas/springboot/app/models/dao/ClienteNoRecibirSmsJpaTest.java` (`@DataJpaTest`, como `TenantIsolationJpaTest`):
  - un cliente nuevo queda con `noRecibirSms = false`
  - se guarda `true` y se vuelve a leer `true`
  - con dos empresas, la casilla de un cliente de A no afecta a uno de B
- `PedidoController` no tiene test de integración del guardado. El cambio en el controlador es solo capturar `estadoAnterior`, y la lógica se prueba en el servicio. Se comprueba a mano (abajo).

### Pasos manuales en producción (Heroku) · Fase 2
1. **Antes o justo después del despliegue**, aplicar a mano `V1008__cliente_no_recibir_sms.sql` en PostgreSQL. Si no se aplica, `ddl-auto=update` añade la columna igualmente gracias al `columnDefinition`, pero el script deja constancia y es idempotente. Hay que indicarlo en el PR.
2. Comprobar: `SELECT count(*) FROM clientes WHERE no_recibir_sms IS NULL;` debe dar 0.
3. Con un usuario ADMIN, en Configuración → Mensajes al cliente:
   - editar el texto con `{cliente}` y `{pedido}`, comprobar la vista previa y el contador (pasar de 160) y guardar
   - pulsar "Restaurar por defecto"
4. Con un usuario sin ADMIN, comprobar que no ve la pestaña.
5. Con un pedido de prueba de un cliente **con teléfono propio del equipo** (nunca de un cliente real):
   - Pendiente → Fin: llega el SMS con el número por empresa
   - volver a guardarlo en Fin: **no** llega otro
6. Marcar "No enviar SMS a este cliente" en ese cliente, pasar otro pedido suyo a Fin y comprobar que la ficha muestra "Desactivado por el cliente" y que no llega SMS.
7. La credencial de Infobip sigue en el código (T-001); esta fase no la toca ni necesita variables de entorno nuevas.

## Riesgos y dudas

### Bloquean la implementación
- **Fase 1: ninguna.** Todas las dudas abiertas se resuelven con valores por defecto que mantienen el comportamiento de hoy (ver abajo).
- **Fase 2: ninguna.** Juanma respondió el 2026-12-09 a los puntos 4 y 6. Las decisiones nuevas de la fase 2 llevan un valor por defecto marcado como *provisional, confirmable por Juanma* (criterios 16, 17, 20, 26 y 27).

### No bloquean: se resuelven con un valor por defecto (que Juanma puede cambiar después)
1. **(a) Opción del taller y también por cliente:** la fase 1 hace el interruptor general y la fase 2 la casilla por cliente, que es lo que propone Juanma en el issue. Por defecto, todos los clientes reciben SMS.
2. **(b) Preferencia de contacto del cliente (`ContactPreference`):** fuera de alcance. El enum no está ligado a ningún cliente, así que no hay nada que respetar todavía. Se resuelve en P-122 (WhatsApp) con la plantilla genérica de esta tarea.
3. **(c) Valor por defecto para talleres existentes y nuevos: activado**, como ahora. Como el valor por defecto se aplica cuando no hay fila, cambiarlo luego es una línea en `TipoMensaje`.
4. **Número del pedido en `{pedido}`:** hoy el SMS usa `npedido` (id global) y la ficha también muestra `npedido`, pero el formulario de alta muestra `numeroEmpresa`. ~~Se mantiene `npedido`~~ **Resuelto (Juanma, 2026-12-09): número por empresa (`numeroEmpresa`), con `npedido` como respaldo si es nulo.** Ver criterio 24.
5. **Permisos:** solo ADMIN puede cambiar la opción, según la seguridad actual (`hasRole("ADMIN")`). El resto de `/configuracion` sigue abierto a cualquier usuario autenticado, como hoy. Restringirlo corresponde a P-121.
6. **Al reactivar la opción**, los pedidos que ya están en "Fin" con estado `DESACTIVADO` enviarán el SMS **la próxima vez que alguien los guarde** (la regla de hoy es "Fin y no enviado"). **Resuelto (Juanma, 2026-12-09): solo se envía en el cambio de estado a "Fin".** Ver criterios 25 y 26. Efecto: un `ERROR` ya no se reintenta solo al volver a guardar; para reintentar, hay que sacar el pedido de "Fin" y volver a ponerlo.

### Riesgos técnicos
- **Credencial de Infobip y remitente escritos en `AppSms.java`.** No se copian aquí y esta tarea no los toca. Ya está registrado en T-001 (Bloqueado: necesita a Juanma para rotar la clave y pasarla a una variable de entorno, p. ej. `INFOBIP_API_KEY`). Al inyectar `AppSms` como bean no cambia nada de esto.
- **Longitud del SMS:** con tildes, `ñ` u otros caracteres fuera de GSM-7, el límite por SMS baja de 160 a 70 caracteres y el coste sube. El contador de la fase 2 avisa por encima de 160, como pide Juanma. Se puede valorar avisar también si hay caracteres no GSM (propuesta, no incluida).
- **Formato del teléfono:** se envía tal cual está guardado. Los teléfonos sin prefijo internacional pueden fallar en Infobip y quedarían como `ERROR`, que ahora al menos se ve en la ficha.
- **El guardado responde con `success: true` aunque falle `pedidoService.save`** (el error va a un flash que no se muestra). Es un problema anterior a esta tarea. Se propone como tarea aparte y no se corrige aquí para que el PR siga siendo pequeño.
- El script `V1007__plantillas_mensaje.sql` se aplica a mano en producción. Si no se aplica, `ddl-auto=update` crea la tabla igualmente, pero sin la restricción única si Hibernate no la genera. dev-bd debe declararla en `@Table(uniqueConstraints=...)` para que también la cree Hibernate.

## Notas para los documentos de área (fase 2)
Esta fase no edita `bd.md`, `backend.md` ni `frontend.md`, porque los están tocando PR paralelos. El jefe de proyecto pasará estas notas cuando se puedan editar sin conflicto.
- **bd.md:**
  - `clientes.no_recibir_sms` (boolean, NOT NULL, por defecto false; P-126 fase 2)
  - script `V1008__cliente_no_recibir_sms.sql` aplicado: hay que quitarlo de la lista de "Reservados" y añadirlo a la de scripts
  - el siguiente número libre no cambia (`V1010__`, salvo que lo use antes otro PR)
- **backend.md:**
  - `PlantillaMensajeService.cambiarTexto/restaurarTexto`
  - `PUT /api/configuracion/mensajes/{tipo}` admite `activa` y/o `texto`
  - `POST /api/configuracion/mensajes/{tipo}/restaurar`
  - `AvisoPedidoTerminadoService.notificarSiProcede(pedido, estadoAnterior)`: solo se envía en la transición a "Fin"; `{pedido}` = `numeroEmpresa`, o `npedido` si es nulo; estado nuevo `DESACTIVADO_CLIENTE`
- **frontend.md:**
  - editor del SMS en `configuracion.html` (marcadores, vista previa con `.text()`, contador de 160 y restaurar)
  - casilla `noRecibirSms` en `form.html` y fila en `ver.html`
