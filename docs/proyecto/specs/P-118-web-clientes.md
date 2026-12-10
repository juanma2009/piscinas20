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
| **F1** | **Tienda online (gestión)**: tablas, CRUD de joyas, metales con suplemento, medidas, hasta 6 fotos en Cloudinary, listado, permisos. | M–L | `V1013__tienda_online.sql` | — (encaja con P-134, ver Permisos) |
| **F2** | **Publicar desde un pedido**: botón "Publicar en Tienda online" en el pedido, que crea una joya en borrador con sus datos y las fotos elegidas. | S | — (la columna `pedido_origen_id` ya va en V1013) | F1 |
| **F3** | **Web pública** que lee el catálogo: `static/tienda/index.html`, `/tienda/{slug}`, nombre y logo del taller, catálogo, ficha, personalización con metales y medidas, cesta, resumen y **contacto con el taller** (todavía sin envío). Textos fijos en 4 idiomas (i18n de Spring) y traducción **manual** de nombre/descripción por idioma. Activación y slug en el perfil de empresa. | M–L | `V1014__tienda_publica.sql` | F1 |
| **F4** | **Recepción de pedidos web**: endpoint público, cliente asociado o creado, un pedido por joya en Trabajos con "Pendiente" y etiqueta "Web", aviso en la campana, antispam y RGPD. | M | `V1015__pedidos_web.sql` | F3 y **PR #131 en master** (toca `Pedido` y `pedidover.html`) |
| **F5** | **Traducción con IA**: `TraduccionService` + implementación con la API de Claude, al guardar y con botón. | S–M | — | F3. Activación **bloqueada** (clave) |

Numeración de scripts: **V1010** queda reservado para P-133 fase 2 y **V1011/V1012** para P-134; esta spec usa **V1013 en adelante**. Si al abrir un PR ya existe ese número, se coge el siguiente libre y se actualiza `docs/proyecto/bd.md`.

La antigua "fase 1" (plantilla de demostración) se integra en F3: la web ya nace leyendo el catálogo real. Al abrir `index.html` con doble clic (`file://`) sigue funcionando en **modo demostración** con datos de ejemplo incrustados, útil para revisar el diseño.

## Situación actual (verificada en el código)

