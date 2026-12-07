# Estado del proyecto

_Última actualización: 2026-12-07 (puesta en marcha del equipo de agentes)._

## Resumen
- **master**: `b647484` — CI "Compilar y testear" en verde (2026-12-04).
- **Producción**: Heroku app `taller`, desplegada `b647484` con éxito. El 2026-12-06 estuvo caída por H14 (sin dyno web); Juanma encendió el dyno y vuelve a funcionar.
- **Backlog**: 9 tareas — 0 hechas, 5 pendientes, 4 bloqueadas esperando a Juanma.

## Módulos implementados
Clientes y pedidos (fotos, comentarios, PDF) · Citas con historial · Albaranes y facturas (numeración por empresa, snapshot) · Inventario y stock por lotes · Producción y checklists · Proveedores, gastos y balance · Dashboard de gestión (KPIs, Chart.js) · Multiempresa (tenant, suscripciones, superadmin, incidencias) · Gestores (envío trimestral) · Usuarios, roles, Magic Link, 2FA TOTP/SMS, Google OAuth · Google Drive, notificaciones, soporte · CI en GitHub Actions + auto-deploy Heroku.

## Riesgos
1. 🔴 Credenciales reales en el repositorio y en su historial (T-001).
2. 🟠 Arranque en Heroku dependiente de la configuración automática (T-002) y dyno Eco que se puede apagar (T-006).
3. 🟡 Errores silenciados en `catch` vacíos (T-008).

## Próximo hito
**Hito 1 — Base sana**: T-002, T-003, T-007, T-008 hechos y T-001 desbloqueado por Juanma.
