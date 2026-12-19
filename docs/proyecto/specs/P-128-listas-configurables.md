# P-128 · Listas desplegables configurables desde administración (issue #128)

_Spec del analista (Lucía), 2026-12-18. Prioridad 14 de 16 en el orden de Juanma. Backlog: P-128 (M)._

## Objetivo
Cada taller decide qué estados, servicios, metales, piezas y tipos aparecen en sus trabajos, desde la pantalla «Personalizar Opciones» (`/configuracion`) que ya existe. Los formularios y filtros de pedidos dejan de usar listas escritas en el código. Un valor ya usado no se borra: se desactiva, y los pedidos antiguos se siguen viendo igual. Al desplegar, ningún taller nota cambios: ve los mismos valores que hoy.

## Situación actual (verificada en el código, rama `master` a `f91f1a5`)
Rutas Java relativas a `src/main/java/com/bolsadeideas/springboot/app/`.

| Sitio | Qué hay hoy |
|---|---|
| `models/entity/configuracion/{Estado,Grupo,Metal,Servicio,Subgrupo}.java` | Solo tienen `id`, `nombre`, `description` y `empresa` (`empresa_id`, `@JsonIgnore`). **No tienen** `activo`, `orden`, marca de estado especial ni relación `Subgrupo → Grupo`. No llevan `@Filter tenantFilter`: el aislamiento lo hacen los servicios con `TenantContext.requireTenant()`. |
| `Metal.java` | `nombre` y `description` llevan `@JsonIgnore`: **`GET /api/configuracion/metales` devuelve solo el `id`** y la pestaña Metales sale con nombres vacíos (error actual). |
| `models/dao/configuracion/*Dao.java` | `findByEmpresaId` y `findByIdAndEmpresaId`. `ServicioDao` tiene además un `findById` sin empresa y un `actualizar` con `@Query UPDATE` sin `@Modifying` que no se usa (código muerto, hay que quitarlo). |
| `models/service/configuracion/` | Interfaces con nombre `*Repository` (son servicios, no repositorios) e implementaciones `EstadoServiceImpl`, `GrupoServiceImpl`, `MetalService`, `ServicioServiceImpl`, `SubgrupoService`. Todas filtran por la empresa del usuario. `deleteById` borra sin comprobar si el valor se usa. `MetalService.deleteById` quita antes el metal de las joyas de la tienda online (`TiendaMetalLimpiezaService`, P-118). |
| `controllers/ConfiguracionRestController.java` | `/api/configuracion/{servicios|metales|subgrupos|estados}`: listar, ver, crear (`POST`), editar (`PUT /{id}`), borrar (`DELETE /{id}`). Recibe y devuelve **la entidad** (sin DTO, sin validación). **No hay endpoints de `grupos`.** |
| `controllers/ConfiguracionController.java` | `GET /configuracion` → `configuracion/configuracion.html`. |
| `templates/configuracion/configuracion.html` | Pestañas Servicios, Metales, Subgrupos y Estados (DataTables por AJAX, modal nombre + descripción), más «Mensajes al cliente» (P-126, solo ADMIN) y el enlace a «Envíos de correo». No hay pestaña de piezas, ni ordenar, ni activar/desactivar. |
| `controllers/PedidoController.java` | Listas fijas en `agregarDatosOpcionesAModelo` (líneas 114-136) y **tres copias** del mismo bloque: búsqueda `POST /pedidos/buscar` (~927-951), `POST /pedidos/buscarFoto` (~1024-1048, además serializa `tiposPorPiezaJson`) y `GET /pedidos/formEditar/{id}` (~1110-1135). Atributos del modelo: `estados`, `servicios`, `metales`, `piezas` (todos `List<String>`) y `tiposPorPieza` (`Map<String, List<String>>`, `HashMap`, sin orden). La copia de un pedido pone `setEstado("Pendiente")` (línea 394). |
| `controllers/RestPedidoController.java:171-182` | `GET /api/pedido/tipoPorPieza`: el mismo mapa fijo. Lo llaman `pedido/pedidolistar.html:664` y `pedido/pedidofotolistar.html:620`. |
| `models/entity/Pedido.java` | Guarda **texto**, no ids: `estado`, `tipoPedido` (servicio), `grupo` (**el metal**), `pieza` y `subgrupo` (los dos con la pieza, ver `actualizarPedidoExistente`), `tipo`. Ojo: en `Pedido` «grupo» es el metal, mientras que la entidad de configuración `Grupo` es la pieza. |
| Estados con significado | Están desordenados: el formulario ofrece `Finalizado`/`Pendiente`; el SMS de P-126 se dispara con `"Fin"` (`AvisoPedidoTerminadoService.ESTADO_FIN`, línea 31), **que el formulario no ofrece**; producción pone `"TERMINADO"` (`InventarioJoyeriaService:207`); las fotos sueltas crean pedidos `"TEMPORAL"` (`PedidoServiceImpl:543`); `PedidoDao` cuenta `'TERMINADO'` (líneas 24, 65) y `'PENDIENTE','EN PROCESO','EN_PROCESO'` (28, 80); las plantillas colorean con `'Finalizado'`, `'Terminado'`, `'Pendiente'` (`pedidofotolistar.html:519,773`, `pedidoform.html:1308`), `'TERMINADO'` (`admin/dashboard_gestion.html:510`) y `'PENDIENTE'/'TERMINADO'` (`static/js/pedidolistar.js:34,38`). |
| JS de `pedidoform.html` | Muestra la fecha de finalizado si el estado es `'Finalizado'` (1308) y oculta «Tipo» si la pieza es `Pulsera`, `Broche` u `Otros` (~1335): **depende de los nombres**. |
| BD | `V1005__configuracion_por_empresa.sql` añadió `empresa_id` (nullable) a `servicio`, `metal`, `subgrupo`, `estado`, `grupo` y `metodo_pago`; las filas antiguas quedaron con `empresa_id` NULL («sin asignar»), invisibles desde entonces. Siguiente script libre: **`V1021__`** (comprobado en `bd.md:107` y con `git ls-tree` en todas las ramas remotas: ninguna usa `V1021`+). |
| Seguridad | `ReglasAcceso.java:296`: `/configuracion/**` y `/api/configuracion/**` son de la sección `CONFIGURACION` (GET → `_VER`, escrituras → `_MODIFICAR`). Solo `/api/configuracion/mensajes/**` es `SOLO_ADMIN` (línea 235). |
| Auditoría | P-120 F1 está desplegada: `AuditoriaService.registrarAccion(TipoEventoAuditoria, EntidadAuditoria, id, ref, Map<String, CambioCampo>)`. `EntidadAuditoria` ya tiene `ESTADO`, `GRUPO`, `METAL`, `SERVICIO`, `SUBGRUPO`. Los listeners automáticos (F2) **no existen todavía**: hay que llamar explícitamente. |
| Alta de empresas | Dos caminos: `models/service/AltaEmpresaService.crear` (superadmin, `@Transactional`) y `models/service/UserService.registerUserWithEmpresa` (registro público desde `LoginController:54`). Ninguno siembra listas. |
| Tienda online (P-118) | `TiendaJoyaService.completarMetales` y `hayMetales` usan `metalService.findAll()`; `TiendaJoyaMetal` tiene FK a `metal`. |

