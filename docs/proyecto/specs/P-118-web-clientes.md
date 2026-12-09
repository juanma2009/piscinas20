# P-118 — Web para clientes: catálogo y pedidos personalizados sincronizados con la aplicación (issue #118)

## Objetivo
Que los clientes de un taller puedan ver sus joyas en una web elegante, personalizarlas (material, talla, acabado y grabado) y enviar la solicitud. La solicitud llega a la aplicación del taller, a **Pedidos**, como **pedido web**, con los datos del cliente y la personalización.

Se entrega por fases pequeñas, **una fase por PR**:

| Fase | Contenido | Tamaño | Depende de |
|---|---|---|---|
| **1** | Plantilla `index.html` única, con productos de ejemplo y confirmación simulada, publicada en `/tienda/`. | S | — |
| **2a** | Recepción en la aplicación: endpoint público protegido, pedido marcado como web, cliente asociado o creado y aviso al taller. La web todavía no lo usa. | M | Respuestas de Juanma (P2, P4–P7, P9) y PR #131 fusionado (toca `Pedido`) |
| **2b** | Conectar la web: confirmación real, web por empresa (`/tienda/{slug}`) con su nombre y logo, y casilla de privacidad. | S–M | 2a |
| **3** (opcional, lo pide el issue "a valorar") | Catálogo real: sección "Catálogo web" en la app (joyas, fotos y precios); la web lo carga en lugar de los ejemplos. | M | 2b; P12 |
| Fuera de #118 | Área de cliente con login, seguimiento de pedidos y aceptación de presupuestos. | — | P-117 fase 3 y P-122 |

Las fases 2a y 2b son la "Fase 2" del issue, partida en dos PR para que cada uno se pueda revisar.

## Situación actual (verificada en el código)