| Pieza | Dónde | Qué aporta / qué falta |
|---|---|---|
| Fotos de pedidos (subida) | `PedidoController.java:1265` (`POST /pedidos/subir-archivos/{npedido}`, multipart) → `models/service/ArchivoSubidaService.java:53` (valida MIME, línea 338) → `CloudinaryService.uploadImage(InputStream, Long npedido, String fileName)` | La subida es **en el servidor**: el navegador manda el fichero a la app y la app lo sube a Cloudinary en la carpeta fija `pedidos/{npedido}` (`CloudinaryService.java`, `uploadParams.put("folder", "pedidos/" + npedido)`). Devuelve `secure_url`. **No hay forma de elegir otra carpeta**: hay que añadir un método. |
| Fotos de pedidos (datos) | `models/entity/ArchivoAdjunto.java` (tabla `archivos_adjuntos`) | Guarda la **URL completa** en `urlCloudinary` (el nombre engaña: no es el `public_id`). No guarda el `public_id`. |
| Galería | `GET /pedidos/listarFotosPedidos` (`PedidoController.java:196`, `templates/pedido/pedidofotolistar.html`) y `GET /api/pedidos/fotos` (`controllers/PedidoFotoRestController.java`) | Muestra la primera foto de cada pedido con `cloudinaryService.obtenerImagen(url)`, que devuelve la URL tal cual (con caché en Redis) o `/img/default.jpg`. **No usa transformaciones** de tamaño: descarga la foto original. |
| Borrado en Cloudinary | `PedidoController.java:1071` → `CloudinaryService.deleteImage(publicId)` | Se le pasa `getUrlCloudinary()` (una URL), pero `destroy` espera el `public_id`: **en pedidos el borrado en Cloudinary probablemente no funciona** (fuera de alcance; la tienda guarda el `public_id` para no repetirlo). |
| Firma de subida directa | `PedidoController.java:1211` y `CloudinaryService.generateUploadSignature` (preset sin firma) | Existe, pero el formulario de pedido no la usa. **La tienda no la usa** (ver Riesgos). |
| CSP | `SecurityConfig.java:69-77` | `img-src https:` permite mostrar las fotos de Cloudinary. `connect-src 'self'` sirve para la web (solo llama a su dominio). La llamada a la IA la hace el servidor: no toca la CSP. |
| Metales por empresa | `models/entity/configuracion/Metal.java` (sin `@Filter`; `nombre` y `description` con `@JsonIgnore`), `MetalDao.findByEmpresaId` / `findByIdAndEmpresaId`, `MetalService.findAll()` (filtra por `TenantContext.requireTenant()`) | La tienda ofrece **los metales configurados de la empresa**. `Metal` no tiene filtro Hibernate: siempre hay que usar los métodos `...EmpresaId`. |
| Pedido | `models/entity/Pedido.java` | Datos que sirven para "Publicar desde pedido": `pieza` (tipo de pieza), `grupo` (metal, texto; `pedidoform.html:482-487`), `observacion`/`observaciones`, `archivosAdjuntos`. No tiene `origen`. |
| Botonera del pedido | `templates/pedido/pedidover.html:602-627` | Aquí va el botón de F2. El PR #131 toca este fichero. |
| Seguridad | `SecurityConfig.java:34-51` | Solo son públicos los estáticos listados, el login y el alta. `/tienda-online/**` (gestión) cae hoy en `anyRequest()`: hay que añadir una regla. |
| Permisos por sección | `docs/proyecto/specs/P-134-roles.md` (fase 2: enum `SeccionApp`, autoridades `SECCION_X_VER/EDITAR`, `ROLE_ADMIN` las recibe todas) | **Solo especificado, no implementado**. F1 debe encajar en cualquiera de los dos órdenes de fusión (ver Permisos). |
| Menú | `templates/admin/shared/left_side.html` (grupo Inventario con `fa-gem`, líneas 132-190; Configuración, 193-235) | Aquí va el grupo "Tienda online". |
| i18n | — | **No existe**: no hay `messages*.properties`, ni `LocaleResolver`, ni `#{...}` en plantillas (comprobado con grep). Spring Boot crea el `MessageSource` en cuanto exista el *bundle* configurado. |
| Cliente de la API de Claude | `pom.xml` (Spring Boot 2.5.6, Java 17, sin WebFlux) | **SDK oficial de Java de Anthropic** (`com.anthropic:anthropic-java`), decisión del 2026-12-10. Ojo: usa OkHttp 4 y Spring Boot 2.5 fija OkHttp 3; hay que fijar `okhttp3.version` (4.x) en el `pom.xml` y comprobar que nada más depende de OkHttp 3. |
| Filtro de empresa | `util/TenantFilter.java`, `util/HibernateFilterAspect.java:34-39` | En peticiones anónimas no hay `TenantContext` y el filtro Hibernate **no se activa**: la parte pública (F3, F4) usa siempre consultas `...EmpresaId` explícitas. |
| Datos de la empresa | `models/entity/Empresa.java` | `nombre`, `telefono`, `email`, `logo` (bytes), `activo`. Sin slug ni "web activa" (F3). |
| Avisos, numeración, presupuestos | `NotificacionService`, `NumeracionRegistroService`, P-117 | Se reutilizan en F4, como en la versión anterior de esta spec. |
| PR #131 (P-126) | Abierto, sin fusionar (comprobado 2026-12-09) | Toca `Pedido`, `pedidover.html`, `SecurityConfig`. F2 añade un botón en `pedidover.html` (conflicto pequeño); **F4 no se abre hasta que #131 esté en master**. |

---

# F1 — Sección "Tienda online" (gestión)

## Alcance F1
**Entra:**
- Tablas, entidades y script `V1013__tienda_online.sql`.
- Listado de joyas y formulario (alta, edición, eliminación) en `/tienda-online/joyas`.
- Metales admitidos por joya con suplemento, casilla "Admite dos metales", medidas a elegir.
- Hasta 6 fotos por joya en Cloudinary, con una principal y orden.
- Estado **Borrador / Publicada** (la marca existe ya, aunque hasta F3 no se vea en ninguna web).
- Cálculo del precio orientativo en un servicio (lo usarán F3 y F4).
- Entrada de menú y regla de seguridad (ver Permisos).

**No entra en F1:** la web pública, el slug, los textos por idioma (F3), la IA (F5), el botón del pedido (F2), acabados configurables (los acabados de la web son una lista fija en F3), stock o inventario (la tienda **no** toca `productos`).

## Modelo de datos (`V1013__tienda_online.sql`, PostgreSQL, idempotente, se aplica a mano antes de desplegar)

