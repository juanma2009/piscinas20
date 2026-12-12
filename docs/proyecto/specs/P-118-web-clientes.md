# P-118 — Tienda online y web para clientes, multilingüe y sincronizada con la aplicación (issue #118)

## Objetivo
Que cada taller gestione en la aplicación, desde una sección nueva **"Tienda online"**, las joyas que quiere enseñar: fotos, precio, descripción, medidas y metales. Que sus clientes las vean en una web propia del taller, en español, inglés, alemán o francés, las personalicen y envíen una **solicitud de pedido** (sin pago) que llega a **Trabajos** como pedido "Web".

## Decisiones de Juanma (último comentario del issue #118, 2026-12-09)

| # | Decisión | Fase |
|---|---|---|
| D1 | La web se publica en la misma app de Heroku, en `/tienda/` y después en `/tienda/{taller}` (slug). | F3 |
| D2 | Una web por taller, **desactivada por defecto**. | F3 |
| D3 | No se cobra: es una solicitud de pedido con **precio orientativo**. | F3, F4 |
| D4 | Cesta con varias joyas; **un pedido por joya** en la aplicación. | F4 |
| D4a | Sección nueva **"Tienda online"** (no "Tienda", para no confundirla con el rol Tienda de P-134): formulario por joya con **fotos, precios, descripción y medidas a elegir**, y **listado de artículos**. | F1 |
| D4b | En cada joya se marcan los **metales admitidos**. Con "Admite dos metales", el cliente elige un metal principal y un **segundo metal distinto** (anillo bicolor). El precio varía según el metal con un **suplemento** que fija el taller. | F1 (gestión), F3–F4 (web) |
| D4c | **Hasta 6 fotos** por joya, **una principal** para el listado, guardadas en **Cloudinary** como la galería. | F1 |
| D4d | Crear una joya de la tienda **a partir del diseño y las fotos de un pedido**, con el botón **"Publicar en Tienda online"** en el pedido. | F2 |
| D5 | Llega a Trabajos con estado **"Pendiente"**, con etiqueta y filtro **"Web"**. | F4 |
| D6 | El cliente se busca por **email** y, si no, por **teléfono**, dentro de la empresa. | F4 |
| D7 | Nombre y teléfono obligatorios; email opcional. | F4 |
| D8 | Privacidad (RGPD) como se propuso: casilla sin marcar, fecha y versión del consentimiento, sin IP, conservación 12 meses. | F3, F4 |
| D9–D12 | Personalización (metal, medida, acabado, grabado); **sin fotos del cliente**; catálogo propio separado del inventario (= "Tienda online"); nombre y logo de cada taller. | F1–F4 |
| D13 | Idiomas: **español, inglés, alemán y francés**. Los textos fijos de la web se traducen en el código. | F3 |
| D13a | Nombre y descripción de cada joya los **traduce la IA** al guardar o con un botón "Traducir con IA", y se pueden **corregir a mano**. Sin clave de IA, se rellenan a mano y, si están vacíos, se muestra el español. | F3 (manual), F5 (IA) |
| D14 | Aviso en la campana. | F4 |
| D15 | Antispam: campo trampa y límite de envíos; captcha de Cloudflare preparado, no activo. | F4 |
| D16 | Sin dominio propio de momento. | — |
| D17 | Sin área de cliente con login. | — |

**Bloqueado — necesita a Juanma (solo F5, activación):** crear la clave de la API de Claude y ponerla en Heroku como variable de entorno `ANTHROPIC_API_KEY`. El código de F5 se puede hacer y fusionar sin la clave (queda desactivado). Coste estimado: céntimos por joya.

## Fases (una por PR)