| Pieza | Dónde | Qué aporta / qué falta |
|---|---|---|
| Página de presentación | `index.html` (raíz del repo, Tailwind por CDN) | **No se toca.** La web de clientes va aparte. |
| Recursos estáticos | `src/main/resources/static/` | Spring Boot sirve aquí todo lo estático. `static/tienda/index.html` se sirve en `/tienda/index.html`. Hoy no existe nada en `/tienda` ni en `/p/` (comprobado con grep). |
| Seguridad | `SecurityConfig.java:34-51` | Solo son públicos los estáticos listados, el login, el alta y `/api/auth/**`. El resto exige sesión (`anyRequest().access(...)`), así que `/tienda/**` redirigiría al login. CSRF solo se ignora en `/api/**` (línea 31). |
| CSP | `SecurityConfig.java:69-78` | Es global y permite `'unsafe-inline'` en script y style (así funciona un `index.html` único), imágenes `data:` y `https:`. `font-src` solo permite `'self'` y cdnjs: **las Google Fonts se bloquearían**. `connect-src 'self'`: la web solo puede llamar a su propio dominio. |
| Filtro de empresa | `util/TenantFilter.java` | Solo actúa si hay usuario autenticado. Para un visitante anónimo **no fija `TenantContext`**. |
| Filtro Hibernate | `util/HibernateFilterAspect.java:34-39` | Si `TenantContext` es nulo, **no activa `tenantFilter`** y las consultas ven datos de todas las empresas. **Riesgo clave para la parte pública** (ver Arquitectura). |
| Modo de acceso | `util/AccessModeFilter.java` | En la instancia `superadmin` todo lo que no sea de superadmin da 404 (correcto: la tienda solo va en la instancia `company`). |
| Pedidos | `models/entity/Pedido.java` (tabla `PEDIDO`, `@Filter tenantFilter`), `PedidoServiceImpl`, `PedidoController`, `RestPedidoController` (`/api/pedido/`), `static/js/pedidolistar.js`, `templates/pedido/pedidolistar.html`, `pedidover.html` | `Pedido` tiene `cliente`, `empresa`, `estado`, `tipoPedido` (servicio configurable), `pieza`, `observacion`, `observaciones`, `numeroEmpresa`. **No tiene campo de origen** ni campos de personalización. |
| Numeración por empresa | `models/service/NumeracionRegistroService.java:30,36` | Asigna `numeroEmpresa` a clientes y pedidos. Se reutiliza. |
| Clientes | `models/entity/Cliente.java`, `models/dao/IClienteDao.java` | Tiene `nombre`, `apellido`, `email`, `telefono` y `empresa`. **No hay búsqueda por email ni por teléfono** dentro de la empresa: hay que añadirla. |
| Catálogo | `models/entity/Producto.java` (tabla `productos`), pantallas `templates/productos/listarMaterial.html` y `materialForm.html` | Es el **inventario de materiales**: precio de compra, stock, proveedor, `tipoMaterial`, `pureza`. No tiene categoría (anillo, collar...), ni fotos múltiples, ni marca de "publicado". **No sirve como catálogo público** y publicarlo expondría el precio de compra. La fase 3 propone una entidad nueva. |
| Fotos | `CloudinaryService`, `ArchivoAdjunto` (`urlCloudinary`), `PedidoFotoRestController` | La subida a Cloudinary se reutiliza en la fase 3 para las fotos del catálogo. |
| Configuración por empresa | `models/entity/configuracion/Servicio.java`, `Metal.java`, `Grupo.java` | Listas por empresa (servicios = `tipoPedido`, metales). Fase 3: la web puede ofrecer los metales configurados. |
| Avisos | `models/service/NotificacionService.java`, `Notificacion` (por empresa desde V1006) | Se reutiliza para avisar al taller de un pedido web nuevo. |
| Datos de la empresa | `models/entity/Empresa.java` | `nombre`, `telefono`, `email`, `direccion`, `logo` (bytes) y `activo`, y vigencia (`EmpresaRepository.permiteAcceso`). **No tiene identificador público** (slug) ni marca de "web activa". |
| Presupuestos | `Presupuesto`, `PresupuestoController` (P-117 fase 1, en master) | P-117 fase 3 prevé `/p/presupuesto/{token}` con `permitAll`, exención en `TenantFilter` y límite por IP. **Esta spec usa el mismo prefijo `/p/` y el mismo mecanismo antiabuso**, para que P-117 fase 3, P-118 y P-122 compartan la base. |
| Caché | Caffeine (`spring.cache.type=caffeine`) | Sirve para un limitador de envíos en memoria sin dependencias nuevas. |
| Migraciones | `src/main/resources/db/migration/`, `docs/proyecto/bd.md:63` | Siguiente libre: `V1010__` (V1008 reservada por el PR #131). Se aplican a mano en producción. |
| PR #131 (P-126, abierto) | Toca `SecurityConfig`, `PedidoController`, `Pedido`, `pedidoform.html`, `pedidover.html` y `configuracion.html` | La fase 1 solo añade una línea a `SecurityConfig` (conflicto trivial). **La fase 2a toca `Pedido` y `pedidover.html`: no se abre hasta que #131 esté en master.** |

## Arquitectura propuesta

### Misma aplicación, rutas públicas por empresa (recomendado)
- **Web**: `src/main/resources/static/tienda/index.html`, servida por la misma app de Heroku en `/tienda/`. Desde la fase 2b, `/tienda/{slug}` sirve el mismo fichero (forward en `MvcConfig`) y el JavaScript lee el slug de la URL.
- **API pública**: prefijo `/p/tienda/{slug}/...`, separado de `/api/**` (que exige sesión y tiene otra política de CSRF). Es el mismo prefijo `/p/` que P-117 fase 3.
- **Ventajas** frente a una web aparte (GitHub Pages, Netlify): un solo despliegue y un solo dominio, sin CORS, la misma CSP, sin coste extra y los tests en el mismo CI.
- **Inconvenientes**: el tráfico público comparte el dyno con la app de gestión, y si el dyno se duerme la primera visita es lenta. Con el volumen esperado de un taller es asumible. Si algún día molesta, el `index.html` se puede sacar a un hosting estático cambiando solo la URL de la API y añadiendo CORS.

### Aislamiento por empresa en la parte pública
- La empresa se identifica **solo por un slug público** (`empresas.tienda_slug`), nunca por su id. Si el slug no existe, la web está desactivada (`tienda_activa = false`) o la empresa no tiene acceso (`permiteAcceso` falso, empresa suspendida), la respuesta es **404** con el mismo cuerpo en los tres casos.
- Como en las peticiones anónimas no hay `TenantContext` y por tanto el filtro Hibernate está apagado, **todas las consultas del servicio público usan métodos `...AndEmpresaId` explícitos** (por ejemplo `findByEmpresaIdAndEmailIgnoreCase`). El servicio fija `TenantContext` con la empresa del slug solo mientras guarda (para el `@PrePersist` de `Pedido`/`Cliente` y la numeración) y lo limpia en un `finally`.
- La respuesta pública **no devuelve datos internos**: ni ids, ni si el cliente ya existía, ni el número interno del pedido. Solo una referencia pública aleatoria (por ejemplo `W-7K3Q9P`).

### Seguridad
- `SecurityConfig`: `permitAll` solo para `/tienda/**` (fase 1) y `/p/tienda/**` (fase 2a). CSRF ignorado solo en `POST /p/tienda/**`. A cambio se exige `Content-Type: application/json` y se comprueba que la cabecera `Origin`, si viene, sea la del propio dominio.
- `TenantFilter.shouldNotFilter`: se eximen `/tienda/` y `/p/tienda/`, para que un usuario del taller con sesión abierta que visite la web no pase por las comprobaciones de su empresa.
- **Antiabuso** (fase 2a):
  - validación Bean Validation con longitudes máximas (nombre 80, email 120, teléfono 20, grabado 25, comentarios 1000) y listas cerradas para material, acabado y talla;
  - campo trampa oculto (honeypot) y tiempo mínimo de 3 s entre cargar la página y enviar; si falla, la respuesta parece correcta pero no se guarda nada;
  - límite de envíos en memoria (Caffeine): por IP 5 por hora y por empresa 50 por día, configurables con `TIENDA_LIMITE_IP_HORA` y `TIENDA_LIMITE_EMPRESA_DIA`. Al superarlo, 429. En Heroku la IP del cliente se toma del último valor de `X-Forwarded-For` que añade el router, no del primero (el primero lo puede falsificar el cliente);
  - captcha opcional (Cloudflare Turnstile, gratuito), activo solo si están definidas `TIENDA_CAPTCHA_SITE_KEY` y `TIENDA_CAPTCHA_SECRET`. Si se activa, hay que añadir `https://challenges.cloudflare.com` a `script-src`, `frame-src` y `connect-src` de la CSP.
- **XSS almacenado**: el texto del grabado y los comentarios los escribe un desconocido y se verán en la aplicación. Thymeleaf escapa con `th:text`, pero `pedidolistar.js` y DataTables pintan con JavaScript: **hay que comprobar que escapan** (o mostrar el texto con `.text()` o con la función `render` con escape). Los tests lo cubren.
- **CSP de la web**: la página tiene que funcionar con la CSP actual. Sin fuentes externas (solo tipografías del sistema, como Georgia o Garamond para los títulos y system-ui para el texto), sin CDN y con las imágenes de ejemplo como SVG en línea o `data:`. Dentro de la página, todo lo que introduce el usuario se pinta con `textContent`, nunca con `innerHTML`.

### Modelo de datos (fase 2a, `V1010__pedidos_web.sql` o el siguiente libre)
- `empresas.tienda_slug VARCHAR(60) NULL UNIQUE` y `empresas.tienda_activa BOOLEAN NOT NULL DEFAULT FALSE`.
- `pedido.origen VARCHAR(10) NOT NULL DEFAULT 'APP'` (`APP` o `WEB`). Así todos los pedidos existentes quedan como `APP`.
- Tabla nueva `pedidos_web` (1:1 con el pedido, `ON DELETE CASCADE`): `id`, `pedido_id` (único), `empresa_id`, `referencia_publica` (única), `nombre_contacto`, `email_contacto`, `telefono_contacto` (los datos tal como los escribió el cliente, aunque se asocie a un cliente existente), `joya_ref`, `joya_nombre`, `categoria`, `material`, `talla`, `acabado`, `grabado`, `comentarios`, `precio_orientativo NUMERIC(12,2)`, `consentimiento_at TIMESTAMP`, `consentimiento_version VARCHAR(20)`, `created_at`. **No se guarda la IP.**
- Se usa una tabla aparte, y no columnas en `PEDIDO`, para tocar lo mínimo `Pedido` (que también toca #131) y para poder aplicar la conservación de datos (RGPD) solo a lo que viene de la web.

## Alcance

**Entra (fase 1):**
- `src/main/resources/static/tienda/index.html` único y autocontenido (HTML5, CSS y JS en el mismo fichero), que funciona abriéndolo con doble clic (`file://`) y servido en `/tienda/`.
- Portada con menú; catálogo de anillos, collares, pulseras y pendientes con filtros; ficha con galería; cesta ("Añadir al pedido"); personalización; resumen; confirmación simulada.
- 12 productos de ejemplo (3 por categoría) incrustados en el propio JS, con imágenes SVG dibujadas en el fichero (sin fotos de terceros, para evitar problemas de derechos).
- Publicación en `/tienda/`: una línea de `permitAll` en `SecurityConfig` y un forward de `/tienda` y `/tienda/` a `/tienda/index.html` en `MvcConfig`.

**No entra en la fase 1:**
- Envío real del pedido, datos guardados en el servidor, cookies o almacenamiento persistente (como mucho `sessionStorage` para la cesta mientras la pestaña está abierta).
- Marca por empresa (nombre y logo reales): fase 2b. En la fase 1 aparece el nombre genérico "Taller Joyería".
- Pago online, área de cliente con login, fotos que suba el cliente, varios idiomas.
- Cualquier cambio en el `index.html` de la raíz.

## Criterios de aceptación (fase 1)

1. Existe `src/main/resources/static/tienda/index.html` y es el único fichero nuevo de la web: no tiene `<script src>`, `<link href>` ni `@import` hacia otros dominios, y todo el CSS y el JS están dentro. El `index.html` de la raíz no cambia (`git diff` vacío).
2. Al abrirlo con doble clic (`file://`) y sin conexión, todo funciona: navegación, filtros, ficha, cesta, personalización y confirmación. La consola del navegador no muestra errores.
3. Sin sesión, `GET /tienda/`, `GET /tienda` y `GET /tienda/index.html` devuelven 200 con la página, sin redirigir a `/login`. El resto de rutas protegidas sigue redirigiendo al login.
4. Servida desde la app, la página funciona con la CSP actual, sin ningún aviso de bloqueo por la CSP en la consola.
5. Diseño adaptable: sin scroll horizontal a 360 px de ancho y bien a 768 px y 1280 px. Tonos neutros (marfil, arena, gris piedra) y detalles dorados (por ejemplo `#B08D57`) en títulos, bordes y botones. El contraste del texto cumple WCAG AA (4,5:1).
6. **Portada** con cabecera, menú (Inicio, Catálogo, Personaliza, Mi pedido con contador de piezas) que en móvil se pliega en un botón, y un acceso destacado al catálogo.
7. **Catálogo**: muestra las 12 joyas de ejemplo, con filtros por **categoría** (anillos, collares, pulseras y pendientes; selección múltiple), **material** (oro amarillo 18k, oro blanco 18k, oro rosa 18k y plata 925; selección múltiple) y **precio** (mínimo y máximo). Los filtros se combinan (Y entre tipos de filtro, O dentro de un mismo tipo), se ven cuántas joyas cumplen el filtro, hay un mensaje "No hay joyas con estos filtros" cuando no queda ninguna y el botón **Limpiar filtros** vuelve a mostrar las 12.
8. **Ficha** de cada joya: galería con al menos 3 imágenes (miniaturas y flechas, que también funcionan con el teclado), nombre, descripción, materiales disponibles, precio ("desde X €", con formato español: `1.250,00 €`) y botón **«Añadir al pedido»**.
9. **Personalización**, al pulsar «Añadir al pedido»:
   - **material** (solo los disponibles para esa joya; obligatorio);
   - **talla**: obligatoria en anillos (talla española 6–30) y pulseras (15–21 cm); longitud opcional en collares (40, 45 o 50 cm); no se pide en pendientes;
   - **acabado** (pulido, mate, satinado o martelé; obligatorio);
   - **grabado** opcional, de hasta 25 caracteres (letras, números, espacios y `& . - ' ♥`), con contador.
   Los errores se muestran junto a cada campo y no se puede seguir mientras haya alguno.
10. **Cesta y resumen**: se pueden añadir varias joyas, cada una con su personalización, y editarlas o quitarlas. Antes de confirmar se ve un **resumen** con cada joya, su personalización, el precio orientativo y el total orientativo, con los datos de contacto (nombre y teléfono obligatorios, email opcional y validado) y una casilla de privacidad **sin marcar** que es obligatoria para confirmar, con un texto provisional.
11. **Confirmación simulada**: al confirmar aparece un mensaje de agradecimiento con un número de pedido de ejemplo (`W-` y 6 caracteres) y la nota "Esta es una demostración: el pedido no se ha enviado". La cesta se vacía. No se hace ninguna petición de red (se comprueba en la pestaña Red).
12. Accesibilidad básica: todos los campos tienen `<label>`, las imágenes tienen `alt`, se puede usar todo con el teclado y el foco se ve.
13. CI en verde.

## Reparto

### Fase 1

**dev-frontend**
1. Crear `src/main/resources/static/tienda/index.html` según los criterios 1, 2 y 4–12. Datos de ejemplo en un array JS al principio del fichero, con la forma que tendrá la API de la fase 3 (`ref`, `nombre`, `categoria`, `materiales[]`, `precioDesde`, `descripcion`, `imagenes[]`), para que en la fase 2b/3 solo cambie su origen. Navegación interna con `#hash` (`#/catalogo`, `#/joya/AN-01`), para que funcione igual en `file://` y en el servidor.
2. Todo lo que escribe el usuario se pinta con `textContent`.

**dev-backend**
1. `SecurityConfig.java`: añadir `"/tienda", "/tienda/**"` a los `permitAll` de la línea 34. Avisar en el PR del conflicto trivial con #131.
2. `MvcConfig.java`: `addViewControllers` con forward de `/tienda` y `/tienda/` a `/tienda/index.html`.
3. `util/TenantFilter.java`: eximir las rutas que empiezan por `/tienda/` y la ruta `/tienda` en `shouldNotFilter`.

### Fase 2a (resumen; se detalla cuando Juanma conteste)

**dev-bd**: `V1010__pedidos_web.sql` idempotente (columnas en `empresas` y `pedido`, y tabla `pedidos_web` con índices por `empresa_id` y `referencia_publica`). Entidad `models/entity/PedidoWeb.java` con `@Filter tenantFilter`, y en `Pedido` el campo `origen` con valor por defecto `APP`. Actualizar `docs/proyecto/bd.md`.

**dev-backend**:
- `controllers/PublicTiendaController.java`: `POST /p/tienda/{slug}/pedidos` (JSON) y `GET /p/tienda/{slug}/info` (nombre de la empresa, si tiene logo y el texto de privacidad), y `GET /p/tienda/{slug}/logo`.
- `models/service/PedidoWebService.java`:
  - resuelve la empresa por slug (404 si no hay web);
  - busca el cliente por email y si no por teléfono normalizado, **solo dentro de esa empresa**, y si no lo encuentra lo crea con `NumeracionRegistroService`. Nunca sobrescribe los datos de un cliente existente;
  - crea **un `Pedido` por joya** con `origen=WEB`, el estado y el servicio decididos en P5, `pieza` = nombre de la joya y `observacion` = resumen legible de la personalización, más su `PedidoWeb`. Todo en una transacción;
  - crea una `Notificacion` para la empresa.
- Nuevos métodos `IClienteDao.findFirstByEmpresaIdAndEmailIgnoreCase` y `findFirstByEmpresaIdAndTelefono`, y `EmpresaRepository.findByTiendaSlugAndTiendaActivaTrue`.
- `util/LimitadorEnviosPublicos` (Caffeine), pensado para que lo reutilicen P-117 fase 3 y P-122.
- `SecurityConfig` (`permitAll` y CSRF de `/p/tienda/**`) y `TenantFilter` (exención).
- Filtro "Origen" en `RestPedidoController` (listado) y campo `origen` en el JSON.

**dev-frontend**: distintivo "Web" en `pedidolistar.html` / `pedidolistar.js` (con escape) y filtro por origen. Bloque "Pedido web" en `pedidover.html` con el contacto y la personalización. En `templates/empresa/perfil.html` (ADMIN): activar la web y editar el slug y el texto de privacidad.

### Fase 2b (resumen)
**dev-frontend**: `tienda/index.html` lee el slug (`/tienda/{slug}`), carga `/p/tienda/{slug}/info` (nombre, logo y privacidad) y envía la confirmación al endpoint. Gestiona 400 (errores por campo), 429 ("Has enviado varias solicitudes, inténtalo más tarde") y 404 ("Esta tienda no está disponible"). Si el fichero se abre con `file://`, sigue en modo demostración.
**dev-backend**: forward de `/tienda/{slug}` en `MvcConfig` y captcha opcional (P10).

### Fase 3 (resumen, opcional)
**dev-bd**: tablas `catalogo_joyas` (empresa, ref, nombre, categoría, materiales, precio desde, descripción, publicada, orden) y `catalogo_fotos` (url de Cloudinary y orden).
**dev-backend**: CRUD por empresa en `/catalogo-web/**` (ADMIN) y `GET /p/tienda/{slug}/catalogo` (solo las joyas publicadas, sin datos internos).
**dev-frontend**: pantallas de gestión y que la web cargue el catálogo real.

## Pruebas (JUnit 5, H2 en memoria, `src/test/resources/application.properties`)

**Fase 1**
- `controllers/TiendaEstaticaAccessTest` (MockMvc con la cadena de seguridad real): `GET /tienda/`, `/tienda` y `/tienda/index.html` sin sesión dan 200 y el contenido incluye el título de la web. `GET /listar` sin sesión sigue redirigiendo a `/login`. La respuesta de `/tienda/` lleva la cabecera CSP.
- `TiendaIndexAutocontenidoTest`: lee `static/tienda/index.html` del classpath y comprueba que no hay `src=` ni `href=` con `http://` o `https://` (salvo enlaces `<a>` de contacto, si los hay), que existen las cuatro categorías y que no hay `fetch(` ni `XMLHttpRequest`.
- Ampliar `util/AccessModeFilterTest`: en modo `superadmin`, `/tienda/` da 404.

**Fase 2a** (adelanto)
- `PedidoWebServiceJpaTest`: crea el pedido en la empresa del slug, con `origen=WEB`; asocia un cliente existente por email y por teléfono **solo de esa empresa** (un cliente con el mismo email en otra empresa no se usa); no sobrescribe los datos del cliente; crea un pedido por joya; slug inactivo o empresa suspendida dan excepción o 404.
- `PublicTiendaControllerTest`: 400 con errores por campo; honeypot relleno o envío en menos de 3 s no guarda nada; límite por IP da 429; la respuesta no incluye ids; `Origin` ajeno da 403; sin sesión funciona y con sesión de otra empresa también guarda en la empresa del slug.
- Plantillas: el grabado `<script>alert(1)</script>` se ve escapado en `pedidover.html` y en el JSON del listado.

## Riesgos

- **Datos personales (RGPD)**: la web recoge nombre, teléfono y email, y el grabado puede contener nombres o fechas. El responsable del tratamiento es cada taller; la plataforma es encargada del tratamiento. Hace falta: casilla de consentimiento sin marcar, enlace a una política de privacidad de cada empresa, guardar la fecha y la versión del consentimiento, no guardar la IP, un plazo de conservación para las solicitudes que no se convierten en pedido y la forma de borrar a petición del cliente. **El texto legal lo debe validar el asesor de Juanma**; el equipo solo prepara una plantilla.
- **Aislamiento por empresa**: el filtro Hibernate no actúa en peticiones anónimas. Si un desarrollador usa un método del DAO sin `EmpresaId`, puede mezclar clientes de empresas distintas. Se mitiga con consultas explícitas y con los tests de aislamiento de la fase 2a.
- **Spam y abuso**: el formulario público acabará recibiendo spam. Se mitiga con validación, honeypot, límite de envíos y captcha activable. El límite en memoria se reinicia con cada despliegue y no se comparte entre dynos (aceptable con un solo dyno).
- **XSS almacenado** en las pantallas del taller a través del grabado y los comentarios (ver Seguridad).
- **Productos de ejemplo en una web pública**: si la web se anuncia antes de la fase 3, los clientes verán joyas y precios que no existen. Ver P12.
- **Coste**: con la misma app y el mismo dyno no hay coste extra. Turnstile es gratuito. Un dominio propio cuesta unos 10–15 €/año, y en Heroku el SSL automático de dominio propio exige un dyno de pago (habría que confirmar el plan actual). En la fase 3, las fotos del catálogo consumen ancho de banda de Cloudinary con cada visita; conviene servirlas con transformaciones de tamaño reducido.
- **Dominio y marca**: en `*.herokuapp.com` la web parece menos profesional y la URL cambia si se cambia de proveedor (T-005, Render). Ver P13.
- **Rendimiento**: un dyno dormido hace que la primera visita tarde. Depende del plan de Heroku.
- **Dependencia del PR #131**: la fase 2a no puede empezar hasta que #131 esté en master.
- **Colisión de nombres**: P-121 crea un rol "Tienda" (personal de mostrador). La ruta pública `/tienda/` no tiene relación con ese rol; si Juanma prefiere evitar confusiones, se puede usar otra ruta (P1).

## Bloqueos
- **Fase 1: no bloqueada.** Usa las propuestas por defecto de P1, P3, P4, P8, P15 y P17. Si Juanma cambia alguna después, el ajuste en un fichero estático es pequeño.
- **Fase 2a: bloqueada** hasta que Juanma conteste P2, P4, P5, P6, P7 y P9 (vale "OK propuestas") y hasta que el PR #131 esté en master.

## Preguntas para Juanma

1. **¿Dónde se publica la web?** Propuesta: en la misma app de Heroku, en `/tienda/` (y `/tienda/{slug}` por empresa desde la fase 2b). Sin coste ni despliegue aparte. Si algún día hace falta, se puede sacar a un hosting estático.
2. **¿Para qué empresa es la web?** Propuesta: una web por empresa, desactivada por defecto. Cada ADMIN la activa desde el perfil de su empresa y elige su dirección (slug, por ejemplo `/tienda/joyeria-garcia`). La primera en activarse sería la tuya. La fase 1 es una plantilla genérica sin empresa.
3. **¿Se cobra en la web?** Propuesta: no. Es una **solicitud de pedido** con precios orientativos ("desde X €"). El taller contacta con el cliente y, si hace falta, le envía un presupuesto (P-117), que el cliente acepta con su enlace.
4. **¿Un pedido web puede tener varias joyas?** Propuesta: sí, con una cesta. En la aplicación se crea **un pedido por joya** (porque cada pedido es una pieza), todos con la misma referencia web para verlos juntos.
5. **¿Con qué estado y tipo llega a Pedidos?** Propuesta: estado "Pendiente" (o el primer estado configurado en la empresa), el servicio que el ADMIN elija en el perfil (por defecto el primero de su lista), `origen = WEB` con un distintivo "Web" en el listado y un filtro por origen.
6. **Si el cliente ya existe, ¿cómo se asocia?** Propuesta: primero por email y si no por teléfono, siempre **dentro de la misma empresa**. Si coincide, el pedido se asocia a ese cliente **sin cambiar sus datos** (lo que escribió en la web se guarda aparte en el pedido web). Si no coincide, se crea un cliente nuevo.
7. **¿Qué datos de contacto son obligatorios?** Propuesta: nombre y teléfono obligatorios; email opcional (el taller trabaja sobre todo con SMS/WhatsApp).
8. **Opciones de personalización.** Propuesta: materiales oro amarillo 18k, oro blanco 18k, oro rosa 18k y plata 925; acabados pulido, mate, satinado y martelé; talla de anillo española 6–30; pulsera 15–21 cm; collar 40/45/50 cm; grabado de hasta 25 caracteres. En la fase 3, cada empresa elegirá los materiales de su lista de metales configurados.
9. **Privacidad (RGPD).** Propuesta: casilla de aceptación sin marcar, con enlace a una política de privacidad de cada empresa (preparamos una plantilla que revisa tu asesor); se guardan la fecha y la versión de la aceptación; no se guarda la IP; las solicitudes web que no se convierten en pedido en curso se borran a los 12 meses.
10. **Protección contra spam.** Propuesta: empezar con validación, campo trampa y límite de envíos (5 por hora por IP y 50 al día por empresa) y dejar preparado el captcha gratuito de Cloudflare (Turnstile), que solo se activa si llega spam (requiere crear una cuenta de Cloudflare y poner sus claves en variables de entorno de Heroku).
11. **¿Cómo se entera el taller de un pedido web?** Propuesta: notificación en la campana de la aplicación. Un email al taller se añadiría cuando esté el envío de email de P-117 fase 2.
12. **Catálogo real (fase 3).** Propuesta: sí, como sección nueva "Catálogo web" separada del inventario de materiales (el inventario tiene precios de compra y stock que no deben publicarse). Hasta entonces, la web no se anuncia a clientes; o, si quieres publicarla antes, nos pasas fotos, nombres y precios de unas 12 joyas reales y las ponemos en lugar de las de ejemplo.
13. **Dominio.** Propuesta: de momento, la dirección de Heroku. Un dominio propio (unos 10–15 €/año, y en Heroku puede requerir un plan de pago para el certificado) se decide cuando la web tenga el catálogo real.
14. **Área de cliente con login.** Propuesta: fuera de #118. Por ahora, el cliente usa enlaces sin registro (presupuesto de P-117 fase 3 y seguimiento de P-122), y el área con login se valora después como tarea aparte.
15. **Idioma.** Propuesta: solo castellano.
16. **¿El cliente puede adjuntar una foto o un boceto?** Propuesta: no en estas fases (más riesgo de abuso y más coste de almacenamiento). Se puede valorar después de la fase 3.
17. **Nombre y logo que se ven en la web.** Propuesta: en la fase 1, "Taller Joyería" genérico; desde la fase 2b, el nombre y el logo del perfil de cada empresa, y su teléfono y email como contacto.
