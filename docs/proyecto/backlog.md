# Backlog

Prioridad: 🔴 crítica · 🟠 alta · 🟡 media · ⚪ baja. Estados: Pendiente · En curso · En revisión (PR) · Hecho · Bloqueado.
Las tareas T-xxx son propuestas: el equipo solo las ejecuta cuando Juanma las encarga (issue con etiqueta `jefe-proyecto` o en la conversación) o pone `Aprobado por Juanma` en su estado. Las peticiones de Juanma se registran como `P-<nº issue>`.
Espejo en Trello: tablero "Taller Joyería (piscinas20)".

## Peticiones de Juanma
| ID | Petición | Estado | PR |
|---|---|---|---|
| — | (ninguna todavía) | | |

## Propuestas (backlog técnico)

| ID | Prioridad | Tarea | Área | Responsable | Estado | Notas |
|---|---|---|---|---|---|---|
| T-001 | 🔴 | Sacar credenciales del repositorio (`configVaraiblesEntorno.env`, Redis y BD en `application.properties`, `cred.json`, `service-account.json`) y usar solo variables de entorno | backend | dev-backend | Bloqueado — necesita a Juanma | Antes de quitar los valores por defecto, Juanma debe confirmar que las Config Vars de Heroku están completas y rotar cada clave (BD, Redis, Cloudinary, Google, Gmail, Infobip). Si no, producción se cae. |
| T-002 | 🟠 | `Procfile` correcto (sustituye `Procfile.txt`; JAR `spring-boot-data-jpa-0.0.1-SNAPSHOT.jar`) | despliegue | dev-backend | Pendiente | Al fusionar redepliega Heroku: comprobar que arranca. |
| T-003 | 🟡 | Limpieza: ficheros de `DELETE_THESE_FILES.txt`, `.exe`, `.winmd`, `dependency-reduced-pom.xml`, `COMMIT_MSG*.txt`, resúmenes antiguos | general | dev-backend | Pendiente | Comprobar que nada referencia a `ChecklistTranslation*` antes de borrar. |
| T-004 | 🟡 | `Dockerfile` usa Java 11 y el proyecto es Java 17 | despliegue | dev-backend | Pendiente | Solo relevante si se usa Render/Docker (ver T-005). |
| T-005 | 🟡 | Decidir Render (`render.yaml`, preview fallida en PR #112) y la app Heroku `young-tundra-97296` | despliegue | — | Bloqueado — necesita a Juanma | Decisión de producto/costes. |
| T-006 | 🟡 | Valorar plan Basic de Heroku (el 2026-12-06 hubo caída por H14: dyno apagado) | despliegue | — | Bloqueado — necesita a Juanma | Pago. |
| T-007 | 🟠 | Empleado fijo `List.of("Anselmo")` en `PedidoController.java:1137`: usar usuario logueado / empleados de la empresa | backend + frontend | analista → dev-backend, dev-frontend | Pendiente | Respetar aislamiento por empresa. |
| T-008 | 🟡 | `catch` autogenerados que se tragan errores y TODO del IDE (`ClienteController:58`, `FacturaController:115`, `AlbaranController:74,230`, servicios) | backend | dev-backend | Pendiente | Registrar con logger y mostrar error útil. |
| T-009 | ⚪ | Que las sesiones en la nube puedan compilar (acceso a `jitpack.io` y `maven.google.com`) | infraestructura | — | Bloqueado — necesita a Juanma | Mientras, se verifica con GitHub Actions. |
