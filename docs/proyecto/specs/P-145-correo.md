# P-145 — Correo de envío: arreglar la creación de usuarios, Brevo y correo por empresa

_Spec del analista, 2026-12-10. Issues: #145 (correo) y la parte de equipo de #146 / #142 (seguridad: credenciales en el repositorio)._

## Objetivo
Que el administrador de una empresa pueda volver a crear usuarios aunque el email falle: el usuario queda PENDIENTE, se ve un mensaje claro y el admin puede reenviar o copiar el enlace de activación. Todos los emails salen por un único servicio con el proveedor de la plataforma (Brevo por SMTP) y sin ninguna credencial escrita en el repositorio.

## Reparto en PR (decisión del analista)
El paso 1 completo no cabe en un PR revisable. Se parte en dos:

| PR | Contenido | Cuándo |
|---|---|---|
| **1a (hoy)** | Arreglar la creación de usuarios: `CorreoService` (activación), errores JSON en `/api/users/**`, PENDIENTE + aviso, "Reenviar" y "Copiar enlace", remitente `MAIL_FROM` separado del usuario SMTP, registro de envíos **solo en el log**, quitar credenciales y valores por defecto (#142) y limpieza de #146 (`cred.json`, `GoogleDriveService`). Sin script SQL. | Hoy |
| **1b** | Registro de envíos en BD (`V1017__`), remitente con el nombre de la empresa y "Responder a" con su correo, migrar el resto de envíos (citas, gestor, alta de empresa, 2FA) a `CorreoService`. | Siguiente daily, tras fusionar 1a |
| 2 | Correo propio por empresa (esbozo al final) | Otro PR, cuando Juanma lo pida |
| 3 | OAuth Google/Microsoft (esbozo al final) | Futuro |

---

## Diagnóstico: por qué sale "Fallo de conexión"

| # | Dónde | Qué pasa |
|---|---|---|
| D1 | `controllers/UserRegistrationRestController.java:96` | El email se envía **dentro** del alta. Cualquier fallo (`IllegalStateException` de configuración, `MailAuthenticationException`, `MailSendException`, `MessagingException`) sale del controlador como excepción → HTTP 500. |
| D2 | `models/service/EmailService.java:138-143` (llamado en `:111`) | Si `MAIL_USER` o `MAIL_PASS` están vacíos lanza `IllegalStateException("El correo de activación no está configurado…")`. Con Gmail mal configurado, `JavaMailSender.send` (`:132`) lanza `MailAuthenticationException`. |
| D3 | `controllers/ErrorController.java:9-12` | No hay `@ControllerAdvice` en el proyecto: el 500 se reenvía a `/error`, que devuelve la vista `"error"` también para `/api/**`. **No existe `templates/error.html`**, así que la respuesta es HTML (o vacía), nunca JSON. |
| D4 | `templates/user/create_user_with_role.html:181-186` | En un no-OK hace `await response.json()`; con HTML lanza excepción y el `catch` de `:185-186` muestra **"Fallo de conexión."**. Además, `:175` dice siempre "Se ha enviado un correo electrónico", aunque no se haya enviado. |
| D5 | `UserRegistrationRestController.java:47-48` | `@Transactional` sin `rollbackFor` y el método declara `throws MessagingException`: si la excepción es comprobada (`MessagingException`) el usuario **se queda guardado** y se responde 500; si es `RuntimeException` (configuración, autenticación SMTP) se deshace todo. Comportamiento incoherente: a veces el reintento dice "El nombre de usuario ya está registrado" (`:55-57`). |
| D6 | `models/dao/UserRepository.java:40-41` (usado en `UserController.java:129`) | La lista de usuarios solo muestra `active = true`. Un usuario PENDIENTE (`active=false`, `UserController`/alta `:70-71`) **no aparece en la lista**: hoy el admin no puede ni verlo. |
| D7 | `EmailService.java:21-22` y `:116` | El remitente (`From`) es `spring.mail.username`. Con Brevo el usuario SMTP es un login técnico que no es una dirección de envío válida: hace falta una variable de remitente aparte. |
| D8 | `controllers/ActivationTokenController.java:53` | El mensaje de enlace inválido dice "Solicita al administrador que reenvíe la invitación", pero esa función no existe. |

La causa concreta en producción (Gmail rechaza o faltan variables) la confirma Juanma con `heroku logs` (#145, bloqueado). La spec arregla el comportamiento en los dos casos.

---

## Paso 1a (hoy) — Alcance

**Entra**
- `CorreoService` nuevo, usado por el email de activación (alta de usuario y reenvío). `EmailService.enviarEmailActivacion` delega en él para no romper `AltaEmpresaService`.
- Errores JSON en `/api/users/**` y reparación del frontend de alta.
- Usuario PENDIENTE + aviso si el email falla; PENDIENTE visible en la lista.
- Endpoints y botones "Reenviar enlace de activación" y "Copiar enlace de activación".
- Variables `MAIL_FROM` y `MAIL_FROM_NAME`; sin valores por defecto con credenciales.
- Registro de cada envío en el log (SLF4J), sin datos sensibles.
- Seguridad #142/#146: quitar `cred.json`, `GoogleDriveService`, su inyección y los valores por defecto de Gmail, Cloudinary y `google.oauth.*`.

**No entra (1b o después)**
- Tabla de registro de envíos en BD.
- Remitente con el nombre de la empresa y Reply-To con su correo.
- Migrar `enviarNotificacionCita`, `enviarDocumentacionGestor`, `TwoFactorMessageService` y el alta de empresa (`AltaEmpresaService`, superadmin) a la nueva lógica de "no perder el usuario". El alta de empresa mantiene su comportamiento actual (deshace todo si el email falla).
- `configVaraiblesEntorno.env` y `service-account.json` (ver Riesgos R1: necesita decisión de Juanma).
- Fases de #146 (Picker, carpetas por empresa).

## Paso 1a — Criterios de aceptación

**Creación de usuario**
1. `POST /api/users/crear-pendiente` con datos válidos y el email enviado con éxito → 200 `{"message": "Usuario creado. Se ha enviado el email de activación.", "emailEnviado": true, "userId": <id>}`. El usuario queda `status=PENDIENTE_ACTIVACION`, `active=false`, en la empresa del admin, con un `ActivationToken` válido 24 h.
2. Si el envío falla por **cualquier** motivo (sin configuración, autenticación, servidor caído, `MessagingException`) → **200** `{"message": "Usuario creado, pero el email no se pudo enviar", "emailEnviado": false, "motivo": "<texto claro>", "userId": <id>}`. El usuario y su token **quedan guardados** (commit antes del envío).
3. `motivo` es un texto para el admin, sin datos técnicos sensibles, según el tipo de fallo:
   - Sin configuración (`MAIL_HOST`, `MAIL_USER`, `MAIL_PASS` o `MAIL_FROM` vacíos): "El correo de la plataforma no está configurado. Usa «Copiar enlace de activación» y envíaselo al usuario."
   - `MailAuthenticationException`: "El servidor de correo rechazó el usuario o la contraseña de envío."
   - Resto (`MailSendException`, `MessagingException`, timeout): "No se pudo conectar con el servidor de correo o rechazó el envío."
4. Errores de validación (sin empresa, usuario repetido, rol no permitido, email vacío o con formato inválido) → 400 `{"message": "..."}` y **no** se guarda nada.
5. Cualquier excepción no prevista en `/api/users/**` → 500 **JSON** `{"message": "Error inesperado al gestionar el usuario. Inténtalo de nuevo o avisa a soporte."}` y `log.error` con la excepción. Nunca HTML.
6. El frontend de alta muestra el `message` del JSON (y `motivo` si viene): `success` si `emailEnviado=true`, `warning` si `false` (texto: "Usuario creado, pero el email no se pudo enviar. <motivo> Puedes reenviarlo o copiar el enlace desde la lista de usuarios."). "Fallo de conexión" solo aparece si `fetch` falla de verdad (red). Si la respuesta no es JSON (HTML de login), "Sesión caducada, vuelve a iniciar sesión".

**Lista de usuarios**
7. `/users` (admin de empresa) muestra los usuarios activos **y** los `PENDIENTE_ACTIVACION` de su empresa, con una columna "Estado" (badge "Activo" / "Pendiente de activación"). Los dados de baja (`active=false` y estado distinto de PENDIENTE) siguen sin aparecer. Superadmin: sin cambios.
8. En las filas PENDIENTE, solo para `ROLE_ADMIN` de la empresa, aparecen los botones "Reenviar enlace de activación" y "Copiar enlace de activación".

**Reenviar y copiar**
9. `POST /api/users/{id}/reenviar-activacion` → genera token nuevo (el anterior deja de valer), envía el email y responde 200 `{"message": "Enlace de activación reenviado.", "emailEnviado": true}` o 200 `{"message": "Se ha generado un enlace nuevo, pero el email no se pudo enviar", "emailEnviado": false, "motivo": "..."}`.
10. `POST /api/users/{id}/enlace-activacion` → genera token nuevo (el anterior, también el del email, deja de valer), **no envía email** y responde 200 `{"enlace": "<APP_BASE_URL>/activar-cuenta?token=...", "caduca": "<ISO-8601>", "message": "Enlace generado. Caduca en 24 horas. El enlace enviado antes por email ya no sirve."}` con cabecera `Cache-Control: no-store`. El frontend lo copia al portapapeles y lo muestra en un campo de solo lectura por si el navegador no permite copiar.
11. Tras 9 o 10, el token anterior responde en `GET /api/auth/validar-activacion` con 400 "El enlace ya no es válido…" y el nuevo con 200. Activar con el nuevo deja el usuario ACTIVO (flujo actual de `ActivationTokenController`).
12. Aislamiento: `{id}` de otra empresa o inexistente → 404 `{"message": "El usuario no existe"}` sin generar token ni enviar nada. La empresa sale de `TenantContext.requireTenant()`, nunca de la petición.
13. Usuario que no está PENDIENTE (ya activo o bloqueado) → 409 `{"message": "El usuario ya está activo; no necesita enlace de activación."}`.
14. Sin `ROLE_ADMIN` → 403 en `/api/users/**`. Superadmin → 403 (regla existente de `/api/**`).

**Envío y registro**
15. El email de activación sale con `From` = `MAIL_FROM` (nombre visible `MAIL_FROM_NAME`, por defecto "Taller Joyería") y no con `MAIL_USER`.
16. Cada intento de envío deja **una** línea de log: `Correo tipo=ACTIVACION empresaId=<id> destino=<email enmascarado> resultado=ENVIADO|ERROR|SIN_CONFIGURAR error=<clase de excepción>`. Nunca aparecen la contraseña SMTP, el token ni el enlace. Email enmascarado: primera letra + `***@` + dominio (`j***@gmail.com`).
17. `spring.mail.properties.mail.debug` no se activa en ningún `.properties` (imprimiría la autenticación SMTP).

**Seguridad (#142 / #146)**
18. No existen `src/main/resources/cred.json`, `apigoogledrice/GoogleDriveService.java` (ni el paquete `apigoogledrice`) ni el campo e import de `RestPedidoController.java:4,47-48`.
19. En `application.properties` y `application-dev.properties`, las propiedades de Gmail (`MAIL_USER`, `MAIL_PASS`), Cloudinary (`CLOUDINARY_*`) y Google (`GOOGLE_OAUTH_CLIENT_ID`, `GOOGLE_OAUTH_CLIENT_SECRET`, también la línea `GOOGLE_CLIENT_ID=`) quedan como `${VAR:}` **sin valor por defecto**. `MAIL_HOST` sin valor por defecto en los tres perfiles (hoy apunta a Gmail). `MAIL_PORT` puede mantener `587`.
20. La aplicación arranca sin esas variables: Cloudinary y el correo quedan "sin configurar" con **un** `log.warn` al arrancar ("Correo de la plataforma sin configurar: faltan MAIL_HOST/MAIL_USER/MAIL_PASS/MAIL_FROM" y "Cloudinary sin configurar"), sin valores. Los tests pasan sin ellas (CI en verde).
21. `grep` de los valores antiguos no encuentra nada en los ficheros del repositorio (lo comprueba el jefe de proyecto localmente, **sin** escribir los valores en el PR ni en documentos).
22. `docs/proyecto/README.md` explica cómo poner las variables en local y existe `.env.example` en la raíz con los nombres y sin valores (#142, paso 2).

## Paso 1a — Reparto

### dev-bd
No hay script SQL en 1a: el reenvío **reutiliza la fila** de `activation_tokens` del usuario (sobrescribe `token_hash`, `expiry_date` y `used=false`), así que no cambia el modelo. `ActivationToken.java:32-34` es `@OneToOne` con `user_id`; Hibernate puede haber creado una restricción única sobre `user_id`, por eso **no** se inserta una segunda fila.
- `models/dao/ActivationTokenRepository.java`: añadir `Optional<ActivationToken> findByUserId(Long userId)` (lo usa dev-backend).
- `models/dao/UserRepository.java`: añadir `Page<User> findListadoByEmpresa(Long empresaId, Pageable)` con `u.empresa.id = :empresaId AND (u.active = true OR u.status = PENDIENTE_ACTIVACION)`. No tocar `findActiveUsersByEmpresa` (otros usos).
- Test `models/dao/UserListadoJpaTest.java` (H2): la consulta devuelve activos y pendientes de la empresa 1, no los de la empresa 2 ni los dados de baja; `findByUserId` devuelve el token del usuario.

### dev-backend
1. **`models/service/CorreoService.java`** (nuevo, `@Service`, `JavaMailSender` por constructor, `@Slf4j` o `LoggerFactory`):
   - Configuración con `@Value`: `spring.mail.host`, `spring.mail.username`, `spring.mail.password`, `app.mail.from` (`${MAIL_FROM:}`), `app.mail.from-name` (`${MAIL_FROM_NAME:Taller Joyería}`).
   - `boolean estaConfigurado()`; `@PostConstruct` con el `log.warn` del criterio 20 si no lo está.
   - `ResultadoEnvio enviar(TipoCorreo tipo, Long empresaId, String destino, String asunto, String html)`: **nunca lanza**; devuelve `ResultadoEnvio(boolean enviado, String motivo)` con los textos del criterio 3; escribe la línea de log del criterio 16 (`log.info` si ENVIADO, `log.warn` si no, con la excepción solo como nombre de clase; el `log.error` con traza se permite pero el mensaje de la excepción de JavaMail puede incluir direcciones: no incluir `getMessage()` en el texto que va al usuario).
   - `TipoCorreo` enum (nuevo, mismo paquete): `ACTIVACION` en 1a (en 1b se añaden `CITA`, `GESTOR`, `ALTA_EMPRESA`, `CODIGO_2FA`).
   - El `From` usa `new InternetAddress(from, fromName, "UTF-8")`.
2. **`models/service/InvitacionUsuarioService.java`** (nuevo): concentra la lógica que hoy está en el controlador.
   - `UsuarioCreado crearPendiente(UserCreationDTO dto, String usernameAdmin)` con `@Transactional`: validaciones del criterio 4 (`IllegalArgumentException` con el texto), guarda usuario y token, devuelve el usuario y el token en claro. **No envía**.
   - `ResultadoEnvio enviarActivacion(User u, String tokenPlano)`: arma el HTML (el de `EmailService.java:120-129`, con el nombre escapado) y llama a `CorreoService` (tipo `ACTIVACION`, `empresaId` del usuario). Se llama **fuera** de la transacción, después del commit.
   - `String regenerarToken(Long userId)` con `@Transactional`: `userRepository.findByIdAndEmpresaId(userId, TenantContext.requireTenant())` (vacío → excepción "no existe" → 404); si `status != PENDIENTE_ACTIVACION` → excepción de estado → 409; reutiliza la fila de `findByUserId` o crea una; nuevo hash con `SecurityUtils.generateSecureToken()` / `hashToken`, caducidad +24 h, `used=false`. Devuelve el token en claro.
   - `String enlace(String tokenPlano)`: `app.base-url` sin barra final + `/activar-cuenta?token=`.
3. **`controllers/UserRegistrationRestController.java`**: quitar `@Transactional` y `throws MessagingException` del método; usar `InvitacionUsuarioService`. Endpoints de los criterios 1, 2, 9, 10 (rutas `/{id}/reenviar-activacion` y `/{id}/enlace-activacion`). `Cache-Control: no-store` en la respuesta del enlace. El enlace y el token no se registran en el log.
4. **`controllers/UserApiErrorAdvice.java`** (nuevo): `@RestControllerAdvice(assignableTypes = UserRegistrationRestController.class)` que traduce `IllegalArgumentException` → 400, "no existe" → 404, estado → 409, `AccessDeniedException` → 403 y `Exception` → 500, siempre `{"message": ...}`. Limitado a este controlador para no cambiar el resto de la app en este PR.
5. **`models/service/EmailService.java`**: `enviarEmailActivacion` delega en `CorreoService` y, si no se envió, lanza `IllegalStateException(motivo)` para conservar el comportamiento de `AltaEmpresaService` (rollback). `verificarConfiguracionInvitaciones` usa `CorreoService.estaConfigurado()`. Quitar el campo `smtpPassword` (`:24-25`). Los demás métodos no cambian en 1a.
6. **`SecurityConfig.java:39`**: `"/api/users/crear-pendiente"` → `"/api/users/**"` con `hasRole("ADMIN")` (sigue antes de `/api/**`). Hoy no hay otras rutas bajo `/api/users`.
7. **`controllers/UserController.java:129`**: usar `findListadoByEmpresa`.
8. **`controllers/ActivationTokenController.java:53`**: sin cambio de texto (ya cuadra con la función nueva).
9. **Limpieza #146**: borrar `src/main/resources/cred.json` y `apigoogledrice/GoogleDriveService.java`; quitar import y campo en `RestPedidoController.java:4,47-48`. Comprobar con `grep` que nada más referencia `apigoogledrice` ni `cred.json`. **No** borrar `GoogleDriveApiService`, `GoogleDriveController` ni `GoogleOAuth*` (son la importación por OAuth del usuario, en uso).
10. **Properties** (criterio 19): `application.properties` (líneas 61-64, 91, 100-101, 117, 119-120), `application-dev.properties` (53-56, 61, 71-72, 90-91), `application-prod.properties` (59). Añadir en los tres `app.mail.from=${MAIL_FROM:}` y `app.mail.from-name=${MAIL_FROM_NAME:Taller Joyería}`. De paso corregir la llave sobrante de `application.properties:9` (`app.support-email=${...}}`). En `src/test/resources/application.properties` añadir `app.mail.from=` vacío (los tests no deben depender de SMTP).
11. **`CloudinaryService.java:33-46`**: si `cloud-name` o `api-key` están vacíos, `log.warn` una vez al arrancar ("Cloudinary sin configurar"); el constructor no debe fallar.
12. **`.env.example`** en la raíz (nombres de la lista de variables de abajo, sin valores) y sección en `docs/proyecto/README.md`.
13. Actualizar `docs/proyecto/backend.md` (servicios y endpoints nuevos).

### dev-frontend
1. **`templates/user/create_user_with_role.html:159-187`**: leer la respuesta con comprobación de tipo (si `Content-Type` no es JSON o el cuerpo empieza por `<` → "Sesión caducada"); `success`/`warning` según `emailEnviado` (criterio 6); `danger` con `message` en 4xx/5xx; "Fallo de conexión" solo en el `catch` de `fetch`. Textos escapados. Quitar el texto fijo de `:175`.
2. **`templates/user/list_users.html:44-84`**: columna "Estado" (badge `badge-success` "Activo" / `badge-warning` "Pendiente de activación" según `user.status`); en filas PENDIENTE y con `isAdmin`, botones `btn-outline-primary btn-sm` con icono (`fa-paper-plane` "Reenviar enlace de activación", `fa-link` "Copiar enlace de activación") y `data-user-id`. Script en el fragmento `script` (hoy vacío, `:102-104`): `fetch` POST con cabecera CSRF del `meta` (como en el alta), confirmación con `mostrarConfirmacion` antes de "Copiar" (avisa de que el enlace anterior dejará de valer), copia con `navigator.clipboard.writeText` y, si falla, modal con `<input readonly>` seleccionado. Resultado con `mostrarMensaje`. El enlace no se guarda en `localStorage` ni se escribe en la consola. Funciona con la navegación SPA (delegación de eventos en `document`).
3. Actualizar `docs/proyecto/frontend.md`.

## Paso 1a — Pruebas (JUnit, H2, perfil de test, sin SMTP real)
No hay GreenMail en `pom.xml`; no se añade. `JavaMailSender` se mockea con Mockito (`@MockBean` en tests de Spring, `mock()` en unitarios). `createMimeMessage()` devuelve `new MimeMessage((Session) null)`.

| Test (nuevo) | Qué comprueba |
|---|---|
| `models/service/CorreoServiceTest.java` (unitario) | Configurado + `send` OK → `enviado=true`, `From` = MAIL_FROM con nombre visible. `send` lanza `MailAuthenticationException` / `MailSendException` → `enviado=false` y motivo del criterio 3, **sin lanzar**. Sin configurar → no llama a `send`, motivo "no está configurado". Con `LogCaptura` (helper existente en `controllers/`): la línea de log tiene tipo, empresaId y email enmascarado y **no** contiene el token, el enlace ni la contraseña. |
| `controllers/UserRegistrationRestControllerTest.java` (`@SpringBootTest` + MockMvc, `@MockBean JavaMailSender`) | Criterios 1, 2 (con `send` lanzando: 200, `emailEnviado=false`, usuario y token en BD), 4 (usuario repetido → 400 JSON y nada guardado), 5 (fallo inesperado → 500 con `Content-Type: application/json`), 9, 10 (token anterior inválido, el nuevo válido vía `/api/auth/validar-activacion`, `Cache-Control: no-store`), 12 (usuario de otra empresa → 404 y `verifyNoInteractions` en el mail), 13 (activo → 409), 14 (usuario sin ADMIN → 403). |
| `models/service/InvitacionUsuarioServiceTest.java` (unitario) | `regenerarToken` reutiliza la fila existente (mismo id, hash distinto, `used=false`); crea una si no había. |
| `models/dao/UserListadoJpaTest.java` (dev-bd) | Criterio 7 a nivel de consulta, con aislamiento por empresa. |
| `controllers/UserListTemplateTest.java` | Procesa `user/list_users` con un activo y un pendiente: badge de estado y botones solo en la fila pendiente y solo con `isAdmin=true`. |
| Ampliar `models/service/AltaEmpresaServiceTest.java` | Sigue pasando con `EmailService` delegando en `CorreoService` (rollback si no se envía). |
| `SpringBootDataJpaApplicationTests` (existente) | Arranca sin `MAIL_*`, `CLOUDINARY_*` ni `GOOGLE_OAUTH_*` reales y sin `cred.json`. |

## Variables de entorno que producción necesita tras 1a (solo nombres)
Las pone Juanma en Heroku; **nadie** las escribe en el repositorio, issues ni PR.
- Correo (Brevo): `MAIL_HOST`, `MAIL_PORT` (si no es 587), `MAIL_USER`, `MAIL_PASS`, `MAIL_FROM` (**nueva**: dirección remitente verificada en Brevo), `MAIL_FROM_NAME` (opcional).
- Enlaces: `APP_BASE_URL` (URL pública de la app; si falta, el enlace de activación apunta a `http://localhost:8080`).
- Cloudinary: `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET`, `CLOUDINARY_UPLOAD_PRESET`.
- Google: `GOOGLE_OAUTH_CLIENT_ID`, `GOOGLE_OAUTH_CLIENT_SECRET` (`GOOGLE_PICKER_API_KEY` ya no tenía valor por defecto).
- Perfil: `SPRING_PROFILES_ACTIVE` (ver R2).
- Ya existentes, fuera de este PR: `SPRING_DATASOURCE_*`, `INFOBIP_*`, `APP_SUPPORT_EMAIL`.

---

## Paso 1b (esbozo detallable en la próxima daily)
- **dev-bd**: script `V1017__registro_envios_correo.sql` (siguiente libre: `V1010`–`V1016` están reservados o usados, ver `bd.md`). Tabla `correo_envios`: `id`, `empresa_id` (FK, nullable para envíos de plataforma), `fecha` TIMESTAMP, `tipo` VARCHAR(30), `destinatario` (enmascarado), `resultado` (`ENVIADO`/`ERROR`/`SIN_CONFIGURAR`), `error` (clase + texto recortado a 255, **sin** token, enlace ni contraseña), índice `(empresa_id, fecha)`. Entidad `CorreoEnvio` con `@Filter tenantFilter` y repositorio. Test JPA de aislamiento.
- **dev-backend**: `CorreoService` guarda cada intento (en transacción propia, `REQUIRES_NEW`, para que un fallo del registro no deshaga el alta); remitente "<nombre de la empresa> (vía Taller Joyería)" con dirección `MAIL_FROM` y `Reply-To` = `empresa.email` si es válido; migrar `enviarNotificacionCita`, `enviarDocumentacionGestor` (quitar el texto "Gmail rechazó…" de `GestorService.java:43`), `TwoFactorMessageService` y `AltaEmpresaService` (alta de empresa: decidir si también queda PENDIENTE + reenviar, ver P4); quitar `System.err` de `EmailService.java:48` y `CitaController.java:189`.
- **dev-frontend**: (opcional) pantalla de solo lectura "Envíos de correo" en Configuración para el admin con los últimos 50 envíos de su empresa.

## Paso 2 (esbozo) — Correo propio de cada empresa
- Script `V1018__config_correo_empresa.sql` (o el siguiente libre cuando se haga): tabla `empresa_correo_config` (una fila por empresa: modo PLATAFORMA/PROPIO, host, puerto, seguridad STARTTLS/SSL, usuario, contraseña cifrada AES-GCM con IV, nombre del remitente).
- Cifrado con `MAIL_CRYPTO_KEY` (Juanma la crea). La contraseña nunca se devuelve en la API ni en logs; solo se sustituye.
- Pestaña "Correo de envío" en Configuración (solo ADMIN), botón "Enviar email de prueba" con el motivo real, ayudas Gmail/Outlook/hosting.
- `CorreoService` elige el `JavaMailSender` de la empresa; si falla, envía por la plataforma y crea una notificación en la campana.
- Tests: ninguna empresa usa ni ve la configuración de otra; la contraseña no aparece en JSON ni en logs.
- Decisión pendiente: ¿una clave general de cifrado (`APP_CRYPTO_KEY`) compartida con la fase 3 de #146 en vez de `MAIL_CRYPTO_KEY`? Propuesta: una sola clave general.

## Paso 3 (esbozo) — OAuth Google/Microsoft
Solo cuando una empresa lo pida. Requiere registrar la app en Google Cloud / Azure y verificación de Google para el permiso de envío. Sin trabajo del equipo hasta entonces.

---

## Riesgos y dudas

**Riesgos**
- **R1 (bloqueante para cerrar #142, no para el PR 1a)**: en el repositorio hay **más** ficheros con credenciales que no nombran los issues: `configVaraiblesEntorno.env` (versionado, con valores en todas sus claves: BD, Cloudinary, Google OAuth, Gmail, Infobip) y `src/main/resources/service-account.json` (configuración de cliente OAuth con `client_secret`; ningún código la referencia). Están en T-001 (Bloqueado — necesita a Juanma). Borrarlos no afecta a Heroku, pero el criterio "no queda ninguna credencial en el repositorio" de #142 y #145 no se cumple sin ellos, y Juanma tendría que rotar también la contraseña de la BD e Infobip. **Pregunta P1**.
- **R2**: producción puede depender hoy de un valor por defecto. `application-prod.properties` ya tiene Cloudinary y Google sin valor por defecto, pero solo aplica si `SPRING_PROFILES_ACTIVE=prod` está en Heroku (el `Procfile` no fija perfil). Si Heroku arranca sin perfil `prod`, hoy usa los valores por defecto de `application.properties` y al quitarlos **dejarían de funcionar las fotos (Cloudinary) y Google Drive/Calendar**. Antes de fusionar, Juanma debe comprobar con `heroku config --app taller` que **existen** (solo nombres) `SPRING_PROFILES_ACTIVE`, `CLOUDINARY_*`, `GOOGLE_OAUTH_*` y `APP_BASE_URL`.
- **R3**: `MAIL_HOST` deja de valer Gmail por defecto. Hasta que Juanma ponga las variables de Brevo, producción no envía emails; con 1a eso ya no impide crear usuarios (se usa "Copiar enlace").
- **R4**: con Brevo, `MAIL_FROM` debe ser una dirección o dominio verificado en Brevo; si no, Brevo rechaza el envío (se verá como motivo "rechazó el envío").
- **R5**: "Copiar enlace" entrega al admin un enlace que da acceso a la cuenta del usuario durante 24 h. Mitigación: solo ADMIN de la misma empresa, solo usuarios PENDIENTE, anula el anterior, `no-store`, nunca en logs.
- **R6**: conflicto de ficheros con P-134 (roles): `SecurityConfig`, `UserController`, `list_users.html`, `UserRegistrationRestController`. Si hay un PR de P-134 abierto, el jefe de proyecto decide el orden; los cambios de 1a son pequeños y localizados.
- **R7**: quitar valores del código no los borra del historial de git; lo que protege es que Juanma rote/anule las claves (#142, #146). Ningún valor se copia en el PR ni en esta spec.

**Preguntas para Juanma (con propuesta por defecto; 1a puede avanzar con ellas)**
- **P1**: ¿Incluimos en el PR 1a el borrado de `configVaraiblesEntorno.env` y `service-account.json` (R1)? Propuesta: **sí**, porque nada los usa, y Juanma rota además BD e Infobip. Si no responde, quedan fuera de 1a y siguen en T-001.
- **P2**: ¿Nombre de las variables de remitente? Propuesta: `MAIL_FROM` (dirección) y `MAIL_FROM_NAME` (nombre, por defecto "Taller Joyería").
- **P3**: "Copiar enlace" anula el enlace que se envió por email. Propuesta: **sí** (los tokens se guardan cifrados con hash y no se pueden recuperar; mantener dos enlaces válidos a la vez es menos seguro).
- **P4** (para 1b): el alta de empresa desde superadmin, si el email falla, ¿debe crear igualmente la empresa y el admin PENDIENTE con "Copiar enlace", como los usuarios? Propuesta: sí, en 1b.
- **P5** (para 1b): ¿se muestra al admin la lista de envíos de su empresa o solo se guarda para soporte? Propuesta: lista de solo lectura en Configuración.

## Pendiente tras 1b (frontend)
- **Enlace a "Envíos de correo" (`/correo/envios`)**: la pantalla existe (solo ADMIN de empresa) pero no tiene enlace para no chocar con PR abiertos. Cuando se fusionen, añadir el acceso en `configuracion/configuracion.html` (PR #153) y/o en `admin/shared/left_side.html` (PR #157, con `sec:authorize="hasRole('ADMIN') and !hasRole('SUPER_ADMIN')"`); no en `templates/user/*` mientras siga la rama P-134.
