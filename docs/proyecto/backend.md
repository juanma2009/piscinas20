# Backend

_Generado del código el 2026-12-07 (actualizado el 2026-12-08, P-126; 2026-12-10, P-145). Lo mantiene `dev-backend`._

## Controladores (`controllers/`)

| Controlador | Ruta base |
|---|---|
| `ActivationTokenController` | /api/auth |
| `ActivationViewController` | — |
| `AdminDashboardController` | /admin/dashboard-gestion |
| `AlbaranController` | /albaranes |
| `BalanceController` | /balance |
| `ChecklistAdminController` | /api/checklist-admin |
| `ChecklistTranslationController` | — |
| `CitaController` | /citas |
| `ClienteController` | /form |
| `ComentarioController` | /api/comentarios |
| `ConfiguracionController` | /configuracion |
| `ConfiguracionRestController` | /api/configuracion |
| `EmpresaPerfilController` | /empresa/perfil |
| `ErrorController` | /error |
| `FacturaController` | /facturas |
| `GestorController` | /gestor |
| `GoogleDriveController` | /api/google/drive |
| `GoogleOAuthController` | /api/google/oauth |
| `InventarioController` | /inventario |
| `LoginController` | — |
| `MaterialController` | /materiales |
| `MensajesConfiguracionRestController` | /api/configuracion/mensajes (solo ADMIN, P-126) |
| `MetodoController` | /metodo |
| `NotificationController` | /notifications |
| `OrdenProduccionController` | /produccion |
| `PedidoController` | /pedidos |
| `PedidoFotoRestController` | /api/pedidos |
| `ProveedoresController` | /proveedor |
| `RestAlbaranController` | /api/albaran/ |
| `RestCitaController` | /api/citas |
| `RestClienteController` | /api/cliente |
| `RestFacturaController` | /api/factura/ |
| `RestPedidoController` | /api/pedido/ |
| `RestWorkshopController` | /api/workshop |
| `RoleController` | /superadmin/roles |
| `SessionApiController` | /api |
| `SistemaAdminController` | /superadmin/sistema |
| `SoporteController` | /soporte |
| `SuperAdminController` | /superadmin |
| `SuscripcionController` | — |
| `UserController` | — |
| `UserRegistrationRestController` | /api/users (solo ADMIN de empresa; errores JSON con `UserApiErrorAdvice`, P-145) |
| `VersionController` | /version (público; solo `{"commit": "<sha>"}` de la versión activa, desde `HEROKU_SLUG_COMMIT`/`SOURCE_VERSION`, o `desconocido`; P-180) |
| `WorkshopController` | /workshop |

## Servicios (`models/service/`)

### Correo y alta de usuarios (P-145, paso 1a)

Spec: `docs/proyecto/specs/P-145-correo.md`.

- `CorreoService` (`@Service`, `JavaMailSender` por constructor): único punto de envío (en 1a solo el email de activación). Configuración: `spring.mail.host`, `spring.mail.username`, `spring.mail.password`, `app.mail.from` (`${MAIL_FROM:}`) y `app.mail.from-name` (`${MAIL_FROM_NAME:Taller Joyería}`).
  - `estaConfigurado()`: host, usuario, contraseña y remitente no vacíos. Al arrancar sin configuración, un `log.warn` "Correo de la plataforma sin configurar: faltan MAIL_HOST/MAIL_USER/MAIL_PASS/MAIL_FROM".
  - `ResultadoEnvio enviar(TipoCorreo, empresaId, destino, asunto, html)`: **nunca lanza**. `From` = `MAIL_FROM` con nombre visible `MAIL_FROM_NAME` (no el usuario SMTP). Motivos: sin configurar → "El correo de la plataforma no está configurado. Usa «Copiar enlace de activación» y envíaselo al usuario."; `MailAuthenticationException` → "El servidor de correo rechazó el usuario o la contraseña de envío."; cualquier otro fallo → "No se pudo conectar con el servidor de correo o rechazó el envío.".
  - Log: una línea por intento, `Correo tipo=ACTIVACION empresaId=<id> destino=j***@dominio resultado=ENVIADO|ERROR|SIN_CONFIGURAR error=<clase> causa=<clase raíz>` (`info` si se envió, `warn` si no). Nunca el token, el enlace, la contraseña ni el `getMessage()` de JavaMail.
- `TipoCorreo` (enum, `ACTIVACION`), `ResultadoEnvio` (record `enviado`, `motivo`), `ActivacionEmail` (asunto, `enlace(baseUrl, token)` y HTML con el nombre escapado).
- `InvitacionUsuarioService`:
  - `crearPendiente(UserCreationDTO, usernameAdmin)` (`@Transactional`): empresa del admin autenticado; valida usuario (obligatorio, ≤ 30, no repetido en toda la plataforma: `existsByUsername` + restricción única de BD, porque `tenantFilter` oculta los de otras empresas), email con formato válido y roles (`ROLE_USER`/`ROLE_ADMIN`). Error → `IllegalArgumentException` sin guardar nada. Guarda el usuario `PENDIENTE_ACTIVACION`, `active=false`, y su token (24 h). **No envía**.
  - `enviarActivacion(Invitacion)`: fuera de la transacción (después del commit) → `CorreoService`.
  - `regenerarToken(userId)` (`@Transactional`): `findByIdAndEmpresaId(id, TenantContext.requireTenant())` (vacío → `UsuarioNoEncontradoException`); no `PENDIENTE_ACTIVACION` → `UsuarioNoPendienteException`; reutiliza la fila de `activation_tokens` (`findByUserId`) con hash nuevo, +24 h y `used=false`, así el enlace anterior deja de valer.
  - `enlace(token)`: `app.base-url` sin barra final + `/activar-cuenta?token=`.
- `EmailService.enviarEmailActivacion` (alta de empresa del superadmin) delega en `CorreoService` y lanza `IllegalStateException(motivo)` si no se envía (rollback de `AltaEmpresaService`, como antes). `verificarConfiguracionInvitaciones()` y el envío al gestor usan `CorreoService.estaConfigurado()`. Citas, gestor y 2FA se migran en 1b.
- `CloudinaryService`: arranca sin `CLOUDINARY_*` (un `log.warn` "Cloudinary sin configurar").

#### Endpoints de `UserRegistrationRestController` (`/api/users/**`)

`SecurityConfig`: `/api/users/**` → `hasRole('ADMIN') and !hasRole('SUPER_ADMIN')` (403 si no). CSRF no requerido (`/api/**`). Errores siempre JSON `{"message": ...}` (`UserApiErrorAdvice`, solo este controlador): `IllegalArgumentException`/cuerpo ilegible → 400, no existe u otra empresa → 404 "El usuario no existe", no pendiente → 409 "El usuario ya está activo; no necesita enlace de activación.", `AccessDeniedException` → 403, resto → 500 "Error inesperado al gestionar el usuario. Inténtalo de nuevo o avisa a soporte." (`log.error` con traza).

| Método | URL | Respuesta 200 |
|---|---|---|
| POST | `/api/users/crear-pendiente` (cuerpo `UserCreationDTO`: `username`, `email`, `nombre`, `apellido`, `puesto`, `roles` [ids], `twoFactorEnabled`) | `{"message":"Usuario creado. Se ha enviado el email de activación.","emailEnviado":true,"userId":N}` o `{"message":"Usuario creado, pero el email no se pudo enviar","emailEnviado":false,"motivo":"...","userId":N}` |
| POST | `/api/users/{id}/reenviar-activacion` | `{"message":"Enlace de activación reenviado.","emailEnviado":true}` o `{"message":"Se ha generado un enlace nuevo, pero el email no se pudo enviar","emailEnviado":false,"motivo":"..."}` |
| POST | `/api/users/{id}/enlace-activacion` (no envía email; `Cache-Control: no-store`) | `{"enlace":"<APP_BASE_URL>/activar-cuenta?token=...","caduca":"2026-12-11T15:00:00+01:00","message":"Enlace generado. Caduca en 24 horas. El enlace enviado antes por email ya no sirve."}` |

