# Proyecto Taller Joyería — documentación de gestión

Aplicación SaaS multiempresa para la gestión de talleres de joyería (pedidos, clientes, citas, facturación, inventario, producción). Repositorio `juanma2009/piscinas20`; producción en Heroku (app `taller`, https://taller-92fe56841c15.herokuapp.com/).

## Equipo de agentes (Claude Code)
| Rol | Dónde | Qué hace |
|---|---|---|
| Jefe de proyecto | `.claude/skills/jefe-proyecto/SKILL.md` (`/jefe-proyecto`) | Daily, prioriza, delega, verifica, documenta, abre PR. |
| Analista | `.claude/agents/analista.md` | Specs con criterios de aceptación y reparto por área. |
| Dev BD | `.claude/agents/dev-bd.md` | PostgreSQL/H2, JPA, entidades, scripts SQL. |
| Dev backend | `.claude/agents/dev-backend.md` | Backend generalista: Java 17, Spring Boot, servicios, REST, tests. |
| Dev backend seguridad | `.claude/agents/dev-backend-seguridad.md` | Spring Security, roles, multiempresa, auditoría, enlaces públicos, copias. |
| Dev backend integraciones | `.claude/agents/dev-backend-integraciones.md` | Email, SMS/WhatsApp, PDF/Excel/CSV, Google, Cloudinary, transportistas, tareas programadas. |
| Dev frontend | `.claude/agents/dev-frontend.md` | Frontend generalista: Thymeleaf, Bootstrap 4, jQuery, JS/CSS. |
| Dev frontend listados | `.claude/agents/dev-frontend-listados.md` | Listados, filtros plegables, accesos directos, configuración, aspecto uniforme. |
| Dev frontend web pública | `.claude/agents/dev-frontend-web-publica.md` | Páginas para clientes finales: catálogo, pedidos web, seguimiento. |

El jefe de proyecto trabaja **hasta 3 encargos en paralelo por daily**, cada uno en su propia copia del repositorio (worktree), su rama y su PR, siguiendo el orden de prioridad de Juanma. Si hay 4 o más PR esperando revisión, no abre más hasta que se revisen.

El jefe de proyecto se ejecuta como sesión principal (no como subagente) porque es quien lanza a los demás.

**Dueño del producto: Juanma.** Revisa y fusiona los pull requests, decide prioridades y es el único que toca Heroku, claves y pagos.

## Cómo pedirle cosas al jefe de proyecto
El jefe de proyecto **solo trabaja en lo que Juanma le encarga**; él lo traslada al analista y a los desarrolladores.
- **Desde el móvil o la web (recomendado)**: abre un issue en GitHub con la etiqueta **`jefe-proyecto`** y escribe lo que quieres en lenguaje normal. En la siguiente daily lo recoge, comenta el avance en el issue y abre un PR con `Closes #N`. Para aclarar o cambiar algo, comenta en el mismo issue.
- **En una sesión de Claude Code**: `/jefe-proyecto <lo que quieres>`.
- Para que haga una tarea del backlog: "Haz T-002" (issue o conversación).

Si no hay encargos, la daily solo verifica, documenta y te propone qué hacer después.

## Sala del equipo
Página «Sala del equipo» en claude.ai: cada agente en su mesa, la pizarra con las tareas y un chat con el jefe de proyecto. Lee el estado del tablero de Trello «Taller Joyería (piscinas20)» (botón **Actualizar la sala**) y los encargos que envíes desde el chat se crean en la lista **📥 Encargos nuevos**, que la daily convierte en issues de GitHub.

## Daily
- Automática de **lunes a viernes, a las 7:20 (Europe/Madrid)**. Corre en una sesión nueva de Claude Code en la nube, con acceso al Trello de Juanma para recoger los encargos de la sala y dejarla al día.
- Manual: en Claude Code, `/jefe-proyecto` (o "haz la daily").
- Resultado: `dailies/AAAA-MM-DD.md`, backlog y estado actualizados, comentarios en los issues de tus peticiones y un pull request a `master` con el trabajo del día.

## Flujo de una tarea
Petición de Juanma → `Pendiente` → (analista) spec en `specs/` → `En curso` (devs) → `En revisión` (PR abierto, CI en verde) → `Hecho` (PR fusionado por Juanma y CI de `master` en verde).

## Documentos
| Fichero | Contenido | Lo actualiza |
|---|---|---|
| `estado.md` | Estado general, módulos, riesgos, próximo hito | Jefe de proyecto |
| `backlog.md` | Tareas priorizadas con estado y responsable | Jefe de proyecto |
| `arquitectura.md` | Tecnologías y estructura | Jefe de proyecto / devs |
| `bd.md` | Modelo de datos y scripts | dev-bd |
| `backend.md` | Servicios, controladores, configuración | dev-backend |
| `frontend.md` | Pantallas, plantillas, JS | dev-frontend |
| `specs/` | Especificaciones de tareas | Analista |
| `dailies/` | Una acta por día laborable | Jefe de proyecto |

## Verificar
- `mvn -B -ntp test` compila y ejecuta los tests con H2 en memoria (no necesita base de datos real).
- Maven necesita acceso a `jitpack.io` (dependencia `com.github.wstrange:googleauth`) y a `maven.google.com`. En las sesiones en la nube con red limitada esos hosts pueden estar bloqueados: entonces la verificación se hace con el CI de GitHub Actions (`.github/workflows/ci.yml`, job "Compilar y testear") sobre la rama o el PR.
- El despliegue a Heroku solo ocurre al fusionar en `master` y con el CI en verde.
