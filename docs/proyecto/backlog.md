# Backlog

Prioridad: 🔴 crítica · 🟠 alta · 🟡 media · ⚪ baja. Estados: Pendiente · En curso · En revisión (PR) · Hecho · Bloqueado.
Las tareas T-xxx son propuestas: el equipo solo las ejecuta cuando Juanma las encarga (issue con etiqueta `jefe-proyecto` o en la conversación) o pone `Aprobado por Juanma` en su estado. Las peticiones de Juanma se registran como `P-<nº issue>`.
Espejo en Trello: tablero "Taller Joyería (piscinas20)".

## Peticiones de Juanma
_Actualizado: 2026-12-18 (daily). Hoy: specs de P-121 y P-128 escritas (preguntas en sus issues); propuesto arreglo urgente de comentarios sin aislar por empresa. 2026-12-17: P-134 fase 2c En revisión (PR #196); P-138 bloque 1 En revisión (PR #197); P-195 (verificar PR y corregir Trello) Hecho. 2026-12-16: P-134 fase 2b en revisión (PR #191, depende de #187); P-140 hecho (#186, desplegado `f170f10`). 2026-12-15: P-134 fase 2a (PR #187) y P-140 (PR #186) en revisión; P-178, P-180 y P-182 hechos (#181, #183, #185). Anterior (2026-12-10): Orden de Juanma: #145 (correo, por delante) → #134 → #139 → #136 / #138 → #140 → #118 → el resto por número. #146 fases 1 y 2 después de #134._
Tamaño: S (1 PR) · M (2–3 PR) · L (3–4 PR) · XL (4 o más PR).
La columna "Orden" es la **propuesta del jefe de proyecto**. Manda la que diga Juanma: si no indica otra cosa, se trabaja en este orden.

| Orden | ID | Petición | Tamaño | Estado | Depende de / relación | PR |
|---|---|---|---|---|---|---|
| — | P-114 | Procfile correcto para Heroku (T-002) | S | Hecho (2026-12-07, desplegado `8b05fe3`) | — | #124 |
| — | P-116 | No ocultar errores en clientes, facturas y albaranes (T-008) | S | Hecho (2026-12-07, desplegado `8b05fe3`) | — | #124 |
| — | P-115 | Asignar el pedido a un joyero de la empresa (T-007) | S | Hecho (2026-12-10, desplegado `90e9d2e`; `V1016` aplicado: Flyway en versión 1020 el 17-dic) | Relacionado con P-121 (roles) | #144 |
| 0 | P-145 | Correo de envío: arreglar la creación de usuarios ("Fallo de conexión"), Brevo y correo por empresa | L (paso 1a, 1b, 2, 3) | Paso 1a En revisión (PR) — spec `specs/P-145-correo.md`; 1b pendiente; Brevo y variables en Heroku: Bloqueado — necesita a Juanma | #142, #146 | #147 |
| 0 | P-142 / P-146 | Quitar credenciales del código (Gmail, Cloudinary, Google: `cred.json`, `google.oauth.*`) | S | Parte del equipo En revisión (mismo PR que P-145 1a). Rotar/anular claves: Bloqueado — necesita a Juanma. Quedan `configVaraiblesEntorno.env`, `service-account.json`, defaults de BD e Infobip (pregunta P1) | T-001 | #147 |
| 1 | P-134 | Página de Roles y permisos por sección | M (fase 1, 2a, 2b, 2c) | Fase 1 Hecho (#160). Fases 2a y 2b Hecho (#187, #191, desplegadas el 16-dic, `V1012` aplicado). Fase 2c (Usuarios para no administradores) En revisión (PR #196, QA Apto con observaciones; 4 preguntas para Juanma en el issue) | Prerrequisito de P-121 | #160, #187, #191, #196 |
| 1 | P-138 | Mismo aspecto en todas las pantallas y accesos rápidos coherentes | L (5 bloques) | Inventario, guía de estilo y bloque 1 (pedidos) En revisión (PR #197). Bloques 2–5 pendientes | Después de P-134 2b (permisos en botones) | #197 |
| — | P-195 | Verificar en GitHub el estado real de los PR y corregir el tablero de Trello (desde la Sala) | S | Hecho (2026-12-17): todos los PR revisados fusionados; Trello corregido (informe en el issue) | — | PR de la daily |
| 1 | P-140 | Facturas fase 2: panel con total con IVA, cuota de IVA en PDF, F11/F13 | M | Hecho (2026-12-15, desplegado `f170f10`). Punto 2 (facturas antiguas): Bloqueado — necesita a Juanma | Continuación de P-133 | #186 |
| — | P-178 / P-180 / P-182 | QA obligatorio en la fusión · prueba tras desplegar · rutina lanza los workflows de la Sala | S c/u | Hecho (2026-12-14, desplegado `ceeaccc`) | — | #181, #183, #185 |
| 2 | P-146 | Fotos: Google Picker (`drive.file`) para todas las empresas y carpetas por empresa en Cloudinary | L (3 fases) | Pendiente — después de #134 | P-118 | — |
| 2 | P-126 | Activar/desactivar el SMS de pedido terminado y texto editable desde Configuración | S–M | Fase 1 En revisión (PR) — spec `specs/P-126-sms-pedido-terminado.md`; fase 2 (editor de texto, casilla por cliente) pendiente | Base de plantillas de mensajes para P-117 y P-122 | #131 |
| 3 | P-130 | Informe (PDF/Excel) de la página de Inventario | S | Esperando a Juanma — preguntas en el issue (2026-12-08) | Si es Excel, misma librería que P-119 (Apache POI) | — |
| 4 | P-121 | Roles Administrador, Tienda y Taller con permisos por sección | M | Spec escrita (2026-12-18, `specs/P-121-roles-tienda-taller.md`, 2 fases, 7 preguntas a Juanma). F1 empieza cuando entre #196 | Responde en parte a P-115; afecta a menús y seguridad | — |
| 5 | P-128 | Listas desplegables configurables desde administración | M | Spec escrita (2026-12-18, `specs/P-128-listas-configurables.md`, 5 fases, 9 preguntas a Juanma). F1 se puede empezar; F4 depende de #197 | Afecta a formularios de pedidos (metales, piezas, tipos…) | — |
| 6 | P-117 | Presupuestos: crear, imprimir (PDF) y enviar por email/WhatsApp | L (3 fases) | Pendiente | Plantillas de P-126 para WhatsApp | — |
| 7 | P-120 | Log de auditoría: accesos, navegación y acciones | L | Pendiente | Mejor después de P-121; reutilizable por P-119 | — |
| 8 | P-125 | Pedidos automáticos al proveedor por stock mínimo | M | Pendiente | Inventario y proveedores | — |
| 9 | P-119 | Contabilidad del taller: ingresos, gastos, saldo e informe trimestral | XL (4 fases) | Pendiente | Auditoría (P-120), Excel (P-130) | — |
| 10 | P-122 | Seguimiento de pedidos para el cliente por WhatsApp (web pública) | L | Pendiente | P-126 (plantillas); endpoint público como P-118 | — |
| 11 | P-118 | Web para clientes: catálogo y pedidos personalizados | L (2 fases) | Pendiente | Endpoint público y antiabuso compartidos con P-122 | — |
| 12 | P-127 | Copias de la BD: crear, descargar, exportar e importar | M | Pendiente — necesitará decisiones de Juanma (dónde se guardan las copias, acceso solo superadmin) | Toca credenciales y Heroku: no se ejecuta sin su visto bueno | — |
| 13 | P-129 | Certificación de piedras: laboratorio, envío, seguimiento y certificado | L | Pendiente | Productos y pedidos | — |
| 14 | P-123 | Guías por sección y vídeos de demostración | M | Pendiente | Al final, cuando las secciones nuevas existan | — |

## Propuestas (backlog técnico)

| ID | Prioridad | Tarea | Área | Responsable | Estado | Notas |
|---|---|---|---|---|---|---|
| T-001 | 🔴 | Sacar credenciales del repositorio (`configVaraiblesEntorno.env`, Redis y BD en `application.properties`, `cred.json`, `service-account.json`) y usar solo variables de entorno | backend | dev-backend | Bloqueado — necesita a Juanma | Antes de quitar los valores por defecto, Juanma debe confirmar que las Config Vars de Heroku están completas y rotar cada clave (BD, Redis, Cloudinary, Google, Gmail, Infobip). Si no, producción se cae. |
| T-002 | 🟠 | `Procfile` correcto (sustituye `Procfile.txt`; JAR `spring-boot-data-jpa-0.0.1-SNAPSHOT.jar`) | despliegue | dev-backend | Hecho — P-114 | Desplegado `8b05fe3` el 2026-12-07 con éxito. |
| T-003 | 🟡 | Limpieza: ficheros de `DELETE_THESE_FILES.txt`, `.exe`, `.winmd`, `dependency-reduced-pom.xml`, `COMMIT_MSG*.txt`, resúmenes antiguos | general | dev-backend | Pendiente | Comprobar que nada referencia a `ChecklistTranslation*` antes de borrar. |
| T-004 | 🟡 | `Dockerfile` usa Java 11 y el proyecto es Java 17 | despliegue | dev-backend | Pendiente | Solo relevante si se usa Render/Docker (ver T-005). |
| T-005 | 🟡 | Decidir Render (`render.yaml`, preview fallida en PR #112) y la app Heroku `young-tundra-97296` | despliegue | — | Bloqueado — necesita a Juanma | Decisión de producto/costes. |
| T-006 | 🟡 | Valorar plan Basic de Heroku (el 2026-12-06 hubo caída por H14: dyno apagado) | despliegue | — | Bloqueado — necesita a Juanma | Pago. |
| T-007 | 🟠 | Empleado fijo `List.of("Anselmo")` en `PedidoController.java:1137`: usar usuario logueado / empleados de la empresa | backend + frontend | analista → dev-backend, dev-frontend | Esperando a Juanma — P-115 | Respetar aislamiento por empresa. |
| T-008 | 🟡 | `catch` autogenerados que se tragan errores y TODO del IDE (`ClienteController:58`, `FacturaController:115`, `AlbaranController:74,230`, servicios) | backend | dev-backend | Hecho — P-116 | Registrar con logger y mostrar error útil. |
| T-009 | ⚪ | Que las sesiones en la nube puedan compilar (acceso a `jitpack.io` y `maven.google.com`) | infraestructura | — | Bloqueado — necesita a Juanma | Mientras, se verifica con GitHub Actions. Apaño encontrado el 2026-12-08: en una copia del proyecto en el scratchpad, sustituir `com.github.wstrange:googleauth` por `com.warrenstrange:googleauth:1.4.0` (Maven Central) permite ejecutar los tests aquí; el repo no se cambia. |
| T-010 | 🟡 | Al reemplazar la foto de un albarán se borra la anterior antes de copiar la nueva: si la copia falla, se pierde | backend | dev-backend | Pendiente | Detectado por el analista en P-116. |
| T-011 | 🟡 | `MvcConfig` usa la ruta Windows `C:/temp/fotos`, que no existe en Heroku | backend | dev-backend | Pendiente | Detectado en P-116. |
| T-012 | ⚪ | `ClienteServiceImpl.count()` devuelve `null` y lo llaman `MaterialController` y `ProveedoresController` | backend | dev-backend | Pendiente | Marcado `@Deprecated` en P-116; corregir aparte. |
| T-013 | ⚪ | `Pedido.fechaEnvioSms` es `DATE`: se pierde la hora del envío del SMS; pasarla a `TIMESTAMP` | BD | dev-bd | Pendiente | Detectado en P-126. |
| T-014 | 🟡 | `/configuracion` lo puede abrir cualquier usuario autenticado (solo los mensajes al cliente exigen ADMIN) | backend | dev-backend | Pendiente | Encaja en P-121 (roles). |
| T-015 | 🟡 | Al actualizar un pedido se responde `success: true` aunque falle `pedidoService.save` (el error va a un flash que no se ve) | backend + frontend | dev-backend | Pendiente | Detectado en P-126. |

