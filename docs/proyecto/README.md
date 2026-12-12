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
| QA tester | `.claude/agents/qa-tester.md` | Prueba cada encargo, busca fallos y emite el informe de QA. |
| Consultor funcional | `.claude/agents/consultor-funcional.md` | Configuración según el negocio del taller, flujos reales y guías de uso. |
| Customer Success | `.claude/agents/customer-success.md` | Acompañamiento tras la entrega, preguntas frecuentes, onboarding y demostraciones. |

Cada encargo terminado deja su **documento de entrega** en `entregas/` (análisis, diagrama de flujo de datos, pruebas y plan de QA). Flujo: analista → desarrolladores → **QA** → PR → (fusión de Juanma) → **consultor funcional** y **customer success**.

El jefe de proyecto trabaja **hasta 3 encargos en paralelo por daily**, cada uno en su propia copia del repositorio (worktree), su rama y su PR, siguiendo el orden de prioridad de Juanma. Si hay 4 o más PR esperando revisión, no abre más hasta que se revisen.

El jefe de proyecto se ejecuta como sesión principal (no como subagente) porque es quien lanza a los demás.

**Dueño del producto: Juanma.** Revisa y **aprueba** los pull requests (comenta `aprobado` en el PR o pulsa «✔ Aprobar» en la Sala del equipo; si tiene pasos manuales en producción, `aprobado, hecho`; los scripts SQL ya no son paso manual: se aplican solos al desplegar, P-166) y el workflow «Fusión automática» los fusiona de uno en uno; Marta vigila cada despliegue (ver «Flujo de aprobación»). Juanma decide prioridades y es el único que cambia Heroku, claves y pagos. El jefe de proyecto puede consultar Heroku en solo lectura (ver el skill `jefe-proyecto`).

## Cómo pedirle cosas al jefe de proyecto
El jefe de proyecto **solo trabaja en lo que Juanma le encarga**; él lo traslada al analista y a los desarrolladores.
- **Desde el móvil o la web (recomendado)**: abre un issue en GitHub con la etiqueta **`jefe-proyecto`** y escribe lo que quieres en lenguaje normal. En la siguiente daily lo recoge, comenta el avance en el issue y abre un PR con `Closes #N`. Para aclarar o cambiar algo, comenta en el mismo issue.
- **En una sesión de Claude Code**: `/jefe-proyecto <lo que quieres>`.
- Para que haga una tarea del backlog: "Haz T-002" (issue o conversación).

Si no hay encargos, la daily solo verifica, documenta y te propone qué hacer después.

## Sala del equipo
Página «Sala del equipo» en claude.ai: cada agente en su mesa, la pizarra con las tareas y un chat con el jefe de proyecto. Lee el estado del tablero de Trello «Taller Joyería (piscinas20)» (botón **Actualizar la sala**) y los encargos que envíes desde el chat se crean en la lista **📥 Encargos nuevos**, que la daily convierte en issues de GitHub. Las **urgentes** (p. ej. una decisión de una reunión de urgencia, con `urgente: sí`) no esperan a la daily: el workflow «Urgentes de la Sala» las convierte en issue (`jefe-proyecto`, `urgente`, `desde-sala`) en 10 minutos y la rutina horaria del jefe de proyecto lanza al agente responsable ([guía](../guias/urgentes-sala.md)).

## Daily
- Automática de **lunes a viernes, a las 7:20 (Europe/Madrid)**. Corre en una sesión nueva de Claude Code en la nube, con acceso al Trello de Juanma para recoger los encargos de la sala y dejarla al día.
- Manual: en Claude Code, `/jefe-proyecto` (o "haz la daily").
- Resultado: `dailies/AAAA-MM-DD.md`, backlog y estado actualizados, comentarios en los issues de tus peticiones y un pull request a `master` con el trabajo del día.

