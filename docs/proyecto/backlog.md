# Backlog

Prioridad: 🔴 crítica · 🟠 alta · 🟡 media · ⚪ baja. Estados: Pendiente · En curso · En revisión (PR) · Hecho · Bloqueado.
Las tareas T-xxx son propuestas: el equipo solo las ejecuta cuando Juanma las encarga (issue con etiqueta `jefe-proyecto` o en la conversación) o pone `Aprobado por Juanma` en su estado. Las peticiones de Juanma se registran como `P-<nº issue>`.
Espejo en Trello: tablero "Taller Joyería (piscinas20)".

## Peticiones de Juanma
| ID | Petición | Estado | PR |
|---|---|---|---|
| P-114 | Procfile correcto para Heroku (T-002) | En revisión (PR) | #124 |
| P-115 | Empleado del pedido: usuario logueado en vez de "Anselmo" (T-007) | Esperando a Juanma — 2 preguntas en el issue (spec `specs/P-115-empleado-pedido.md`) | — |
| P-116 | No ocultar errores en clientes, facturas y albaranes (T-008) | En revisión (PR) — spec `specs/P-116-no-ocultar-errores.md` | ver daily 2026-12-07 |
| P-117 | Presupuestos: crear, imprimir y enviar por email/WhatsApp (3 fases) | Pendiente — en cola | — |
| P-118 | Web para clientes: catálogo y pedidos personalizados (2 fases) | Pendiente — en cola | — |
| P-119 | Contabilidad del taller: ingresos, gastos, saldo e informe trimestral (4 fases) | Pendiente — en cola | — |
| P-120 | Log de auditoría: quién entra, dónde, qué hace y cuándo | Pendiente — en cola | — |
| P-121 | Roles Administrador, Tienda y Taller con permisos por sección | Pendiente — en cola | Relacionado con P-115 (qué usuarios cuentan como empleados). |
| P-122 | Seguimiento de pedidos para el cliente por WhatsApp | Pendiente — en cola | Relacionado con P-117 (envío por WhatsApp). |
| P-123 | Guías básicas de cada sección y vídeos de demostración | Pendiente — en cola | — |

## Propuestas (backlog técnico)

| ID | Prioridad | Tarea | Área | Responsable | Estado | Notas |
|---|---|---|---|---|---|---|
| T-001 | 🔴 | Sacar credenciales del repositorio (`configVaraiblesEntorno.env`, Redis y BD en `application.properties`, `cred.json`, `service-account.json`) y usar solo variables de entorno | backend | dev-backend | Bloqueado — necesita a Juanma | Antes de quitar los valores por defecto, Juanma debe confirmar que las Config Vars de Heroku están completas y rotar cada clave (BD, Redis, Cloudinary, Google, Gmail, Infobip). Si no, producción se cae. |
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
