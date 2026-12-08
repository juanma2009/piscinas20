# Backlog

Prioridad: 🔴 crítica · 🟠 alta · 🟡 media · ⚪ baja. Estados: Pendiente · En curso · En revisión (PR) · Hecho · Bloqueado.
Las tareas T-xxx son propuestas: el equipo solo las ejecuta cuando Juanma las encarga (issue con etiqueta `jefe-proyecto` o en la conversación) o pone `Aprobado por Juanma` en su estado. Las peticiones de Juanma se registran como `P-<nº issue>`.
Espejo en Trello: tablero "Taller Joyería (piscinas20)".

## Peticiones de Juanma
_Actualizado: 2026-12-07 tarde. Hay 17 peticiones abiertas (#114–#130)._
Tamaño: S (1 PR) · M (2–3 PR) · L (3–4 PR) · XL (4 o más PR).
La columna "Orden" es la **propuesta del jefe de proyecto**. Manda la que diga Juanma: si no indica otra cosa, se trabaja en este orden.

| Orden | ID | Petición | Tamaño | Estado | Depende de / relación | PR |
|---|---|---|---|---|---|---|
| — | P-114 | Procfile correcto para Heroku (T-002) | S | En revisión (PR) | — | #124 |
| — | P-116 | No ocultar errores en clientes, facturas y albaranes (T-008) | S | En revisión (PR) — spec `specs/P-116-no-ocultar-errores.md` | — | #124 |
| 1 | P-115 | Empleado del pedido: usuario logueado en vez de "Anselmo" (T-007) | S | Esperando a Juanma — 2 preguntas en el issue (spec `specs/P-115-empleado-pedido.md`) | Relacionado con P-121 (roles) | — |
| 2 | P-126 | Activar/desactivar el SMS de pedido terminado y texto editable desde Configuración | S–M | Pendiente | Base de plantillas de mensajes para P-117 y P-122 | — |
| 3 | P-130 | Informe (PDF/Excel) de la página de Inventario | S | Pendiente | Si es Excel, misma librería que P-119 (Apache POI) | — |
| 4 | P-121 | Roles Administrador, Tienda y Taller con permisos por sección | M | Pendiente | Responde en parte a P-115; afecta a menús y seguridad | — |
| 5 | P-128 | Listas desplegables configurables desde administración | M | Pendiente | Afecta a formularios de pedidos (metales, piezas, tipos…) | — |
| 6 | P-117 | Presupuestos: crear, imprimir (PDF) y enviar por email/WhatsApp | L (3 fases + fase 4 opcional) | Esperando a Juanma — spec `specs/P-117-presupuestos.md`; D1 (estados y validez) y D5 (líneas) bloquean la fase 1; preguntas en el issue (2026-12-08) | Fase 1 independiente de #131; fases 3 y 4 dependen de #131 (plantillas, `PedidoController`) | — |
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
| T-001 | 🔴 | Sacar credenciales del repositorio (`configVaraiblesEntorno.env`, Redis y BD en `application.properties`, `cred.json`, `service-account.json`) y usar solo variables de entorno | backend | dev-backend | Bloqueado — necesita a Juanma | Antes de quitar los valores por defecto, Juanma debe confirmar que las Config Vars de Heroku están completas y rotar cada clave (BD, Redis, Cloudinary, Google, Gmail, Infobip). Si no, producción se cae. Detectado el 2026-12-08 (spec P-117): `application-dev.properties:71-72` lleva como valor por defecto de `MAIL_USER`/`MAIL_PASS` una cuenta de Gmail y su contraseña de aplicación en claro; conviene rotarla antes de la fase 2 de P-117. |
| T-002 | 🟠 | `Procfile` correcto (sustituye `Procfile.txt`; JAR `spring-boot-data-jpa-0.0.1-SNAPSHOT.jar`) | despliegue | dev-backend | En revisión (PR) — P-114 | Al fusionar redepliega Heroku: comprobar que arranca. |
| T-003 | 🟡 | Limpieza: ficheros de `DELETE_THESE_FILES.txt`, `.exe`, `.winmd`, `dependency-reduced-pom.xml`, `COMMIT_MSG*.txt`, resúmenes antiguos | general | dev-backend | Pendiente | Comprobar que nada referencia a `ChecklistTranslation*` antes de borrar. |
| T-004 | 🟡 | `Dockerfile` usa Java 11 y el proyecto es Java 17 | despliegue | dev-backend | Pendiente | Solo relevante si se usa Render/Docker (ver T-005). |
| T-005 | 🟡 | Decidir Render (`render.yaml`, preview fallida en PR #112) y la app Heroku `young-tundra-97296` | despliegue | — | Bloqueado — necesita a Juanma | Decisión de producto/costes. |
| T-006 | 🟡 | Valorar plan Basic de Heroku (el 2026-12-06 hubo caída por H14: dyno apagado) | despliegue | — | Bloqueado — necesita a Juanma | Pago. |
| T-007 | 🟠 | Empleado fijo `List.of("Anselmo")` en `PedidoController.java:1137`: usar usuario logueado / empleados de la empresa | backend + frontend | analista → dev-backend, dev-frontend | Esperando a Juanma — P-115 | Respetar aislamiento por empresa. |
| T-008 | 🟡 | `catch` autogenerados que se tragan errores y TODO del IDE (`ClienteController:58`, `FacturaController:115`, `AlbaranController:74,230`, servicios) | backend | dev-backend | En revisión (PR) — P-116 | Registrar con logger y mostrar error útil. |
| T-009 | ⚪ | Que las sesiones en la nube puedan compilar (acceso a `jitpack.io` y `maven.google.com`) | infraestructura | — | Bloqueado — necesita a Juanma | Mientras, se verifica con GitHub Actions. |
| T-010 | 🟡 | Al reemplazar la foto de un albarán se borra la anterior antes de copiar la nueva: si la copia falla, se pierde | backend | dev-backend | Pendiente | Detectado por el analista en P-116. |
| T-011 | 🟡 | `MvcConfig` usa la ruta Windows `C:/temp/fotos`, que no existe en Heroku | backend | dev-backend | Pendiente | Detectado en P-116. |
| T-012 | ⚪ | `ClienteServiceImpl.count()` devuelve `null` y lo llaman `MaterialController` y `ProveedoresController` | backend | dev-backend | Pendiente | Marcado `@Deprecated` en P-116; corregir aparte. |
