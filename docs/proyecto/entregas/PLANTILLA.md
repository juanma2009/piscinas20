# Entrega P-<nº issue> · <título del encargo>

- **Agente:** <nombre del agente> · **Fecha:** AAAA-MM-DD · **Rama / PR:** <rama> / #<nº>
- **Issue:** #<nº> · **Spec:** docs/proyecto/specs/P-<nº>-<slug>.md

## 1. Análisis
Qué se pedía, qué se ha hecho y por qué así. Decisiones tomadas, alternativas descartadas y lo que queda fuera.

## 2. Diagrama de flujo de datos
```mermaid
flowchart LR
  U[Usuario / rol] -->|acción| C[Controlador]
  C --> S[Servicio]
  S -->|consulta filtrada por empresa| R[(Repositorio / tabla)]
  S --> X[Servicio externo, si lo hay]
  S --> V[Vista / respuesta]
```
Explica en 2-4 líneas el recorrido de los datos y dónde se aplica el aislamiento por empresa y los permisos.

## 3. Cambios
| Fichero | Qué cambia |
|---|---|

Pasos manuales en producción (variables de entorno, datos a corregir antes de que un script pueda aplicarse): <ninguno / lista>. Los scripts de `db/migration/` se aplican solos en la fase release de Heroku (P-166); no son un paso manual.

## 4. Pruebas automáticas
Tests añadidos o cambiados y resultado (local o CI).

## 5. Plan de pruebas para QA
Casos que el agente `qa-tester` debe comprobar, uno por criterio de aceptación:

| # | Rol / usuario | Pasos | Resultado esperado |
|---|---|---|---|
| 1 | | | |

Casos límite y de error, y comprobación de que otra empresa no ve los datos.

## 6. Cómo ha quedado (para el jefe de proyecto)
Resumen de 3-5 líneas: estado, riesgos y qué falta.