## Flujo de una tarea
Petición de Juanma → `Pendiente` → (analista) spec en `specs/` → `En curso` (devs) → `En revisión` (PR abierto, CI en verde) → `Hecho` (PR aprobado por Juanma, fusionado por el workflow «Fusión automática» y CI de `master` en verde).

## Flujo de aprobación y fusión (P-167)
1. El PR está en «🔍 En revisión» con CI «Compilar y testear» en verde y QA hecho.
2. Juanma aprueba: comentario que empieza por `aprobado` en el PR, revisión APPROVED o botón «✔ Aprobar» de la Sala (comentario en la tarjeta de Trello). Con pasos manuales en producción: `aprobado, hecho`.
3. `.github/workflows/fusion-automatica.yml` (al comentar, al revisar y cada 10 min) comprueba la aprobación (de `juanma2009`, sin el pie de Claude, posterior al último commit de código), conflictos, rama al día con `master` (la pone al día si hace falta), CI verde del PR y de `master`, y fusiona con `merge` de uno en uno siguiendo la **cola de fusión** (urgentes → «Depende de #N» → infraestructura → scripts de BD por versión → número de encargo) y solo con el último despliegue de Heroku correcto. Cada PR muestra su posición en un comentario que se actualiza. Si algo lo impide, lo comenta una vez en el PR.
4. Tras fusionar: comentario en el PR, CI de `master` (lanzado por el workflow si no hay `FUSION_TOKEN`), despliegue de Heroku y tarjeta a «✅ Hecho» (si hay secretos de Trello).
5. Marta vigila el CI de `master` y el despliegue; si fallan, prepara el arreglo o la reversión para que Juanma lo apruebe.

Detalle, secretos opcionales (`FUSION_TOKEN`, `TRELLO_KEY`, `TRELLO_TOKEN`, variable `TRELLO_BOARD_ID`) y cómo comprobar el modo activo: [docs/guias/fusion-automatica.md](../guias/fusion-automatica.md).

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
| `entregas/` | Documento de entrega de cada encargo, con el informe de QA | Desarrolladores y QA |
| `../guias/` | Guías de uso, novedades, preguntas frecuentes y guiones de demostración | Consultor funcional y Customer Success |

## Variables de entorno (local y Heroku)
Ninguna credencial se escribe en el repositorio (P-142, P-145): los `.properties` solo llevan `${VARIABLE:}` sin valor por defecto.
- **Lista de nombres**: `.env.example` en la raíz (sin valores).
- **En local**: copia `.env.example` a `.env` (está en `.gitignore`) y rellena tus valores; cárgalas en la configuración de ejecución del IDE (IntelliJ: *Run configuration → Environment variables*, o el plugin EnvFile) o exportándolas en la terminal antes de `mvn spring-boot:run`.
- **En Heroku**: las pone Juanma con `heroku config:set` (nadie las copia en issues, PR ni documentos).
- Sin `MAIL_*`, `CLOUDINARY_*` o `GOOGLE_OAUTH_*` la aplicación arranca igual: el correo y Cloudinary quedan "sin configurar" con un aviso en el log, y el alta de usuarios funciona con "Copiar enlace de activación".
- Correo: `MAIL_FROM` es la dirección remitente verificada en el proveedor (Brevo) y es distinta de `MAIL_USER` (login SMTP). `MAIL_FROM_NAME` es opcional.

## Verificar
- `mvn -B -ntp test` compila y ejecuta los tests con H2 en memoria (no necesita base de datos real).
- Maven necesita acceso a `jitpack.io` (dependencia `com.github.wstrange:googleauth`) y a `maven.google.com`. En las sesiones en la nube con red limitada esos hosts pueden estar bloqueados: entonces la verificación se hace con el CI de GitHub Actions (`.github/workflows/ci.yml`, job "Compilar y testear") sobre la rama o el PR.
- El despliegue a Heroku solo ocurre al fusionar en `master` y con el CI en verde.