**`tienda_joyas`**
| Columna | Tipo | Notas |
|---|---|---|
| `id` | `bigserial` PK | |
| `empresa_id` | `bigint NOT NULL` FK `empresas(id)` | `@Filter tenantFilter` en la entidad |
| `referencia` | `varchar(30) NOT NULL` | `UNIQUE (empresa_id, referencia)`. Si se deja vacía, se genera por categoría: `AN-001`, `CO-001`, `PU-001`, `PE-001`, `OT-001` (siguiente número libre de la empresa) |
| `nombre` | `varchar(120) NOT NULL` | En español (idioma base) |
| `descripcion` | `varchar(2000)` | Texto plano, en español |
| `categoria` | `varchar(20) NOT NULL` | Enum `CategoriaJoya`: `ANILLO`, `COLLAR`, `PULSERA`, `PENDIENTES`, `OTRO` |
| `precio_base` | `numeric(12,2) NOT NULL` | `CHECK (precio_base >= 0)` |
| `admite_dos_metales` | `boolean NOT NULL DEFAULT false` | |
| `suplemento_dos_metales` | `numeric(12,2) NOT NULL DEFAULT 0` | Mano de obra del bicolor; ver pregunta N1 |
| `medida_etiqueta` | `varchar(30)` | p. ej. "Talla", "Longitud". Nulo = la joya no pide medida |
| `medida_obligatoria` | `boolean NOT NULL DEFAULT false` | |
| `publicada` | `boolean NOT NULL DEFAULT false` | |
| `orden` | `int NOT NULL DEFAULT 0` | Orden en la web |
| `pedido_origen_id` | `bigint NULL` FK `pedido(npedido)` `ON DELETE SET NULL` | Lo rellena F2; se crea ya para no necesitar otro script |
| `created_at`, `updated_at` | `timestamp` | `@PrePersist`/`@PreUpdate` |

Índice: `(empresa_id, publicada, orden)`.

**`tienda_joya_metales`**: `id`, `joya_id` FK `tienda_joyas` `ON DELETE CASCADE`, `metal_id` FK `metal(id)` `ON DELETE CASCADE`, `suplemento numeric(12,2) NOT NULL DEFAULT 0 CHECK (>= 0)`, `UNIQUE (joya_id, metal_id)`. (Comprobar el nombre real de la tabla de `Metal`, que no tiene `@Table`; con la estrategia de nombres de Spring es `metal`.)

**`tienda_joya_medidas`**: `id`, `joya_id` FK `ON DELETE CASCADE`, `valor varchar(20) NOT NULL`, `orden int NOT NULL`, `UNIQUE (joya_id, valor)`.

**`tienda_joya_fotos`**: `id`, `joya_id` FK `ON DELETE CASCADE`, `empresa_id bigint NOT NULL`, `url varchar(500) NOT NULL` (`secure_url`), `public_id varchar(255) NOT NULL`, `principal boolean NOT NULL DEFAULT false`, `orden int NOT NULL`, `created_at`. Índice único parcial `(joya_id) WHERE principal` (como mucho una principal). El máximo de 6 lo controla el servicio.

`ddl-auto=update` crea las tablas en H2 y entornos nuevos, pero no los `ON DELETE`, los `CHECK` ni el índice parcial: el servicio no puede depender de ellos (ver punto 7 del reparto backend).

## Precio orientativo
`PrecioJoyaService.calcular(joya, metalPrincipalId, segundoMetalId)`:
- Un metal: `precio_base + suplemento(metal principal)`.
- Dos metales (solo si `admite_dos_metales` y son distintos): `precio_base + max(suplemento principal, suplemento segundo) + suplemento_dos_metales` (**propuesta**, pendiente de la pregunta N1; si Juanma elige otra fórmula solo cambia este método y su test).
- "Desde X €" (listado y web) = `precio_base + menor suplemento` de los metales admitidos.
- Siempre `BigDecimal`, redondeo `HALF_UP` a 2 decimales.

## Fotos (cómo encaja con la galería)
Mismo patrón que las fotos de pedido, para no abrir caminos nuevos:
- Subida **en el servidor** (multipart a la app y de ahí a Cloudinary), como `ArchivoSubidaService`, sin preset sin firma en el navegador y sin cambiar la CSP.
- Carpeta **`tienda/{empresaId}/{joyaId}`** (no `pedidos/`), `public_id` aleatorio (UUID) para no exponer nombres de fichero.
- Se guarda **la URL y el `public_id`**, para poder borrar de verdad (en pedidos solo se guarda la URL; ver Situación actual).
- Formatos JPEG, PNG y WebP (reutilizar la validación MIME de `ArchivoSubidaService.validarTipoMime` extrayéndola a un método estático o utilidad); máximo 10 MB por foto (más restrictivo que los 50 MB globales).
- Miniaturas: en el listado y en la web se usa la URL con transformación (`/upload/c_fill,w_400,h_400,f_auto,q_auto/...`), generada por un ayudante; la ficha usa `w_1200,c_limit,f_auto,q_auto`. Así se ahorra ancho de banda de Cloudinary.