| Fase | Contenido | Tamaño | Script | Depende de |
|---|---|---|---|---|
| **F1** | **Tienda online (gestión)**: tablas, CRUD de joyas, metales con suplemento, medidas, hasta 6 fotos en Cloudinary, listado, permisos (en el controlador). | M–L | `V1013__tienda_online.sql` (confirmado 2026-12-11) | — (encaja con P-134, ver Permisos; menú en PR aparte tras #157 y p134) |
| **F2** | **Publicar desde un pedido**: botón "Publicar en Tienda online" en el pedido, que crea una joya en borrador con sus datos y las fotos elegidas. | S | — (la columna `pedido_origen_id` ya va en V1013) | F1 |
| **F3** | **Web pública** que lee el catálogo: `static/tienda/index.html`, `/tienda/{slug}`, nombre y logo del taller, catálogo, ficha, personalización con metales y medidas, cesta, resumen y **contacto con el taller** (todavía sin envío). Textos fijos en 4 idiomas (i18n de Spring) y traducción **manual** de nombre/descripción por idioma. Activación y slug en el perfil de empresa. | M–L | `V1014__tienda_publica.sql` | F1 |
| **F4** | **Recepción de pedidos web**: endpoint público, cliente asociado o creado, un pedido por joya en Trabajos con "Pendiente" y etiqueta "Web", aviso en la campana, antispam y RGPD. | M | `V1015__pedidos_web.sql` | F3 (el PR #131 ya está en master) |
| **F5** | **Traducción con IA**: `TraduccionService` + implementación con la API de Claude, al guardar y con botón. | S–M | — | F3. Activación **bloqueada** (clave) |

Numeración de scripts: **V1010** queda reservado para P-133 fase 2 y **V1011/V1012** para P-134; esta spec usa **V1013 en adelante**. Si al abrir un PR ya existe ese número, se coge el siguiente libre y se actualiza `docs/proyecto/bd.md`.

La antigua "fase 1" (plantilla de demostración) se integra en F3: la web ya nace leyendo el catálogo real. Al abrir `index.html` con doble clic (`file://`) sigue funcionando en **modo demostración** con datos de ejemplo incrustados, útil para revisar el diseño.

## Situación actual (verificada en el código de `origin/master` a6bb9c2, 2026-12-11)

| Pieza | Dónde | Qué aporta / qué falta |
|---|---|---|
| Fotos de pedidos (subida) | `PedidoController.java:1249` (`POST /pedidos/subir-archivos/{npedido}`, multipart) → `models/service/ArchivoSubidaService.java:53` (`procesarArchivos`; MIME en `validarTipoMime`, líneas 338-344, admite jpeg/png/gif/webp/bmp) → `CloudinaryService.uploadImage(InputStream, Long npedido, String fileName)` (línea 72) | La subida es **en el servidor**. `uploadImageFromStream` (privado, líneas 84-128) fija la carpeta `pedidos/{npedido}` (línea 90), `resource_type=auto`, `overwrite=true`, y guarda la URL en Redis con el nombre de fichero como clave (línea 116). Devuelve solo `secure_url`. **No hay forma de elegir carpeta ni de recuperar el `public_id`**: hay que añadir un método. |
| Cloudinary sin configurar | `CloudinaryService.java:48-51` (P-142) | Las credenciales ya **no tienen valor por defecto** en los `.properties` (`CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET`); si faltan, la app arranca con un `WARN` y la subida falla. La tienda debe devolver un error claro ("No se ha podido subir la foto") sin romper la ficha. |
| Fotos de pedidos (datos) | `models/entity/ArchivoAdjunto.java` (tabla `archivos_adjuntos`) | Guarda la **URL completa** en `urlCloudinary` (no el `public_id`). |
| Galería | `GET /pedidos/listarFotosPedidos` (`PedidoController.java:200`, `templates/pedido/pedidofotolistar.html`) y `controllers/PedidoFotoRestController.java` | `cloudinaryService.obtenerImagen(url)` devuelve la URL tal cual (caché Redis) o `/img/default.jpg`. **No usa transformaciones** de tamaño. |
| Borrado en Cloudinary | `PedidoController.java:1044-1056` → `CloudinaryService.deleteImage(publicId)` (línea 182) | Se le pasa la URL, pero `destroy` espera el `public_id`: **en pedidos el borrado en Cloudinary no funciona** (fuera de alcance). La tienda guarda el `public_id`. |
| Firma de subida directa | `PedidoController.java:1195` y `CloudinaryService.generateUploadSignature` (línea 231) | Existe; **la tienda no la usa**. |
| CSRF | `SecurityConfig.java:31` | **`csrf().ignoringAntMatchers("/api/**")`**: todo lo que cuelga de `/api/` va **sin CSRF**. Por eso las llamadas AJAX de la tienda (fotos, orden) **no** van bajo `/api/` sino bajo `/tienda-online/...`, donde el CSRF sí se exige. |
| Reglas de acceso | `SecurityConfig.java:34-54` | `/tienda-online/**` cae en `anyRequest()` (línea 54): `isAuthenticated() and !hasRole('SUPER_ADMIN')`. **F1 no toca `SecurityConfig`**: el control "solo Administrador" va en el controlador (patrón de #157 `AuditoriaController` y de P-145 1b `CorreoEnvioViewController`/`CorreoEnvioRestController`: `request.isUserInRole("ADMIN") && !request.isUserInRole("SUPER_ADMIN")`, si no `AccessDeniedException` → 403). |
| CSP | `SecurityConfig.java:72-81` | `img-src 'self' data: https: blob:` permite las fotos de Cloudinary y las vistas previas locales (`blob:`). `connect-src 'self' ... https://upload.cloudinary.com`: la tienda solo llama a su propio dominio. Sin cambios. |
| Instancias | `util/AccessModeFilter.java` | En la instancia `superadmin`, cualquier ruta que no sea de superadministración da 404: `/tienda-online/**` queda fuera sin tocar el filtro. En `company`, pasa. |
| Metales por empresa | `models/entity/configuracion/Metal.java` (tabla `metal`, `empresa_id` desde `V1005`; sin `@Filter`; `nombre` y `description` con `@JsonIgnore`), `models/dao/configuracion/MetalDao.java:10-11` (`findByEmpresaId`, `findByIdAndEmpresaId`), `models/service/configuracion/MetalService.java` (`findAll` línea 50, `deleteById` línea 28, ambos con `TenantContext.requireTenant()`) | La tienda ofrece **los metales configurados de la empresa**, siempre con los métodos `...EmpresaId`. El borrado de un metal entra por `ConfiguracionRestController.java:92-96` (`DELETE /api/configuracion/metales/{id}`) → `MetalService.deleteById`. |
| Asignar empresa al guardar | `models/entity/Presupuesto.java:37` (`@Filter`) y `:133-143` (`@PrePersist` con `TenantContext.getCurrentTenant()`) | Patrón a copiar en `TiendaJoya`. |
| Pedido | `models/entity/Pedido.java` (`@Table(name = "PEDIDO")`, PK `npedido` con secuencia `pedido_seq`) | La FK `pedido_origen_id` apunta a `pedido(npedido)`. |
| Permisos por sección | `docs/proyecto/specs/P-134-roles.md` (fase 2: enum `SeccionApp`, autoridades `SECCION_X_VER/EDITAR`, `ROLE_ADMIN` las recibe todas, sin `@EnableGlobalMethodSecurity`) | Fase 1 en curso (rama `claude/p134-roles-f1`); fase 2 **sin implementar**. Ver "Permisos". |
| Menú | `templates/admin/shared/left_side.html` (307 líneas; grupo Inventario `fa-gem` líneas 132-188, líneas en blanco 189-191, "7. Administración" 192-232) | Lo tocan #157 (añade "Auditoría" tras la 213 y tras la 258) y `claude/p134-roles-f1` (añade tras la 255 y quita 214-219). **F1 no lo toca**; ver "Menú (cambio diferido)". |
| Pruebas: configuración compartida | `src/test/java/.../config/TestConfig.java` (lo cambia #157) y `models/service/TenantIsolationJpaTest.java` (lo cambia #154) | F1 **no modifica** ninguno de los dos: crea clases de test nuevas que copian su patrón. |
| i18n | — | No existe (F3). |
| Cliente de la API de Claude | `pom.xml` | F5. F1 **no toca** `pom.xml`. |
| Filtro de empresa | `util/TenantFilter.java`, `util/HibernateFilterAspect.java` | En gestión (F1) el `TenantContext` está fijado por `TenantFilter`; aun así las búsquedas por id usan `findByIdAndEmpresaId` explícito (defensa en profundidad, como `MetalService`). |
| Datos de la empresa | `models/entity/Empresa.java` (`@Table(name = "EMPRESAS")`) | Sin slug ni "web activa" (F3). |
| PR #131 (P-126 fase 1) | **Fusionado** en master | Ya no bloquea F4. F2 debe volver a localizar la botonera de `pedidover.html` al abrirse. |

---

# F1 — Sección "Tienda online" (gestión)

_Revisada el 2026-12-11 contra `origin/master` a6bb9c2 (después de P-142, S-2FA #156, #147 y #153) y contra el trabajo abierto: PR #150, #151, #154, #157 y ramas `claude/p134-roles-f1` y `claude/p145-correo-1b`._

## Restricciones de convivencia (para no pisar trabajo abierto)
F1 **no modifica** ninguno de estos ficheros:

| Fichero | Quién lo toca | Cómo lo resuelve F1 |
|---|---|---|
| `SecurityConfig.java` | `claude/p134-roles-f1` (y P-134 fase 2) | Acceso "solo Administrador" en el controlador (`TiendaOnlineAcceso`, ver Permisos). `/tienda-online/**` ya cae en `anyRequest()` (autenticado y no superadministrador). |
| `util/AccessModeFilter.java` | `claude/p134-roles-f1` | No hace falta: en la instancia `superadmin` ya da 404 a todo lo que no sea suyo. |
| `templates/admin/shared/left_side.html` | #157 y `claude/p134-roles-f1` | Sin enlace en el menú en F1. El cambio exacto queda anotado en "Menú (cambio diferido)". |
| `pom.xml`, `application*.properties` | — | No hacen falta: Cloudinary y multipart (50 MB global) ya están configurados; el límite de 10 MB por foto lo aplica el servicio. |
| `src/test/.../config/TestConfig.java`, `models/service/TenantIsolationJpaTest.java` | #157 y #154 | Tests nuevos que copian su patrón. |
| `User`, `UserService`, `UserController`, `Role`, `templates/user/*` | `claude/p134-roles-f1` | No se usan. |
| `CorreoService`, `EmailService`, `SuperAdminController`, `CitaController`, `GestorService`, `TwoFactorMessageService`, `templates/fragmentos/` | `claude/p145-correo-1b` | No se usan. Las plantillas de F1 van en `templates/tiendaonline/` (carpeta nueva). |
| `templates/fragmentos/listado-plegable.html`, `static/css/listado-plegable.css`, `static/js/listado-plegable.js` | #150 (sin fusionar) | F1 **no depende** de ellos. Si #150 se fusiona antes de empezar el frontend, se puede reutilizar el fragmento en el listado (opcional). |
| `templates/admin/admin_layout.html` | #151 | Solo se usa con `layout:decorate`, sin cambios. |

Ficheros existentes que F1 sí modifica (ninguna rama abierta los toca, comprobado con `git diff --name-only origin/master...<rama>` y en los worktrees de p134 y p145b): `models/service/CloudinaryService.java`, `models/service/ArchivoSubidaService.java` (solo si se extrae la validación MIME; ver backend-integraciones 2), `models/service/configuracion/MetalService.java`. Documentación: `docs/proyecto/bd.md`, `backend.md`, `frontend.md` (también los tocan p134 y p145b: añadir **secciones nuevas al final**; el conflicto, si sale, es solo de texto y se resuelve conservando ambas partes).

## Alcance F1
**Entra:**
- Tablas, entidades y script `V1013__tienda_online.sql` (**número confirmado**: reservado para P-118 en `bd.md:74` y sin usar en master ni en ninguna rama o worktree abiertos; en uso o reservados: V1008, V1009, V1010, V1011 (p134), V1012 (P-134 f2), V1016, V1017 (p145b), V1019 (#157), V1020).
- Listado de joyas y formulario (alta, edición, eliminación) en `/tienda-online/joyas`.
- Metales admitidos por joya con suplemento, casilla "Admite dos metales" con su suplemento, medidas a elegir.
- Hasta 6 fotos por joya en Cloudinary, con una principal y orden.
- Estado **Borrador / Publicada** (la marca existe ya, aunque hasta F3 no se vea en ninguna web).
- Cálculo del precio orientativo en un servicio (lo usarán F3 y F4).
- Control de acceso "solo Administrador" en el controlador, preparado para P-134 fase 2.

**No entra en F1:** enlace en el menú (cambio diferido), cambios en `SecurityConfig`, la web pública, el slug, los textos por idioma (F3), la IA (F5), el botón del pedido (F2), acabados configurables, stock o inventario (la tienda **no** toca `productos`).

## Rutas de F1
Todas bajo **`/tienda-online/joyas`** (pantallas y AJAX). **No se usa `/api/tienda-online/**`**: `SecurityConfig.java:31` desactiva el CSRF en `/api/**`, y las subidas y borrados de fotos deben llevar CSRF.

| Método y ruta | Qué hace | Exige |
|---|---|---|
| `GET /tienda-online/joyas` | Listado con filtros (`categoria`, `estado`, `q`, `page`) | Ver |
| `GET /tienda-online/joyas/nueva` | Formulario vacío | Crear / modificar |
| `GET /tienda-online/joyas/{id}/editar` | Ficha de edición (con el gestor de fotos) | Crear / modificar |
| `POST /tienda-online/joyas` | Guardar (alta o edición; `id` oculto) | Crear / modificar |
| `GET /tienda-online/joyas/{id}/eliminar` | Confirmación | Crear / modificar |
| `POST /tienda-online/joyas/{id}/eliminar` | Borrar | Crear / modificar |
| `POST /tienda-online/joyas/{id}/fotos` (multipart `fotos[]`) | Subir fotos; devuelve JSON con la lista | Crear / modificar |
| `DELETE /tienda-online/joyas/{id}/fotos/{fotoId}` | Borrar foto | Crear / modificar |
| `PUT /tienda-online/joyas/{id}/fotos/{fotoId}/principal` | Marcar principal | Crear / modificar |
| `PUT /tienda-online/joyas/{id}/fotos/orden` (JSON `[fotoId, …]`) | Reordenar | Crear / modificar |

Las respuestas JSON nunca exponen `empresa_id` ni la entidad: DTO `FotoJoyaDto` (`id`, `url`, `miniatura`, `principal`, `orden`). El `public_id` **no** sale al navegador.

## Modelo de datos (`V1013__tienda_online.sql`, PostgreSQL, idempotente, se aplica a mano antes de desplegar)

**`tienda_joyas`**
| Columna | Tipo | Notas |
|---|---|---|
| `id` | `bigserial` PK | |
| `empresa_id` | `bigint NOT NULL` FK `empresas(id)` | `@Filter tenantFilter` en la entidad |
| `referencia` | `varchar(30) NOT NULL` | `UNIQUE (empresa_id, referencia)`. Si se deja vacía, se genera por categoría: `AN-001`, `CO-001`, `PU-001`, `PE-001`, `OT-001` (siguiente número libre de la empresa) — **provisional** (P1) |
| `nombre` | `varchar(120) NOT NULL` | En español (idioma base) |
| `descripcion` | `varchar(2000)` | Texto plano, en español |
| `categoria` | `varchar(20) NOT NULL` | Enum `CategoriaJoya`: `ANILLO`, `COLLAR`, `PULSERA`, `PENDIENTES`, `OTRO` |
| `precio_base` | `numeric(12,2) NOT NULL` | `CHECK (precio_base >= 0)` |
| `admite_dos_metales` | `boolean NOT NULL DEFAULT false` | |
| `suplemento_dos_metales` | `numeric(12,2) NOT NULL DEFAULT 0` | `CHECK (>= 0)`. Suplemento fijo por combinar dos metales (N1) |
| `medida_etiqueta` | `varchar(30)` | p. ej. "Talla", "Longitud". Nulo = la joya no pide medida |
| `medida_obligatoria` | `boolean NOT NULL DEFAULT false` | |
| `publicada` | `boolean NOT NULL DEFAULT false` | |
| `orden` | `int NOT NULL DEFAULT 0` | Orden en la web |
| `pedido_origen_id` | `bigint NULL` FK `pedido(npedido)` `ON DELETE SET NULL` | Lo rellena F2; se crea ya para no necesitar otro script. En la entidad, de momento solo `Long pedidoOrigenId` (sin `@ManyToOne`) |
| `created_at`, `updated_at` | `timestamp` | `@PrePersist`/`@PreUpdate` |

Índice: `(empresa_id, publicada, orden)`.

**`tienda_joya_metales`**: `id bigserial`, `joya_id` FK `tienda_joyas(id)` `ON DELETE CASCADE`, `metal_id` FK `metal(id)` `ON DELETE CASCADE`, `suplemento numeric(12,2) NOT NULL DEFAULT 0 CHECK (suplemento >= 0)`, `UNIQUE (joya_id, metal_id)`. La tabla de `Metal` se llama `metal` (confirmado en `V1005__configuracion_por_empresa.sql:3`).

**`tienda_joya_medidas`**: `id bigserial`, `joya_id` FK `ON DELETE CASCADE`, `valor varchar(20) NOT NULL`, `orden int NOT NULL`, `UNIQUE (joya_id, valor)`.

**`tienda_joya_fotos`**: `id bigserial`, `joya_id` FK `ON DELETE CASCADE`, `empresa_id bigint NOT NULL` FK `empresas(id)`, `url varchar(500) NOT NULL` (`secure_url`), `public_id varchar(255) NOT NULL`, `principal boolean NOT NULL DEFAULT false`, `orden int NOT NULL`, `created_at timestamp`. Índice único parcial `ux_tienda_joya_foto_principal ON tienda_joya_fotos (joya_id) WHERE principal` (como mucho una principal). El máximo de 6 lo controla el servicio.

Ningún cambio en tablas existentes. `ddl-auto=update` crea las tablas en H2 y entornos nuevos, pero no los `ON DELETE`, los `CHECK` ni el índice parcial: el servicio no puede depender de ellos (por eso `MetalService.deleteById` limpia antes; ver backend 5). En H2 la FK de `tienda_joya_metales.metal_id` se crea **sin cascada**: sin esa limpieza, borrar un metal admitido fallaría.

## Precio orientativo (N1 respondida)
`PrecioJoyaService.calcular(joya, metalPrincipalId, segundoMetalId)`:
- Un metal: `precio_base + suplemento(metal principal)`.
- Dos metales (solo si `admite_dos_metales` y son distintos): `precio_base + max(suplemento principal, suplemento segundo) + suplemento_dos_metales`. Ejemplo de la spec: 400 + max(150, 120) + 60 = **610 €**.
- "Desde X €" (listado y web) = `precio_base + menor suplemento` de los metales admitidos (sin metales: `precio_base`).
- Metal no admitido, segundo metal igual al principal o joya sin "admite dos metales" con segundo metal → `IllegalArgumentException`.
- Siempre `BigDecimal`, redondeo `HALF_UP` a 2 decimales.

## Fotos (cómo encaja con Cloudinary y la galería)
- Subida **en el servidor** (multipart a la app y de ahí a Cloudinary), como `ArchivoSubidaService`; sin preset sin firma en el navegador y sin cambiar la CSP.
- Método nuevo en `CloudinaryService`: `ImagenSubida subirImagen(InputStream in, String carpeta, String publicId)` que devuelve `secure_url` **y** `public_id`, con `resource_type=image`, `overwrite=false` y **sin** escribir en la caché Redis (la caché de `uploadImageFromStream` usa el nombre de fichero como clave y no aporta nada aquí). `uploadImage(..., Long npedido, ...)` y `uploadImageFromStream` **no cambian**.
- Carpeta **`tienda/{empresaId}/{joyaId}`**, `public_id` = UUID aleatorio (no se exponen nombres de fichero).
- Se guarda **la URL y el `public_id`**; el borrado llama a `deleteImage(publicId)` (línea 182, sin cambios) con el `public_id`.
- Formatos JPEG, PNG y WebP; máximo **10 MB** por foto (**provisional**, P3). Se comprueban el `Content-Type` **y** la extensión.
- Miniaturas: ayudante estático `CloudinaryService.transformar(String url, String transformacion)` que inserta la transformación tras `/upload/` (si la URL no es de Cloudinary, la devuelve igual). Listado: `c_fill,w_200,h_200,f_auto,q_auto`; gestor de fotos: `c_fill,w_400,h_400,f_auto,q_auto`.
- Si Cloudinary no está configurado o falla (P-142, `CloudinaryService.java:48-51`): la subida responde 502 con "No se ha podido subir la foto. Inténtalo más tarde." y no se guarda nada.

## Permisos (sin tocar `SecurityConfig`; encaje con P-134)
- **F1**: un único componente `models/service/tiendaonline/TiendaOnlineAcceso.java` con `exigirVer(HttpServletRequest)`, `exigirEditar(HttpServletRequest)` y `puedeEditar(HttpServletRequest)`. En F1 las tres reglas son la misma: `request.isUserInRole("ADMIN") && !request.isUserInRole("SUPER_ADMIN")` (N2: al principio solo el Administrador); si no, `AccessDeniedException` → 403 (mismo patrón que `AuditoriaController` de #157 y `CorreoEnvioViewController` de P-145 1b). **Todos** los métodos de `TiendaOnlineController` y `TiendaOnlineFotoController` llaman a `exigirVer` o `exigirEditar` como primera línea, según la tabla de rutas.
- Usuarios de rol Tienda, Taller o Usuario (antiguo): 403. Sin sesión: `/login` (regla `anyRequest()` existente). Superadministrador: 403 en la instancia combinada y 404 en la `superadmin`.
- **Cuando llegue P-134 fase 2** (lo hace el PR de esa fase; anotarlo en el backlog y en el PR de F1):
  1. Añadir al enum `SeccionApp`, entre `INVENTARIO` y `CONFIGURACION`, esta fila:

     | Código | Nombre visible | Rutas ("Ver") | GET que exigen "Crear / modificar" (además de todo POST/PUT/PATCH/DELETE) | POST de solo lectura | URL de entrada |
     |---|---|---|---|---|---|
     | `TIENDA_ONLINE` | Tienda online | `/tienda-online/**` | `/tienda-online/joyas/nueva`, `/tienda-online/joyas/*/editar`, `/tienda-online/joyas/*/eliminar`, `/tienda-online/joyas/desde-pedido/**` (F2) | — | `/tienda-online/joyas` |

     En el orden de "página de entrada" de P-134, después de Inventario.
  2. Cambiar **solo el cuerpo** de `TiendaOnlineAcceso`: `exigirVer` → autoridad `SECCION_TIENDA_ONLINE_VER`; `exigirEditar`/`puedeEditar` → `SECCION_TIENDA_ONLINE_EDITAR` (vía `SecurityContextHolder`). El Administrador las recibe todas, así que nada cambia para él; el rol Tienda solo entra si el superadministrador marca la casilla (N2).
  3. Las reglas generadas desde `SeccionApp` en `SecurityConfig` cubren `/tienda-online/**`; la comprobación del controlador queda como segunda barrera coherente. El test de cobertura de rutas de P-134 debe pasar con las rutas de F1.
  4. Menú: usar la variante "con P-134 fase 2" del bloque siguiente.
- Si P-134 fase 2 se fusiona **antes** que F1, F1 hace directamente los puntos 1–2 en su PR (y ahí sí toca `SeccionApp`, no `SecurityConfig`).

## Menú (cambio diferido, fuera de F1)
Se añade en un PR pequeño **cuando #157 y `claude/p134-roles-f1` estén fusionados** (los dos tocan `left_side.html`). Cambio exacto: insertar el bloque en las líneas en blanco que hay entre el cierre del grupo Inventario (`</li>` de la línea 188 en master a6bb9c2) y el comentario `<!-- 7. Administración -->` (línea 192), con la sangría del resto de grupos:

```html
<!-- 6b. Tienda online (P-118) -->
<li class="nav-item" sec:authorize="hasRole('ADMIN') and !hasRole('SUPER_ADMIN')">
    <a class="nav-link">
        <i class="nav-icon fas fa-store"></i>
        <p>Tienda online <i class="right fas fa-angle-left"></i></p>
    </a>
    <ul class="nav nav-treeview">
        <li class="nav-item"><a class="nav-link" th:href="@{/tienda-online/joyas}"><i class="fas fa-list nav-icon"></i><p>Listado de joyas</p></a></li>
        <li class="nav-item"><a class="nav-link" th:href="@{/tienda-online/joyas/nueva}"><i class="fas fa-plus nav-icon"></i><p>Nueva joya</p></a></li>
    </ul>
</li>
```

Con P-134 fase 2: el `li` exterior con `sec:authorize="hasAuthority('SECCION_TIENDA_ONLINE_VER')"` y el de "Nueva joya" con `sec:authorize="hasAuthority('SECCION_TIENDA_ONLINE_EDITAR')"`. Test: ampliar el test de plantilla del menú que exista entonces (o `TiendaOnlineTemplatesTest`) para comprobar que el Administrador ve "Tienda online" y el rol Tienda no.

Hasta entonces, la sección se abre con la URL `/tienda-online/joyas` (**provisional**, P5). El listado lleva su propio botón "Nueva joya".

## Criterios de aceptación (F1)

**Datos**
1. Tras aplicar `V1013` en una base con datos, existen las cuatro tablas con sus FK, `UNIQUE`, `CHECK` y el índice parcial de foto principal; ejecutar el script dos veces no da error ni duplica nada. No cambia ninguna tabla existente.
2. `docs/proyecto/bd.md` documenta las tablas y `V1013` como **usado** (sección nueva al final).

**Acceso**
3. Sin sesión, `GET /tienda-online/joyas` redirige a `/login`.
4. Con un usuario autenticado sin `ROLE_ADMIN` (p. ej. solo `ROLE_USER` o `ROLE_TIENDA`), **todas** las rutas de la tabla de rutas dan **403** (pantallas y JSON).
5. Un usuario con `ROLE_ADMIN` y `ROLE_SUPER_ADMIN` recibe 403. Un administrador de empresa recibe 200 en `GET /tienda-online/joyas`.
6. `SecurityConfig.java`, `AccessModeFilter.java`, `left_side.html`, `pom.xml` y los `.properties` no aparecen en el diff del PR.

**Listado** (`GET /tienda-online/joyas`, `templates/tiendaonline/listado.html`)
7. Tabla con: miniatura de la foto principal (o un marcador "Sin foto"), referencia, nombre, categoría, precio "desde" en formato español (`1.250,00 €`), número de fotos (`3/6`), metales (`Oro amarillo, Plata +1`), estado (**Publicada** / **Borrador**) y acciones Editar/Eliminar. Botón "Nueva joya" arriba. En móvil (360 px) se ve sin scroll horizontal (columnas secundarias ocultas).
8. Filtros por categoría, estado y texto (referencia o nombre), paginación de 20, orden por `orden` y después por nombre. Solo aparecen joyas **de la empresa del usuario**.
9. Si la empresa no tiene metales configurados, el listado y el formulario muestran el aviso "Configura antes tus metales" con enlace a `/configuracion`.

**Formulario** (`GET /tienda-online/joyas/nueva`, `GET /tienda-online/joyas/{id}/editar`, `POST /tienda-online/joyas`)
10. Campos y validaciones (mensajes junto a cada campo; al fallar se conservan los datos escritos):
   - Referencia: opcional al crear (se genera según la categoría), máximo 30, letras, números y `-`; única en la empresa sin distinguir mayúsculas ("Ya existe una joya con esa referencia").
   - Nombre: obligatorio, máximo 120.
   - Categoría: obligatoria, de la lista cerrada.
   - Descripción: opcional, máximo 2000, con contador; texto plano.
   - Precio base: obligatorio, `>= 0` y `<= 999.999,99`, admite coma decimal.
   - Metales: lista de **los metales configurados de la empresa** (`MetalService.findAll()`), cada uno con casilla "Admite" y campo **suplemento** (€, `>= 0`, por defecto 0).
   - **"Admite dos metales"**: solo se puede marcar con al menos 2 metales admitidos; al marcarla aparece "Suplemento por dos metales" (€, `>= 0`). El servidor lo rechaza igualmente si hay menos de 2.
   - **Medidas a elegir**: etiqueta, casilla "Obligatoria" y lista de valores (máximo 40, cada uno de hasta 20 caracteres, sin repetir) que se añaden, quitan y ordenan. Al elegir categoría en una joya nueva se proponen (**provisional**, P2): anillo "Talla" 6–30 (obligatoria); pulsera "Longitud" 15–21 cm (obligatoria); collar "Longitud" 40/45/50 cm (opcional); pendientes y otro, sin medida.
   - Orden (número, por defecto 0) y estado Publicada/Borrador.
11. **Para guardar como "Publicada"** hacen falta nombre, precio base, al menos un metal admitido y al menos una foto. Si falta algo, se guarda como **Borrador** y se muestra "Guardada como borrador: falta …" con la lista. En el alta (aún sin fotos) siempre queda en Borrador y se redirige a la ficha de edición para subir fotos.
12. El servidor rechaza (errores de formulario) metales de **otra empresa** o inexistentes, `admite_dos_metales` con menos de 2 metales y suplementos negativos, aunque el navegador se manipule.
13. En la ficha se ve el **precio orientativo de ejemplo** con el primer metal ("Con Oro amarillo: 1.250,00 €") y, si admite dos metales, un ejemplo bicolor, calculados por `PrecioJoyaService` (no en JavaScript).

**Fotos** (en la ficha de edición)
14. Se suben una o varias fotos (JPEG, PNG, WebP; máximo 10 MB cada una) hasta un total de **6**; si la subida haría pasar de 6, se rechaza entera con "Máximo 6 fotos por joya" y **no se llama a Cloudinary**. Otros formatos o tamaños se rechazan con un mensaje claro (400).
15. Cada foto se sube a la carpeta `tienda/{empresaId}/{joyaId}` y se guardan su URL y su `public_id`.
16. La primera foto queda como **principal**; se puede cambiar la principal (siempre hay exactamente una si hay fotos) y el orden (botones subir/bajar, accesibles con teclado). Al borrar la principal, pasa a serlo la primera que quede.
17. Al borrar una foto se llama a `CloudinaryService.deleteImage` con el **`public_id`**. Si Cloudinary falla, la foto se quita igualmente de la joya y se registra un `WARN` (sin la URL completa ni credenciales).
18. Si una joya publicada se queda sin fotos, pasa a Borrador y la respuesta lo indica para mostrar el aviso.
19. Sin CSRF, cualquier `POST`/`PUT`/`DELETE` de la tabla de rutas da **403**.

**Eliminar**
20. `GET /tienda-online/joyas/{id}/eliminar` pide confirmación y el `POST` borra la joya, sus metales, medidas y fotos, y las fotos en Cloudinary con el mismo criterio que el 17.

**Aislamiento y seguridad**
21. Ver, editar, borrar o tocar fotos de una joya **de otra empresa** (o de una foto que no sea de esa joya) da **404**, en pantallas y en JSON.
22. Borrar un metal en Configuración (`DELETE /api/configuracion/metales/{id}`) que esté admitido en joyas no da error: se quita de esas joyas y las publicadas que se queden sin metales pasan a Borrador.
23. Nombre, descripción y valores de medida se muestran escapados (`th:text`; en JavaScript con `textContent`). Prueba con `<script>alert(1)</script>`.

**Calidad**
24. Aspecto de las pantallas de gestión (`layout:decorate="~{admin/admin_layout}"`), zonas táctiles de 45×45 px en móvil.
25. `docs/proyecto/backend.md` y `docs/proyecto/frontend.md` documentan la sección (sección nueva al final). Tests de "Pruebas F1" y CI en verde.

## Reparto F1
Rutas Java relativas a `src/main/java/com/bolsadeideas/springboot/app/`.

**dev-bd**
1. `src/main/resources/db/migration/V1013__tienda_online.sql` según el modelo de datos (`CREATE TABLE IF NOT EXISTS`, `CREATE INDEX IF NOT EXISTS`, `CREATE UNIQUE INDEX IF NOT EXISTS ... WHERE principal`, FK con `ON DELETE`, `CHECK`), con consulta de comprobación final comentada.
2. Entidades en `models/entity/tiendaonline/`: `TiendaJoya` (`@Table(name = "tienda_joyas")`, `@Filter(name = "tenantFilter", condition = "empresa_id = :tenantId")`, `@PrePersist`/`@PreUpdate` con fechas y empresa desde `TenantContext` como `Presupuesto.java:133-143`), `TiendaJoyaMetal` (`@ManyToOne(fetch = LAZY) Metal`), `TiendaJoyaMedida`, `TiendaJoyaFoto` (con `empresa`), enum `CategoriaJoya` (con prefijo `AN/CO/PU/PE/OT` y nombre visible). `@OneToMany(mappedBy, cascade = ALL, orphanRemoval = true)` desde `TiendaJoya`, `LAZY`, `@OrderBy("orden")`. `BigDecimal` con `precision = 12, scale = 2`. Sin `@Data` (usar `@Getter @Setter`, `equals/hashCode` por `id`).
3. Repositorios en `models/dao/tiendaonline/`: `TiendaJoyaRepository` (`findByIdAndEmpresaId`, `existsByEmpresaIdAndReferenciaIgnoreCase`, `existsByEmpresaIdAndReferenciaIgnoreCaseAndIdNot`, búsqueda paginada por empresa con filtros —consulta JPQL o `Specification`—, `findReferenciasByEmpresaIdAndPrefijo` para el siguiente número), `TiendaJoyaFotoRepository` (`countByJoyaId`, `findByIdAndJoyaId`), `TiendaJoyaMetalRepository` (`findByMetalId`, `deleteByMetalId`).
4. `docs/proyecto/bd.md`: sección nueva al final "Tienda online (P-118 F1)" con las cuatro tablas y "`V1013` usado; `V1014`/`V1015` siguen reservados para F3/F4". No editar la línea 74 (la reserva ya está; la consolida el jefe de proyecto al fusionar p134/p145b).

**dev-backend** (núcleo)
1. `models/service/tiendaonline/TiendaOnlineAcceso.java` (ver Permisos).
2. `models/service/tiendaonline/PrecioJoyaService.java`: `calcular(...)` y `precioDesde(joya)`.
3. `models/service/tiendaonline/TiendaJoyaService.java`: `listar(filtro, pageable)`, `obtener(id)` (`findByIdAndEmpresaId` con `TenantContext.requireTenant()`; si no, `TiendaJoyaNoEncontradaException` con `@ResponseStatus(NOT_FOUND)`), `guardar(form)` (validaciones 10–12, referencia generada, paso a Borrador del 11; devuelve la joya y la lista de "faltas"), `eliminar(id)` (borra fotos en Cloudinary vía `TiendaJoyaFotoService.borrarTodas`, criterio 20), `@Transactional`.
4. DTO en `models/dto/tiendaonline/`: `TiendaJoyaForm` (Bean Validation; `List<MetalAdmitidoForm>` con `metalId`, `admite`, `suplemento`; `List<String> medidas`), `FiltroTiendaJoya`, `FotoJoyaDto`. No enlazar la entidad.
5. `models/service/configuracion/MetalService.java` `deleteById` (línea 28): antes de borrar, llamar a `TiendaMetalLimpiezaService.quitarMetal(metalId)` (nuevo, `models/service/tiendaonline/`, depende solo de los repositorios para evitar dependencias circulares con `TiendaJoyaService`, que usa `MetalService.findAll`), que borra las filas de `tienda_joya_metales` y pasa a Borrador las publicadas sin metales; `@Transactional` en `deleteById`. Criterio 22.
6. `controllers/TiendaOnlineController.java` (`@Controller`, `@RequestMapping("/tienda-online/joyas")`): las pantallas de la tabla de rutas, con `TiendaOnlineAcceso` en cada método y `flash` para "Guardada como borrador: falta …".
7. `docs/proyecto/backend.md`: sección nueva al final.

**dev-backend-integraciones** (Cloudinary y fotos; puede ir en paralelo al núcleo una vez estén las entidades)
1. `models/service/CloudinaryService.java`: `subirImagen(InputStream, String carpeta, String publicId)` → `ImagenSubida` (`models/dto/tiendaonline/ImagenSubida.java`, `record` o clase con `url` y `publicId`), y `static String transformar(String url, String transformacion)`. Sin tocar el constructor ni los métodos existentes.
2. Validación de formato: crear `util/ImagenValidacion.java` (`esImagenPermitida(contentType, nombre, Set<String> tipos)`) para la tienda. **No** cambiar `ArchivoSubidaService.validarTipoMime` en F1 (admite gif/bmp y su cambio no es necesario); se puede unificar más adelante.
3. `models/service/tiendaonline/TiendaJoyaFotoService.java`: `subir(joyaId, MultipartFile[])` (comprueba total ≤ 6, formato y 10 MB **antes** de llamar a Cloudinary; carpeta `tienda/{empresaId}/{joyaId}`; UUID), `marcarPrincipal`, `reordenar`, `borrar` (criterios 14–18), `borrarTodas(joya)`. Al marcar principal, primero quitar la anterior y `flush()` (el índice parcial no admite dos `true` a la vez en PostgreSQL).
4. `controllers/TiendaOnlineFotoController.java` (`@RestController`, `@RequestMapping("/tienda-online/joyas/{id}/fotos")`): `POST` multipart, `DELETE /{fotoId}`, `PUT /{fotoId}/principal`, `PUT /orden`; 400 con `{ "message": … }` en validación, 404 si la joya o la foto no son de la empresa, 502 si Cloudinary falla. `TiendaOnlineAcceso.exigirEditar` en cada método.

**dev-frontend-listados**
1. `src/main/resources/templates/tiendaonline/listado.html` (criterios 7–9), con `layout:decorate="~{admin/admin_layout}"`, filtros por GET y paginación (puede reutilizar `templates/paginator-nav.html` si encaja).
2. `src/main/resources/templates/tiendaonline/form.html` (criterios 10–13 y 24) y `src/main/resources/templates/tiendaonline/eliminar.html` (confirmación).
3. Gestor de fotos en la ficha (criterios 14–19): `src/main/resources/static/js/tienda-online-fotos.js`, CSRF con las `meta` `_csrf`/`_csrf_header` en la propia plantilla (como `pedido/pedidoform.html:10-11` y `:883-884`), miniaturas con la URL transformada que devuelve el servidor, `textContent` para todo texto.
4. `src/main/resources/static/js/tienda-online-form.js`: medidas (añadir, quitar, subir/bajar, valores por defecto por categoría), "Admite dos metales" y contador de descripción. Formato de importes en español y validación equivalente a la del servidor (sin sustituirla).
5. `docs/proyecto/frontend.md`: sección nueva al final.

## Pruebas F1 (JUnit 5, H2 en memoria, perfil de test)
Rutas relativas a `src/test/java/com/bolsadeideas/springboot/app/`. **Todas nuevas**; no se modifican `config/TestConfig.java` ni `models/service/TenantIsolationJpaTest.java`.
- **`models/service/tiendaonline/PrecioJoyaServiceTest`** (unitario): un metal; dos metales con la fórmula de N1 (caso 400/150/120/60 → 610,00); segundo metal igual al principal, metal no admitido o joya sin "admite dos metales" → excepción; `precioDesde` con el menor suplemento y sin metales; redondeo a 2 decimales.
- **`models/service/tiendaonline/TiendaJoyaServiceJpaTest`** (`@DataJpaTest`, patrón de `TenantIsolationJpaTest`, `@MockBean CloudinaryService`): joya en la empresa A; `obtener` desde B → no encontrada; referencia duplicada en A rechazada (sin distinguir mayúsculas) y la misma en B permitida; generación `AN-001`, `AN-002`; metal de B rechazado en una joya de A; "Publicada" sin foto → Borrador con la falta; borrar la joya borra metales, medidas y fotos.
- **`models/service/tiendaonline/TiendaMetalLimpiezaJpaTest`** (`@DataJpaTest`): borrar por `MetalService.deleteById` un metal admitido no falla en H2, lo quita de la joya y la pasa a Borrador si se queda sin metales.
- **`models/service/tiendaonline/TiendaJoyaFotoServiceTest`** (Mockito): séptima foto rechazada sin llamar a Cloudinary; formato o tamaño no válidos sin llamar a Cloudinary; carpeta `tienda/{empresaId}/{joyaId}`; una sola principal; borrar la principal promueve la siguiente; `deleteImage` recibe el `public_id`; fallo de Cloudinary al borrar no impide quitar la foto; joya publicada sin fotos pasa a Borrador.
- **`models/service/CloudinaryServiceTransformarTest`** (unitario): `transformar` inserta tras `/upload/` y deja igual una URL ajena o nula.
- **`controllers/TiendaOnlineSeguridadTest`** (`@WebMvcTest(controllers = {TiendaOnlineController.class, TiendaOnlineFotoController.class})` + `@Import({SecurityConfig.class, TwoFactorVerificationService.class})`, patrón de `MensajesConfiguracionSecurityTest`; servicios con `@MockBean`): anónimo → `/login`; `ROLE_USER` y `ROLE_TIENDA` → 403 en todas las rutas; `ROLE_ADMIN`+`ROLE_SUPER_ADMIN` → 403; `ROLE_ADMIN` → 200; `POST`/`DELETE` sin CSRF → 403; joya de otra empresa (servicio lanza `TiendaJoyaNoEncontradaException`) → 404.
- **`controllers/TiendaOnlineTemplatesTest`** (renderizado Thymeleaf, como `PresupuestoTemplatesTest`): el listado y el formulario renderizan; un nombre con `<script>` sale escapado; aviso "Configura antes tus metales" sin metales; errores por campo.

Iterar: `mvn test -Dtest='PrecioJoyaServiceTest,TiendaJoyaServiceJpaTest,TiendaMetalLimpiezaJpaTest,TiendaJoyaFotoServiceTest,CloudinaryServiceTransformarTest,TiendaOnlineSeguridadTest,TiendaOnlineTemplatesTest'`. Completo: `mvn -B -ntp test`.

## Decisiones provisionales de F1 (sin respuesta de Juanma; se aplican salvo que diga otra cosa)
- **P1 (provisional)**: referencias automáticas `AN-001`, `CO-001`, `PU-001`, `PE-001`, `OT-001` por empresa.
- **P2 (provisional)**: medidas propuestas por categoría del criterio 10.
- **P3 (provisional)**: solo JPEG, PNG y WebP, máximo 10 MB por foto.
- **P4 (provisional)**: sin pantalla "Ver" aparte; la ficha de edición hace de ficha.
- **P5 (provisional)**: hasta el PR del menú, la sección se abre con la URL `/tienda-online/joyas`.
- **P6 (provisional)**: grupo propio "Tienda online" (`fa-store`) en el menú, entre Inventario y Administración.

---

# F2 — Publicar en Tienda online desde un pedido

**Objetivo:** reutilizar el diseño y las fotos de un trabajo ya hecho para crear una joya de la tienda.

**Alcance y comportamiento**
- Botón **"Publicar en Tienda online"** (`fa-store`) en la botonera de `templates/pedido/pedidover.html` (localizar las líneas al abrir F2; #131 y #153 ya fusionados la cambiaron), visible solo con "Ver" en Trabajos y "Crear / modificar" en Tienda online (hoy: administrador).
- `GET /tienda-online/joyas/desde-pedido/{npedido}` abre el formulario de F1 **prellenado**: nombre = `pieza` del pedido; categoría deducida de `pieza` si coincide (anillo, collar, pulsera, pendientes) y si no `OTRO`; descripción = `observacion` (recortada a 2000); metal admitido = el metal configurado cuyo nombre coincide con `grupo`; precio base vacío; estado **Borrador**. Debajo, las fotos del pedido (`archivosAdjuntos` con `urlCloudinary`) con casillas **sin marcar** para elegir cuáles copiar (máximo 6).
- Al guardar (`POST`), las fotos elegidas se **copian** en Cloudinary a `tienda/{empresaId}/{joyaId}` (subida desde la URL remota), no se enlazan: así borrar una foto del pedido no rompe la tienda. Se guarda `pedido_origen_id`.
- La joya nunca hereda datos del cliente (nombre, teléfono, comentarios internos). Aviso fijo en la pantalla: "Comprueba que las fotos no muestran datos ni rostros del cliente".
- Pedido de otra empresa o inexistente → 404.

**Reparto F2**
- dev-backend: `TiendaJoyaService.prellenarDesdePedido(npedido)` y `crearDesdePedido(form, fotosElegidas)`; `CloudinaryService.copiarDesdeUrl(url, carpeta, publicId)` (subida por URL remota); validar que cada URL elegida pertenece a un adjunto **de ese pedido** (no se acepta una URL cualquiera del navegador; se envían ids de `ArchivoAdjunto`); controlador en `TiendaOnlineController`.
- dev-frontend: botón en `pedidover.html` (comprobar antes que ninguna rama abierta lo toque) y bloque de selección de fotos en `templates/tiendaonline/form.html`.
- Sin script SQL.

**Pruebas F2**: `TiendaJoyaDesdePedidoTest` — prellenado (pieza, observación, metal por nombre); solo se copian los adjuntos elegidos y del propio pedido (id de adjunto de otro pedido → 400); pedido de otra empresa → 404; `pedido_origen_id` guardado; la copia llama a Cloudinary con la carpeta de la tienda.

---

# F3 — Web pública multilingüe que lee el catálogo

**Objetivo:** cada taller con la web activada tiene `/tienda/{slug}` con su nombre, logo y sus joyas publicadas, en es/en/de/fr.

## Arquitectura (se mantiene de la versión anterior)
- Web: un único `src/main/resources/static/tienda/index.html` autocontenido (HTML, CSS y JS dentro; sin CDN ni fuentes externas; compatible con la CSP actual). `/tienda`, `/tienda/` y `/tienda/{slug}` hacen *forward* al fichero (`MvcConfig.addViewControllers`); el JS lee el slug de la URL. Con `file://` funciona en **modo demostración** con 12 joyas de ejemplo (SVG en línea).
- API pública de solo lectura bajo **`/p/tienda/{slug}/...`** (mismo prefijo `/p/` que P-117 fase 3 y P-122): `GET info`, `GET logo`, `GET catalogo?lang=xx`, `GET joyas/{referencia}?lang=xx`, y `GET /p/tienda/textos?lang=xx`.
- **Aislamiento**: la empresa se resuelve solo por slug (`EmpresaRepository.findByTiendaSlugAndTiendaActivaTrue` + `permiteAcceso`). Slug inexistente, web desactivada o empresa suspendida → **404 con el mismo cuerpo**. En peticiones anónimas no hay filtro Hibernate: todas las consultas usan `...EmpresaId` explícito. Solo se devuelven joyas **publicadas** y nunca `id`, `empresa_id`, `pedido_origen_id` ni `public_id`; las joyas se identifican por `referencia`.
- `SecurityConfig`: `permitAll` para `/tienda`, `/tienda/**` y `GET /p/tienda/**`. `TenantFilter.shouldNotFilter` exime `/tienda` y `/p/tienda/`.
- Respuestas del catálogo con `Cache-Control: public, max-age=300`.

## Idiomas
- **Textos fijos** con el i18n de Spring: `src/main/resources/i18n/tienda.properties` (español, por defecto), `tienda_en.properties`, `tienda_de.properties`, `tienda_fr.properties`, en UTF-8. En `application.properties`: `spring.messages.basename=i18n/tienda`, `spring.messages.encoding=UTF-8`, `spring.messages.fallback-to-system-locale=false`. (Hoy no hay ningún `MessageSource` ni `#{...}` en plantillas, así que no afecta al resto de la app; si más adelante se internacionaliza la gestión, se añade otro *basename* separado por comas.)
- Como la web es estática, `GET /p/tienda/textos?lang=xx` devuelve en JSON todas las claves del *bundle* para ese idioma (idioma no admitido → `es`). `index.html` lleva incrustado el español como respaldo (modo `file://` o si falla la petición).
- Elección del idioma: `?lang=` en la URL; si no hay, el del navegador si es es/en/de/fr; si no, español. Selector ES · EN · DE · FR en la cabecera, que cambia `?lang=` (enlace compartible) y `<html lang>`. Sin cookies.
- Categorías, acabados, etiquetas de medidas por defecto y mensajes de error van en el *bundle*. Los **nombres de los metales** se muestran como los tiene configurados el taller (ver Riesgos).
- **Nombre y descripción de cada joya por idioma**: tabla `tienda_joya_textos` (`joya_id` FK `ON DELETE CASCADE`, `idioma varchar(2)` en `en|de|fr`, `nombre varchar(120)`, `descripcion varchar(2000)`, `origen varchar(10)` `MANUAL|IA`, `hash_es varchar(64)` (huella del texto español del que se tradujo), `updated_at`, `UNIQUE (joya_id, idioma)`). El español sigue en `tienda_joyas`. Si un campo está vacío en un idioma, la API devuelve el español (D13a).
- En el formulario de F1 se añaden pestañas **Español · English · Deutsch · Français** para nombre y descripción; editar a mano guarda `origen = MANUAL`. Si cambia el español, las traducciones cuyo `hash_es` ya no coincide se marcan "Puede estar desactualizada".

## Datos (`V1014__tienda_publica.sql`)
`empresas.tienda_slug varchar(60) NULL UNIQUE`, `empresas.tienda_activa boolean NOT NULL DEFAULT false`, `empresas.tienda_privacidad_url varchar(300) NULL`, y la tabla `tienda_joya_textos`.

## Alcance F3 (resumen de criterios)
1. Perfil de empresa (`templates/empresa/perfil.html`, solo administrador): activar la web, slug (minúsculas, números y guiones, 3–60, único, propuesto a partir del nombre) y enlace a su política de privacidad. Muestra la URL pública.
2. `/tienda/{slug}` con web activa: nombre, logo, teléfono y email del taller; catálogo con **solo las joyas publicadas**, filtros por categoría, metal y precio; ficha con galería (foto principal primero, hasta 6, miniaturas transformadas), descripción en el idioma elegido y "desde X €".
3. Personalización: **metal principal** (de los admitidos); si la joya admite dos metales, casilla "Combinar con un segundo metal" y **segundo metal** que excluye el principal; **medida** con los valores de la joya (obligatoria si así está marcada); acabado (pulido, mate, satinado, martelé); grabado opcional (25 caracteres). El precio orientativo se actualiza al elegir y coincide con `PrecioJoyaService` (la API devuelve suplementos y la fórmula se prueba con los mismos casos).
4. Cesta y resumen con total orientativo. En F3 el último paso **no envía nada**: muestra el resumen para copiar y los botones "Llamar", "WhatsApp" y "Email" del taller con el resumen en el texto. F4 lo sustituye por el envío real.
5. Todo funciona en los 4 idiomas; los 4 *bundles* tienen exactamente las mismas claves (test).
6. Slug inexistente, web desactivada o empresa suspendida → página "Esta tienda no está disponible" y la API da 404 idéntico. Una joya en Borrador no aparece ni por URL directa.
7. Criterios de diseño y accesibilidad de la versión anterior: adaptable (360/768/1280 px), tonos neutros con dorado `#B08D57`, contraste WCAG AA, `label` en todos los campos, `alt` en imágenes, teclado y foco visibles, sin fuentes ni scripts externos, sin errores de CSP en consola, todo texto de usuario con `textContent`.
8. En la instancia `superadmin`, `/tienda/` da 404 (`AccessModeFilter`).

## Reparto F3
- **dev-bd**: `V1014__tienda_publica.sql`; entidad `TiendaJoyaTexto`; campos nuevos en `Empresa`; `bd.md`.
- **dev-backend**: `controllers/PublicTiendaController.java` (`/p/tienda/...`), `models/service/tiendaonline/TiendaPublicaService.java` (resolución por slug, DTO públicos sin ids, *fallback* de idioma), `TiendaTextosService` (lee el `ResourceBundle` `i18n/tienda` y devuelve sus claves), `MvcConfig` (*forwards*), `SecurityConfig` y `TenantFilter`, guardado de textos por idioma en `TiendaJoyaService`, slug y activación en el controlador del perfil de empresa.
- **dev-frontend**: `static/tienda/index.html`; `i18n/tienda*.properties` (con traducciones revisadas: ver Riesgos); pestañas de idioma en `templates/tiendaonline/form.html`; bloque "Web de la tienda" en `templates/empresa/perfil.html`.

## Pruebas F3
`PublicTiendaControllerTest` (sin sesión: 200 con slug activo; 404 idéntico en los tres casos de desactivación; una joya en Borrador no sale; la respuesta no contiene `id`, `empresaId`, `publicId` ni `pedidoOrigen`; `?lang=de` devuelve el alemán y, si está vacío, el español); `TiendaPublicaServiceJpaTest` (dos empresas con la misma referencia: cada slug ve solo las suyas); `TiendaTextosCompletosTest` (mismas claves y ningún valor vacío en los 4 ficheros); `TiendaIndexAutocontenidoTest` (sin `src`/`href` a otros dominios); `AccessModeFilterTest` ampliado.

---

# F4 — Recepción de pedidos web

Se mantiene el diseño de la versión anterior (fase 2a), con estos ajustes:
- **Script `V1015__pedidos_web.sql`**: `pedido.origen varchar(10) NOT NULL DEFAULT 'APP'` (`APP`|`WEB`) y tabla `pedidos_web` (1:1 con el pedido, `ON DELETE CASCADE`): `referencia_publica` (`W-` + 6 caracteres, compartida por todos los pedidos de una misma solicitud), datos de contacto tal como los escribió el cliente, `joya_referencia`, `joya_nombre` (copia, sin FK: la joya puede borrarse después), `categoria`, `metal_principal`, `segundo_metal`, `medida`, `acabado`, `grabado`, `comentarios`, `idioma`, `precio_orientativo numeric(12,2)` (**recalculado en el servidor** con `PrecioJoyaService`; el precio que envíe el navegador se ignora), `consentimiento_at`, `consentimiento_version`, `created_at`. **Sin IP.**
- `POST /p/tienda/{slug}/pedidos` (JSON). Valida que cada joya esté **publicada** en esa empresa, que los metales y la medida estén entre los admitidos y que el segundo metal sea distinto y solo si la joya lo admite.
- Cliente: por email y si no por teléfono normalizado, **solo en la empresa del slug** (D6); si no existe, se crea con `NumeracionRegistroService`; nunca se sobrescriben sus datos. Nombre y teléfono obligatorios, email opcional (D7).
- **Un `Pedido` por joya** (D4) con `origen = WEB`, estado **"Pendiente"** (D5; si la empresa no tiene ese estado, su primer estado configurado), `pieza` = nombre de la joya, `grupo` = metal principal (más "/ segundo metal" si lo hay), `observacion` = resumen legible de la personalización. Todo en una transacción. `TenantContext` se fija con la empresa del slug solo mientras se guarda y se limpia en `finally`.
- Aviso en la campana con `NotificacionService` (D14).
- Trabajos: etiqueta **"Web"** y filtro por origen en `pedidolistar.html`/`pedidolistar.js` y `RestPedidoController`; bloque "Pedido web" en `pedidover.html` (con escape).
- Antispam (D15): Bean Validation con longitudes máximas, campo trampa, tiempo mínimo de 3 s, límite en memoria (Caffeine) de 5 por hora por IP y 50 al día por empresa (`TIENDA_LIMITE_IP_HORA`, `TIENDA_LIMITE_EMPRESA_DIA`), IP del último valor de `X-Forwarded-For`; CSRF ignorado solo en `POST /p/tienda/**` a cambio de exigir `Content-Type: application/json` y `Origin` propio. Captcha Turnstile preparado y **desactivado** salvo que existan `TIENDA_CAPTCHA_SITE_KEY` y `TIENDA_CAPTCHA_SECRET`.
- RGPD (D8): casilla sin marcar con enlace a `tienda_privacidad_url`; se guardan fecha y versión; borrado a los 12 meses de las solicitudes que no pasan de "Pendiente" (tarea programada; plazo configurable).
- La web (F3) cambia el último paso por el envío real y gestiona 400, 429 y 404 en el idioma elegido.
- El PR #131 ya está en master: F4 solo depende de F3.

**Reparto F4**: dev-bd (`V1015`, entidad `PedidoWeb`, `Pedido.origen`); dev-backend (`PedidoWebService`, endpoint, `IClienteDao.findFirstByEmpresaIdAndEmailIgnoreCase` y `findFirstByEmpresaIdAndTelefono`, `util/LimitadorEnviosPublicos` reutilizable por P-117 y P-122, filtro por origen, notificación, tarea de conservación); dev-frontend (envío en `index.html`, etiqueta y filtro "Web", bloque en `pedidover.html`).

**Pruebas F4**: `PedidoWebServiceJpaTest` (empresa del slug; asociación por email y teléfono solo en esa empresa; no sobrescribe; un pedido por joya; precio recalculado; segundo metal no admitido → 400; joya en Borrador → 400); `PublicTiendaPedidoControllerTest` (400 por campo; trampa o < 3 s no guarda; 429; `Origin` ajeno 403; respuesta sin ids; con sesión de otra empresa guarda en la del slug); XSS en `pedidover.html` y en el JSON del listado.

---

# F5 — Traducción con IA

**Bloqueado — necesita a Juanma** solo para **activarlo en producción** (clave en `ANTHROPIC_API_KEY`). El PR se puede hacer y fusionar antes: sin clave queda desactivado y todo funciona a mano.

## Diseño
- Interfaz `models/service/traduccion/TraduccionService`:
  - `boolean disponible()`;
  - `Map<String, TextoTraducido> traducir(String nombreEs, String descripcionEs, Set<String> idiomas)` (`TextoTraducido` = `nombre`, `descripcion`), que lanza `TraduccionException` si falla.
- Implementaciones:
  - `ClaudeTraduccionService`: usa el **SDK oficial de Java de Anthropic** (`AnthropicClient`; no se llama a la API a mano con `HttpClient`). **Modelo: `claude-haiku-5-5` (Claude Haiku 5.5), decisión de Juanma del 2026-12-10**, configurable con `tienda.traduccion.modelo=${TIENDA_TRADUCCION_MODELO:claude-haiku-5-5}`. La clave se lee de `ANTHROPIC_API_KEY` (nunca en el código ni en los `.properties`). Se hace una sola petición por joya para los 3 idiomas, con `output_config.effort` = `low` (traducción corta). Para recibir `{"en":{"nombre":"…","descripcion":"…"},"de":{…},"fr":{…}}` se usan **salidas estructuradas** (`output_config.format` con esquema JSON), no una instrucción de "responde solo JSON". La instrucción de sistema es la de un traductor de joyería que conserva medidas, quilates y nombres propios. `max_tokens` es de unos 4000, con el tiempo de espera y los reintentos del SDK. Se comprueba `stop_reason` antes de leer el contenido: con `refusal` o `max_tokens` se lanza `TraduccionException`, y Haiku no tiene alternativa automática en el servidor. La respuesta se valida (idiomas esperados, longitudes 120/2000, texto plano sin etiquetas HTML). Coste orientativo: 0,10 $ por millón de tokens de entrada y 0,50 $ por millón de salida, menos de una centésima de céntimo por joya.
  - `TraduccionDesactivadaService`: `disponible() = false`. Se elige con `@ConditionalOnProperty`/`@ConditionalOnExpression` según `ANTHROPIC_API_KEY` vacía o no (propiedad `tienda.traduccion.api-key=${ANTHROPIC_API_KEY:}`, sin valor por defecto en ningún `.properties`).
- **Cuándo traduce**:
  - **Al guardar** una joya, si hay clave: solo los idiomas con el campo **vacío** o con `origen = IA` cuyo `hash_es` ya no coincide con el español. **Nunca sobrescribe un texto `MANUAL`** (pregunta N3). Se ejecuta tras confirmar la transacción (`@TransactionalEventListener(AFTER_COMMIT)` + `@Async`), para que un fallo o la lentitud de la IA no impidan guardar.
  - **Botón "Traducir con IA"** en las pestañas de idioma (solo visible si `disponible()`): traduce los 3 idiomas, **también los manuales**, tras confirmación ("Se sustituirán los textos de inglés, alemán y francés"), y muestra el resultado en el formulario para revisarlo antes de guardar.
  - Lo traducido se guarda con `origen = IA` y `hash_es`; al editarlo a mano pasa a `MANUAL`.
- **Límites y coste**: como mucho `TIENDA_TRADUCCION_LIMITE_DIA` traducciones por empresa al día (por defecto 200, Caffeine); log de nº de llamadas y tokens de la respuesta (`usage`), **nunca** la clave ni el texto completo.
- **Errores**: sin clave, 401/403, 429 o tiempo agotado → aviso "No se ha podido traducir; puedes escribirlo a mano" y los campos quedan como estaban. La web sigue mostrando el español si están vacíos.
- **Privacidad**: solo se envían el nombre y la descripción de la joya (sin datos de clientes). Mencionarlo en `docs/proyecto/arquitectura.md` (proveedor externo).

**Reparto F5**: dev-backend (interfaz, dos implementaciones, configuración, evento al guardar, endpoint `POST /tienda-online/joyas/{id}/traducir` (fuera de `/api/` para conservar el CSRF, como las fotos de F1) que devuelve las propuestas sin guardar, documentación en `backend.md` y `arquitectura.md` con la variable `ANTHROPIC_API_KEY`); dev-frontend (botón, confirmación, estado "Traducido por IA" / "Corregido a mano" / "Puede estar desactualizada" en cada pestaña). Sin script SQL.

**Pruebas F5**: `ClaudeTraduccionServiceTest` con el cliente del SDK envuelto en una interfaz propia y simulado con Mockito: la petición lleva el modelo `claude-haiku-5-5`, el esquema de salida y los textos esperados, y la clave no sale en el log; `stop_reason` `refusal` o `max_tokens` → `TraduccionException`; respuesta válida → 3 idiomas; JSON roto, idioma ausente o texto demasiado largo → `TraduccionException`; HTML eliminado. `TraduccionDesactivadaTest`: sin clave se carga la implementación desactivada y el formulario no muestra el botón. `TraduccionAlGuardarTest`: no pisa textos `MANUAL`; retraduce `IA` con `hash_es` distinto; un fallo de la IA no deshace el guardado; límite diario.

---

## Riesgos y dudas
- **Permisos y orden de fusión con P-134**: F1 no toca `SecurityConfig`; el acceso va en `TiendaOnlineAcceso`. El PR de P-134 fase 2 debe añadir `TIENDA_ONLINE` a `SeccionApp` y cambiar el cuerpo de `TiendaOnlineAcceso` a las autoridades `SECCION_TIENDA_ONLINE_*`; si se olvida, el test de cobertura de rutas de P-134 lo detecta (las rutas `/tienda-online/**` quedarían sin sección). Anotarlo en el backlog en ambas tareas. P-134 menciona que "V1010 sigue reservado por P-133/P-118": P-118 ya no usa V1010.
- **Menú diferido**: mientras no se fusione el PR del menú, la sección solo se abre por URL. Si #157 o p134 se retrasan mucho, el jefe de proyecto puede decidir añadir el bloque igualmente (conflicto pequeño en `left_side.html`, en un hueco que ninguno de los dos toca: líneas 189-191).
- **CSRF en `/api/**`**: `SecurityConfig.java:31` lo desactiva para todo `/api/`. F1 lo evita usando `/tienda-online/...`; conviene revisar en otra tarea si otras API con escritura deberían exigirlo.
- **Credenciales de Cloudinary**: resuelto por P-142 (los `.properties` ya no tienen valores por defecto; se leen de `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY` y `CLOUDINARY_API_SECRET`). Si la clave antigua no se ha rotado todavía, sigue siendo recomendable hacerlo. La clave de IA de F5 **no** debe tener valor por defecto en ningún fichero.
- **Ancho de banda de Cloudinary**: la web pública muestra fotos a visitantes anónimos. Se mitiga con miniaturas transformadas (`f_auto`, `q_auto`, tamaños reducidos). Revisar el plan de Cloudinary cuando la web tenga tráfico.
- **Fotos de pedidos con datos del cliente** (F2): una foto puede mostrar la mano, el rostro o un grabado con nombre. Se mitiga con selección explícita (casillas sin marcar) y el aviso en pantalla.
- **Calidad de las traducciones fijas**: los textos de la web en alemán y francés los prepara el equipo (con ayuda de IA) y conviene que los revise alguien con buen nivel antes de anunciar la web.
- **Nombres de metales**: se muestran como los configura el taller (p. ej. "Oro amarillo 18k" en la web alemana). Posible ampliación de F5: traducir también los nombres de los metales.
- **Coste de la IA**: Claude Haiku con ~1.000 tokens por joya cuesta céntimos; el límite diario y la traducción solo cuando cambia el español evitan sorpresas.
- **Aislamiento en la parte pública** (F3, F4), **spam**, **XSS almacenado** y **RGPD**: igual que en la versión anterior; mitigados con consultas `...EmpresaId`, DTO sin ids, antispam, `textContent`/`th:text` y los tests indicados. El texto legal lo valida el asesor de Juanma.
- **Tamaño de F1**: es el PR más grande. Si supera unas 1.000 líneas de cambio, se puede partir en F1a (joyas, metales, medidas, listado, permisos) y F1b (fotos), sin cambiar los criterios.
- **PR #131**: ya fusionado; F2 y F4 ya no dependen de él.

## Bloqueos
- **F1, F2 y F3: no bloqueadas.** F1 usa las propuestas de las preguntas N1 y N2; si Juanma cambia algo, solo cambian `PrecioJoyaService` y su test (N1) o una fila de permisos (N2).
- **F4: no bloqueada** (el PR #131 ya está en master); depende de F3.
- **F5: Bloqueado — necesita a Juanma** para la clave `ANTHROPIC_API_KEY` en Heroku (solo para activarlo; el desarrollo no se bloquea).

## Preguntas nuevas para Juanma
- **N1. Precio con dos metales.** Propuesta: precio base + **el mayor** de los dos suplementos + un "suplemento por dos metales" que el taller pone en cada joya (por defecto 0). Ejemplo: base 400 €, oro blanco +150 €, oro amarillo +120 €, bicolor +60 € → 610 €. Alternativa: sumar los dos suplementos enteros (670 €).
- **N2. ¿Quién gestiona la Tienda online?** Propuesta: al principio solo el **Administrador**; el rol Tienda no la ve hasta que lo marques en la pantalla de permisos (P-134). El botón "Publicar en Tienda online" del pedido sigue la misma regla.
- **N3. Traducción automática y correcciones a mano.** Propuesta: al guardar, la IA solo rellena los idiomas vacíos o los que tradujo ella antes y el español ha cambiado; **nunca pisa lo que has corregido a mano**. El botón "Traducir con IA" sí lo traduce todo de nuevo, pidiendo confirmación.


## Respuestas de Juanma a N1–N3 (2026-12-10)
- **N1**: precio = base + el suplemento del metal más caro + un suplemento fijo por combinar dos metales, puesto por el taller en cada joya (0 por defecto). ✅
- **N2**: al principio solo el Administrador gestiona la Tienda online, y después quien tenga el permiso de P-134. El botón "Publicar en Tienda online" del pedido sigue la misma regla y crea una joya en Borrador con los datos del diseño y las fotos elegidas, sin datos del cliente. ✅
- **N3**: se escribe en español y la IA traduce a en/de/fr. Los textos fijos van en `messages_*.properties`; las traducciones de cada joya, en una tabla de la base de datos, editables y sin pisar lo corregido a mano. ✅

---

# Plan de hoy (F1)

Rama `claude/p118-tienda-f1` (desde `origin/master` a6bb9c2). Un PR. Script `V1013__tienda_online.sql` (aplicar a mano en producción antes de desplegar; indicarlo en el PR). Rutas Java relativas a `src/main/java/com/bolsadeideas/springboot/app/`; tests relativos a `src/test/java/com/bolsadeideas/springboot/app/`.

**Orden**: dev-bd primero (entidades y repositorios). Después, en paralelo, dev-backend, dev-backend-integraciones y dev-frontend-listados (el frontend puede empezar con las plantillas mientras se termina el backend; el contrato son las rutas y los DTO de esta spec).

| Quién | Ficheros nuevos | Ficheros modificados |
|---|---|---|
| **dev-bd** | `src/main/resources/db/migration/V1013__tienda_online.sql`; `models/entity/tiendaonline/TiendaJoya.java`, `TiendaJoyaMetal.java`, `TiendaJoyaMedida.java`, `TiendaJoyaFoto.java`, `CategoriaJoya.java`; `models/dao/tiendaonline/TiendaJoyaRepository.java`, `TiendaJoyaMetalRepository.java`, `TiendaJoyaFotoRepository.java` | `docs/proyecto/bd.md` (sección nueva al final) |
| **dev-backend** | `models/service/tiendaonline/TiendaOnlineAcceso.java`, `PrecioJoyaService.java`, `TiendaJoyaService.java`, `TiendaMetalLimpiezaService.java`, `TiendaJoyaNoEncontradaException.java`; `models/dto/tiendaonline/TiendaJoyaForm.java`, `MetalAdmitidoForm.java`, `FiltroTiendaJoya.java`; `controllers/TiendaOnlineController.java`; tests `models/service/tiendaonline/PrecioJoyaServiceTest.java`, `TiendaJoyaServiceJpaTest.java`, `TiendaMetalLimpiezaJpaTest.java`, `controllers/TiendaOnlineSeguridadTest.java` | `models/service/configuracion/MetalService.java` (`deleteById`); `docs/proyecto/backend.md` (sección nueva al final) |
| **dev-backend-integraciones** | `models/dto/tiendaonline/ImagenSubida.java`, `FotoJoyaDto.java`; `util/ImagenValidacion.java`; `models/service/tiendaonline/TiendaJoyaFotoService.java`; `controllers/TiendaOnlineFotoController.java`; tests `models/service/tiendaonline/TiendaJoyaFotoServiceTest.java`, `models/service/CloudinaryServiceTransformarTest.java` | `models/service/CloudinaryService.java` (solo añade `subirImagen` y `transformar`) |
| **dev-frontend-listados** | `src/main/resources/templates/tiendaonline/listado.html`, `form.html`, `eliminar.html`; `src/main/resources/static/js/tienda-online-form.js`, `tienda-online-fotos.js`; test `controllers/TiendaOnlineTemplatesTest.java` | `docs/proyecto/frontend.md` (sección nueva al final) |

**Prohibido tocar en este PR**: `SecurityConfig.java`, `util/AccessModeFilter.java`, `templates/admin/shared/left_side.html`, `templates/admin/admin_layout.html`, `pom.xml`, `application*.properties`, `config/TestConfig.java`, `TenantIsolationJpaTest.java`, `ArchivoSubidaService.java`, y los ficheros de las ramas `claude/p134-roles-f1` y `claude/p145-correo-1b` listados en "Restricciones de convivencia". El criterio 6 lo comprueba en la revisión.

**Pendiente para después (no hoy)**: PR pequeño del menú (bloque de "Menú (cambio diferido)") cuando #157 y `claude/p134-roles-f1` estén en master; ajuste de `TiendaOnlineAcceso` y fila `TIENDA_ONLINE` en el PR de P-134 fase 2.

**Si el PR pasa de unas 1.000 líneas**: partir en F1a (dev-bd + dev-backend + listado/formulario) y F1b (dev-backend-integraciones + gestor de fotos), sin cambiar los criterios.

**Bloqueos**: ninguno. Las decisiones P1–P6 son provisionales y no bloquean.
