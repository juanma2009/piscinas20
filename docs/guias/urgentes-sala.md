# Urgentes de la Sala: de la decisión al PR sin esperar a la daily (encargo #175)

Cuando en una **reunión de urgencia** de la Sala del equipo Juanma decide una opción, el agente que corresponde se pone con ella en la hora siguiente, sin esperar a la daily del día siguiente.

> El workflow solo funciona cuando está en `master`. Este PR cambia `.github/workflows`, así que Juanma lo fusiona a mano.

## Qué pasa, paso a paso
1. **Sala** (botón «Decidir opción N»): crea una tarjeta en **📥 Encargos nuevos** con `urgente: sí`, `agente: <responsable>`, `origen: reunión de urgencia` y la decisión. La tarjeta la crea la cuenta de Trello de Juanma.
2. **Workflow «Urgentes de la Sala»** (`.github/workflows/urgentes-sala.yml`, cada 10 minutos):
   - lee las tarjetas de «📥 Encargos nuevos» que son urgentes (`urgente: sí` o `urgente: si` en la descripción, o el nombre empieza por «URGENTE») y que **no** tienen la línea `issue:`;
   - comprueba que la tarjeta la creó un **administrador del tablero** (Juanma). Si no, la ignora y lo anota en el resumen de la ejecución;
   - crea un issue: el título es el nombre de la tarjeta, y el cuerpo lleva la descripción (la decisión), «Agente responsable», el enlace a la tarjeta y un marcador oculto `<!-- desde-sala:<id> -->`. Lleva las etiquetas `jefe-proyecto`, `urgente` y `desde-sala`, que se crean solas si no existen;
   - escribe `issue: N` en la descripción de la tarjeta, la mueve arriba del todo en **➡️ Siguiente** y comenta en ella «Issue #N creado; lo atiende el equipo en la próxima hora».
   - Si una ejecución anterior creó el issue pero no llegó a actualizar la tarjeta, la siguiente encuentra el issue por el marcador y solo actualiza la tarjeta, sin crear otro issue.
3. **Rutina de urgentes** del jefe de proyecto (cada hora en horario laboral): toma el issue, comenta «En curso: lo hace …», lanza al agente responsable y abre un PR con `Closes #N` y la etiqueta `urgente`.
4. **Juanma aprueba** el PR. La fusión automática lo pone el primero de la cola, porque es urgente.

## Qué necesita (los mismos secretos que la fusión automática)
En el repositorio → **Settings** → **Secrets and variables** → **Actions**:
- Secretos `TRELLO_KEY` y `TRELLO_TOKEN` (del token de la cuenta de Juanma, con lectura y escritura).
- Variable `TRELLO_BOARD_ID`: el código del tablero «Taller Joyería (piscinas20)».

Los pasos para crearlos están en [fusion-automatica.md](fusion-automatica.md#trello-opcional-aprobar-desde-la-sala-del-equipo). Nunca pegues los valores en issues, PR ni documentos. **Sin ellos, el workflow termina en verde sin hacer nada** y lo dice en el resumen de la ejecución.

El workflow usa el token de Actions (`GITHUB_TOKEN`) con solo dos permisos: `contents: read`, para descargar el script, e `issues: write`, para crear issues y etiquetas. No necesita `FUSION_TOKEN`.

## Lanzarlo a mano y comprobar
El cron de GitHub puede retrasarse o saltarse ejecuciones, sobre todo en repositorios con poca actividad. Para lanzarlo ya:
1. GitHub → pestaña **Actions** → «Urgentes de la Sala» → **Run workflow** → rama `master`.
2. Marca **Simulacro** si solo quieres ver qué haría: no crea issues ni toca Trello.
3. Abre la ejecución: el **resumen** dice cuántas tarjetas urgentes ha visto, qué issues ha creado y cuáles ha ignorado (y por qué).

Lo mismo vale para «Fusión automática» (Actions → «Fusión automática» → Run workflow).

## Seguridad
- Solo cuentan las tarjetas creadas por un administrador del tablero, es decir, la cuenta de Juanma. Los agentes usan esa misma cuenta de Trello, pero no crean tarjetas urgentes en «📥 Encargos nuevos».
- El jefe de proyecto solo acepta issues `desde-sala` abiertos por `github-actions[bot]` con el marcador `desde-sala`, además de los de `juanma2009`.
- El texto de la tarjeta se copia al issue como texto: no se ejecuta nada. Las credenciales de Trello van en una cabecera, nunca en la URL ni en los logs.
- El workflow no descarga código de ningún PR: solo `.github/scripts` de la rama por defecto.
- Nada de esto fusiona: la fusión sigue necesitando la aprobación de Juanma.

## Si algo va mal
- No aparece el issue: lanza el workflow a mano y mira el resumen. Puede que falten los secretos, que la tarjeta no la creara Juanma, que no tenga `urgente: sí` o que ya tenga `issue:`.
- Se ha creado por error: cierra el issue y archiva la tarjeta. No se vuelve a crear, porque la tarjeta ya tiene `issue: N`.
- Desactivarlo: Actions → «Urgentes de la Sala» → «…» → **Disable workflow**.

## El cron puede retrasarse (P-182)
El `schedule` de GitHub (`*/10`) es de mejor esfuerzo y en la práctica casi no se ejecuta. Por eso la rutina horaria del jefe de proyecto lanza este workflow con `workflow_dispatch` (`gh api -X POST repos/juanma2009/piscinas20/actions/workflows/urgentes-sala.yml/dispatches -f ref=master`) al empezar; el cron queda como respaldo. Si necesitas la lectura de urgentes ya, lánzalo a mano: Actions → workflow → Run workflow.