## Permisos (encaje con P-134)
- Rutas de gestión: `/tienda-online/**` (pantallas) y `/api/tienda-online/**` (AJAX de fotos y orden). Prefijo distinto de la web pública `/tienda/**` (`antMatchers("/tienda/**")` no casa con `/tienda-online`). Un test lo comprueba.
- **Nueva sección en `SeccionApp`** (P-134 fase 2), entre `INVENTARIO` y `CONFIGURACION`:

| Código | Nombre visible | Rutas ("Ver") | Rutas que exigen "Crear / modificar" (además de todo POST/PUT/PATCH/DELETE) | POST de solo lectura | URL de entrada |
|---|---|---|---|---|---|
| `TIENDA_ONLINE` | Tienda online | `/tienda-online/**`, `/api/tienda-online/**` | GET `/tienda-online/joyas/nueva`, `/tienda-online/joyas/*/editar`, `/tienda-online/joyas/*/eliminar`, `/tienda-online/joyas/desde-pedido/**` (F2) | — | `/tienda-online/joyas` |

- Permisos iniciales: **Administrador** la tiene siempre (P-134 da todas las autoridades a `ROLE_ADMIN`). Tienda, Taller y Usuario (antiguo): **sin acceso** (denegar por defecto; no hace falta fila en `permisos_rol`). El superadministrador puede marcarla después. Ver pregunta N2.
- **Orden de fusión** (P-134 fase 2 todavía no está implementada):
  - Si **F1 entra antes** que P-134 fase 2: regla `antMatchers("/tienda-online/**", "/api/tienda-online/**").hasRole("ADMIN")` en `SecurityConfig` (antes de la regla genérica `/api/**` de la línea 45) y el menú con `sec:authorize="hasRole('ADMIN') and !hasRole('SUPER_ADMIN')"`. **El PR de P-134 fase 2 debe sustituirla** por la sección `TIENDA_ONLINE` de la tabla anterior (avisarlo en ambos PR y en el backlog).
  - Si **P-134 fase 2 entra antes**: F1 añade directamente el valor `TIENDA_ONLINE` al enum, el menú con `hasAuthority('SECCION_TIENDA_ONLINE_VER')` / `..._EDITAR` y los botones Nuevo/Editar/Eliminar del listado con `SECCION_TIENDA_ONLINE_EDITAR`. El test de cobertura de rutas de P-134 debe pasar.
  - En ambos casos, F2 exige además "Ver" en Trabajos para ver el botón en el pedido.

## Criterios de aceptación (F1)

**Datos**
1. Tras aplicar `V1013` en una base con datos, existen las cuatro tablas con sus FK, `UNIQUE`, `CHECK` y el índice parcial de foto principal; ejecutar el script dos veces no da error ni duplica nada. No cambia ninguna tabla existente.
2. `docs/proyecto/bd.md` documenta las tablas, `V1013` y el siguiente libre.

**Acceso y menú**
3. Sin sesión, `GET /tienda-online/joyas` redirige a `/login`. Con un usuario sin permiso (hoy: no administrador; con P-134: sin `SECCION_TIENDA_ONLINE_VER`) da **403**, y el menú no muestra "Tienda online".
4. Un administrador ve en el menú el grupo **"Tienda online"** (icono `fa-store`) con "Listado de joyas" y "Nueva joya".
5. `GET /tienda/` (ruta pública futura) no queda afectado por las reglas de `/tienda-online/**` y viceversa (test).

**Listado** (`GET /tienda-online/joyas`, `templates/tiendaonline/listado.html`)
6. Tabla con: miniatura de la foto principal (o un marcador "Sin foto"), referencia, nombre, categoría, precio "desde" en formato español (`1.250,00 €`), número de fotos (`3/6`), metales (`Oro amarillo, Plata +1`), estado (**Publicada** / **Borrador**) y acciones Ver/Editar/Eliminar. En móvil (360 px) se ve sin scroll horizontal (columnas secundarias ocultas o tarjetas).
7. Filtros por categoría, estado y texto (referencia o nombre), y orden por `orden` y después por nombre. Solo aparecen joyas **de la empresa del usuario**.
8. Si la empresa no tiene metales configurados, el listado y el formulario muestran el aviso "Configura antes tus metales" con enlace a Configuración.