## Inventario de desplegables (criterio 1 del issue)

| Pantalla | Desplegable | Origen hoy | Decisión | Motivo |
|---|---|---|---|---|
| Pedido: alta/edición, listado, galería | Estado | Lista fija | **Configurable** (con marca de estado especial) | Lo pide el issue. Los estados con lógica (pendiente, terminado) se identifican por marca, no por nombre. |
| Pedido | Servicio (`tipoPedido`) | Lista fija | **Configurable** | Lo pide el issue. |
| Pedido | Metal (`grupo`) | Lista fija | **Configurable** (tabla `metal`, compartida con la tienda online) | Lo pide el issue. |
| Pedido | Pieza (`pieza`) | Lista fija | **Configurable** (tabla `grupo`) | Lo pide el issue. |
| Pedido | Tipo (`tipo`) por pieza | Mapa fijo | **Configurable** (tabla `subgrupo` con su pieza) | Lo pide el issue. |
| Pedido | Joyero asignado | Usuarios activos (P-115) | Fijo (datos) | Sale de los usuarios; ya resuelto en P-115. |
| Pedido / listados | Cliente | Clientes de la empresa | Fijo (datos) | Son datos, no una lista de opciones. |
| Factura (`factura/form.html:368`) | Método de pago | Lista fija `FacturaController.metodos()` (Transferencia, Tarjeta, Efectivo, Otro) aunque ya existe la entidad `MetodoPago` con CRUD en `/metodo` | **Pregunta 3** (propuesta: configurable en la fase 5) | Ya hay mantenimiento propio por empresa; falta que la factura lo use. |
| Factura (`factura/form.html:283-337`) | Tipo de factura, clase de operación, régimen, territorio, IVA | Fijos en plantilla | Fijo | Valores legales/fiscales con lógica asociada (límites, Verifactu). |
| Factura (`form.html:344`) | Estado del pago | Fijo | Fijo | Lógica de cobro. |
| Facturas listado (`factura/listarFactura.html:62`) | «Tipo» (REDISEÑO, DISEÑO NUEVO, ARREGLO, `FacturaController:127`) | Lista fija | Fijo, fuera de alcance (pregunta 8) | No corresponde a ningún campo configurable; hay que entender antes qué filtra. |
| Citas (`citas/form.html`, `listar.html`) | Tipo, estado | Enums `Cita.TipoCita`, `Cita.EstadoCita` | Fijo | Tienen lógica (recogida/entrega, cancelada). |
| Presupuestos | Estado, IVA | Enum `EstadoPresupuesto`, fijo | Fijo | Lógica de flujo (P-117) y fiscal. |
| Inventario (`productos/materialForm.html`, `inventario/formCompra.html`) | Tipo de material (ORO/PLATA/PLATINO/OTRO), pureza, unidad | Fijos | Fijo | Lógica de lotes, pureza y stock. |
| Proveedor (`proveedor/proveedorForm.html:50`) | Clasificación fiscal (LOTE/GASTO) | Fijo | Fijo | Lo usa la contabilidad (#119). |
| Tienda online | Categoría (`CategoriaJoya`) | Enum | Fijo | Web pública; cambiarla rompería enlaces y filtros públicos. |
| Tienda online | Metales admitidos | Tabla `metal` | Configurable (ya lo es) | Se ve afectada por activar/desactivar (criterio 14). |
| Taller (`models/entity/workshop/`) | `FinishType`, `PlatingType`, `SettingType`, `StoneShape`, `StoneFamily`, `StoneOrigin`, `StoneRiskFlag`, `Priority`, `OrderType`, `IntakeCondition`, `ContactPreference` | Enums | **Fijo** (pregunta 1) | Hoy **ninguna pantalla los usa** (solo `OrderStone`, sin controlador ni plantilla). Hacerlos configurables no tendría efecto visible. |
| Checklist del taller | Opciones de cada punto | Plantillas en BD (`/api/checklist-admin`) | Ya configurable | Sin cambios. |
| Auditoría, superadmin, usuarios/roles | Filtros, contratos, incidencias, roles | Enums / BD (P-134) | Fijo | Listas de la plataforma o con lógica de seguridad. |

## Diseño

### Datos (las cinco tablas de configuración)
- Columnas nuevas en `servicio`, `metal`, `estado`, `grupo` y `subgrupo`:
  - `activo boolean NOT NULL DEFAULT true`
  - `orden integer NOT NULL DEFAULT 0` (orden de aparición; empate → nombre)
- `estado.clave varchar(20) NULL`: marca fija del estado. Enum Java nuevo `ClaveEstado` (`models/entity/configuracion/ClaveEstado.java`, `@Enumerated(STRING)`): `PENDIENTE`, `EN_PROCESO`, `TERMINADO`, `BORRADOR`. Nulo = estado sin significado especial. P-122 podrá añadir claves nuevas.
- `subgrupo.grupo_id bigint NULL REFERENCES grupo(id)` (`@ManyToOne(LAZY)` en `Subgrupo`, `@JsonIgnore`): el tipo pertenece a una pieza. Nulo solo en datos antiguos (se desactivan, ver migración).
- Nombres únicos por empresa **sin distinguir mayúsculas** (y en `subgrupo`, únicos dentro de su pieza). En PostgreSQL con índice único sobre `(empresa_id, lower(nombre))` / `(grupo_id, lower(nombre))` creado por el script; en Java lo comprueba el servicio (H2 no admite índices por expresión, por eso no va en la entidad).
- Nombre: obligatorio, sin espacios al principio/final, máximo 60 caracteres. Descripción opcional, máximo 255.
- **Los pedidos siguen guardando el texto** (`pedido.estado`, `tipo_pedido`, `grupo`, `pieza`, `subgrupo`, `tipo`). No se añaden FKs en `pedido`: así los pedidos antiguos se ven igual aunque el valor se desactive, y no hay que tocar listados, PDF ni Jasper. «Valor en uso» = existe algún pedido de la empresa con ese texto (sin distinguir mayúsculas) en su columna.

### Reglas de negocio
1. **Activar/desactivar**: un valor desactivado no sale en los formularios de alta; en la edición de un pedido que ya lo tiene, sí sale (para no perderlo al guardar). En los filtros salen todos (activos y desactivados).
2. **Borrar**: solo si no está en uso (ni en pedidos ni, en metales, en `tienda_joya_metal`; ni, en piezas, con tipos dentro). Si está en uso → 409 con «Está en uso en N trabajos. Desactívalo para que no salga en los trabajos nuevos.».
3. **Renombrar**: cambia el nombre en la configuración **y en los pedidos de esa empresa que tenían el nombre anterior** (propuesta por defecto de la pregunta 4), en la misma transacción. Pieza → actualiza `pedido.pieza` y `pedido.subgrupo`; tipo → `pedido.tipo` solo de los pedidos de esa pieza; metal → `pedido.grupo`; servicio → `pedido.tipo_pedido`; estado → `pedido.estado`. Si Juanma elige no propagar, se omite este paso y nada más cambia.
4. **Estados especiales**: cada empresa tiene siempre **un estado activo con clave `PENDIENTE`** y **uno con clave `TERMINADO`**. Se pueden renombrar, pero no desactivar ni borrar (409, «Este estado lo usa la aplicación (pedido terminado / pendiente). Puedes cambiarle el nombre.»). La clave no se edita desde la API (la pone la siembra). `BORRADOR` es el estado de los pedidos creados al subir fotos; está desactivado y no sale en formularios.
5. **Orden**: se reordena una lista completa enviando los ids en el orden nuevo; los tipos se ordenan dentro de su pieza.
6. **Aislamiento**: toda lectura y escritura filtra por `TenantContext.requireTenant()`; un id de otra empresa responde 404 (nunca 403, para no revelar que existe). El cliente nunca manda la empresa.
7. **Auditoría (#120)**: cada alta, cambio (nombre, descripción, activo, orden) y borrado llama a `AuditoriaService.registrarAccion` con `ALTA` / `MODIFICACION` / `BORRADO`, la `EntidadAuditoria` de la lista, el id y el nombre como referencia, y los campos cambiados (`CambioCampo.de(antes, despues)`). Un reordenado genera un único `MODIFICACION` con referencia «Orden de <lista>». Si el renombrado propaga a pedidos, el detalle lleva `"pedidosActualizados": {"antes": null, "despues": N}`.
8. **Permisos (#121)**: ver las listas (`GET`) → sección Configuración·Ver (como hoy). Escribir (`POST/PUT/PATCH/DELETE` en `/api/configuracion/{servicios,metales,estados,grupos,subgrupos}/**`) → **solo Administrador** (propuesta por defecto de la pregunta 7). Los formularios de pedidos no necesitan la API: reciben las opciones en el modelo.

### Siembra (valores por defecto = los de hoy)
Una única fuente en Java: `models/service/configuracion/ListasPorDefecto.java` (constantes), y el script `V1021` repite los mismos valores (un test compara ambos).

| Lista | Valores (en este orden) |
|---|---|
| Estados | `Pendiente` (clave `PENDIENTE`), `Finalizado` (clave `TERMINADO`) |
| Servicios | `Pedido`, `Compostela` |
| Metales | `Oro Amarillo`, `Oro Blanco`, `Oro Rosa`, `Plata`, `Platino`, `Otro` |
| Piezas → tipos | `Anillo` → Anillo, Alianzas, 1/2 Alianzas, Solitarios, Sello · `Colgante` → Con Piedra, Sin Piedra · `Pulsera` → Pulsera · `Pendientes` → Pendiente, Criollas, 1/2 Criolla, Aretes, Largos · `Aro` → Aro, Aro Entorcillado, Cierre caja, Aros · `Broche` → Broche · `Otros` → Otros |

- **Empresas nuevas**: `ListasConfigurablesService.sembrarPorDefecto(Long empresaId)` (idempotente: inserta solo lo que falte, comparando sin mayúsculas) se llama dentro de la transacción de `AltaEmpresaService.crear` y de `UserService.registerUserWithEmpresa`.
- **Empresas existentes**: script `V1021__listas_configurables.sql` (abajo).

### Migración `V1021__listas_configurables.sql` (dev-bd)
Idempotente, sin `BEGIN/COMMIT`, siguiendo `bd.md` → «Cómo añadir un script». Pasos:
1. `CREATE TABLE IF NOT EXISTS` de las cinco tablas con las columnas actuales (corre antes que Hibernate) y `ADD COLUMN IF NOT EXISTS` de `activo`, `orden`, `estado.clave`, `subgrupo.grupo_id` (+ FK `fk_subgrupo_grupo` con el bloque `DO $$ ... pg_constraint`).
2. **Filas «sin asignar»** (`empresa_id IS NULL`, de antes de V1005; invisibles desde entonces): propuesta por defecto de la pregunta 6 → se borran las que no estén referenciadas; si alguna `metal` sin empresa estuviera referenciada desde `tienda_joya_metal`, `RAISE EXCEPTION` con un mensaje claro (paso manual). Antes de escribir el script, dev-bd consulta cuántas hay con una consulta nueva de solo lectura en `.github/heroku-consultas/` (P-189; solo recuentos por tabla, sin nombres de empresa).
3. Para **cada empresa** de `empresas`: inserta cada valor por defecto que no exista ya (sin mayúsculas), con su orden. Los valores propios que ya tuviera (p. ej. metales creados para la tienda online) se conservan activos, ordenados detrás.
4. **Valores en uso que no están en la lista**: para cada empresa, los textos distintos (recortados, no vacíos) de `pedido.estado`, `tipo_pedido`, `grupo`, `pieza` y del par (`pieza`, `tipo`) que no existan se insertan **desactivados** (orden detrás de los activos), para que los filtros los encuentren. Una pieza en uso que no exista se crea desactivada para poder colgar sus tipos.
5. Claves de estado: `Pendiente` → `PENDIENTE`, `Finalizado` → `TERMINADO`; estados antiguos `Fin`, `TERMINADO`, `Terminado` → `TERMINADO` (desactivados); `EN PROCESO`, `EN_PROCESO` → `EN_PROCESO` (desactivados); `TEMPORAL` → `BORRADOR` (desactivado). Solo si `clave IS NULL`.
6. Subgrupos antiguos sin pieza (`grupo_id IS NULL`, creados con la pestaña actual): `activo = false` (salen en la pantalla como «Sin pieza» para reasignarlos).
7. Índices únicos `ux_<tabla>_empresa_nombre` sobre `(empresa_id, lower(nombre))` (y `ux_subgrupo_grupo_nombre`). Si hay duplicados previos → `RAISE EXCEPTION` listando tabla y recuento (paso manual).
8. **No modifica ningún pedido.**

Se prueba dos veces seguidas en PostgreSQL 16 con: empresa sin configuración, empresa con metales propios, filas sin empresa, pedidos con estados `Fin`/`TERMINADO`/`TEMPORAL` y piezas fuera de la lista. La segunda pasada no cambia nada (mismo md5 de las cinco tablas).

### Backend
- **`ListasConfigurablesService`** (nuevo, `models/service/configuracion/`): CRUD común de las cinco listas con validación, reglas 1–7 y siembra. Los servicios actuales (`EstadoServiceImpl`, `MetalService`, …) delegan en él o se reducen; no se duplica lógica por lista. `MetalService.deleteById` mantiene la limpieza de la tienda solo para metales sin uso.
- **`OpcionesPedidoService`** (nuevo): construye las opciones de pedidos de la empresa del usuario.
  - `paraFormulario(Pedido pedidoONull)`: activos ordenados + el valor actual del pedido si no está (al final).
  - `paraFiltros()`: todos los valores (activos primero).
  - Devuelve **las mismas formas que hoy** (`List<String>` y `LinkedHashMap<String, List<String>>` con orden) en los atributos `estados`, `servicios`, `metales`, `piezas`, `tiposPorPieza` (y `tiposPorPiezaJson` en la galería), para que **las plantillas de pedidos no cambien en la fase 1**. Atributo nuevo `estadoTerminado` (nombre del estado `TERMINADO`) para la fase 4.
- **`PedidoController`**: `agregarDatosOpcionesAModelo` usa `OpcionesPedidoService`; las tres copias (`buscar`, `buscarFoto`, `editar`) se sustituyen por esa llamada. Sin `Arrays.asList(...)` de valores de negocio.
- **`RestPedidoController.getTiposDePieza`**: devuelve `paraFiltros().tiposPorPieza`.
- **`ConfiguracionRestController`**: DTOs (`models/dto/configuracion/OpcionListaDto` de salida: `id`, `nombre`, `description`, `activo`, `orden`, `clave` (solo estados), `grupoId` (solo tipos), `usos`; `OpcionListaForm` de entrada: `nombre`, `description`, `grupoId`). Se mantiene `description` en el JSON para no romper la pantalla actual hasta la fase 2.

  | Método | Ruta | Cuerpo | Respuesta |
  |---|---|---|---|
  | GET | `/api/configuracion/{lista}` (`servicios`, `metales`, `estados`, `grupos`, `subgrupos?grupoId=`) | — | 200 lista ordenada, activos y desactivados |
  | GET | `/api/configuracion/{lista}/{id}` | — | 200 / 404 |
  | POST | `/api/configuracion/{lista}` | `OpcionListaForm` | 201 creado / 400 validación / 409 duplicado |
  | PUT | `/api/configuracion/{lista}/{id}` | `OpcionListaForm` | 200 (renombra y propaga) / 400 / 404 / 409 |
  | PATCH | `/api/configuracion/{lista}/{id}/activo` | `{"activo": bool}` | 200 / 404 / 409 (estado especial) |
  | PUT | `/api/configuracion/{lista}/orden` | `{"ids": [..], "grupoId": n?}` | 200 / 400 si los ids no son exactamente los de la lista |
  | DELETE | `/api/configuracion/{lista}/{id}` | — | 204 / 404 / 409 en uso |

  Errores en JSON `{"error": "<texto para el usuario>"}`. `POST /subgrupos` sin `grupoId` se acepta en la fase 1 (lo hace la pantalla actual) y crea el tipo desactivado y «Sin pieza»; desde la fase 2 la pantalla siempre lo manda.
- **`ReglasAcceso`**: antes de la fila de la sección Configuración (línea 296), escrituras `POST/PUT/PATCH/DELETE` sobre `/api/configuracion/servicios/**`, `/metales/**`, `/estados/**`, `/grupos/**`, `/subgrupos/**` → `SOLO_ADMIN`. GET sin cambios.
- **Tienda online**: `TiendaJoyaService.completarMetales` y `hayMetales` usan solo metales activos, más los que la joya ya tenía admitidos.

## Fases (cada fase = un PR)

### Fase 1 · Datos, siembra, API y pedidos desde la configuración (no toca plantillas) — M
dev-bd + dev-backend. Sin dependencias. **No toca** `pedido/*.html` ni `configuracion.html`: los pedidos muestran los mismos valores que hoy, pero ya salen de la BD.

### Fase 2 · Pantalla «Personalizar Opciones» completa — S/M
dev-frontend-listados (+ dev-backend si falta algo de la API). Depende de la fase 1. **No toca plantillas de pedidos.**

### Fase 3 · Estados especiales por marca (SMS, producción, panel) — S
dev-backend (+ dev-frontend-listados en `admin/dashboard_gestion.html` y `static/js/pedidolistar.js`). Depende de la fase 1 y de la **pregunta 5** (hay propuesta por defecto; no bloquea). No toca las plantillas de #197.

### Fase 4 · Plantillas de pedidos — S — **Depende de #197**
dev-frontend-listados. Toca `pedido/pedidoform.html`, `pedido/pedidolistar.html`, `pedido/pedidofotolistar.html`, `pedido/pedidover.html` y `pedido/fragmentos.html` (este último lo crea #197). Empezar cuando #197 esté fusionado.

### Fase 5 · Otras listas (opcional) — S
Solo si Juanma responde «sí» a la pregunta 3 (métodos de pago). Sin dependencias de #197.

## Criterios de aceptación

### Fase 1
1. Tras aplicar `V1021`, cada empresa existente tiene en sus cinco listas al menos los valores por defecto de la tabla de siembra, activos y en ese orden; los valores propios que ya tenía siguen activos.
2. Los textos que aparecen en pedidos de una empresa y no están en la lista (p. ej. `Fin`, `TEMPORAL`, una pieza antigua) existen desactivados en su lista; ningún pedido cambia.
3. Los estados `Pendiente` y `Finalizado` de cada empresa tienen las claves `PENDIENTE` y `TERMINADO`; `Fin`/`TERMINADO`/`Terminado` → `TERMINADO`, `TEMPORAL` → `BORRADOR`, todos desactivados.
4. No quedan filas con `empresa_id` NULL en `servicio`, `metal`, `estado`, `grupo`, `subgrupo` (según la respuesta a la pregunta 6).
5. Ejecutar `V1021` dos veces seguidas en PostgreSQL 16 no cambia nada la segunda vez.
6. Una empresa creada desde superadmin (`AltaEmpresaService.crear`) o desde el registro público (`UserService.registerUserWithEmpresa`) tiene los valores por defecto al terminar el alta; si la siembra falla, el alta se deshace.
7. El formulario de alta de pedido (`GET /pedidos/form`) y la edición (`GET /pedidos/formEditar/{id}`) reciben en `estados`, `servicios`, `metales`, `piezas` y `tiposPorPieza` los valores **activos** de la empresa del usuario, en el orden configurado; con dos empresas con listas distintas, cada una ve solo las suyas.
8. Al editar un pedido cuyo metal, pieza, tipo, servicio o estado está desactivado, ese valor aparece en su lista y el pedido se guarda sin perderlo.
9. Listado, búsqueda (`POST /pedidos/buscar`), galería (`/pedidos/buscarFoto`) y `GET /api/pedido/tipoPorPieza` ofrecen todos los valores de la empresa (activos y desactivados).
10. `PedidoController` y `RestPedidoController` no contienen listas de valores de negocio (`"Oro Amarillo"`, `"Compostela"`, `"Alianzas"`…); `agregarDatosOpcionesAModelo` es el único punto que rellena las opciones.
11. `GET /api/configuracion/metales` devuelve `nombre` y `description` (hoy salen vacíos).
12. La API permite crear, renombrar, cambiar descripción, activar/desactivar, reordenar y borrar en las cinco listas, con las respuestas de la tabla de endpoints; nombre vacío, de más de 60 caracteres o repetido (sin mayúsculas, dentro de la empresa o de la pieza) → 400/409 con mensaje.
13. Borrar un valor usado en algún pedido de la empresa (o un metal admitido en la tienda, o una pieza con tipos) → 409 y no se borra; sin uso → 204.
14. Renombrar un valor actualiza también los pedidos de **esa** empresa con el nombre anterior (solo los de su pieza, si es un tipo); los de otra empresa con el mismo texto no cambian. (Si la pregunta 4 se responde «no», el criterio pasa a: los pedidos conservan el nombre anterior.)
15. Desactivar o borrar el estado con clave `PENDIENTE` o `TERMINADO` → 409; renombrarlo → 200.
16. Un metal desactivado no se ofrece en el formulario de joyas de la tienda online salvo en las joyas que ya lo tenían.
17. Aislamiento: con un usuario de la empresa A, `GET/PUT/PATCH/DELETE` sobre un id de la empresa B → 404 y la fila de B no cambia; `GET` de cualquier lista no devuelve filas de B.
18. Permisos: un Administrador puede escribir; un usuario con Configuración·Modificar pero sin rol Administrador recibe 403 en `POST/PUT/PATCH/DELETE` y 200 en `GET`; el superadministrador recibe 403.
19. Cada alta, modificación (nombre, descripción, activo, orden) y borrado deja un evento en la auditoría de la empresa con la entidad, el id, el nombre y los cambios.

### Fase 2
20. En `/configuracion` hay pestañas **Estados, Servicios, Metales, Piezas y tipos** (desaparece «Subgrupos»): cada lista muestra nombre, descripción, nº de usos y un interruptor Activo; los desactivados se ven atenuados con la etiqueta «Desactivado».
21. Se puede añadir y renombrar desde el modal; los errores 400/409 de la API se muestran con `mostrarMensaje` sin cerrar el modal.
22. Se puede reordenar (subir/bajar o arrastrar) y el orden se guarda en una sola llamada; al recargar se conserva.
23. «Piezas y tipos»: al elegir una pieza se ven y gestionan sus tipos; los tipos «Sin pieza» (antiguos) aparecen aparte con un selector para asignarles pieza.
24. El botón Borrar solo aparece si el valor no tiene usos; si los tiene, se ofrece «Desactivar». Los estados con marca muestran «Estado del sistema: pendiente/terminado» y no tienen ni Borrar ni interruptor.
25. Un usuario que no es Administrador ve las listas en solo lectura (sin botones de añadir, editar, ordenar, activar ni borrar).
26. Se ve bien a 390 px y a 1600 px (sin scroll horizontal; acciones en el FAB en móvil según la guía de P-138).

### Fase 3
27. El SMS de pedido terminado (P-126) se envía en la transición a un estado con clave `TERMINADO` (por defecto «Finalizado»), sea cual sea su nombre; renombrarlo no cambia el comportamiento. `AvisoPedidoTerminadoService` deja de comparar con `"Fin"`.
28. Copiar un pedido lo deja en el estado con clave `PENDIENTE`; cerrar la última orden de producción (`InventarioJoyeriaService`) lo pasa al estado con clave `TERMINADO`; los pedidos de fotos se crean con el estado `BORRADOR`. Ninguna clase Java asigna estados por texto literal.
29. Las consultas de `PedidoDao` que hoy usan `'TERMINADO'` y `'PENDIENTE','EN PROCESO','EN_PROCESO'` usan los nombres de los estados de la empresa con esa clave (contando también los desactivados con la misma clave).
30. El panel (`admin/dashboard_gestion.html`) y `static/js/pedidolistar.js` colorean por la clave del estado, no por su texto.

### Fase 4 (Depende de #197)
31. `pedidoform.html` muestra la fecha de finalizado cuando el estado elegido es el de clave `TERMINADO` (atributo `estadoTerminado`), no comparando con `'Finalizado'`.
32. El campo «Tipo» se oculta cuando la pieza tiene un solo tipo o ninguno, sin nombres de piezas en el JS.
33. En los filtros de listado y galería, los valores desactivados aparecen al final con «(desactivado)»; el color del estado en listado, galería, ficha (`pedidover.html`) y `pedido/fragmentos.html` sale de la clave.
34. Los tests de plantillas de #197 (`PedidosAspectoTemplateTest`) siguen en verde.

### Fase 5 (solo si la pregunta 3 es «sí»)
35. El formulario de factura ofrece los métodos de pago activos de la empresa (`MetodoPago`, `/metodo`) en vez de la lista fija de `FacturaController.metodos()`; las facturas antiguas muestran su método aunque ya no exista.

### Todas las fases
36. CI en verde (`mvn test`, H2) y SonarCloud sin incidencias nuevas de severidad alta.

## Reparto

### Fase 1
**dev-bd**
- `src/main/resources/db/migration/V1021__listas_configurables.sql` (nuevo).
- `.github/heroku-consultas/configuracion-sin-empresa.sql` (nueva, solo recuentos por tabla) y su entrada en la lista de consultas; ejecutarla antes de cerrar el script.
- Entidades: `models/entity/configuracion/{Estado,Grupo,Metal,Servicio,Subgrupo}.java` (`activo`, `orden`, `clave`, `grupo`; quitar `@JsonIgnore` de `Metal.nombre/description`), `ClaveEstado.java` (nuevo).
- DAOs `models/dao/configuracion/*Dao.java`: consultas ordenadas por empresa, existencia por nombre sin mayúsculas, tipos por pieza; quitar los métodos muertos de `ServicioDao`. En `PedidoDao`: recuentos de uso por columna y empresa y las actualizaciones de renombrado (`@Modifying`, con `empresa.id` explícito).
- `docs/proyecto/bd.md`: columnas nuevas, script `V1021` (resultado de las dos pasadas), siguiente número libre `V1022`.

**dev-backend**
- Nuevos: `models/service/configuracion/ListasConfigurablesService.java`, `OpcionesPedidoService.java`, `ListasPorDefecto.java`; `models/dto/configuracion/OpcionListaDto.java`, `OpcionListaForm.java`.
- Modificar: `models/service/configuracion/{EstadoServiceImpl,GrupoServiceImpl,MetalService,ServicioServiceImpl,SubgrupoService}.java` y sus interfaces; `controllers/ConfiguracionRestController.java`; `controllers/PedidoController.java` (líneas 114-136, ~927-951, ~1024-1048, ~1110-1135); `controllers/RestPedidoController.java:171-182`; `models/service/AltaEmpresaService.java`; `models/service/UserService.java`; `models/service/tiendaonline/TiendaJoyaService.java`; `util/ReglasAcceso.java`.
- `docs/proyecto/backend.md`: tabla de endpoints de `/api/configuracion`.

### Fase 2
**dev-frontend-listados**
- `src/main/resources/templates/configuracion/configuracion.html` (pestañas, interruptor, orden, piezas → tipos, solo lectura sin ADMIN con `sec:authorize="hasRole('ADMIN')"`). No tocar la pestaña «Mensajes al cliente».
- `docs/proyecto/frontend.md`.

**dev-backend** (solo si hace falta): ajustes de la API detectados al montar la pantalla.

### Fase 3
**dev-backend**: `models/service/AvisoPedidoTerminadoService.java` (`ESTADO_FIN`), `controllers/PedidoController.java:394` y `actualizarPedidoExistente`, `models/service/InventarioJoyeriaService.java:207`, `models/service/PedidoServiceImpl.java:543`, `models/dao/PedidoDao.java` (líneas 24, 28, 65, 80), `models/service/DashboardServiceImpl.java`; método `EstadoPedidoService` (o en `ListasConfigurablesService`) `nombrePorClave(ClaveEstado)` y `nombresConClave(ClaveEstado)`.
**dev-frontend-listados**: `templates/admin/dashboard_gestion.html:510`, `static/js/pedidolistar.js:34-38` (reciben la clave junto al estado; `RestPedidoController` añade `claveEstado` al JSON).

### Fase 4 (Depende de #197)
**dev-frontend-listados**: `templates/pedido/pedidoform.html` (~1302-1350), `pedido/pedidolistar.html` (filtros ~160-190 y AJAX ~664), `pedido/pedidofotolistar.html` (~415-450, 519, 620, 773), `pedido/pedidover.html`, `pedido/fragmentos.html`. **dev-backend**: atributos `estadoTerminado` y marca de desactivado en las opciones de filtros si la plantilla lo necesita.

### Fase 5
**dev-backend**: `controllers/FacturaController.java:229-233` (`metodos()` → `ServiceMetodo` de la empresa), siembra de métodos por defecto en `ListasPorDefecto`; **dev-bd**: script `V10xx` que siembra `metodo_pago` en empresas sin ninguno y resuelve sus filas sin empresa; **dev-frontend-listados**: `templates/factura/form.html:368` si cambia el valor.

## Pruebas (JUnit, H2 en memoria, perfil de test)
Fase 1:
- `ListasConfigurablesServiceTest` (nuevo, `@DataJpaTest` H2, dos empresas): crear, validación de nombre, duplicado sin mayúsculas, renombrar con propagación limitada a la empresa y a la pieza, desactivar, borrar con y sin uso, estados `PENDIENTE`/`TERMINADO` protegidos, reordenar, siembra idempotente (dos llamadas = mismos datos). Criterios 6, 12–15, 17.
- `OpcionesPedidoServiceTest` (nuevo): orden, solo activos en formulario, valor actual desactivado incluido, todos en filtros, `LinkedHashMap` ordenado. Criterios 7–9.
- `ConfiguracionRestControllerTest` (nuevo, `@WebMvcTest` + `SecurityConfig` real, como `MensajesConfiguracionSecurityTest`): ADMIN 200/201/204, rol con Configuración·Modificar 403 en escrituras y 200 en GET, superadmin 403, id de otra empresa 404, 409 en uso, JSON de metales con `nombre`. Criterios 11–13, 17, 18.
- `PedidoOpcionesControllerTest` (nuevo): el modelo de `/pedidos/form`, `/pedidos/formEditar/{id}`, `/pedidos/buscar`, `/pedidos/buscarFoto` y `/api/pedido/tipoPorPieza` trae los valores de la empresa del usuario; test que lee el fuente de `PedidoController.java` y `RestPedidoController.java` y falla si contiene `"Oro Amarillo"`, `"Compostela"` o `"Alianzas"`. Criterios 7–10.
- `ListasPorDefectoMigracionTest` (nuevo): cada valor de `ListasPorDefecto` aparece en `V1021__listas_configurables.sql`. `MigracionesReleaseTest` (existente) valida el nombre.
- Ampliar `AltaEmpresaServiceTest` (siembra y rollback) y añadir uno para `UserService.registerUserWithEmpresa`. Criterio 6.
- Auditoría: `ListasConfigurablesServiceTest` con `AuditoriaService` simulado verifica tipo, entidad y cambios. Criterio 19.
- Ampliar `ReglasAccesoTest` con las rutas nuevas. Ampliar los tests de `TiendaJoyaService` (metal desactivado). Criterio 16.
- PostgreSQL 16 temporal: `V1021` dos veces (dev-bd, anotado en `bd.md`). Criterios 1–5.

Fase 2: `ConfiguracionTemplateTest` (nuevo, renderiza la plantilla con ADMIN y sin ADMIN: pestañas, botones ocultos). Comprobación manual a 390/1600 px con capturas en `docs/proyecto/entregas/`.
Fase 3: ampliar `AvisoPedidoTerminadoServiceTest` (estado renombrado con clave `TERMINADO` envía; `Fin` desactivado con clave también cuenta), tests de `PedidoDao` con H2 para las consultas por clave, test de copia de pedido y de cierre de orden de producción.
Fase 4: ampliar `PedidosAspectoTemplateTest` (de #197) y `PedidoFormEmpleadoTemplateTest`: sin `'Finalizado'` ni nombres de piezas en el JS, «(desactivado)» en filtros.

## Dependencias
- **#197 (P-138 bloque 1, sin fusionar)**: solo la fase 4. Las fases 1–3 no tocan `pedido/*.html`.
- **P-126 (#126)**: la fase 3 cambia cuándo se envía el SMS (pregunta 5).
- **P-120 F1** (desplegada): API de auditoría. Si F2 (listeners) se fusiona antes, comprobar que no se dupliquen eventos de estas entidades (quitar las llamadas explícitas o sacarlas de la lista blanca del listener).
- **P-121 / P-134**: regla «solo Administrador» (pregunta 7). #196 no toca `ReglasAcceso` ni estos ficheros.
- **P-122 / #119**: reutilizarán `ClaveEstado` y `ListasConfigurablesService` (categorías de contabilidad).

## Riesgos
- **Cambio de comportamiento del SMS (fase 3)**: hoy el formulario solo ofrece «Finalizado» y el SMS espera «Fin», así que desde el formulario **no se envía ningún SMS** (posible error no detectado de P-126; conviene confirmarlo con el historial de `estado_envio_sms` en producción). Al pasar a la clave `TERMINADO`, los talleres con el SMS activado empezarán a enviarlo al marcar «Finalizado». Por eso va en una fase aparte y con pregunta.
- **Consultas de `PedidoDao` por texto** (fase 3): el panel y «terminados pendientes de facturar» cambiarán sus cifras al contar también «Finalizado». Es lo correcto, pero Juanma lo notará.
- **Renombrado masivo**: actualiza pedidos con `@Modifying` (el primero del proyecto); los futuros listeners de P-120 F2 no lo verán, por eso se audita a mano con el número de pedidos.
- **Metales propios de la tienda** pasarán a salir también en el formulario de pedidos (siguen activos). Se pueden desactivar sin afectar a las joyas que ya los tienen.
- **Duplicados o datos raros en producción** (nombres repetidos, espacios): el script se para con `RAISE EXCEPTION` y el despliegue no se activa; hay que limpiarlos a mano. Mitigación: consulta previa P-189.
- **Ventana del despliegue**: una empresa dada de alta entre la fase release y el arranque de la versión nueva no tendría siembra; muy improbable. Si ocurre, se arregla repitiendo `sembrarPorDefecto` (idempotente).
- **Conflicto con #197** en la fase 4 si se empieza antes de su fusión.

## Preguntas para Juanma
Ninguna bloquea las fases 1 y 2; la 5 condiciona la fase 3 y la 3 decide si hay fase 5. Si no hay respuesta, se aplica la opción por defecto.
1. **Listas del módulo del taller** (acabados, chapados, engastes, formas y tipos de piedra, prioridad…): hoy no las usa ninguna pantalla. **Por defecto: se quedan fijas**; se harán configurables cuando exista la pantalla que las use.
2. **Listas que el taller no puede cambiar**: **por defecto, fijas** las fiscales y legales de factura (tipo, clase de operación, régimen, territorio, IVA, estado del pago), estados de citas y presupuestos, tipo de material/pureza/unidad de inventario, clasificación fiscal de proveedores y categorías de la tienda online.
3. **Métodos de pago**: ya se mantienen en `/metodo`, pero la factura usa una lista fija. **Por defecto: sí entran**, en la fase 5 (la factura usa los de la empresa; se siembran Transferencia, Tarjeta, Efectivo y Otro).
4. **Al renombrar un valor**, ¿cambian también los pedidos antiguos que lo tenían? **Por defecto: sí** (así los filtros siguen encontrándolos). Alternativa: los pedidos conservan el nombre antiguo.
5. **SMS de pedido terminado**: hoy se envía al pasar a «Fin», un estado que el formulario no ofrece. **Por defecto: se envía al pasar al estado marcado como «terminado»**, que para todos los talleres es «Finalizado» (y se le puede cambiar el nombre). ¿De acuerdo?
6. **Registros «sin asignar» de V1005** (valores creados antes de la multiempresa, hoy invisibles): **por defecto: se borran** los que no estén en uso, después de contarlos. Alternativa: asignarlos a una empresa concreta (dinos cuál).
7. **Quién cambia las listas**: **por defecto: solo el Administrador** (como dice el issue); el resto las ve en solo lectura. Alternativa: también los roles con permiso Configuración·Modificar (P-134).
8. **Filtro «Tipo» del listado de facturas** (REDISEÑO, DISEÑO NUEVO, ARREGLO): **por defecto: se queda como está**, fuera de esta tarea. ¿Debería salir de la lista de servicios de pedidos?
9. **Valores por defecto de las empresas nuevas**: **por defecto: los mismos de hoy**, incluido el servicio «Compostela». ¿Prefieres una lista más genérica para talleres nuevos?
