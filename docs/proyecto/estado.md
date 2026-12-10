# Estado del proyecto

_Última actualización: 2026-12-08 (daily)._

## Resumen
- **master**: `8b05fe3` (PR #124 fusionado) — CI "Compilar y testear" en verde (2026-12-07).
- **Producción**: Heroku app `taller`, desplegada `8b05fe3` con éxito (2026-12-07 16:22 UTC), ya con el `Procfile` correcto (T-002).
- **Peticiones de Juanma**: 16 registradas (#114–#130) — 2 hechas (P-114, P-116), 1 en revisión (P-126 fase 1, PR del 2026-12-08), 2 esperando respuesta (P-115, P-130), 11 en cola con orden propuesto en `backlog.md`.
- **Backlog técnico**: 15 tareas — 2 hechas (T-002, T-008), 1 esperando a Juanma, 8 pendientes, 4 bloqueadas.

## Módulos implementados
Clientes y pedidos (fotos, comentarios, PDF) · Citas con historial · Albaranes y facturas (numeración por empresa, snapshot) · Inventario y stock por lotes · Producción y checklists · Proveedores, gastos y balance · Dashboard de gestión (KPIs, Chart.js) · Multiempresa (tenant, suscripciones, superadmin, incidencias) · Gestores (envío trimestral) · Usuarios, roles, Magic Link, 2FA TOTP/SMS, Google OAuth · Google Drive, notificaciones, soporte · CI en GitHub Actions + auto-deploy Heroku.

## Riesgos
1. 🔴 Credenciales reales en el repositorio y en su historial (T-001).
2. 🟠 Dyno Eco que se puede apagar (T-006).
3. 🟡 Al guardar un pedido se responde éxito aunque falle el guardado (T-015); `/configuracion` abierto a cualquier usuario (T-014, se resuelve con P-121).

## Próximo hito
**Hito 1 — Base sana**: T-002 y T-008 hechos; faltan T-007/P-115 (esperando a Juanma), T-003 y T-001 (bloqueado).
**En curso**: P-126 (SMS configurable) — fase 1 en revisión, fase 2 (editor del texto y casilla por cliente) en la próxima daily.
**Hito 2 — Nuevas secciones**: Presupuestos (P-117), Web de clientes (P-118) y Contabilidad (P-119), por fases y un PR por fase.