**Formulario** (`GET /tienda-online/joyas/nueva`, `GET /tienda-online/joyas/{id}/editar`, `POST /tienda-online/joyas`)
9. Campos y validaciones (mensajes junto a cada campo; al fallar se conservan los datos escritos):
   - Referencia: opcional al crear (se genera según la categoría), máximo 30, letras, números y `-`; única en la empresa ("Ya existe una joya con esa referencia").
   - Nombre: obligatorio, máximo 120.
   - Categoría: obligatoria, de la lista cerrada.
   - Descripción: opcional, máximo 2000, con contador; texto plano (sin editor HTML).
   - Precio base: obligatorio, `>= 0` y `<= 999.999,99`, admite coma decimal.
   - Metales: lista de **los metales configurados de la empresa**, cada uno con casilla "Admite" y campo **suplemento** (€, `>= 0`, por defecto 0).
   - **"Admite dos metales"**: solo se puede marcar si hay al menos 2 metales admitidos; al marcarla aparece "Suplemento por dos metales" (€, `>= 0`). Si se desmarcan metales hasta quedar uno, la casilla se desmarca y el servidor lo rechaza igualmente.
   - **Medidas a elegir**: etiqueta, casilla "Obligatoria" y lista de valores (máximo 40, cada uno de hasta 20 caracteres, sin repetir) que se añaden, quitan y ordenan. Al elegir categoría en una joya nueva, se proponen valores por defecto que se pueden cambiar: anillo "Talla" 6–30 (obligatoria); pulsera "Longitud" 15–21 cm (obligatoria); collar "Longitud" 40/45/50 cm (opcional); pendientes y otro, sin medida.
   - Orden (número, por defecto 0) y estado Publicada/Borrador.
10. **Para guardar como "Publicada"** hacen falta nombre, precio base, al menos un metal admitido y al menos una foto. Si falta algo, se guarda como **Borrador** y se muestra "Guardada como borrador: falta …" con la lista.
11. El servidor rechaza (400/errores de formulario) metales de **otra empresa** o inexistentes, `admite_dos_metales` con menos de 2 metales y suplementos negativos, aunque el navegador se manipule.
12. Debajo del formulario se ve el **precio orientativo de ejemplo** con el primer metal ("Con Oro amarillo: 1.250,00 €") y, si admite dos metales, el ejemplo bicolor, calculados por `PrecioJoyaService` (no en JavaScript).

**Fotos** (en la ficha de edición; la joya debe estar guardada antes)
13. Se suben una o varias fotos (JPEG, PNG, WebP; máximo 10 MB cada una) hasta un total de **6**; la séptima se rechaza con "Máximo 6 fotos por joya" y no se sube nada a Cloudinary. Otros formatos se rechazan con un mensaje claro.
14. Cada foto se sube a la carpeta `tienda/{empresaId}/{joyaId}` y se guardan su URL y su `public_id`.
15. La primera foto queda como **principal**; se puede cambiar la principal (siempre hay exactamente una si hay fotos) y el orden (flechas o arrastrar, accesible con teclado). Al borrar la principal, pasa a serlo la primera que quede.
16. Al borrar una foto se llama a `CloudinaryService.deleteImage(publicId)` con el **`public_id`** (no la URL). Si Cloudinary falla, la foto se quita igualmente de la joya y se registra un `WARN`.
17. Si una joya publicada se queda sin fotos, pasa a Borrador con aviso.

**Eliminar**
18. `GET /tienda-online/joyas/{id}/eliminar` pide confirmación (modal) y el `POST` borra la joya, sus metales, medidas y fotos (y las fotos en Cloudinary, con el mismo criterio del criterio 16).

**Aislamiento y seguridad**
19. Ver, editar, borrar o subir fotos a una joya **de otra empresa** da **404** (no 403, para no revelar que existe), en pantallas y en `/api/tienda-online/**`.
20. Borrar un metal en Configuración que esté admitido en joyas no da error: se quita de esas joyas (y las que se queden sin metales pasan a Borrador).
21. Nombre, descripción y valores de medida se muestran escapados (`th:text`; en JavaScript con `textContent`). Prueba con `<script>alert(1)</script>`.
22. Los POST llevan CSRF (formulario Thymeleaf y cabecera en AJAX, como `pedidoform.html`).

**Calidad**
23. El aspecto sigue el de las pantallas de gestión (`layout:decorate="~{admin/admin_layout}"`), con zonas táctiles de 45×45 px en móvil.
24. `docs/proyecto/backend.md` y `docs/proyecto/frontend.md` documentan la sección. Tests de "Pruebas F1" y CI en verde.

## Reparto F1