- `UserController` (`GET /users`, admin de empresa): `UserRepository.findListadoByEmpresa` (activos + `PENDIENTE_ACTIVACION`). Superadmin sin cambios.
- Seguridad (#142/#146): eliminados `cred.json` y `apigoogledrice/GoogleDriveService` (y su inyección en `RestPedidoController`); los `.properties` ya no tienen valores por defecto para Gmail, Cloudinary, `google.oauth.*` ni `MAIL_HOST`. Nombres de variables en `.env.example`.

### Mensajes al cliente (P-126)

- `PlantillaMensajeService`: `obtener(empresaId, tipo)` (fila o valores por defecto sin guardar), `cambiarActiva(empresaId, tipo, activa)` (crea la fila si no existe), `renderizar(plantilla, valores)` (marcadores `{cliente}`, `{pedido}`, `{taller}`, `{telefonoTaller}`; nulo → vacío; marcador desconocido se deja tal cual), `textoEfectivo(p)` y `esPersonalizada(p)`. Genérico por `TipoMensaje`, para reutilizar en P-122/P-117.
- `AvisoPedidoTerminadoService.notificarSiProcede(Pedido)`: SMS al pasar a "Fin". Recibe `AppSms` por constructor (mockeable). Usa la empresa del pedido; si `TenantContext` está definido y no coincide, no envía (`log.warn`). No guarda el pedido. Estados en `estadoEnvioSms`: `ENVIADO` (`enviadoSms=true`, `fechaEnvioSms`), `ERROR: <código>` (se reintenta al volver a guardar), `SIN_TELEFONO`, `DESACTIVADO`. Devuelve `ResultadoSms` con `getAviso()` (texto para el usuario en `SIN_TELEFONO` y `ERROR`, si no nulo). Logs solo con id de pedido, id de empresa y código HTTP.
- `Pedido.getEstadoSmsClave()` (`ENVIADO`/`ERROR`/`SIN_TELEFONO`/`DESACTIVADO`/`NO_ENVIADO`) y `getEstadoSmsTexto()` (Enviado/Error/Sin teléfono/Desactivado/No enviado), `@Transient`; interpretan también los valores antiguos (`Mensaje: 200 OK`, `Error en el envío: ...`).
- `PedidoController.guardar` (`POST /pedidos/form`, actualización): añade `"aviso"` al JSON solo si el SMS no se envió por falta de teléfono o por error.

### Joyero asignado al pedido (P-115)

- `EmpleadoPedidoService` (`@Service`): **único sitio** con las reglas de asignación de un pedido a un joyero. #121 (roles) debe ampliar `asignablesEmpresaActual()` para limitarlo a los joyeros y añadir en `PedidoDao` la consulta por `empleadoUsuarioId`.
  - `asignablesEmpresaActual()`: empresa de `TenantContext.requireTenant()` → `UserRepository.findAsignablesByEmpresaId(empresaId)`; vuelve a filtrar empresa, `active` y `status` (`ACTIVO` o nulo), excluye `ROLE_SUPER_ADMIN` y ordena por nombre visible sin distinguir mayúsculas.
  - `usernameLogueado()`: `auth.getName()` de `SecurityContextHolder` (no se toca `CustomUserDetails`, que va en sesión).
  - `opcionesParaAlta(username)` / `opcionesParaEdicion(pedido, username)`: `List<OpcionEmpleado>` con la preselección de R4 (logueado en alta; en edición el asignado, o una opción histórica al principio; si no hay nada, el logueado). Si el logueado no es asignable se añade al principio `(null, "— Selecciona joyero —", false, true)`. Nombres visibles repetidos → etiqueta `"Nombre (username)"`.
  - `asignarEnAlta(pedido, idRecibido, username)` (R5): ignora lo que traiga el binding; vacío → logueado (si no es asignable: `EmpleadoNoValidoException("Selecciona el joyero asignado")`); id de un asignable → guarda id y `getNombreVisible()`; cualquier otro valor (otra empresa, inexistente, bloqueado, superadmin, no numérico) → `EmpleadoNoValidoException("Empleado no válido para esta empresa")` sin tocar el pedido.
  - `validarYAsignarEnEdicion(existente, idRecibido)` (R6): vacío o igual al id que ya tenía → conserva `empleado` y `empleadoUsuarioId` (históricos como "Anselmo" o usuarios bloqueados); id asignable → reasigna; otro valor → excepción **antes** de tocar el pedido.
- `EmpleadoNoValidoException` (`RuntimeException`): mensaje para el usuario.
- `UserRepository.findAsignablesByEmpresaId(Long)`: `SELECT DISTINCT ... LEFT JOIN FETCH u.roles`, `u.empresa.id = :empresaId` explícito (no depende de `tenantFilter`), `active = true`, `status` nulo o `ACTIVO`.
- `User.getNombreVisible()` (`@Transient`) y `User.nombreVisible(nombre, apellido, username)` estático: "nombre apellido", solo "nombre" o el username. `CustomUserDetails.getNombreCompleto()` reutiliza el estático.
- `models/dto/OpcionEmpleado`: clase con getters `getId()` (Long, null en la opción vacía y en el histórico sin usuario), `getEtiqueta()` (sin el sufijo " (histórico)"), `isHistorico()`, `isSeleccionada()`.
- `PedidoController`:
  - `GET /pedidos/form`, `/pedidos/form/{clienteId}`, `/pedidos/copiar/{id}`: atributo de modelo **`empleados`** = `opcionesParaAlta(...)`. Se elimina `empleadoLogueado` y ya no se rellena `pedido.empleado` al abrir el formulario. La copia no hereda el joyero del original.
  - `GET /pedidos/formEditar/{id}`: atributo **`empleados`** = `opcionesParaEdicion(pedido, ...)`. Eliminado el atributo `empleado` (`List.of("Anselmo")`).
  - `POST /pedidos/form`: el parámetro `empleado` se sustituye por **`empleadoUsuarioId`** (String, opcional; el `value` del `<select name="empleadoUsuarioId">`). En edición se valida antes de modificar el pedido; en alta se asigna antes de `save`. Si no es válido: **400 `{"error": "<mensaje>"}`** sin `save` ni SMS. El servidor rellena siempre `pedido.empleado` con el nombre visible.

### Endpoints de `MensajesConfiguracionRestController`

La empresa sale siempre de `TenantContext.requireTenant()`. `{tipo}` = nombre del enum (`SMS_PEDIDO_TERMINADO`); desconocido → 400 `{"error": "..."}`. Sin ADMIN → 403 (regla en `SecurityConfig` antes de `/api/**`). CSRF no requerido (`/api/**` ignorado).

| Método | URL | Cuerpo | Respuesta 200 |
|---|---|---|---|
| GET | `/api/configuracion/mensajes/{tipo}` | — | `{"tipo","activa","texto","textoPorDefecto","personalizado"}` |
| PUT | `/api/configuracion/mensajes/{tipo}` | `{"activa": true\|false}` (obligatorio y booleano, si no 400) | igual que GET, ya guardado |

`texto` es el texto efectivo que se envía (el personalizado o el de por defecto).

### Lista completa

AlbaranServiceImpl AlbaranesService ActivacionEmail AltaEmpresaService ArchivoAdjuntoService CorreoService InvitacionUsuarioService EmpleadoPedidoService ArchivoSubidaService CitaServiceImpl ClienteServiceImpl CloudinaryService ComentarioService CustomUserDetails CustomUserDetailsService DashboardServiceImpl EmailService FacturaFiscalService FacturaPdfService GestorService GestorTrimestralScheduler GoogleCalendarService GoogleDriveApiService GoogleOAuthService ICitaService IClienteService IDashboardService IMetodo IUploadFileService InventarioJoyeriaService NotificacionService NumeracionFacturaService NumeracionRegistroService PedidoService PedidoServiceImpl ProductoService ProductoServiceImpl ProveedorService ProveedorServiceImpl ServiceMetodo UploadFileServiceImpl UserService VigenciaEmpresaService CacheConfig EstadoRepository EstadoServiceImpl GrupoRepository GrupoServiceImpl MetalRepository MetalService ServicioRepository ServicioServiceImpl SubGrupoRepository SubgrupoService ArchivosQueueConsumer ArchivosRedisConsumer RedisConfig RedisQueueConsumer RedisQueueProducer RedisTestService ChecklistDataCleanup ChecklistSeeder ChecklistTranslationService WorkshopService WorkshopServiceImpl 

## Configuración

- ConfigHeroku.java
- GoogleOAuthConfig.java
- GoogleOAuthTokenClient.java
- MvcConfig.java
- SchedulingConfig.java
- SecurityConfig.java
- ServletInitializer.java
- SpringBootDataJpaApplication.java

## Presupuestos (P-117 fase 1)

Spec: `docs/proyecto/specs/P-117-presupuestos.md`. Entidades y DAO en `bd.md`. Controladores nuevos: `PresupuestoController` (`/presupuestos`) y `RestPresupuestoController` (`/api/presupuesto/`). Servicios nuevos: `NumeracionPresupuestoService`, `PresupuestoCalculoService`, `PresupuestoService`, `PresupuestoPdfService` (y la excepción `PresupuestoValidacionException`). _(Las tablas generales de arriba se completarán cuando se fusione el PR #131, para no generar conflictos.)_

### Servicios
- `NumeracionPresupuestoService.asignar(p, empresaId)`: bloquea la empresa (`bloquearParaNumeracion`) y asigna `PR-AAAA-NNNNNN` con `ultimoNumero(empresa, año de emisión) + 1`. Lanza `IllegalArgumentException` si ya tiene número.
- `PresupuestoCalculoService` (sin estado): `calcular(p)` rellena `importe` de cada línea, `baseImponible`, `cuotaIva`, `cuotaRetencion` y `total` (S5, `BigDecimal` `HALF_UP`); `validar(p)` devuelve los mensajes del criterio 5 (cliente, fechas, IVA 21/10/4, IRPF solo empresa y 0–100, al menos una línea, producto, cantidad > 0, precio ≥ 0, descuento 0–100, longitudes). `TIPOS_IVA` para el selector.
- `PresupuestoService` (`@Transactional`, empresa de `TenantContext.requireTenant()`; sin tenant lanza `AccessDeniedException`):
  - `buscar(FiltroPresupuesto, Pageable)` (orden `PresupuestoSpecs.ORDEN_LISTADO`, cliente inicializado), `obtener(id)` (null si no es de la empresa; carga cliente, empresa, pedido y líneas), `listarPorCliente`, `clientesDeEmpresa`, `pedidosDeCliente`, `buscarProductos(term)` (nombre o código, máx. 30), `nuevo(clienteId)` (hoy, hoy + 30, IVA 21, BORRADOR; cliente ajeno se ignora). `idsClientesEmpresa(clientes)` (ids de clientes empresa para las plantillas) y `completarLineas(presupuestoId, lineas)` (concepto e importe para repintar el formulario; solo lectura).
  - `guardar(PresupuestoForm form, List<LineaPresupuestoForm>)` → `PresupuestoGuardado` (presupuesto, `alta`, `aviso`). Recarga cliente/pedido/productos con `findByIdAndEmpresaId`/`findByNpedidoAndEmpresaId` (ajeno → `AccessDeniedException`), pedido de otro cliente → error de validación, errores → `PresupuestoValidacionException(getErrores())` sin guardar nada. Edición: solo BORRADOR/ENVIADO (si no, `IllegalStateException(NO_EDITABLE)`); un ENVIADO sigue ENVIADO y devuelve `aviso = AVISO_REENVIAR`. El concepto de cada línea se copia del producto; al editar se conserva el snapshot guardado para el mismo producto. El número no cambia.
  - `cambiarEstado(id, destino)`: solo transiciones de `EstadoPresupuesto.puedePasarA`; ACEPTADO/RECHAZADO ponen `fechaRespuesta`, Reabrir (→ BORRADOR) la vacía. `duplicar(id)`: BORRADOR nuevo con número nuevo, fechas de hoy y las mismas líneas. `eliminar(id)`: solo BORRADOR. Ids ajenos → `AccessDeniedException`; reglas incumplidas → `IllegalStateException` con el mensaje para el flash.
  - Nunca modifica `Producto` (sin movimientos de stock).
- `PresupuestoPdfService.generar(p)`: OpenPDF con el estilo de `FacturaPdfService` (título PRESUPUESTO, número, fecha, "Válido hasta", logo y datos de la empresa, cliente con NIF si es empresa, líneas, base, IVA, "Retención IRPF (x %)" y "TOTAL A PAGAR" si hay retención —si no, "TOTAL"—, observaciones, condiciones y pie "Este documento no es una factura."). Solo usa datos ya cargados (sirve fuera de transacción). Error → `IllegalStateException("No se pudo generar el PDF del presupuesto", e)`.

### Endpoints (`PresupuestoController`, sin `@SessionAttributes`)
| Método y ruta | Respuesta |
|---|---|
| `GET /presupuestos/listar?cliente=&estado=&desde=&hasta=&numero=&page=` | vista `presupuesto/listar` (10 por página). Filtros inválidos se ignoran (atributo `warning`). |
| `GET /presupuestos/form[?clienteId=X]` | vista `presupuesto/form` (alta) |
| `GET /presupuestos/editar/{id}` | vista `presupuesto/form`; ACEPTADO/RECHAZADO → `redirect:/presupuestos/ver/{id}` con flash `error` "Un presupuesto aceptado o rechazado no se puede modificar" |
| `POST /presupuestos/form` | OK → `redirect:/presupuestos/ver/{id}` con flash `success` (y `warning` = aviso de reenviar si era ENVIADO); errores → vista `presupuesto/form` con `errores` |
| `GET /presupuestos/ver/{id}` | vista `presupuesto/ver` |
| `POST /presupuestos/{id}/estado` (param `estado` = `ENVIADO`, `ACEPTADO`, `RECHAZADO` o `BORRADOR` para Reabrir) | `redirect:/presupuestos/ver/{id}` con flash `success` o `error` |
| `POST /presupuestos/{id}/duplicar` | `redirect:/presupuestos/editar/{nuevoId}` con flash `success` |
| `POST /presupuestos/{id}/eliminar` | `redirect:/presupuestos/listar` (`success`) o `redirect:/presupuestos/ver/{id}` (`error` si no es BORRADOR) |
| `GET /presupuestos/pdf/{id}` | `application/pdf`, `inline; filename="presupuesto-PR-AAAA-NNNNNN.pdf"`, `Cache-Control: private, no-store`; 404 si no es de la empresa; 500 si falla la generación |
| `GET /presupuestos/cargar-productos/{term}` | JSON `[{id, nombre, codigo, precio, descuento}]` (catálogo de la empresa, por nombre o código) |
| `GET /presupuestos/pedidos-cliente/{clienteId}` | JSON `[{npedido, numero, fecha (dd/MM/yyyy), estado, tipoPedido, pieza}]`; cliente ajeno → `[]` |
| `GET /api/presupuesto/listarPorCliente?clienteId=X[&page=&size=]` | JSON `{recordsTotal, recordsFiltered, data:[{id, numero, fechaEmision, fechaValidez (ISO), concepto, baseImponible, total, estado (visible, incl. CADUCADO), estadoEtiqueta, caducado}]}`; cliente ajeno → `data` vacío. `size` máx. 500 |

Presupuesto de otra empresa (o inexistente): `pdf` → 404; `ver`, `editar`, `POST form`, `estado`, `duplicar`, `eliminar` → `redirect:/presupuestos/listar` con flash `error` "El presupuesto no existe". Errores inesperados: `log.error` con el id y flash `error` no vacío.

### Atributos de modelo (para `dev-frontend`)
- `presupuesto/listar`: `titulo`, `presupuestos` (`Page<Presupuesto>`; usar `p.estadoVisible` —`CADUCADO` incluido— y `p.estadoVisible.etiqueta`, `p.cliente.nombre`, `p.total`, `p.fechaEmision`, `p.fechaValidez`, `p.numero`), `page` (`PageRender`, URL con los filtros; `paginator-nav :: paginator`), `filtro` (`FiltroPresupuesto`: `cliente`, `estado`, `desde`, `hasta`, `numero`), `clientes` (`List<Cliente>` de la empresa), `clientesEmpresa` (`Set<Long>` de ids de clientes empresa, calculado con `FacturaFiscalService.esEmpresa`; las plantillas no replican la regla), `estados` (`EstadoPresupuesto.values()`), opcional `warning`.
- `presupuesto/form`: `titulo`, `presupuesto` (campos `id`, `numero`, `estado`, `fechaEmision`, `fechaValidez`, `ivaPorcentaje`, `retencionIrpf`, `concepto`, `observaciones`, `condiciones`, `cliente`), `edicion` (boolean), `lineas` (`List<LineaPresupuestoForm>`: `productoId`, `concepto`, `cantidad`, `precio`, `descuento`, `importe`; usar esto y no `presupuesto.items`. Al volver con errores, `PresupuestoService.completarLineas` rellena `concepto` desde el snapshot guardado o el producto de la empresa —nunca desde `linea_concepto[]`— e `importe`), `clientes`, `clientesEmpresa` (igual que en el listado; `data-empresa` de cada opción), `pedidos` (mapas como en `pedidos-cliente`), `pedidoSeleccionado` (npedido o null), `clienteEmpresa` (mostrar "IRPF %" solo si es true), `tiposIva` (21, 10, 4), `avisoEnviado` (true si se edita un ENVIADO: mostrar "Has modificado un presupuesto ya enviado; vuelve a enviarlo al cliente"), `errores` (`List<String>`, vacía si no hay).
- `presupuesto/ver`: `titulo`, `presupuesto` (con `cliente`, `empresa`, `pedido`, `items` cargados; importes `baseImponible`, `cuotaIva`, `cuotaRetencion`, `total`, `retencionIrpf`), `lineas`, `estadoVisible`, `transiciones` (`Set<EstadoPresupuesto>` permitidas: pintar un botón por cada una; `BORRADOR` = "Reabrir"), `puedeEditar`, `puedeEliminar`, `clienteEmpresa`, `nifCliente`.

### Calidad (SonarCloud)
- Comentarios: Sonar (S1135) marca como TODO la palabra española "todo"; en estos ficheros se ha reformulado. No queda trabajo pendiente marcado en el código: lo que falta de P-117 (envío por email, SMS y conversión a pedido) está en las fases 2–4 de la spec.
- `PresupuestoService.guardar`, `PresupuestoCalculoService.validar` y `PresupuestoSpecs.filtrar` están divididos en métodos privados para bajar la complejidad cognitiva, sin cambios de comportamiento (los cubren los mismos tests).

### Campos del formulario `POST /presupuestos/form`
- Cabecera: `id` (oculto, solo en edición), `clienteId`, `pedidoId` (opcional), `fechaEmision`, `fechaValidez` (`yyyy-MM-dd` o `dd/MM/yyyy`), `ivaPorcentaje` (21/10/4), `retencionIrpf` (vacío = sin retención), `concepto`, `observaciones`, `condiciones`. Se enlazan en el DTO `models/dto/PresupuestoForm` (atributo `presupuestoForm`), nunca en la entidad `Presupuesto` (regla Sonar S4684): estado, número, importes o empresa no existen en el DTO y cualquier parámetro con esos nombres se ignora. Al volver con errores, el controlador construye un `Presupuesto` solo para pintar (`presupuesto` en el modelo) y no lo guarda.
- Líneas (arrays paralelos, mismo orden): `linea_producto[]` (id de producto, obligatorio), `linea_cantidad[]`, `linea_precio[]` (sin IVA), `linea_descuento[]` (vacío = 0). Admiten coma o punto decimal. `linea_concepto[]` se puede enviar pero se ignora (el concepto sale del producto). Las filas completamente vacías se descartan.

## Facturas (P-133 fase 1)

Spec: `docs/proyecto/specs/P-133-facturas.md`. Importes en la entidad (dev-bd): `Factura.getTotal()` = total guardado (Lombok), `getBaseImponible()` = suma de líneas, `getTotalAPagar()` = total guardado o, si es null, base + cuota IVA (0 si no hay) − retención IRPF (2 decimales, HALF_UP). `getSubTotal()` @Deprecated (= base).

- **Causa raíz del listado cortado**: con `spring.jpa.open-in-view=false`, las vistas leían `Factura.items` sin sesión (`LazyInitializationException`). `ClienteServiceImpl.findByvenviadoagestor`, `findByvenviadoagestorS`, `findByClienteAndProveedorAndTipo` y `findFacturaByIdPage` son ahora `@Transactional(readOnly = true)` y, antes de devolver, el helper privado `inicializarLineas(Page<Factura>)` inicializa cliente, líneas y el producto de las líneas sin snapshot (`precioEmitido` null). Las líneas se cargan por lotes (`@BatchSize(50)`). Siguen filtrando por `empresaActual()`.
- `FacturaController`:
  - `GET /facturas/listarFacturasSinContabilizar` y `GET /facturas/listarFacturasContabilizadas`: 10 por página, `id` descendente (constantes `TAMANO_PAGINA`, `ORDEN_RECIENTES`). Atributos del modelo sin cambios: `facturas` (`Page<Factura>`), `page` (`PageRender`), `titulo`, `clientes`, `tipos` (sin contabilizar). `date` (contabilizadas) eliminado en P-140.
  - `POST /facturas/buscar`: misma paginación y orden; la URL del `PageRender` pasa de `/listarFactura` (inexistente) a `/facturas/listarFacturasSinContabilizar`. Una sola consulta (antes tres). Atributos sin cambios (`facturas`, `page`, `cantidad`, `textoR`, `titulo`, `clientes`, `tipos`, `countMaterial`, `countProveedor`).
  - `GET /facturas/ver/{id}`: `totalConImpuestos` = `factura.getTotalAPagar()`; `total` = `factura.getBaseImponible()`.
  - En las plantillas usar `factura.totalAPagar` (Total) y `factura.baseImponible` (Base imponible).
- `GET /api/factura/listarPorCliente` (`RestFacturaController`): cada elemento de `data` lleva `id`, `nfactura` (nuevo, puede ser null), `dfechaAlbaran`, `cliente.nombre`, `tipoPedido`, `subTotal` (ahora = total a pagar; se mantiene la clave por compatibilidad con `ver.html`) y `totalAPagar` (nuevo, mismo valor).
- `FacturaPdfService`: "TOTAL A PAGAR" se pinta siempre con `getTotalAPagar()` (facturas antiguas sin `ivaTotal`: cuota 0).
- `GestorService` (envío al gestor): el ZIP lleva `Factura.pdfEmitido` si existe (el PDF entregado al cliente); solo si no hay PDF emitido se regenera con `FacturaPdfService.generar`.

## Facturas (P-140 fase 2)

Spec: `docs/proyecto/specs/P-140-facturas-fase2.md`. Entrega: `docs/proyecto/entregas/P-140.md`.

- **Panel de inicio** (`DashboardServiceImpl`, `GET /admin/dashboard-gestion`): `getFacturacionTotal()`, `getFacturacionMesTotal(inicio, fin)` y `getFacturacionDia(inicio, fin)` suman el **total a pagar** de cada factura (base + IVA − retención), igual que el listado, el detalle y el PDF. Leen `IFacturaDao.lineasParaTotalesDeEmpresa[EnPeriodo]` (proyección `LineaTotalFactura`, una fila por línea; no carga `Factura` ni `pdfEmitido`) y agrupan por factura en el helper `sumarTotalesAPagar` (base con `ItemFactura.importe`, total con `Factura.calcularTotalAPagar`, acumulado en `BigDecimal` y redondeado a 2 decimales). Siguen filtrando por `empresaActual()` (`AccessDeniedException` sin tenant) y devuelven 0,0 sin facturas. Nombres y tipos sin cambios: `AdminDashboardController` y la plantilla no cambian. Las cifras suben en facturas antiguas cuyo `total` guardado no lleva IVA.
- **Regla única** (entidades): `Factura.calcularCuotaIva`, `Factura.calcularTotalAPagar`, `ItemFactura.importe` (estáticos). `getTotalAPagar()` y `calcularImporte()` delegan en ellos. Nuevo `Factura.getCuotaIva()` (`Double`, null sin `iva` ni `ivaTotal`).
- **PDF** (`FacturaPdfService.generar`): la línea de cuota se pinta siempre que haya `iva` o `ivaTotal`, con el valor de `getCuotaIva()` (antes solo con `ivaTotal`, y el TOTAL A PAGAR sumaba una cuota no pintada). Etiqueta: "IVA x % · cuota" para particulares con `iva`; si no, "Cuota de IVA" (ya no sale "IVA null %"). El PDF emitido guardado (`pdfEmitido`) no cambia: el arreglo se ve en los PDF regenerados.
- **`GET /api/cliente/ver/{id}`** (`RestClienteController`, F13): devuelve `ResponseEntity`; 404 si el cliente no existe o es de otra empresa (antes 200 con cuerpo vacío). Pedidos de `PedidoService.findAllByClienteIds` (`npedido`, `ref`, `estado`) y facturas de `IClienteService.findFacturaByIdPage` (`id`, `nfactura`, `total` = total a pagar, `totalAPagar`), ambos transaccionales y filtrados por empresa. Ya no recorre `Cliente.getPedido()`/`getFacturas()` (lanzaban `LazyInitializationException` con `open-in-view=false`).
- **`FacturaController`** (F11): sin campos de instancia `fechadefactura`, `total`, `anticipo` ni `date`; `listarFacturasContabilizadas` ya no añade `date` al modelo (ninguna plantilla lo usaba).
- `Producto` con `@BatchSize(size = 50)`.
- Pendientes de la fase 1: F11 y F13 hechos; F10 descartado (la tabla de la ficha del cliente es DataTables en cliente); F12 y F14 pasan a la revisión general #138. Punto 2 de #140 (datos de facturas antiguas) bloqueado hasta que Juanma revise las consultas de diagnóstico de `bd.md`.

## Manejo de errores

- Log con SLF4J (`LoggerFactory.getLogger(getClass())` o Lombok `@Slf4j`); nunca `catch` vacío, `printStackTrace()` ni `System.out`: `log.error("mensaje {}", id, e)` con la excepción como último argumento, y al usuario un flash `error` (o código HTTP en endpoints binarios) con texto no vacío. En el log solo identificadores técnicos, sin datos personales (P-116).

## Tests

- FacturaNavigationTest.java
- FacturaPdfAccessTest.java
- FacturaVerTemplateTest.java
- SoporteControllerTest.java
- UserTenantAccessTest.java
- AlbaranControllerErroresTest.java, ClienteControllerVerFotoTest.java, FacturaGestorErroresTest.java (helper `LogCaptura`), ClienteServiceImplStubsTest.java (P-116)
- EmpresaVigenciaJpaTest.java
- ItemFacturaSnapshotTest.java
- AltaEmpresaServiceTest.java
- CustomUserDetailsServiceModeTest.java
- FacturaFiscalServiceTest.java
- FacturaPdfServiceTest.java
- GestorPdfExportTest.java
- NumeracionFacturaJpaTest.java
- NumeracionFacturaServiceTest.java
- NumeracionRegistroJpaTest.java
- TenantIsolationJpaTest.java
- VigenciaEmpresaServiceTest.java
- FacturaListadoServiceTest.java (P-133: `@DataJpaTest` sin transacción de test; listados, búsqueda y facturas del cliente leídas fuera de sesión y sin facturas de otra empresa)
- FacturaPdfServiceTest.java y GestorPdfExportTest.java ampliados en P-133 (TOTAL A PAGAR siempre; PDF emitido en el ZIP; facturas de otra empresa no se envían)
- P-140: DashboardFacturacionTest.java (`@DataJpaTest` + `DashboardServiceImpl`: panel = listado, tipo 68 sin cuota, periodo, aislamiento, sin tenant), RestClienteControllerTest.java (F13), FacturaDaoJpaTest.java (proyección del panel), FacturaTotalesTest.java, ItemFacturaSnapshotTest.java y FacturaPdfServiceTest.java ampliados (reglas estáticas, cuota de IVA en el PDF)
- AccessModeFilterTest.java
- TenantFilterVigenciaTest.java
- P-115: UserAsignablesJpaTest.java (`models/dao/`, consulta de asignables por empresa y persistencia de `Pedido.empleadoUsuarioId`), EmpleadoPedidoServiceTest.java (reglas R1-R6 con repositorio simulado), PedidoEmpleadoControllerTest.java (modelo de `editar`, 400 sin `save` ni SMS en edición y alta)
- P-126: PlantillaMensajeServiceTest.java, AvisoPedidoTerminadoServiceTest.java (Infobip simulado con `mock(AppSms.class)`), MensajesConfiguracionRestControllerTest.java (unitario, aislamiento por empresa), MensajesConfiguracionSecurityTest.java (`@WebMvcTest` + `SecurityConfig` real: USER → 403, ADMIN → 200), PlantillaMensajeJpaTest.java (dev-bd)

## Deuda conocida

- `catch` autogenerados y TODO del IDE: resuelto en los ficheros de P-116; quedan `printStackTrace` en otros controladores fuera de ese alcance. Si falla la copia de la foto de un albarán que ya tenía foto, la anterior se pierde (se borra antes de copiar). `MvcConfig` sirve `/upload/**` desde `C:/temp/fotos/`. `ClienteServiceImpl.count()` @Deprecated (devuelve null).
- `AppSms` (ya `@Service`, ahora inyectado en `AvisoPedidoTerminadoService`): la credencial de Infobip y el remitente siguen escritos en el código (T-001, bloqueado: necesita a Juanma). Además usa `System.out`/`printStackTrace` en sus `catch` y tiene un campo `PedidoService` sin uso; no se ha tocado en P-126.
- `Pedido.fechaEnvioSms` es `@Temporal(DATE)`: en BD se pierde la hora del envío (la ficha mostraría 00:00). Pasarlo a `TIMESTAMP` corresponde a dev-bd.
- `POST /pedidos/form` responde `success: true` aunque falle `pedidoService.save` en una actualización (anterior a P-126).

## Roles (P-134 fase 1)

- Página `/superadmin/roles` (antes `/admin/roles`, que daba 404 en las dos instancias): solo `SUPER_ADMIN` (regla `/superadmin/**`) y solo en la instancia `superadmin` (`AccessModeFilter`). `SecurityConfig` ya no tiene `/admin/roles/**` ni `/roles/**`.
- `RoleController` (sin enlazar la entidad): `GET` → `roles/roles` con `roles` (`List<Role>`, sin `ROLE_SUPER_ADMIN`, primero los del sistema), `usuariosPorRol` (`Map<Long, Long>`, recuento global, solo lo ve el superadministrador), `roleForm` y `titulo`. `POST /superadmin/roles` (alta), `POST /update` (`id`, `etiqueta`, `descripcion`, `estado`; un `nombre` se ignora), `POST /toggle` (`id`) y `POST /delete` (`id`). Siempre `redirect:/superadmin/roles` con flash `successMessage` o `errorMessage`; nunca 500 por reglas de negocio.
- `RoleForm` (`models/dto`): `id`, `etiqueta` (`@NotBlank @Size(max=60)`), `descripcion` (`@Size(max=255)`), `estado` (`Boolean`): con la casilla y el marcador `_estado` de Spring, sin marcar = `false`; si no llega nada, `null` = activo al crear y sin cambios al editar.
- `IRoleService`/`RoleService`: `generarCodigo` (mayúsculas, sin tildes, ñ → N, espacios y guiones → `_`, sin otros caracteres ni `_` repetidos, un único `ROLE_`, máximo 50), `crear`, `actualizar`, `cambiarEstado`, `eliminar`, `asignables()`, `validarAsignables(ids[, actuales])` y `comprobarCambioAdministrador`. Errores como `RoleValidacionException` (extiende `IllegalArgumentException`, así el alta por API sigue dando 400). Roles del sistema (`CODIGOS_SISTEMA` o `sistema = true`): no se desactivan ni se eliminan. Un rol con usuarios no se elimina ("No se puede eliminar: lo tienen N usuarios.").
- `User.getGrantedAuthorities()` solo concede los roles con `estado = true`: el cambio se nota en el siguiente login (D6). `UserService` crea `ROLE_ADMIN` activo y de sistema si faltara (normalmente lo hace `RoleSeeder`).
- Asignación a usuarios: el alta (`InvitacionUsuarioService.crearPendiente`, `/register`) y la ficha (`/user/profile`, `/user/updateProfile`) ofrecen `roleService.asignables()` (activos, sin superadmin) y validan con `validarAsignables`: superadmin, inactivo nuevo o inexistente se rechazan (400 en la API; `errorMessage` en la ficha, sin guardar nada). Un rol inactivo que el usuario ya tenía se puede conservar al editar su ficha. Solo un Administrador (rol `ROLE_ADMIN` activo) puede dar o quitar `ROLE_ADMIN` (respuesta 3 de Juanma).
- Tests: RoleServiceTest, RoleControllerTest (standalone), RoleSecurityTest (`@WebMvcTest` + `SecurityConfig` real en modo `superadmin`: SUPER_ADMIN 200, ADMIN/USER 403, anónimo → login, `/admin/roles` 404; la vista se sustituye por un bean `roles/roles` para no depender de la plantilla), RoleSecurityEmpresasTest (modo `company`: 404), UserAuthoritiesTest, UserRolesAsignablesTest, AccessModeFilterTest y UserRegistrationRestControllerTest ampliados.
- Fase 2a hecha (ver sección siguiente) y fase 2b (pantalla de casillas, menú y botones según permisos: sección «Permisos por sección (P-134 fase 2b)»). Tras desplegar la 2b ya se pueden asignar Tienda, Taller y roles propios a usuarios reales.

## Permisos por sección (P-134 fase 2a, seguridad)

- **Modelo:** enum `SeccionApp` (9 secciones) y tabla global `permisos_rol` (dev-bd, `bd.md`). Autoridades `SECCION_<SECCION>_VER|CREAR|MODIFICAR`.
- **Login:** `CustomUserDetailsService` concede los roles activos (`User.getGrantedAuthorities()`) más `IPermisoRolService.autoridadesDe(roles)` (`PermisoRolService`): solo roles activos; `ROLE_SUPER_ADMIN` → ninguna `SECCION_*`; `ROLE_ADMIN` → todas sin consultar la tabla (`PANEL` solo `_VER`); el resto → unión de las filas de sus roles (`findByRole_IdIn`, nunca con lista vacía), normalizada (crear o modificar ⇒ ver; `VER_Y_EDITAR` ⇒ crear = modificar; `SOLO_VER` ⇒ solo ver). Filas con sección desconocida (`seccion == null`) se ignoran con WARN. Se calcula una vez por login (D6): cambiar permisos se nota al volver a entrar.
- **Reglas por URL:** `util/ReglasAcceso` es la fuente de verdad (lista ordenada, sin Spring); `SecurityConfig` la recorre con `antMatchers(metodo, patrones).access(expresion)` y termina con `anyRequest()` = `isAuthenticated() and !hasRole('SUPER_ADMIN')`. Orden: públicas / `/superadmin/**` → solo Administrador (`/empresa/perfil`, `/api/configuracion/mensajes`, `/auditoria`, `/correo`, `/api/correo`, `/api/checklist-admin`, `/api/workshop/debug`, `/tienda-online`) → siempre permitidas (`/user/**`, `/soporte/**`, `/notifications/**`, `/api/session-ping`, `/api/google/**`, `/upload/**`, `/clear-cookies`) → apoyo de solo lectura (`/api/cliente/**`, estadísticas y listados por cliente de la ficha) → secciones (filas específicas, después `POST/PUT/PATCH/DELETE` → `_MODIFICAR`, y el resto → `_VER`). Expresión de sección: `!hasRole('SUPER_ADMIN') and (hasRole('ADMIN') or hasAuthority('SECCION_X_NIVEL'))`. Los patrones de una sola ruta fuera de un prefijo se escriben con `/**` (`/listar/**`) para que la barra final no caiga en `anyRequest()`.
- **Añadir un controlador:** clasificar sus rutas en `ReglasAcceso`; `ReglasAccesoCoberturaTest` falla si alguna ruta de `controllers/` o `apisms/` no casa con ninguna regla.
- **Página de entrada** (formulario y 2FA): `ReglasAcceso.destinoTrasLogin` → superadministrador `/superadmin/dashboard`; Administrador `/listar`; resto `SeccionApp.urlEntrada` (Clientes, Trabajos, Presupuestos, Facturas, Citas, Inventario, Panel, Configuración, Usuarios; sin secciones `/user/profile`). Se quitó `defaultSuccessUrl("/listar", true)`.
- **Dentro de controladores:** `PermisosUsuario` (`@Component`): `tiene(autoridad)` (cierto con `ROLE_ADMIN`, falso para el superadministrador), `exigir(autoridad)` → `AccessDeniedException` (403) y `esAdministrador()` estático.
  - `POST /pedidos/form` (alta y edición): la URL admite Crear o Modificar; `PedidoController.guardar` exige, antes de escribir y fuera del `try`, `SECCION_TRABAJOS_MODIFICAR` si llega el `npedido` de un pedido existente y `SECCION_TRABAJOS_CREAR` en otro caso (un `npedido` inexistente acaba en alta, así que también exige Crear).
  - `GET /pedidos/ver/{id}` y `GET /pedidos/pedidos/form/{c}/{p}` sin pedido → `redirect:/pedidos/listarPedidos` (antes `/listar`, que el Taller no tiene).
  - `POST /users/deactivate/{id}`: un no administrador (con Usuarios) no da de baja a un usuario con `ROLE_ADMIN` (403). Las comprobaciones `isAdmin` de editar a otros no cambian hasta la 2b.
- `RoleService.eliminar` borra antes `permisos_rol` del rol (`deleteByRole_Id`; en H2 no hay `ON DELETE CASCADE`).
- Sin `@Secured`/`@PreAuthorize` en `controllers/` (no había `@EnableGlobalMethodSecurity`: eran inertes).
- `/verify_2fa/reenviar` pasa a `isAuthenticated()` (antes caía en `anyRequest()`, que negaba al superadministrador aunque `AccessModeFilter` le dejaba llegar).
- Tests: PermisoRolServiceTest, SeccionAppTest, ReglasAccesoTest, ReglasAccesoCoberturaTest, SeccionSecurityTest (`@WebMvcTest` con controlador de prueba que responde 200 a todo y `SecurityConfig` real), CustomUserDetailsServicePermisosTest, PermisosUsuarioTest, PedidoGuardarPermisoTest, UserBajaAdminTest; ajustados TwoFactorWebFlowTest (usuario con `SECCION_CLIENTES_VER` y destino por rol tras el 2FA), CustomUserDetailsServiceModeTest, RoleServiceTest, PedidoEmpleadoControllerTest y UserRolesAsignablesTest.

## Permisos por sección (P-134 fase 2b, seguridad)

- **Pantalla de casillas** — `PermisoRolController` (`@RequestMapping("/superadmin/roles/{id}/permisos")`, constructor con `IPermisoRolService` e `IRoleService`). Seguridad: regla `/superadmin/**` → `SUPER_ADMIN` (`ReglasAcceso`) y 404 en la instancia `company` (`AccessModeFilter`); CSRF por defecto. Permisos y roles son configuración global (D3b, sin `empresa_id`): no lee ni escribe datos de negocio.
  - `GET` → vista `roles/permisos` con `role` (`Role`), `filas` (`List<FilaPermiso>`, 9 en el orden de `SeccionApp`), `esAdministrador` (`boolean`, `ROLE_ADMIN`) y `titulo` («Permisos de <nombre visible>»). Rol inexistente, id nulo o `ROLE_SUPER_ADMIN` → `redirect:/superadmin/roles` con `errorMessage` «El rol no existe.» (nunca 500).
  - `POST` (`@ModelAttribute("permisosRolForm") PermisosRolForm`): campos `filas[i].seccion` (código del enum, p. ej. `CLIENTES`), `filas[i].ver`, `filas[i].crear`, `filas[i].modificar` (`Boolean`; sin enviar = `false`; admite `true`/`on` y el marcador `_filas[i].x` de Thymeleaf). Solo se enlazan campos `filas*` y como mucho 32 filas; un índice mayor → listado con «Datos de permisos no válidos.». Códigos desconocidos se ignoran; secciones repetidas se suman. Éxito → `redirect:/superadmin/roles/{id}/permisos` con `successMessage` «Permisos de <rol> guardados. Se aplican cuando cada usuario vuelva a iniciar sesión.»; error de negocio (Administrador, superadministrador) → mismo destino con `errorMessage`; rol inexistente → listado con `errorMessage`.
  - Para la plantilla: en la casilla única «Crear / modificar» de las secciones `VER_Y_EDITAR` basta enviar `filas[i].modificar` (el servicio iguala crear y modificar). `FilaPermiso` tiene `seccion` (`SeccionApp`: `nombreVisible`, `icono`, `casillas`), `codigo` (= `seccion.name()`), `ver`, `crear`, `modificar`.
- **`IPermisoRolService`** (`PermisoRolService`, ahora con `RoleRepository`):
  - `permisosDe(roleId)`: una `FilaPermiso` por sección, normalizada; sin fila → `false`; filas con sección desconocida, ignoradas. `ROLE_ADMIN` → todo marcado (Panel solo Ver) sin consultar. Rol inexistente → `RoleValidacionException("El rol no existe.")`.
  - `guardar(roleId, Map<SeccionApp, boolean[]>)` (`@Transactional`): rechaza `ROLE_ADMIN` («El Administrador tiene siempre todos los permisos.») y `ROLE_SUPER_ADMIN`; normaliza; escribe **una fila por sección del enum** (actualiza las existentes, crea las que falten, las no enviadas a `false`) y **nunca borra** (ni las de sección desconocida), así `RoleSeeder` no vuelve a sembrar un rol del sistema que se quede sin permisos. Un rol desactivado se puede editar. Log INFO solo con el código del rol.
  - `seccionesConVer(roles)`: `Map<Long, List<SeccionApp>>` (orden del enum) con una sola consulta `findByRole_IdIn` (nunca con lista vacía); `ROLE_ADMIN` → todas sin consultar; cada rol con id tiene entrada (lista vacía si ninguna).
- **`IRoleService.buscarGestionable(id)`** (antes privado en `RoleService`): rol por id; nulo, inexistente o `ROLE_SUPER_ADMIN` → `RoleValidacionException("El rol no existe.")`.
- **`RoleController`**: el listado añade `resumenPermisos` (`Map<Long, List<SeccionApp>>`, de `seccionesConVer`); el alta con éxito redirige a `/superadmin/roles/{id}/permisos` con «Rol X creado. Ahora marca sus permisos.».
- **`SeccionApp.todasLasAutoridades()`**: lista inmutable de las 25 autoridades del Administrador (Ver, Crear y Modificar de cada sección; Panel solo Ver). La usan `PermisoRolService.autoridadesDe` y `VistaPermisosAdvice`.
- **`VistaPermisosAdvice`** (`@ControllerAdvice` sin dependencias; métodos estáticos sobre el `SecurityContext`; arranca en todos los `@WebMvcTest`). Atributos de modelo en **todas** las vistas:
  - `urlInicio` (`String`): `ReglasAcceso.destinoTrasLogin(autoridades)` (Taller `/pedidos/listarPedidos`; Tienda, Usuario (antiguo) y Administrador `/listar`; sin secciones `/user/profile`; superadministrador `/superadmin/dashboard`); anónimo o sin sesión → `null`. Uso: `th:href="@{${urlInicio ?: '/user/profile'}}"`.
  - `permisosSeccion` (`List<String>`): autoridades `SECCION_*` del usuario, ordenadas. Con `ROLE_ADMIN` (sin `SUPER_ADMIN`) → `SeccionApp.todasLasAutoridades()` aunque la sesión no las tenga; superadministrador o anónimo → `[]`. `admin_layout.html` lo publica en `window.PERMISOS_SECCION` y `window.tienePermiso('TRABAJOS_MODIFICAR')` (sin el prefijo `SECCION_`). Solo nombres de autoridades: nada de datos del usuario ni de la empresa. Con Boot 2.5 los atributos por defecto no se añaden a las URL de redirección.
- **`ReglasAcceso`** (QA 3): variantes con barra final en las altas exactas: `/presupuestos/form/`, `/inventario/compras/nueva/`, `/produccion/nueva/`, `/users/new/` → `_CREAR`.
- **Fuera de la 2b (hecho en la 2c, ver sección siguiente):** los `isAdmin` de `UserController`.
- Tests: PermisoRolServiceTest (ampliado), PermisoRolSeederJpaTest (ampliado: criterio 7, sin duplicados, conserva sección desconocida, resumen con datos sembrados), PermisoRolControllerTest (nuevo, standalone), VistaPermisosAdviceTest (nuevo, sin Spring), RoleSecurityTest y RoleSecurityEmpresasTest (ampliados: `SUPER_ADMIN` 200/302, `ADMIN`, Tienda y un rol con Usuarios/Configuración 403, anónimo → login, POST sin CSRF 403; `company` → 404), RoleControllerTest (constructor, `resumenPermisos`, redirección tras crear), ReglasAccesoTest (barras finales y `/superadmin/roles/{id}/permisos`), CustomUserDetailsServicePermisosTest (constructor).

## Usuarios para no administradores (P-134 fase 2c, seguridad)
- **`ReglasGestionUsuarios`** (`models/service/`, `@Component`, depende de `IPermisoRolService`). Permisos del actor = autoridades de la **sesión** (D6); permisos del destino o de un rol = `autoridadesDe(roles)` (solo roles activos).
  - `puedeGestionar(objetivo, actorEsAdmin)`: Administrador → sí salvo superadmin; si no, exige `SECCION_USUARIOS_MODIFICAR`, destino sin `ROLE_ADMIN`/`ROLE_SUPER_ADMIN` y permisos del destino ⊆ los del actor. **No mira la empresa**: el llamador carga el destino con `findByIdAndEmpresaId(id, TenantContext)`. `exigirGestionar` → `AccessDeniedException` (403).
  - `comprobarRolesAsignables(roles, actorEsAdmin)`: para un no administrador, ningún `ROLE_ADMIN`/`ROLE_SUPER_ADMIN` ni rol con permisos que él no tenga → `RoleValidacionException` («No puedes asignar el rol X: tiene permisos que tú no tienes.»; 400 en la API). `filtrarAsignables` para los desplegables.
- **`UserController`**: `usuarioAEditar(userId, actual, actorAdmin)` (vacío o propio → el actual; ajeno → `usuarioDeEmpresa` + `exigirGestionar`) en `showProfile`, `updateProfile`, `changePasswordAjax` y `changePassword`. Roles editables si Administrador o editando a otro (nunca los propios de un no administrador); 2FA solo Administrador. Modelo de la ficha (`prepararFicha`): `user`, `rolesList` (filtrada para no administradores), `titulo`, `isAdmin`, `editingOwnProfile`, `puedeEditarRoles`, `puedeGestionar`. `/users` añade `editables` (`Set<Long>`: el propio + los gestionables). Alta (`/users/new`, `/register`) ofrece/valida solo roles asignables; `createUserForm(Model, Principal)`.
- **`UserRegistrationRestController`**: `crear-pendiente` valida roles asignables si no es Administrador; `reenviar-activacion` y `enlace-activacion` exigen poder gestionar al pendiente (un no administrador nunca obtiene el enlace de un Administrador pendiente); usuario de otra empresa → 404 del servicio.
- Sin cambios en `SecurityConfig`/`ReglasAcceso` (`/user/**` sigue «siempre permitida»; la decisión es del controlador). Dar de baja sigue como la 2a.
- Tests: `UserGestionNoAdminTest` (SpringBootTest + MockMvc, criterios 1–11), `ReglasGestionUsuariosTest`, `UserListTemplateTest` y `PermisosRolTemplateTest` (ampliados).

## P-118 F1: fotos de la Tienda online (integraciones)
- `CloudinaryService.subirImagen(InputStream, carpeta, publicId)` devuelve `ImagenSubida(url, publicId)` (image, overwrite=false, sin Redis) y `transformar(url, transformacion)` inserta la transformacion tras `/upload/`.
- `TiendaJoyaFotoService`: maximo 6 fotos por joya; valida tipo, extension, 10 MB y firma real (JPEG/PNG/WebP) antes de llamar a Cloudinary; carpeta `tienda/{empresaId}/{joyaId}`, `public_id` UUID; borrado por `public_id` (si falla, solo WARN).
- `TiendaOnlineFotoController` en `/tienda-online/joyas/{id}/fotos` (fuera de `/api/**`, con CSRF). Respuestas `{ "fotos": [{id,url,miniatura,principal,orden}], "pasadaABorrador": bool }`; errores `{ "message": ... }` (400, 404, 502).
- Tests: `TiendaJoyaFotoServiceTest`, `CloudinaryServiceTransformarTest` (sin Cloudinary real).

## Tienda online: gestion de joyas (P-118 F1, nucleo)
- `TiendaOnlineAcceso` (`models/service/tiendaonline/`): `exigirVer/exigirEditar/puedeEditar(request)`; solo `ADMIN` sin `SUPER_ADMIN`, si no `AccessDeniedException` (403). Sin tocar `SecurityConfig`.
- `PrecioJoyaService`: `calcular(joya, metalPrincipalId, segundoMetalId)` (base + suplemento; dos metales: base + max + suplemento de combinar) y `precioDesde(joya)`. `BigDecimal`, HALF_UP a 2 decimales; combinaciones no validas -> `IllegalArgumentException`.
- `TiendaJoyaService`: `listar`, `obtener` (404 `TiendaJoyaNoEncontradaException` si es de otra empresa), `guardar(form)` (`Guardado{joya,nueva,faltas}`; errores de campo via `TiendaJoyaValidacionException`; referencia automatica AN/CO/PU/PE/OT-001; "Publicada" sin nombre/precio/metal/foto pasa a Borrador), `eliminar` (borra fotos en Cloudinary con `TiendaJoyaFotoService.borrarTodas`), `ejemplosPrecio`, `preciosDesde`, `formularioNuevo/formularioDe/completarMetales`.
- `TiendaMetalLimpiezaService.quitarMetal(metalId)`: llamado por `MetalService.deleteById` (ahora `@Transactional`); quita el metal de las joyas y pasa a Borrador las publicadas que se quedan sin metales.
- `TiendaOnlineController` (`/tienda-online/joyas`): `GET ""`, `GET /nueva`, `GET /{id}/editar`, `POST ""`, `GET|POST /{id}/eliminar`. Vistas `tiendaonline/listado`, `form`, `eliminar`. Atributos: listado `joyas` (Page), `preciosDesde` (Map id->BigDecimal), `filtro` (categoria, estado PUBLICADA|BORRADOR, q, page), `categorias`, `sinMetales`; form `joya` (TiendaJoyaForm; `metales[i].metalId/nombre/admite/suplemento`, `medidas[]`), `categorias`, `sinMetales`, `joyaId`, `fotos` (FotoJoyaDto) y `ejemplosPrecio` (descripcion, precio) solo al editar; eliminar `joyaNombre`, `joyaId`. Flash: `success`, `warning` ("Guardada como borrador: falta ...").

## P-145 paso 1b — Correo: registro de envíos, remitente por empresa y migración (dev-backend)

**`CorreoService`** es ya el único punto de envío de correo (activación de usuario, alta de empresa, cita, gestor y código 2FA). Nunca lanza.
- **Registro**: cada intento (ENVIADO, ERROR o SIN_CONFIGURAR, también sin destinatario) guarda una fila en `correo_envios` mediante `CorreoRegistroService.registrar` (`@Transactional(REQUIRES_NEW)`). La entidad enmascara el destino y limpia el error; además `CorreoService` solo guarda nombres de clase de la excepción (`MailSendException (causa ...)`), nunca el mensaje del servidor. Si guardar el registro falla → `log.warn` y el envío sigue.
- **Remitente**: dirección siempre `MAIL_FROM`. Si el correo es de una empresa: nombre visible `"<nombre empresa> (vía <MAIL_FROM_NAME>)"` y `Reply-To` = `empresa.email` si es un email válido; si no, solo la plataforma. Envíos sin empresa (alta de empresa) → solo la plataforma.
- **Motivos**: SIN_CONFIGURAR da "Usa «Copiar enlace de activación»…" solo en `ACTIVACION`; en el resto, "El correo de la plataforma no está configurado.".
- `TipoCorreo`: `ACTIVACION`, `ALTA_EMPRESA`, `CITA`, `GESTOR`, `CODIGO_2FA` (con `getEtiqueta()` para mostrar). Se guarda por nombre: no renombrar.
- Adjuntos: `enviar(tipo, empresaId, destino, asunto, cuerpo, html, Adjunto)`; `Adjunto(nombre, datos, tipoMime)`.

**Envíos migrados**
- Cita (`EmailService.enviarNotificacionCita`): devuelve `ResultadoEnvio` (null si el cliente no tiene email), empresa de la cita, nombre y observación escapados. `CitaController` sin `System.err`: si falla, flash `warning` "La cita se ha guardado, pero el email de confirmación no se pudo enviar. <motivo>" (la plantilla `citas/listar` aún no muestra flashes: frontend).
- Gestor (`EmailService.enviarDocumentacionGestor(empresaId, …)`): si no sale lanza `IllegalStateException(motivo + " La documentación sigue pendiente de enviar.")`; `GestorService` ya no traduce excepciones de JavaMail (se quitó el texto "Gmail rechazó…") y no marca nada como enviado.
- 2FA (`TwoFactorMessageService.sendVerificationCode(empresaId, email, code)`): por `CorreoService` (`CODIGO_2FA`); si no sale lanza `MessagingException(motivo)` (sin el código). En `TwoFactorVerificationService` solo cambia la llamada (pasa la empresa del usuario); la lógica de verificación no cambia.
- Alta de empresa (decisión provisional **P4**): `AltaEmpresaService.crear(dto)` (`@Transactional`, ya no exige correo configurado) + `enviarInvitacion(alta)` después del commit (`ALTA_EMPRESA`, envío de plataforma). Si el email falla, la empresa y su admin PENDIENTE quedan creados y `SuperAdminController` muestra "Empresa creada. Su administrador queda pendiente de activación." + error "El email de invitación no se pudo enviar. <motivo>". `EmailService.enviarEmailActivacion` y `verificarConfiguracionInvitaciones` se han quitado.

**Consulta de envíos (decisión provisional P5)**: `GET /api/correo/envios?page=N` (`CorreoEnvioRestController`). Seguridad: regla existente de `/api/**` (superadmin 403) y en el controlador ROLE_ADMIN (si no, 403 `{"message": …}`). Empresa de `TenantContext`. Página de 20, más recientes primero; `page` negativo → 0.
```json
{"contenido":[{"id":11,"fecha":"2026-12-11T09:30:00","tipo":"CITA","tipoTexto":"Confirmación de cita",
  "destinatario":"l***@cliente.es","resultado":"ENVIADO|ERROR|SIN_CONFIGURAR","error":null}],
 "pagina":0,"tamano":20,"totalElementos":1,"totalPaginas":1}
```

**Tests** (JavaMailSender simulado, sin SMTP): `CorreoServiceTest` (ampliado: registro en éxito/fallo/sin configurar, error sin mensaje del servidor, fallo del registro no rompe el envío, remitente y Reply-To por empresa, plataforma, adjunto), `CorreoRegistroIntegracionTest` (`@DataJpaTest` sin transacción de test, H2: filas reales, aislamiento por empresa, nada sensible), `CorreoEnvioRestControllerTest` (`@WebMvcTest` + `SecurityConfig`: ADMIN 200 solo su empresa, USER 403, superadmin 403), `EmailServiceTest`, `TwoFactorMessageServiceTest`, `AltaEmpresaServiceTest` (reescrito para P4); ajustados `GestorPdfExportTest`, `TwoFactorVerificationServiceTest`, `TwoFactorWebFlowTest` (firma nueva).

**Pendiente**: pantalla "Envíos de correo" en Configuración (frontend); mostrar flash `warning` en `citas/listar`; botón de reenviar/copiar invitación del admin de una empresa nueva desde superadmin (hoy el admin de la empresa no existe aún para usarlo); confirmar P4/P5 con Juanma.

## P-165 — Informe de SonarCloud en los PR y reparación del quality gate (dev-backend)

**Workflow `.github/workflows/sonar-informe.yml`** (script `.github/scripts/sonar_informe.py`, solo librería estándar de Python):
- Se lanza en `pull_request` (opened, synchronize, reopened, ready_for_review), en `push` a `master` y a mano (`workflow_dispatch`, input `pr`; vacío = master).
- SonarCloud es una app de GitHub y no un workflow, así que no sirve `workflow_run`: el job espera (hasta 30 min, cada 30 s) a que el check «SonarCloud Code Analysis» del commit de cabeza termine.
- Consulta la API pública: `api/qualitygates/project_status`, `api/issues/search` (`resolved=false&sinceLeakPeriod=true`, paginado de 500) y `api/hotspots/search` (`status=TO_REVIEW&inNewCodePeriod=true`), con `pullRequest=<n>` o `branch=master`.
- Publica o actualiza **un único comentario** en el PR, localizado por el marcador oculto `<!-- sonar-informe:p165 -->`: estado del quality gate y condiciones fallidas, tabla de issues (tipo, severidad, regla, fichero:línea, mensaje; máx. 200 filas) y tabla de hotspots. En master solo escribe el resumen del job (`GITHUB_STEP_SUMMARY`) y el log.
- Permisos: `contents: read`, `checks: read`, `pull-requests: write`, `issues: write`. Sin secretos: si el proyecto dejara de ser público, crear el secreto opcional `SONAR_TOKEN` (se envía como Bearer). PR de forks: no se ejecuta (token de solo lectura).
- Leer el informe: `gh api repos/juanma2009/piscinas20/issues/<nº PR>/comments --jq '.[] | select(.body | contains("sonar-informe:p165")) | .body'`.

**Reparaciones (bugs y vulnerabilidades de SonarCloud):**
- `RoleSeeder` (PR #160, rama `claude/p134-roles-f1`): `@Transactional` pasa de `sembrar()` a `run()` (java:S2229, bloqueante).
- `ClienteServiceImpl.saveAlbaran` y `GoogleOAuthService.getLinkedAccountInfo`: `@Transactional` para que la llamada interna a `findOne` / `getValidAccessTokenOrRefresh` sí sea transaccional (java:S2229, bloqueantes).
- `CorreoService.Adjunto` (record con `byte[]`): `equals`/`hashCode` por contenido (java:S6218).
- `CorreoEnvio.SECRETO`: flag `u` (`(?iu)`); antes «CONTRASEÑA=…» en mayúsculas no se ocultaba (java:S5866).
- `DatosSolicitud`: ya no usa `getRequestedSessionId()` (id que envía el navegador, java:S2254). Al destruirse la sesión, `AuditoriaAccesosListener` guarda su id (del servidor) en un atributo de la petición y el evento LOGOUT lo usa para `sesion_ref`.
- `AuditoriaService.registrarAcceso`: comprueba el posible `null` de `Cache.get` (javabugs:S2259).
- Plantillas (solo atributos de accesibilidad, sin cambio visual): `tiendaonline/form.html` (#161) y `form.html` con `aria-label` en casillas e importes; `productos/materialForm.html` con `id` explícito igual al que genera `th:field`; `factura/detalle.html` con `lang="es"` (Web:InputWithoutLabelCheck, Web:S5254).
- Pendiente en master (deuda anterior a #159/#161, ver `docs/proyecto/entregas/P-165.md`): ~95 campos sin etiqueta y 22 `<html>` sin `lang` en plantillas antiguas, ids duplicados y llamadas JS con argumentos de más en `pedido/pedidoform.html`, 4 vinculaciones de entidad en controladores (java:S4684), 1 hotspot de API traversal y 92 security hotspots sin revisar (la revisión se marca en SonarCloud, la tiene que hacer Juanma o un token con permiso).
