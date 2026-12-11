# P-120 — Log de auditoría: quién entra, dónde entra, qué hace y cuándo (issue #120)

> **Decisión del jefe de proyecto (2026-12-11), coordinación P-119 / P-120:** la tabla `auditoria_eventos`, la entidad y el servicio de auditoría **los crea P-120 F1** (`V1019__auditoria_eventos.sql`), que se desarrolla primero porque P-119 espera respuestas de Juanma. P-119 **no crea otra tabla**: `V1018__contabilidad.sql` queda con las tablas de contabilidad, y P-119 F1 usa el servicio de P-120. Para la trazabilidad contable, P-120 ofrece además `registrarEnTransaccion(...)` (`@Transactional(propagation = MANDATORY)`, síncrono): si no se puede auditar, no se guarda el movimiento. El resto de eventos usan el registro asíncrono, que no interrumpe la acción del usuario.

## Objetivo
Que el administrador de cada taller pueda consultar quién ha entrado en la aplicación, desde dónde, qué secciones ha visitado y qué ha dado de alta, modificado, anulado, borrado, descargado o enviado, con fecha y hora. El superadministrador ve la de todos los talleres. El mismo registro sirve de trazabilidad para la contabilidad (#119), para no tener dos sistemas.

Se entrega en **tres fases, un PR cada una**:
- **F1 — Accesos, modelo y pantalla.** Tabla, servicio de registro asíncrono, accesos (login correcto y fallido, logout, sesión caducada, 2FA), pantalla para el administrador y para el superadministrador, y la API `registrarAccion` que ya puede usar #119. Script `V1019`.
  - **Cambio de alcance (2026-12-11):** los eventos de 2FA (`DOSFA_*`, criterio 7 y `TwoFactorAuditoriaTest`) quedan **pospuestos a una fase posterior** para no chocar con otro cambio en curso en `TwoFactorController` y `TwoFactorAuthenticationFilter`. F1 no toca esos ficheros; los tipos `DOSFA_*` ya existen en el enum.
- **F2 — Acciones sobre las entidades.** Altas, modificaciones, anulaciones y borrados de las entidades principales con los cambios, y descargas y envíos (PDF, email, SMS).
- **F3 — Navegación, exportación CSV y conservación.** Secciones visitadas, CSV del periodo filtrado y borrado automático de los registros caducados.

Orden de fases: se sigue el del issue (acciones antes que navegación) porque #119 necesita la trazabilidad de acciones y porque la navegación es lo que más volumen genera y depende de la respuesta de Juanma (pregunta 2).

---

## Situación actual (verificado en el código, rama `origin/master`)
Rutas relativas a `src/main/java/com/bolsadeideas/springboot/app/` y `src/main/resources/`.

| # | Sitio | Qué hay | Consecuencia para la auditoría |
|---|---|---|---|
| S1 | `SecurityConfig.java:60` y `:102-114` | `successHandler` propio (lambda): guarda `User.ultimaIpAcceso` y `User.ultimoAcceso` y redirige a `/listar` o `/superadmin/dashboard`. | Es el punto "natural", pero **`SecurityConfig` lo toca el PR #147 (abierto)**. F1 no lo modifica: usa eventos de Spring Security (ver D2). |
| S2 | `SecurityConfig.java:61` y `:116-119` | `failureHandler` = `SimpleUrlAuthenticationFailureHandler("/login?error=true")`. No registra nada. | Igual que S1: se usan los eventos de fallo. |
| S3 | `SecurityConfig.java:63-68` | `logout()` en `/logout`, invalida la sesión. Con CSRF activo (línea 31) solo funciona por **POST**. El botón de `admin/shared/header.html:100` hace POST (correcto). | Spring Security 5.5 añade solo `LogoutSuccessEventPublishingLogoutHandler`: el POST a `/logout` publica `LogoutSuccessEvent` sin tocar `SecurityConfig`. |
| S4 | `admin/admin_layout.html:168` y `:175`, `suscripcion/vencida.html:18`, `controllers/LoginController.java:63-67` | El aviso de inactividad y "Cerrar sesión" de suscripción vencida hacen **GET `/logout`**, que cae en `LoginController.logout()` y solo redirige: **la sesión no se invalida**. | Ese "cierre" no genera `LogoutSuccessEvent`; la sesión acaba caducando y se registrará como `SESION_CADUCADA`. No se arregla aquí (no se toca `admin_layout.html`); ver riesgo R7. |
| S5 | `util/TenantFilter.java` | Va **después** de `UsernamePasswordAuthenticationFilter` (`SecurityConfig.java:91`). Pone `TenantContext` con `CustomUserDetails.getEmpresaId()` tras comprobar usuario activo, empresa y vigencia; lo limpia en `finally`. No se ejecuta en `/login` ni `/logout` (`shouldNotFilter`). | En el momento del login **no hay `TenantContext`**: la empresa se toma del principal (`CustomUserDetails.getEmpresaId()`). Para F2/F3 sí hay `TenantContext`. No hace falta tocar el filtro. |
| S6 | `util/AccessModeFilter.java` | En modo `company` responde 404 a `/superadmin/**`; en modo `superadmin` solo deja pasar `/superadmin/**`, `/login`, `/logout`, `/verify_2fa` y estáticos. | La pantalla del superadministrador debe colgar de `/superadmin/auditoria` (si no, da 404 en su instancia). La del taller va en `/auditoria`. No hace falta tocar el filtro. |
| S7 | `apisms/d2fa/TwoFactorAuthenticationFilter.java` | Si el usuario tiene `twoFactorEnabled`, genera un código, lo guarda en `users.secret`, lo envía por email (línea 65) y redirige a `/verify_2fa`. Se crea como `@Bean` en `SecurityConfig.java:121-124` con inyección por campo `@Autowired`. | Punto para registrar `DOSFA_CODIGO_ENVIADO` sin tocar `SecurityConfig` (se añade un campo `@Autowired`). **Nunca** se copia el código ni `user.secret`. |
| S8 | `apisms/d2fa/TwoFactorController.java:36-70` | `POST /verify_2fa` valida el código. | Punto para `DOSFA_OK` / `DOSFA_FALLIDO`. El evento se registra con el usuario **autenticado** (`SecurityContextHolder`). Hay observaciones de seguridad sobre el 2FA que se han comunicado a Juanma por un canal privado (R8). |
| S9 | TOTP | `templates/setup-totp.html` y `verify-totp.html` existen, pero **no hay ningún controlador** que los sirva (grep de `totp`/`GoogleAuthenticator` en `src/main/java`: sin resultados). | En F1 solo hay 2FA por código enviado. Si se activa TOTP, debe llamar a la misma API. |
| S10 | `models/service/InventarioJoyeriaService.java:134-138`, `:215-219`, `:385-396` y `models/entity/MovimientoStock.java` | "Movimientos de auditoría" de stock: `movimientos_stock` con tipo, cantidad, fecha, `usuarioRegistro` (texto) y `stockResultante`. | Es un **libro de stock de negocio**, no un log de seguridad: se mantiene tal cual. En F2 las altas de `MovimientoStock` también dejan un evento `ALTA` (entidad `MOVIMIENTO_STOCK`) para tener una única pantalla de consulta. |
| S11 | `SchedulingConfig.java` | `@EnableScheduling` activo salvo `app.scheduling.enabled=false`. No hay `@EnableAsync` ni ningún `Executor` propio en el proyecto. | La purga de F3 puede ser `@Scheduled`. El registro asíncrono usa un ejecutor propio que **no** sea un bean de tipo `java.util.concurrent.Executor` (si lo fuera, Spring Boot dejaría de crear su `applicationTaskExecutor`). |
| S12 | `application*.properties` | No hay `server.forward-headers-strategy`. | En Heroku `request.getRemoteAddr()` devuelve la IP del router, no la del cliente: **`users.ultima_ip_acceso` probablemente guarda IPs internas**. La auditoría lee `X-Forwarded-For` (ver D6). Cambiar la propiedad espera al PR #147 (toca los `.properties`). |
| S13 | `util/HibernateFilterAspect.java` | Activa `tenantFilter` antes de cada método de `models/service/*` salvo para `SUPER_ADMIN`. | La entidad nueva lleva `@Filter tenantFilter` como defensa adicional; las consultas nuevas filtran además por `empresa_id` explícito. |
| S14 | `src/main/java` | No hay ningún `@Modifying` (grep). | Los listeners de Hibernate de F2 ven todas las escrituras de la aplicación (no hay actualizaciones masivas por JPQL que se los salten). |
| S15 | `models/service/CustomUserDetails.java` | Principal con `getEmpresaId()`, `getEmpresaNombre()`, `getNombreCompleto()`. | Fuente de usuario y empresa en los eventos de acceso. |

PR abiertos que condicionan (consultados el 2026-12-11): **#147** (P-145 1a) toca `SecurityConfig`, `UserController`, `UserRegistrationRestController`, `application*.properties`, `bd.md`, `backend.md`, `frontend.md`; **#151** (P-139) toca `admin/admin_layout.html` y `FacturaController`; **#150** (P-136) toca `presupuesto/*`. Esta spec no necesita ninguno de esos ficheros en F1 salvo la documentación (ver Reparto).

---

## Diseño

### D1. Tabla `auditoria_eventos`, solo inserción
Una sola tabla para las tres fases y para #119. **Sin claves foráneas** (si se borra un usuario o una empresa, sus eventos se quedan; y un `ON DELETE SET NULL` sería un UPDATE, que la tabla prohíbe). Los datos del usuario se guardan como foto del momento.

| Columna | Tipo | Notas |
|---|---|---|
| id | BIGSERIAL PK | |
| fecha | TIMESTAMP NOT NULL | instante del evento en UTC (`Instant`; Heroku corre en UTC). La pantalla lo muestra en `Europe/Madrid`. |
| empresa_id | BIGINT NULL | empresa del usuario o del registro afectado. Nulo: superadministrador o login fallido de un usuario que no existe. |
| usuario_id | BIGINT NULL | id de `users` (nulo si no se identifica). |
| username | VARCHAR(100) NULL | foto del nombre de usuario. En login fallido **solo** si el usuario existe (ver D5). |
| usuario_nombre | VARCHAR(150) NULL | foto del nombre visible (`CustomUserDetails.getNombreCompleto()`). |
| categoria | VARCHAR(20) NOT NULL | `ACCESO`, `ACCION`, `NAVEGACION`. |
| tipo | VARCHAR(40) NOT NULL | enum `TipoEventoAuditoria` (tabla de tipos más abajo). |
| motivo | VARCHAR(40) NULL | código del motivo de un fallo: `CREDENCIALES`, `USUARIO_DESACTIVADO`, `CUENTA_BLOQUEADA`, `CUENTA_CADUCADA`, `CODIGO_INCORRECTO`, `OTRO`. Nunca el mensaje de la excepción. |
| seccion | VARCHAR(40) NULL | enum `SeccionAuditoria` (ver D9). |
| entidad | VARCHAR(40) NULL | enum `EntidadAuditoria`: `PEDIDO`, `FACTURA`, `CLIENTE`, ... y `MOVIMIENTO_CONTABLE` para #119. |
| entidad_id | VARCHAR(64) NULL | id técnico del registro (texto: hay claves `Long` con nombres distintos, p. ej. `Pedido.npedido`). |
| entidad_ref | VARCHAR(100) NULL | referencia visible: nº de factura, nº de presupuesto, nº de pedido, nombre del cliente **no** (ver D5). |
| detalle | VARCHAR(4000) NULL | JSON de cambios `{"campo":{"antes":"…","despues":"…"}}` o datos del envío (`{"canal":"EMAIL","plantilla":"FACTURA"}`). Truncado a 4000 con marca `"…(truncado)"`. |
| ruta | VARCHAR(255) NULL | ruta de la petición **sin query string** (`request.getRequestURI()` menos el context path). |
| metodo_http | VARCHAR(10) NULL | |
| ip | VARCHAR(45) NULL | ver D6. |
| user_agent | VARCHAR(255) NULL | truncado a 255. El "navegador o dispositivo" se deduce al mostrar (D10). |
| sesion_ref | VARCHAR(16) NULL | primeros 16 hex del SHA-256 del id de sesión: agrupa eventos de una sesión **sin** guardar el id de sesión (que permitiría secuestrarla). |
| instancia | VARCHAR(12) NULL | `company` / `superadmin` / `combined` (`app.access-mode`). |

Índices: `ix_auditoria_empresa_fecha (empresa_id, fecha DESC)`, `ix_auditoria_empresa_usuario_fecha (empresa_id, usuario_id, fecha DESC)`, `ix_auditoria_empresa_entidad (empresa_id, entidad, entidad_id)`, `ix_auditoria_fecha (fecha)` (purga y vista del superadministrador).

**Solo inserción, en tres capas:**
1. Entidad `AuditoriaEvento` con `@org.hibernate.annotations.Immutable`, todas las columnas `updatable = false`, sin setters públicos (constructor/builder) y `@Filter(name = "tenantFilter", condition = "empresa_id = :tenantId")`.
2. Repositorio `AuditoriaEventoRepository extends org.springframework.data.repository.Repository<AuditoriaEvento, Long>, JpaSpecificationExecutor<AuditoriaEvento>`: **solo** declara `save(AuditoriaEvento)` y las consultas. No hereda `CrudRepository`, así que no existen `delete*` (en Spring Data 2.5 `JpaSpecificationExecutor` no tiene `delete`).
3. En PostgreSQL, trigger `trg_auditoria_solo_insercion` (V1019): prohíbe cualquier `UPDATE` y los `DELETE` de filas con menos de 90 días (mínimo de la política de conservación, pregunta 1). Solo la purga de F3 borra, y únicamente filas caducadas. En H2 (tests) no hay trigger: las capas 1 y 2 se prueban con tests.

### D2. Accesos sin tocar `SecurityConfig` (F1)
Clase nueva `models/service/auditoria/AuditoriaAccesosListener` (`@Component`) con métodos `@EventListener`:

| Evento de Spring | Quién lo publica (sin cambios nuestros) | Tipo registrado |
|---|---|---|
| `AuthenticationSuccessEvent` | `ProviderManager` con el `DefaultAuthenticationEventPublisher` que crea Spring Boot (`SecurityAutoConfiguration`) | `LOGIN_OK`. **No** escuchar `InteractiveAuthenticationSuccessEvent` (sería un duplicado). |
| `AbstractAuthenticationFailureEvent` (y subclases) | ídem | `LOGIN_FALLIDO` con `motivo` según la subclase: `...BadCredentialsEvent` → `CREDENCIALES`, `...DisabledEvent` → `USUARIO_DESACTIVADO`, `...LockedEvent` → `CUENTA_BLOQUEADA`, `...ExpiredEvent`/`...CredentialsExpiredEvent` → `CUENTA_CADUCADA`, resto → `OTRO`. |
| `LogoutSuccessEvent` | `LogoutSuccessEventPublishingLogoutHandler`, que `LogoutConfigurer` añade solo | `LOGOUT` |
| `HttpSessionDestroyedEvent` | `HttpSessionEventPublisher` (bean nuevo en `AuditoriaConfig`, ver abajo) | `SESION_CADUCADA` (regla abajo) |

- **Contexto de la petición.** Spring Boot registra `RequestContextFilter` antes de la cadena de seguridad, así que en los eventos de login y logout `RequestContextHolder.getRequestAttributes()` da la petición: de ahí salen IP, user agent, ruta y `sesion_ref`. Si no hay petición (p. ej. caducidad), esos campos quedan nulos.
- **Usuario y empresa en login correcto:** del principal `CustomUserDetails` (`getUsername()`, `getEmpresaId()`, `getNombreCompleto()`); `usuario_id` se busca en el hilo asíncrono (`UserRepository.findByUsername`), no en el del login.
- **Login fallido:** `event.getAuthentication().getName()` es el texto tecleado. Se busca en el hilo asíncrono; si existe el usuario, se guardan `usuario_id`, `username` y su `empresa_id` (así el administrador ve los intentos contra sus usuarios); si no existe, `username`, `usuario_id` y `empresa_id` quedan **nulos** (solo lo ve el superadministrador, con IP). **Jamás** se lee `getCredentials()`.
- **Sesión caducada:** `HttpSessionDestroyedEvent` llega tanto al invalidar (logout) como al caducar. Regla: es caducidad si `System.currentTimeMillis() - session.getLastAccessedTime() >= session.getMaxInactiveInterval() * 1000L - 1000`. Si `getLastAccessedTime()` lanza `IllegalStateException`: caducidad si no hay petición ligada al hilo; si la hay, no se registra nada (el logout ya se registró). El usuario sale del `SecurityContext` guardado en el atributo `SPRING_SECURITY_CONTEXT` de la sesión; si no hay usuario autenticado, no se registra.
- **`AuditoriaConfig`** (`@Configuration` nueva en `models/service/auditoria/` o raíz del paquete): `@Bean HttpSessionEventPublisher` (Spring Boot lo registra como listener de la sesión) y `@Bean AuditoriaEjecutor` (D3). No usa `@EnableAsync`.
- **Verificación obligatoria:** el test de integración de F1 comprueba con la `SecurityConfig` real que los cuatro eventos llegan. Si alguno no llegara, **no** se toca `SecurityConfig` en F1: se avisa al jefe de proyecto y esa parte espera a que se fusione el PR #147.

**2FA** (no hay evento de Spring; se llama a `AuditoriaService` directamente, sin tocar `SecurityConfig`):
- `apisms/d2fa/TwoFactorAuthenticationFilter.java`: nuevo campo `@Autowired private AuditoriaService auditoria;` y, tras `session.setAttribute("2FA_CODE_SENT", true)`, `DOSFA_CODIGO_ENVIADO` con `detalle {"canal":"EMAIL"}`. Si el envío falla (`catch` de la línea 66), se registra `DOSFA_ENVIO_FALLIDO` (sin el código ni el email).
- `apisms/d2fa/TwoFactorController.java`: `DOSFA_OK` en la rama correcta y `DOSFA_FALLIDO` (`motivo CODIGO_INCORRECTO`) en la otra, con el usuario **autenticado** (`SecurityContextHolder`). Ni `code` ni `user.getSecret()` llegan a la auditoría.

### D3. Registro asíncrono que no rompe la acción
`models/service/auditoria/AuditoriaService`:
- API pública (la usan F1, F2, F3 y #119):
  - `void registrarAcceso(TipoEventoAuditoria tipo, DatosSolicitud solicitud, String usernameIntentado, String motivo)` (la usa el listener).
  - `void registrarAccion(TipoEventoAuditoria tipo, EntidadAuditoria entidad, Object entidadId, String entidadRef, Map<String, CambioCampo> cambios)`: usuario, empresa (`TenantContext`) y petición se capturan **en el hilo que llama**.
  - `void registrarAccion(..., Long empresaId)`: variante con empresa explícita para el superadministrador y procesos programados (`GestorTrimestralScheduler`).
  - Lectura: `Page<AuditoriaEventoVista> buscarEmpresa(FiltroAuditoria filtro, Pageable p)` (empresa siempre de `TenantContext.requireTenant()`, se ignora cualquier `empresaId` del filtro), `Page<AuditoriaEventoVista> buscarGlobal(FiltroAuditoria filtro, Pageable p)` (solo superadministrador; `empresaId` opcional) y `List<AuditoriaEventoVista> historial(EntidadAuditoria entidad, Object entidadId)` (empresa de `TenantContext`; la usará #119 para el "Historial" de un movimiento).
- **Captura síncrona, escritura asíncrona.** En el hilo de la petición solo se construye un objeto inmutable con textos ya saneados (D5); `AuditoriaEjecutor` lo guarda en otro hilo. El hilo de escritura no tiene `SecurityContext` ni `TenantContext`: no los necesita.
- **`AuditoriaEjecutor`** (clase propia, **no** implementa `java.util.concurrent.Executor`): envuelve un `ThreadPoolExecutor` de 1 hilo (nombre `auditoria-1`), cola acotada de 2000 y política de descarte que suma un contador y hace `log.warn` como mucho una vez por minuto ("Auditoría: cola llena, {} eventos descartados"). Método `ejecutar(Runnable)` y `@PreDestroy` que espera hasta 5 s a vaciar la cola. Fábrica estática `AuditoriaEjecutor.sincrono()` para los tests.
- **Nunca propaga errores:** todo `registrar*` y la tarea asíncrona van en `try/catch (RuntimeException e)` con `log.error("Auditoría: no se pudo registrar el evento {} de la empresa {}", tipo, empresaId, e)` (solo identificadores, regla P-116). La acción del usuario sigue.
- **Transacción:** la tarea asíncrona llama a `repo.save` (transacción propia). Las acciones de F2 se encolan **después del commit** (D8): si la acción se deshace, no queda evento.
- **Ráfagas de fallos de login (bots):** contador Caffeine por IP (ya está en el `pom.xml`): como mucho 20 `LOGIN_FALLIDO` por IP y minuto; a partir de ahí se descarta y se registra un único `LOGIN_FALLIDO_LIMITADO` por IP y minuto.

### D4. Tipos de evento (`TipoEventoAuditoria`, con texto legible en español)
| Categoría | Tipos | Fase |
|---|---|---|
| ACCESO | `LOGIN_OK`, `LOGIN_FALLIDO`, `LOGIN_FALLIDO_LIMITADO`, `LOGOUT`, `SESION_CADUCADA`, `DOSFA_CODIGO_ENVIADO`, `DOSFA_ENVIO_FALLIDO`, `DOSFA_OK`, `DOSFA_FALLIDO` | F1 |
| ACCION | `ALTA`, `MODIFICACION`, `ANULACION`, `BORRADO`, `DESCARGA`, `ENVIO`, `EXPORTACION` | API en F1; uso en F2 (y `EXPORTACION` de la propia auditoría en F3) |
| NAVEGACION | `VISITA_SECCION` | F3 |

### D5. Nada sensible en el log
- **Nunca se guardan:** contraseñas ni sus hashes, `getCredentials()`, códigos 2FA (`code`, `users.secret`), tokens (activación, magic link, Google OAuth/Drive, Cloudinary), cabeceras salvo `User-Agent` y `X-Forwarded-For`, cookies, id de sesión (solo `sesion_ref`), cuerpo de la petición, query string, parámetros del formulario.
- **Lista negra de campos** (constante en `AuditoriaSaneador`, comparación sin distinguir mayúsculas y por "contiene"): `password`, `contrasena`, `secret`, `token`, `totp`, `codigo2fa`, `clave`, `apikey`, `credential`. Si un campo así cambia en F2, el detalle dice `{"password":{"cambio":"valor oculto"}}` y nada más.
- **Datos personales de clientes** (teléfono, email, DNI/NIF, dirección): en F2 solo el nombre del campo y "modificado", sin valores (pregunta 5). `entidad_ref` nunca es el nombre de un cliente: para clientes es su id.
- `AuditoriaSaneador`: trunca (`ruta` 255, `user_agent` 255, `detalle` 4000), quita la query string de la ruta y elimina caracteres de control.

### D6. IP del cliente
`AuditoriaSaneador.ipCliente(request)`: si hay `X-Forwarded-For`, el **último** valor de la lista (el que añade el router de Heroku; los anteriores los puede inventar el cliente); si no, `request.getRemoteAddr()`. Cuando se fusione el PR #147, se propone `server.forward-headers-strategy=native` en `application-prod.properties` en una tarea aparte (arreglaría también `users.ultima_ip_acceso`, S12).

### D7. Quién ve qué
- **Administrador del taller** (`ROLE_ADMIN`, sin `SUPER_ADMIN`): `GET /auditoria` en la instancia `company`. Solo eventos con `empresa_id` = su empresa (`TenantContext.requireTenant()`). Ve la IP (pregunta 3).
- **Superadministrador:** `GET /superadmin/auditoria` en la instancia `superadmin`, todas las empresas, con filtro "Empresa" (incluida "Sin empresa": superadministradores y fallos de usuarios inexistentes).
- **Resto de roles:** 403.
- **Sin tocar `SecurityConfig`:** `/auditoria` ya exige autenticado y no `SUPER_ADMIN` (`anyRequest`, línea 53); el control de `ROLE_ADMIN` se hace **en el controlador** (las anotaciones `@Secured`/`@PreAuthorize` no funcionan: no hay `@EnableGlobalMethodSecurity`, ver P-134 C15): si no tiene `ROLE_ADMIN`, `throw new AccessDeniedException(...)` → 403. `/superadmin/**` ya exige `SUPER_ADMIN` (línea 40). Cuando se fusione el PR #147, se puede añadir `.antMatchers("/auditoria/**").hasRole("ADMIN")` como refuerzo (opcional, no bloquea).
- Cuando llegue P-134 fase 2 (permisos por sección), "Auditoría" se da de alta en su catálogo solo para Administrador.

### D8. Acciones sobre entidades (F2)
- **Altas, modificaciones y borrados: listeners de Hibernate posteriores al commit**, sin tocar controladores ni servicios: clase `AuditoriaHibernateListener` que implementa `PostCommitInsertEventListener`, `PostCommitUpdateEventListener` y `PostCommitDeleteEventListener` (Hibernate 5.4, incluido en Spring Boot 2.5; no hace falta tocar el `pom.xml`), registrada en un `@PostConstruct` de `AuditoriaHibernateRegistro` con `entityManagerFactory.unwrap(SessionFactoryImplementor.class).getServiceRegistry().getService(EventListenerRegistry.class).appendListeners(...)`. No se usa Envers (crearía una tabla `_aud` por entidad y necesita el `pom.xml`).
  - El listener solo actúa sobre una **lista blanca de entidades** con su lista blanca de campos (constante `CamposAuditados`): `Cliente`, `Pedido`, `Factura`, `Albaran`, `Cita`, `Presupuesto`, `CompraInventario`, `OrdenProduccion`, `MovimientoStock` (solo alta), `Producto`, `Proveedor`, `MetodoPago`, `Gestor`, `PlantillaMensaje`, `Empresa` (perfil), `User` (`active`, `status`, `nombre`, `apellido`, `email` sin valor, `twoFactorEnabled`, `password` → "valor oculto"), `Role` y `configuracion/*` (`Estado`, `Grupo`, `Metal`, `Servicio`, `Subgrupo`). Las líneas (`ItemFactura`, `ItemAlbaran`, `ItemPresupuesto`) no generan eventos propios: el de la cabecera lleva `"lineas":{"antes":n,"despues":m}`.
  - `MODIFICACION` compara `event.getOldState()` y `event.getState()` (solo los índices de `event.getDirtyProperties()`), y no registra nada si no cambia ningún campo de la lista blanca.
  - **Anulación:** cuando el campo de estado pasa a un valor de anulación (`Pedido`/`Factura`/`Presupuesto`/`Cita` con estado "anulado"/"cancelado" según su enum o texto; `User.active` a `false`) el tipo es `ANULACION` en vez de `MODIFICACION`. La tabla exacta de valores la cierra dev-backend al implementar, con grep de cada enum.
  - Usuario y empresa: el listener corre en el hilo de la petición tras el commit, así que lee `SecurityContextHolder` y `TenantContext`; si no hay (procesos programados), `username` = `"sistema"` y la empresa sale de la propia entidad (`getEmpresa().getId()`).
- **Descargas y envíos: llamada explícita** a `auditoria.registrarAccion(DESCARGA|ENVIO, ...)` en los puntos que hoy sirven PDF o envían algo (verificados con grep): `ClienteController.java:63` y `:225`, `FacturaController.java:119` y `:172`, `PresupuestoController.java:281`, `AlbaranController.java:324`, `PedidoController.java:1160`; envíos en `EmailService`, `GestorService` (ZIP al gestor) y `AvisoPedidoTerminadoService` (SMS). `detalle` solo con canal y tipo de documento, **nunca** con el email o el teléfono de destino.
- **#119 (contabilidad):** sus servicios llaman a `registrarAccion(ALTA|MODIFICACION|ANULACION, EntidadAuditoria.MOVIMIENTO_CONTABLE, id, ref, cambios)` (o añaden su entidad a la lista blanca del listener si F2 ya está fusionada) y usan `historial(...)` para mostrar quién hizo qué. Para eso basta con **F1**: #119 no necesita esperar a F2 ni a F3.
- **Usuarios y roles:** los cambios en `User` y `Role` los capta el listener sin tocar `UserController`. Los eventos explícitos de invitación por email (`InvitacionUsuarioService`, que crea el PR #147) **esperan a que se fusione el PR #147**.

### D9. Navegación por secciones (F3)
- `HandlerInterceptor` `AuditoriaNavegacionInterceptor`, registrado en una clase nueva `AuditoriaWebConfig implements WebMvcConfigurer` (no en `MvcConfig`, para no chocar con otros PR).
- Solo peticiones `GET` con respuesta < 400, fuera de `/api/**`, `/error`, estáticos (`/css`, `/js`, `/images`, `/admin/dist`, `/admin/plugins`, `/upload`, `/uploads`, `/fotos`), y que resuelvan una sección.
- **Una fila por cambio de sección** (propuesta de la pregunta 2): el último valor se guarda en el atributo de sesión `AUDITORIA_ULTIMA_SECCION`; solo se registra si cambia. Así la navegación por AJAX (SPA) dentro de una sección no multiplica filas.
- Tabla de secciones (`SeccionAuditoria`), por prefijo de ruta; si P-134 fase 2 ya está fusionada, usar su catálogo de secciones en lugar de este enum:

| Prefijo | Sección |
|---|---|
| `/listar`, `/form`, `/ver`, `/eliminar`, `/buscar` (rutas de `ClienteController`) | CLIENTES |
| `/pedidos`, `/workshop` | TRABAJOS |
| `/presupuestos` | PRESUPUESTOS |
| `/facturas` | FACTURAS |
| `/albaranes` | ALBARANES |
| `/citas` | CITAS |
| `/inventario`, `/produccion`, `/materiales` | INVENTARIO |
| `/proveedor`, `/metodo`, `/configuracion` | CONFIGURACION |
| `/gestor`, `/balance`, `/admin/dashboard-gestion` | GESTION |
| `/users`, `/register`, `/empresa/perfil` | ADMINISTRACION |
| `/auditoria` | AUDITORIA |
| `/soporte`, `/notifications` | OTRAS |
| `/superadmin/**` | SUPERADMIN |

### D10. Pantalla (F1; CSV en F3)
- Filtros: usuario (desplegable con los usuarios de la empresa, `UserRepository` con `empresa_id` explícito), desde/hasta (por defecto los últimos 7 días; máximo 366 días por consulta), categoría, tipo, sección (desde F3) y, en la de superadministrador, empresa.
- Paginación en el servidor, 50 por página, orden `fecha DESC, id DESC`, con `paginator-nav.html` / `util/paginator/PageRender`.
- Columnas: Fecha y hora (`dd/MM/yyyy HH:mm:ss`, `Europe/Madrid`), Usuario (nombre visible y usuario; "Desconocido" si es nulo), Evento (texto legible del tipo y, si hay, del motivo), Sección, Registro (entidad + `entidad_ref` o id), IP, Dispositivo (`DescripcionNavegador.de(userAgent)`, p. ej. "Chrome · Windows", "Safari · iPhone"; sin librerías nuevas), y un botón "Ver cambios" que despliega el `detalle` como lista "campo: antes → después" (escapado con `th:text`, nunca `th:utext`).
- La pantalla no tiene botones de editar ni borrar.

### D11. Exportación CSV (F3)
`GET /auditoria/exportar` y `GET /superadmin/auditoria/exportar` con los mismos filtros y las mismas reglas de empresa. UTF-8 con BOM, separador `;` (Excel en español), máximo 50 000 filas (si hay más, se avisa y se pide acotar fechas), escritura en *streaming*. **Protección contra inyección de fórmulas:** toda celda que empiece por `=`, `+`, `-`, `@`, tabulador o retorno de carro se prefija con `'`. La exportación deja un evento `EXPORTACION` (sección `AUDITORIA`).

### D12. Conservación (F3)
`AuditoriaPurgaJob` (`@Scheduled(cron = "0 30 3 * * *", zone = "Europe/Madrid")`), con los plazos en `@Value` con valor por defecto (no hace falta tocar los `.properties`): `app.auditoria.retencion.navegacion-dias:90`, `app.auditoria.retencion.general-dias:365`, `app.auditoria.retencion.contable-dias:2190` (6 años para eventos de `FACTURA` y `MOVIMIENTO_CONTABLE`; pregunta 1). Borra por lotes de 5000 con SQL nativo (`JdbcTemplate`, única vía de borrado de la aplicación) y deja en el log técnico cuántas filas ha borrado. El trigger de V1019 impide borrar nada de menos de 90 días.

---

## Script SQL: `src/main/resources/db/migration/V1019__auditoria_eventos.sql` (F1)
Número: `V1008`, `V1010`–`V1015` reservados, `V1016` usado (P-115), `V1017` reservado (P-145 1b), `V1018` reservado (P-119). **Se usa `V1019`.** Idempotente, PostgreSQL, se aplica a mano en producción (sin Flyway; indicarlo en el PR). `ddl-auto=update` crea la tabla desde la entidad, pero no los índices descendentes ni el trigger: el script debe aplicarse en cuanto se despliegue F1. En los tests (H2, `create-drop`) la tabla la crea Hibernate.

```sql
-- P-120 F1: log de auditoría (solo inserción). Idempotente. PostgreSQL.
CREATE TABLE IF NOT EXISTS auditoria_eventos (
    id              BIGSERIAL PRIMARY KEY,
    fecha           TIMESTAMP    NOT NULL,
    empresa_id      BIGINT       NULL,
    usuario_id      BIGINT       NULL,
    username        VARCHAR(100) NULL,
    usuario_nombre  VARCHAR(150) NULL,
    categoria       VARCHAR(20)  NOT NULL,
    tipo            VARCHAR(40)  NOT NULL,
    motivo          VARCHAR(40)  NULL,
    seccion         VARCHAR(40)  NULL,
    entidad         VARCHAR(40)  NULL,
    entidad_id      VARCHAR(64)  NULL,
    entidad_ref     VARCHAR(100) NULL,
    detalle         VARCHAR(4000) NULL,
    ruta            VARCHAR(255) NULL,
    metodo_http     VARCHAR(10)  NULL,
    ip              VARCHAR(45)  NULL,
    user_agent      VARCHAR(255) NULL,
    sesion_ref      VARCHAR(16)  NULL,
    instancia       VARCHAR(12)  NULL
);
-- Sin claves foráneas a propósito (ver spec D1).

CREATE INDEX IF NOT EXISTS ix_auditoria_empresa_fecha ON auditoria_eventos (empresa_id, fecha DESC);
CREATE INDEX IF NOT EXISTS ix_auditoria_empresa_usuario_fecha ON auditoria_eventos (empresa_id, usuario_id, fecha DESC);
CREATE INDEX IF NOT EXISTS ix_auditoria_empresa_entidad ON auditoria_eventos (empresa_id, entidad, entidad_id);
CREATE INDEX IF NOT EXISTS ix_auditoria_fecha ON auditoria_eventos (fecha);

CREATE OR REPLACE FUNCTION auditoria_solo_insercion() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'UPDATE' THEN
        RAISE EXCEPTION 'auditoria_eventos es de solo inserción: UPDATE no permitido';
    END IF;
    IF TG_OP = 'DELETE' AND OLD.fecha > (now() AT TIME ZONE 'UTC') - INTERVAL '90 days' THEN
        RAISE EXCEPTION 'auditoria_eventos: no se pueden borrar eventos de menos de 90 días';
    END IF;
    RETURN OLD;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_auditoria_solo_insercion ON auditoria_eventos;
CREATE TRIGGER trg_auditoria_solo_insercion
    BEFORE UPDATE OR DELETE ON auditoria_eventos
    FOR EACH ROW EXECUTE FUNCTION auditoria_solo_insercion();

-- Diagnóstico (solo lectura), para decidir la conservación:
-- select pg_size_pretty(pg_database_size(current_database()));
-- select pg_size_pretty(pg_total_relation_size('auditoria_eventos')), count(*) from auditoria_eventos;
-- select empresa_id, categoria, count(*) from auditoria_eventos
--  where fecha > now() - interval '30 days' group by empresa_id, categoria order by 3 desc;
```
Nota: `EXECUTE FUNCTION` requiere PostgreSQL 11 o superior (Heroku usa 14+). Si fuera anterior, `EXECUTE PROCEDURE`.

---

## Criterios de aceptación

### F1 — Accesos, modelo y pantalla
1. Un login correcto deja un `LOGIN_OK` con `usuario_id`, `username`, `usuario_nombre`, `empresa_id` de su empresa, fecha, IP, user agent, `sesion_ref` e `instancia`. `users.ultimo_acceso` se sigue actualizando como hoy.
2. Un login con contraseña incorrecta de un usuario existente deja un `LOGIN_FALLIDO` con `motivo = CREDENCIALES`, su `usuario_id` y su `empresa_id`; con un usuario desactivado, `motivo = USUARIO_DESACTIVADO`.
3. Un login con un usuario inexistente deja un `LOGIN_FALLIDO` con `username`, `usuario_id` y `empresa_id` nulos, e IP.
4. Ninguna columna de ningún evento contiene la contraseña tecleada, su hash, el código 2FA, `users.secret`, el id de sesión ni la query string de la petición.
5. Más de 20 fallos por IP en un minuto: se guardan 20 `LOGIN_FALLIDO` y un único `LOGIN_FALLIDO_LIMITADO`.
6. El POST a `/logout` deja un `LOGOUT` del usuario; la caducidad de una sesión autenticada deja un `SESION_CADUCADA`; un logout no deja además un `SESION_CADUCADA`.
7. Con 2FA activo: envío del código → `DOSFA_CODIGO_ENVIADO`; código correcto → `DOSFA_OK`; incorrecto → `DOSFA_FALLIDO` (`motivo CODIGO_INCORRECTO`), todos con el usuario autenticado.
8. Si el guardado del evento lanza una excepción o la cola está llena, el login, el logout y la verificación 2FA terminan igual que sin auditoría (mismas redirecciones y códigos HTTP), y el error queda en el log técnico solo con tipo e id de empresa.
9. El registro no se hace en el hilo de la petición: con el ejecutor real, el `save` ocurre en el hilo `auditoria-1`.
10. `GET /auditoria` con `ROLE_ADMIN` muestra solo eventos de su empresa, paginados de 50 en 50, más recientes primero; un parámetro `empresaId` en la URL se ignora.
11. `GET /auditoria` con un usuario sin `ROLE_ADMIN` → 403. `GET /superadmin/auditoria` en la instancia `company` → 404 y con `ROLE_ADMIN` en `combined` → 403.
12. `GET /superadmin/auditoria` con `SUPER_ADMIN` muestra eventos de todas las empresas y "Sin empresa", y filtra por empresa.
13. Los filtros usuario, desde/hasta, categoría y tipo funcionan y se combinan; el desplegable de usuarios solo contiene usuarios de la empresa.
14. La pantalla muestra fecha y hora en hora de Madrid, el dispositivo legible y no tiene ninguna acción de editar o borrar.
15. `AuditoriaEventoRepository` no tiene métodos de borrado ni de actualización, y modificar una entidad cargada y hacer `flush` no cambia la fila (`@Immutable`).
16. `AuditoriaService.registrarAccion` y `historial` existen y están probados con una entidad ficticia, listos para #119.
17. En el login aparece el aviso de RGPD aprobado por Juanma (pregunta 4).
18. CI en verde; `bd.md`, `backend.md` y `frontend.md` actualizados.

### F2 — Acciones
19. Alta, modificación y borrado de cada entidad de la lista blanca dejan `ALTA`, `MODIFICACION` y `BORRADO` con `entidad`, `entidad_id`, `entidad_ref` y, en modificaciones, solo los campos cambiados con antes y después.
20. Un cambio de estado a anulado/cancelado (o desactivar un usuario) deja `ANULACION`.
21. Si la transacción se deshace, no queda ningún evento.
22. Cambiar la contraseña de un usuario deja `MODIFICACION` con `{"password":{"cambio":"valor oculto"}}` y sin el hash; cambiar el teléfono de un cliente deja el campo como "modificado" sin valores.
23. Las descargas de PDF y los envíos (email, ZIP al gestor, SMS) dejan `DESCARGA` / `ENVIO` sin la dirección ni el teléfono de destino.
24. Un evento de una acción de la empresa A nunca se guarda con `empresa_id` de B (la empresa sale de la entidad o de `TenantContext`, y si no coinciden se usa la de la entidad y se hace `log.warn`).
25. Si el listener falla, la acción del usuario se completa igual.

### F3 — Navegación, CSV y conservación
26. Ir de Trabajos a Facturas y volver deja tres `VISITA_SECCION` (Trabajos, Facturas, Trabajos); recargar Trabajos o navegar por AJAX dentro de Trabajos no añade filas.
27. Las peticiones a `/api/**`, estáticos, `/error` y las respuestas ≥ 400 no generan `VISITA_SECCION`.
28. La exportación CSV respeta filtros y empresa, lleva BOM y `;`, neutraliza fórmulas y deja un `EXPORTACION`.
29. La purga borra solo lo que supera cada plazo y por lotes; con el trigger de V1019, un `DELETE` de un evento de menos de 90 días falla en PostgreSQL.

---

## Reparto

### F1
**dev-bd**
- `models/entity/AuditoriaEvento.java` (D1; `@Immutable`, `@Filter tenantFilter`, enums como `@Enumerated(STRING)`), enums `CategoriaAuditoria`, `TipoEventoAuditoria`, `EntidadAuditoria`, `SeccionAuditoria` (en `models/entity/` o `models/entity/auditoria/`).
- `models/dao/AuditoriaEventoRepository.java` y `models/dao/AuditoriaSpecs.java` (como `PresupuestoSpecs`: `filtrarEmpresa(empresaId, ...)` lanza `IllegalArgumentException` si `empresaId` es null; `filtrarGlobal(empresaIdOpcional, sinEmpresa, ...)`).
- `src/main/resources/db/migration/V1019__auditoria_eventos.sql`.
- `docs/proyecto/bd.md`: apartado "Auditoría (P-120)" al final y V1019 en la lista. El PR #147 también toca `bd.md`: añadir solo al final para que el conflicto, si lo hay, sea trivial.

**dev-backend**
- `models/service/auditoria/`: `AuditoriaService`, `AuditoriaEjecutor`, `AuditoriaSaneador`, `DatosSolicitud`, `CambioCampo`, `FiltroAuditoria`, `AuditoriaEventoVista`, `AuditoriaAccesosListener`, `AuditoriaConfig`, `DescripcionNavegador`.
- ~~`apisms/d2fa/TwoFactorAuthenticationFilter.java` y `apisms/d2fa/TwoFactorController.java` (solo añadir las llamadas de D2).~~ Pospuesto (ver alcance de F1).
- `controllers/AuditoriaController.java` (`/auditoria`, comprobación de `ROLE_ADMIN` en el controlador) y `controllers/SuperAdminAuditoriaController.java` (`/superadmin/auditoria`; no se toca `SuperAdminController`).
- `src/test/.../config/TestConfig.java`: bean `AuditoriaEjecutor.sincrono()` con `@Primary` para los tests (o propiedad equivalente).
- `docs/proyecto/backend.md`: apartado "Auditoría (P-120)" al final.
- **No tocar:** `SecurityConfig`, `UserController`, `templates/user/*`, `admin/admin_layout.html`, `.properties`, `pom.xml`.

**dev-frontend**
- `templates/auditoria/listar.html` (taller), `templates/superadmin/auditoria.html` y `templates/auditoria/fragmentos.html` (filtros, tabla, detalle; compartidos por las dos).
- `templates/admin/shared/left_side.html`: enlace "Auditoría" (`fas fa-clipboard-list`) en el menú "Administración" del taller (`hasRole('ADMIN') and !hasRole('SUPER_ADMIN')`, junto a "Usuarios", ~línea 209) y en el menú de superadministración (~línea 258).
- `templates/login.html`: aviso de RGPD (texto de la pregunta 4).
- Convenciones de `frontend.md`: compatible con la navegación SPA, flash con `<output>`, `th:text` siempre, sin DataTables (paginación en servidor).
- `docs/proyecto/frontend.md`: apartado al final.

### F2
**dev-backend**: `models/service/auditoria/AuditoriaHibernateListener.java`, `AuditoriaHibernateRegistro.java`, `CamposAuditados.java`; llamadas explícitas en `ClienteController`, `FacturaController`, `PresupuestoController`, `AlbaranController`, `PedidoController` (endpoints PDF de D8), `EmailService`, `GestorService`, `AvisoPedidoTerminadoService`. **`FacturaController` lo toca el PR #151**: si sigue abierto, esa llamada espera a que se fusione el PR #151. Invitaciones de usuario: espera a que se fusione el PR #147.
**dev-frontend**: "Ver cambios" ya existe desde F1; solo textos legibles de entidades y campos si hace falta.
**dev-bd**: sin script (mismas columnas); actualizar `bd.md`.

### F3
**dev-backend**: `AuditoriaNavegacionInterceptor`, `AuditoriaWebConfig`, `AuditoriaPurgaJob`, exportación en `AuditoriaController` y `SuperAdminAuditoriaController` (`AuditoriaCsvWriter`).
**dev-frontend**: filtro "Sección" y botón "Exportar CSV" en `auditoria/fragmentos.html`.
**dev-bd**: sin script salvo que Juanma pida otro mínimo en el trigger (entonces `V10xx` siguiente libre).

---

## Pruebas (JUnit 5, perfil `test`, H2 en memoria)
F1:
- `models/dao/AuditoriaEventoJpaTest` (dev-bd): guarda y lee; `AuditoriaSpecs.filtrarEmpresa` con dos empresas solo devuelve la propia y lanza con `empresaId` nulo; `filtrarGlobal` devuelve ambas y "Sin empresa"; por reflexión, `AuditoriaEventoRepository` no declara métodos `delete*`/`update*`; cambiar un campo de un evento cargado y `flush` no altera la fila.
- `models/service/auditoria/AuditoriaServiceTest` (unitario, ejecutor síncrono, repositorio simulado): repositorio que lanza → `registrar*` no lanza y queda un `log.error` (usar `LogCaptura`) sin datos personales; cola llena → descarta y avisa; `buscarEmpresa` ignora el `empresaId` del filtro; sin tenant → `AccessDeniedException`.
- `AuditoriaSaneadorTest`: IP desde `X-Forwarded-For` (último valor) y sin cabecera; quita query string (`/activar-cuenta?token=abc` → `/activar-cuenta`); truncados; lista negra de campos.
- `AuditoriaAccesosIntegrationTest` (`@SpringBootTest` + `@AutoConfigureMockMvc` + `@ActiveProfiles("test")`, `SecurityConfig` real, ejecutor síncrono): criterios 1, 2, 3, 5 y 6 (logout) con `formLogin()`/`logout()` de `spring-security-test`; **test "nada sensible"**: login fallido con la contraseña `"Clave-Prueba-987!"` y 2FA con código `"424242"` → ningún valor de ninguna columna de ningún evento contiene esos textos ni el hash ni `users.secret`; **test "el fallo no rompe"**: con `@MockBean AuditoriaEventoRepository` que lanza, el login sigue redirigiendo a `/listar`.
- `AuditoriaSesionCaducadaTest` (unitario): `HttpSessionDestroyedEvent` con sesión caducada y contexto autenticado → `SESION_CADUCADA`; sesión invalidada dentro de su plazo → nada; sin usuario → nada.
- `TwoFactorAuditoriaTest` (unitario sobre `TwoFactorController` y `TwoFactorAuthenticationFilter` con servicios simulados): criterio 7, y que el evento lleva el usuario autenticado.
- `controllers/AuditoriaControllerTest` (**aislamiento por empresa**): admin de A ve solo A con `?empresaId=B`; USER → 403; superadministrador ve A, B y "Sin empresa" y filtra; criterio 13.
- `util/AccessModeFilterTest` (ampliar): `/superadmin/auditoria` → 404 en `company`, pasa en `superadmin`.
- `controllers/AuditoriaTemplatesTest`: renderiza las dos pantallas, hora de Madrid, `detalle` escapado (un valor `<script>` sale como texto) y sin botones de borrar.

F2: `AuditoriaHibernateListenerTest` (`@SpringBootTest`, ejecutor síncrono): criterios 19–22 y 24 con `Pedido`, `Cliente`, `User`; rollback sin evento; listener que lanza no rompe el guardado. Tests de controlador de descargas: criterio 23.
F3: `AuditoriaNavegacionInterceptorTest` (criterios 26–27), `AuditoriaCsvWriterTest` (BOM, `;`, fórmulas, aislamiento), `AuditoriaPurgaJobTest` (plazos por categoría y lotes; el trigger no se prueba en H2).

---

## Riesgos y dudas
- **R1. Volumen en Heroku Postgres (plan básico).** Estimación por taller con 10 usuarios, ~400 bytes por fila con índices: accesos ~40 filas/día (≈ 6 MB/año); acciones ~200/día (≈ 30–40 MB/año con `detalle`); navegación por **cada pantalla** ~1 000–2 000/día (≈ 150–300 MB/año); por **cambio de sección** ~100–150/día (≈ 20 MB/año). Con el plan Essential-0 (1 GB en total para toda la base de datos) registrar cada pantalla de varios talleres no cabe ni un año; por secciones y con conservación, sí. Si el plan fuera el antiguo con límite de 10 000 filas, la auditoría no es viable sin cambiar de plan. **Hace falta saber el plan y el tamaño actual** (consultas de diagnóstico del script o `heroku pg:info`).
- **R2. Conexiones:** el ejecutor usa un solo hilo, así que como mucho ocupa una conexión del pool. Si hay muchos eventos, se acumulan en cola (2000) y después se descartan con aviso: se prefiere perder eventos a frenar la aplicación.
- **R3. Eventos perdidos** al reiniciar el dyno (los de la cola que no se vacíe en 5 s) o por descarte. Aceptable para un log de actividad; para contabilidad (#119) la fuente de verdad sigue siendo su propia tabla con `creado_por`/`fecha`.
- **R4. RGPD:** IP y actividad de los empleados son datos personales; hace falta el aviso (pregunta 4) y una conservación limitada (pregunta 1). No se guardan datos de clientes en claro (D5).
- **R5. Eventos de Spring Security:** se ha comprobado en el código que no hay `AuthenticationEventPublisher` propio y que Spring Boot 2.5 crea el de por defecto, pero **se verifica con el test de integración**; si no llegaran, esa parte espera a que se fusione el PR #147 para tocar `SecurityConfig`.
- **R6. Listeners de Hibernate (F2):** captan todas las escrituras de JPA, pero no las que se hagan con SQL nativo o `JdbcTemplate` (hoy no hay `@Modifying`). Cualquier PR futuro que escriba con SQL nativo debe llamar a `registrarAccion` a mano.
- **R7 (fuera de alcance).** El aviso de inactividad de `admin_layout.html` y `suscripcion/vencida.html` hacen GET `/logout`, que no cierra la sesión (S4). Propuesta de tarea aparte tras el PR #151/#147.
- **R8 (fuera de alcance, seguridad).** Observaciones sobre el flujo 2FA comunicadas a Juanma por un canal privado; se tratarán en una tarea aparte. No se detallan aquí porque el repositorio es público.
- **R9 (fuera de alcance).** `users.ultima_ip_acceso` probablemente guarda la IP del router de Heroku (S12): se arregla con `server.forward-headers-strategy=native` cuando se fusione el PR #147.
- **R10. Orden con #119:** #119 va antes en la lista (prioridad 6) pero depende de esta auditoría. Basta con fusionar **F1** de P-120 antes de la fase de #119 que registre quién da de alta, modifica o anula movimientos; las fases de #119 que no lo necesiten pueden avanzar en paralelo.
- **Bloqueos:** F1 **no** está bloqueada para empezar: las preguntas 1, 2 y 5 afectan a F2/F3 y la 3 y 4 tienen propuesta por defecto aplicable. Solo el texto del aviso de RGPD (criterio 17) necesita el visto bueno de Juanma antes de fusionar F1.

## Preguntas para Juanma
1. **Conservación.** Propuesta: navegación 3 meses; accesos y acciones 12 meses; acciones sobre facturas y contabilidad 6 años (plazo de conservación de la documentación contable). El borrado es automático cada noche. ¿Vale, o prefieres otros plazos?
2. **Navegación.** Propuesta: registrar solo **cuando el usuario cambia de sección** (Trabajos, Facturas, Clientes…), no cada pantalla ni cada recarga. Ocupa unas 10 veces menos y basta para saber "dónde entra". ¿Vale, o necesitas cada pantalla?
3. **Quién ve la auditoría y la IP.** Propuesta: solo el Administrador de cada taller (y el superadministrador, de todos), y el Administrador **sí** ve la IP y el dispositivo de sus empleados. ¿Algún otro rol (p. ej. "Contable" para la parte de contabilidad) debe verla?
4. **Aviso RGPD.** Propuesta: debajo del botón de entrar, el texto "Por seguridad, se registran los accesos y la actividad en la aplicación (fecha, hora, dirección IP y navegador). Más información: el administrador de tu taller." ¿Vale este texto o quieres un enlace a una política de privacidad?
5. **Datos de clientes en los cambios.** Propuesta: para teléfono, email, DNI/NIF y dirección del cliente se registra "campo modificado" **sin** los valores; para el resto (estado, importes, fechas, joyero…) se guarda antes y después. ¿Vale?
6. **Exportación CSV.** Propuesta: en la fase 3, como dice el issue, con un máximo de 50 000 filas por exportación. ¿La necesitas antes (fase 1)?
7. **Acciones del superadministrador sobre un taller** (p. ej. desactivar a su administrador o cambiar su contrato). Propuesta: se guardan con la empresa afectada y el administrador del taller las ve como "Superadministración", sin el nombre de la persona. ¿Vale, o deben quedar ocultas para el taller?
8. **Plan de Heroku Postgres.** ¿Qué plan tiene la base de datos (p. ej. Essential-0 de 1 GB)? Si no lo sabes, puedes ejecutar la consulta de diagnóstico del script para ver el tamaño actual.

## Comentario para el issue
```
Hola Juanma. Ya está la especificación del log de auditoría (docs/proyecto/specs/P-120-auditoria.md). Se hará en tres fases, cada una en su PR:

1. Accesos (entradas correctas y fallidas, salidas, sesiones caducadas y verificación en dos pasos) y la pantalla de Auditoría para el administrador de cada taller y para el superadministrador.
2. Altas, modificaciones, anulaciones y borrados de los datos importantes, con qué cambió, y las descargas y envíos (PDF, email, SMS). La contabilidad (#119) usará este mismo registro.
3. Pantallas o secciones visitadas, exportación a CSV y borrado automático de los registros antiguos.

El registro no guarda contraseñas, códigos ni tokens, no se puede modificar ni borrar desde la aplicación, y si falla no interrumpe lo que esté haciendo el usuario.

Para seguir necesito que me confirmes estas propuestas (si te valen, basta con "OK a todo"):

1. Conservación: secciones visitadas 3 meses; accesos y acciones 12 meses; acciones sobre facturas y contabilidad 6 años. Se borra solo cada noche.
2. Secciones visitadas: se registra solo cuando el usuario cambia de sección (Trabajos, Facturas, Clientes…), no cada pantalla. Ocupa unas 10 veces menos.
3. Solo el Administrador de cada taller ve la auditoría de su taller (el superadministrador, la de todos), y sí ve la IP y el dispositivo de sus empleados. ¿Algún otro rol, como "Contable", debe verla?
4. Aviso en la pantalla de entrada: "Por seguridad, se registran los accesos y la actividad en la aplicación (fecha, hora, dirección IP y navegador). Más información: el administrador de tu taller." ¿Vale o prefieres enlazar una política de privacidad?
5. Datos de clientes (teléfono, email, DNI/NIF, dirección): se registra que se modificaron, pero sin guardar los valores. Del resto (estado, importes, fechas…) se guarda el antes y el después.
6. Exportación CSV en la fase 3, con un máximo de 50.000 filas por exportación. ¿La necesitas antes?
7. Lo que haga el superadministrador sobre un taller lo verá el administrador de ese taller como "Superadministración", sin el nombre de la persona. ¿Vale?
8. ¿Qué plan tiene la base de datos de Heroku (por ejemplo, Essential-0 de 1 GB)? Guardar cada pantalla visitada de varios talleres llenaría 1 GB en menos de un año; por secciones y con la conservación propuesta, cabe.

La fase 1 puede empezar ya con estas propuestas por defecto. Solo el texto del aviso (punto 4) necesita tu visto bueno antes de publicarla.
```

## Notas de implementación F1 (dev-backend, 2026-12-11)
- **2FA pospuesto:** ver el alcance de F1. Pendiente: criterio 7 y `TwoFactorAuditoriaTest`.
- **`docs/proyecto/backend.md` no se ha actualizado en F1** (lo toca el PR #147): el apartado "Auditoría (P-120)" se añade al final cuando se fusione. Mientras, el resumen está aquí:
  - Paquete `models/service/auditoria/`: `AuditoriaService` (registro y lectura), `AuditoriaEjecutor` (hilo `auditoria-1`, cola 2000), `AuditoriaConfig` (`HttpSessionEventPublisher` y ejecutor), `AuditoriaAccesosListener` (`AuthenticationSuccessEvent`, `AbstractAuthenticationFailureEvent`, `LogoutSuccessEvent`, `HttpSessionDestroyedEvent`), `AuditoriaSaneador`, `DatosSolicitud`, `CambioCampo`, `FiltroAuditoria`, `AuditoriaEventoVista`, `OpcionUsuario`, `MotivoAuditoria`, `DescripcionNavegador`.
  - API para #119: `registrarAccion(tipo, entidad, entidadId, entidadRef, cambios[, empresaId])` (asíncrono, nunca lanza), `registrarEnTransaccion(tipo, entidad, entidadId, entidadRef, cambios[, empresaId])` (`MANDATORY`, síncrono, lanza si no puede guardar) e `historial(entidad, entidadId)` (empresa de `TenantContext`).
  - Login fallido de un usuario desactivado: Spring lo notifica como `BadCredentials` (el `UserDetailsService` lanza `UsernameNotFoundException`); el servicio lo corrige a `USUARIO_DESACTIVADO` al encontrar el usuario inactivo.
  - Endpoints: `GET /auditoria` (vista `auditoria/listar`; `ROLE_ADMIN` sin `ROLE_SUPER_ADMIN`, comprobado en el controlador → 403) y `GET /superadmin/auditoria` (vista `superadmin/auditoria`; `ROLE_SUPER_ADMIN`). Parámetros: `usuarioId`, `desde`, `hasta` (`yyyy-MM-dd`, inclusive, hora de Madrid; por defecto los últimos 7 días, máximo 366), `categoria`, `tipo`, `seccion`, `page`; solo en la del superadministrador, `empresaId` y `sinEmpresa=true`.
  - Atributos de modelo: `titulo`, `filtro` (`FiltroAuditoria`), `eventos` (`Page<AuditoriaEventoVista>`, 50 por página), `page` (`PageRender` con los filtros en la URL, para `paginator-nav`), `usuarios` (`List<OpcionUsuario>`: `id`, `texto`), `categorias`, `tipos` (enums con `getTexto()`), `rangoRecortado` (boolean), `maxDias`, `superadmin` (boolean) y, solo en la global, `empresas` (`List<Empresa>`). Cada `AuditoriaEventoVista` trae `fechaTexto` (Madrid), `usuarioTexto`, `eventoTexto`, `seccionTexto`, `registroTexto`, `ip`, `dispositivo`, `empresaId`, `tieneCambios` y `cambios` (`campo`, `antes`, `despues`; `antes` nulo si no aplica).
  - Tests: `AuditoriaAccesosIntegrationTest` y `AuditoriaFalloNoRompeIntegrationTest` (`@SpringBootTest` con la `SecurityConfig` real; los cuatro eventos de Spring llegan sin tocarla), `AuditoriaServiceTest`, `AuditoriaSaneadorTest`, `AuditoriaSesionCaducadaTest`, `controllers/AuditoriaControllerTest`, `controllers/AuditoriaSeguridadTest` y `AccessModeFilterTest` ampliado. `TestConfig` declara `AuditoriaEjecutor.sincrono()` como `@Primary`.