**dev-bd**
1. `src/main/resources/db/migration/V1013__tienda_online.sql` según el modelo de datos (`CREATE TABLE IF NOT EXISTS`, `CREATE UNIQUE INDEX IF NOT EXISTS ... WHERE principal`, FK con `ON DELETE`), con consulta de comprobación final. Confirmar el nombre real de la tabla de `Metal` y de la PK de `pedido` (`npedido`).
2. Entidades nuevas en `models/entity/tiendaonline/`: `TiendaJoya` (`@Filter(name = "tenantFilter", condition = "empresa_id = :tenantId")`, `@PrePersist` que asigna la empresa desde `TenantContext` como `Presupuesto.java:133-141`), `TiendaJoyaMetal`, `TiendaJoyaMedida`, `TiendaJoyaFoto`, y enum `CategoriaJoya`. Relaciones `@OneToMany(mappedBy, cascade = ALL, orphanRemoval = true)` desde `TiendaJoya`, `LAZY`. `BigDecimal` para importes. Sin exponer entidades en JSON (DTO).
3. Repositorios en `models/dao/tiendaonline/`: `TiendaJoyaRepository` (`findByIdAndEmpresaId`, `existsByEmpresaIdAndReferenciaIgnoreCase`, búsqueda paginada por empresa con filtros, siguiente número por prefijo), `TiendaJoyaFotoRepository` (`countByJoyaId`), `TiendaJoyaMetalRepository` (`deleteByMetalId`, `findJoyaIdsByMetalId`).
4. Actualizar `docs/proyecto/bd.md` (tablas, V1013 y siguiente libre: V1014 reservado para F3, V1015 para F4).

**dev-backend**
1. `models/service/CloudinaryService.java`: método nuevo `ImagenSubida subirImagen(InputStream in, String carpeta, String publicId)` (devuelve `secure_url` y `public_id`), reutilizando `uploadImageFromStream` sin cambiar el comportamiento de `uploadImage(..., Long npedido, ...)`. Ayudante `String transformar(String url, String transformacion)` que inserta la transformación tras `/upload/`.
2. `models/service/tiendaonline/TiendaJoyaService.java` (+ interfaz si es el patrón del paquete): listar, obtener (`findByIdAndEmpresaId` con `TenantContext.requireTenant()`; 404 si no), guardar (validaciones de los criterios 9–11, generación de referencia, paso a Borrador del criterio 10), eliminar.
3. `models/service/tiendaonline/TiendaJoyaFotoService.java`: subir (máximo 6, MIME, 10 MB, carpeta), marcar principal, reordenar, borrar (criterios 13–17).
4. `models/service/tiendaonline/PrecioJoyaService.java`: `calcular(...)` y `precioDesde(joya)`.
5. `controllers/TiendaOnlineController.java` (`/tienda-online/joyas`, pantallas, DTO `models/dto/tiendaonline/TiendaJoyaForm.java` con Bean Validation; no enlazar la entidad) y `controllers/TiendaOnlineFotoRestController.java` (`/api/tienda-online/joyas/{id}/fotos`: `POST` multipart, `DELETE /{fotoId}`, `PUT /{fotoId}/principal`, `PUT /orden`).
6. `SecurityConfig.java`: regla de la sección Permisos según el orden de fusión con P-134.
7. `models/service/configuracion/MetalService.deleteById`: antes de borrar el metal, quitarlo de las joyas (`TiendaJoyaMetalRepository`) y pasar a Borrador las que se queden sin metales (criterio 20). No depender del `ON DELETE CASCADE` (en H2 no existe).
8. Actualizar `docs/proyecto/backend.md`.

**dev-frontend**
1. `templates/tiendaonline/listado.html` (criterios 6–8) y `templates/tiendaonline/form.html` (criterios 9–12 y 23), con `layout:decorate="~{admin/admin_layout}"`.
2. Gestor de fotos en el formulario (criterios 13–17): JS en `static/js/tienda-online-fotos.js`, cabecera CSRF como `pedidoform.html`, miniaturas con la URL transformada, `textContent` para todo texto.
3. Menú en `templates/admin/shared/left_side.html`: grupo "Tienda online" (`fa-store`) con la condición que corresponda según el orden de fusión con P-134.
4. Formato de importes en español y validación en el navegador equivalente a la del servidor (sin sustituirla).
5. Actualizar `docs/proyecto/frontend.md`.

## Pruebas F1 (JUnit 5, H2 en memoria, perfil de test)
- **`models/service/tiendaonline/PrecioJoyaServiceTest`** (unitario): un metal; dos metales con la fórmula propuesta; segundo metal igual al principal o joya sin "admite dos metales" → excepción; `precioDesde` con el menor suplemento; redondeo a 2 decimales.
- **`models/service/tiendaonline/TiendaJoyaServiceJpaTest`** (`@DataJpaTest`, patrón de `TenantIsolationJpaTest`, `@MockBean CloudinaryService`): crea joya en la empresa A; `obtener` desde la empresa B → no encontrada; referencia duplicada en A rechazada y la misma en B permitida; generación `AN-001`, `AN-002`; metal de B rechazado en una joya de A; "Publicada" sin foto → Borrador; borrar un metal la quita de la joya y la pasa a Borrador; borrar la joya borra metales, medidas y fotos.
- **`models/service/tiendaonline/TiendaJoyaFotoServiceTest`** (Mockito): séptima foto rechazada sin llamar a Cloudinary; carpeta `tienda/{empresaId}/{joyaId}`; una sola principal; borrar la principal promueve la siguiente; `deleteImage` recibe el `public_id`; fallo de Cloudinary al borrar no impide quitar la foto.
- **`controllers/TiendaOnlineControllerTest`** (MockMvc con la cadena de seguridad real): anónimo → `/login`; usuario sin permiso → 403; administrador → 200; joya de otra empresa → 404; POST sin CSRF → 403; formulario inválido muestra errores por campo; nombre con `<script>` sale escapado.
- **`SecurityConfig`**: `/tienda-online/joyas` no es público y `/tienda/` no exige el permiso de la sección (cuando exista la regla de F3).
- Si P-134 fase 2 ya está: `SeccionCoberturaTest` incluye las rutas nuevas sin fallar.

Iterar: `mvn test -Dtest=PrecioJoyaServiceTest,TiendaJoyaServiceJpaTest,TiendaJoyaFotoServiceTest,TiendaOnlineControllerTest`. Completo: `mvn -B -ntp test`.

---

# F2 — Publicar en Tienda online desde un pedido

**Objetivo:** reutilizar el diseño y las fotos de un trabajo ya hecho para crear una joya de la tienda.

**Alcance y comportamiento**
- Botón **"Publicar en Tienda online"** (`fa-store`) en la botonera de `templates/pedido/pedidover.html` (líneas 602-627), visible solo con "Ver" en Trabajos y "Crear / modificar" en Tienda online (hoy: administrador).
- `GET /tienda-online/joyas/desde-pedido/{npedido}` abre el formulario de F1 **prellenado**: nombre = `pieza` del pedido; categoría deducida de `pieza` si coincide (anillo, collar, pulsera, pendientes) y si no `OTRO`; descripción = `observacion` (recortada a 2000); metal admitido = el metal configurado cuyo nombre coincide con `grupo`; precio base vacío; estado **Borrador**. Debajo, las fotos del pedido (`archivosAdjuntos` con `urlCloudinary`) con casillas **sin marcar** para elegir cuáles copiar (máximo 6).
- Al guardar (`POST`), las fotos elegidas se **copian** en Cloudinary a `tienda/{empresaId}/{joyaId}` (subida desde la URL remota), no se enlazan: así borrar una foto del pedido no rompe la tienda. Se guarda `pedido_origen_id`.
- La joya nunca hereda datos del cliente (nombre, teléfono, comentarios internos). Aviso fijo en la pantalla: "Comprueba que las fotos no muestran datos ni rostros del cliente".
- Pedido de otra empresa o inexistente → 404.

**Reparto F2**
- dev-backend: `TiendaJoyaService.prellenarDesdePedido(npedido)` y `crearDesdePedido(form, fotosElegidas)`; `CloudinaryService.copiarDesdeUrl(url, carpeta, publicId)` (subida por URL remota); validar que cada URL elegida pertenece a un adjunto **de ese pedido** (no se acepta una URL cualquiera del navegador; se envían ids de `ArchivoAdjunto`); controlador en `TiendaOnlineController`.
- dev-frontend: botón en `pedidover.html` (conflicto pequeño con #131: avisarlo en el PR) y bloque de selección de fotos en `templates/tiendaonline/form.html`.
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
- **No se abre hasta que el PR #131 esté en master.**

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

**Reparto F5**: dev-backend (interfaz, dos implementaciones, configuración, evento al guardar, endpoint `POST /api/tienda-online/joyas/{id}/traducir` que devuelve las propuestas sin guardar, documentación en `backend.md` y `arquitectura.md` con la variable `ANTHROPIC_API_KEY`); dev-frontend (botón, confirmación, estado "Traducido por IA" / "Corregido a mano" / "Puede estar desactualizada" en cada pestaña). Sin script SQL.

**Pruebas F5**: `ClaudeTraduccionServiceTest` con el cliente del SDK envuelto en una interfaz propia y simulado con Mockito: la petición lleva el modelo `claude-haiku-5-5`, el esquema de salida y los textos esperados, y la clave no sale en el log; `stop_reason` `refusal` o `max_tokens` → `TraduccionException`; respuesta válida → 3 idiomas; JSON roto, idioma ausente o texto demasiado largo → `TraduccionException`; HTML eliminado. `TraduccionDesactivadaTest`: sin clave se carga la implementación desactivada y el formulario no muestra el botón. `TraduccionAlGuardarTest`: no pisa textos `MANUAL`; retraduce `IA` con `hash_es` distinto; un fallo de la IA no deshace el guardado; límite diario.

---

## Riesgos y dudas
- **Permisos y orden de fusión con P-134**: si F1 entra antes, su regla `hasRole('ADMIN')` tiene que convertirse en la sección `TIENDA_ONLINE` en el PR de P-134 fase 2; si se olvida, el test de cobertura de rutas de P-134 lo detecta. Conviene anotarlo en el backlog en ambas tareas. P-134 menciona que "V1010 sigue reservado por P-133/P-118": con esta spec, P-118 ya no usa V1010.
- **Credenciales de Cloudinary en el repositorio**: `application.properties` y `application-dev.properties` tienen **valores por defecto reales** para `CLOUDINARY_API_KEY` y `CLOUDINARY_API_SECRET`. No lo arregla esta spec, pero la tienda multiplica el uso de Cloudinary: **recomiendo una tarea aparte para quitar esos valores y rotar la clave**. La clave de IA de F5 **no** debe tener valor por defecto en ningún fichero.
- **Ancho de banda de Cloudinary**: la web pública muestra fotos a visitantes anónimos. Se mitiga con miniaturas transformadas (`f_auto`, `q_auto`, tamaños reducidos). Revisar el plan de Cloudinary cuando la web tenga tráfico.
- **Fotos de pedidos con datos del cliente** (F2): una foto puede mostrar la mano, el rostro o un grabado con nombre. Se mitiga con selección explícita (casillas sin marcar) y el aviso en pantalla.
- **Calidad de las traducciones fijas**: los textos de la web en alemán y francés los prepara el equipo (con ayuda de IA) y conviene que los revise alguien con buen nivel antes de anunciar la web.
- **Nombres de metales**: se muestran como los configura el taller (p. ej. "Oro amarillo 18k" en la web alemana). Posible ampliación de F5: traducir también los nombres de los metales.
- **Coste de la IA**: Claude Haiku con ~1.000 tokens por joya cuesta céntimos; el límite diario y la traducción solo cuando cambia el español evitan sorpresas.
- **Aislamiento en la parte pública** (F3, F4), **spam**, **XSS almacenado** y **RGPD**: igual que en la versión anterior; mitigados con consultas `...EmpresaId`, DTO sin ids, antispam, `textContent`/`th:text` y los tests indicados. El texto legal lo valida el asesor de Juanma.
- **Tamaño de F1**: es el PR más grande. Si supera unas 1.000 líneas de cambio, se puede partir en F1a (joyas, metales, medidas, listado, permisos) y F1b (fotos), sin cambiar los criterios.
- **Dependencia del PR #131**: F2 tiene un conflicto pequeño en `pedidover.html`; F4 no se abre hasta que #131 esté en master.

## Bloqueos
- **F1, F2 y F3: no bloqueadas.** F1 usa las propuestas de las preguntas N1 y N2; si Juanma cambia algo, solo cambian `PrecioJoyaService` y su test (N1) o una fila de permisos (N2).
- **F4: bloqueada** hasta que el PR #131 esté en master.
- **F5: Bloqueado — necesita a Juanma** para la clave `ANTHROPIC_API_KEY` en Heroku (solo para activarlo; el desarrollo no se bloquea).

## Preguntas nuevas para Juanma
- **N1. Precio con dos metales.** Propuesta: precio base + **el mayor** de los dos suplementos + un "suplemento por dos metales" que el taller pone en cada joya (por defecto 0). Ejemplo: base 400 €, oro blanco +150 €, oro amarillo +120 €, bicolor +60 € → 610 €. Alternativa: sumar los dos suplementos enteros (670 €).
- **N2. ¿Quién gestiona la Tienda online?** Propuesta: al principio solo el **Administrador**; el rol Tienda no la ve hasta que lo marques en la pantalla de permisos (P-134). El botón "Publicar en Tienda online" del pedido sigue la misma regla.
- **N3. Traducción automática y correcciones a mano.** Propuesta: al guardar, la IA solo rellena los idiomas vacíos o los que tradujo ella antes y el español ha cambiado; **nunca pisa lo que has corregido a mano**. El botón "Traducir con IA" sí lo traduce todo de nuevo, pidiendo confirmación.


## Respuestas de Juanma a N1–N3 (2026-12-10)
- **N1**: precio = base + el suplemento del metal más caro + un suplemento fijo por combinar dos metales, puesto por el taller en cada joya (0 por defecto). ✅
- **N2**: al principio solo el Administrador gestiona la Tienda online, y después quien tenga el permiso de P-134. El botón "Publicar en Tienda online" del pedido sigue la misma regla y crea una joya en Borrador con los datos del diseño y las fotos elegidas, sin datos del cliente. ✅
- **N3**: se escribe en español y la IA traduce a en/de/fr. Los textos fijos van en `messages_*.properties`; las traducciones de cada joya, en una tabla de la base de datos, editables y sin pisar lo corregido a mano. ✅
