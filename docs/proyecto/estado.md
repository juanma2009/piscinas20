# Estado del proyecto

_Última actualización: 2026-12-07 tarde (primeras peticiones de Juanma)._

## Resumen
- **master**: `ab9b679` — CI "Compilar y testear" en verde (2026-12-07).
- **Producción**: Heroku app `taller`, desplegada `ab9b679` con éxito (2026-12-07). El 2026-12-06 estuvo caída por H14 (sin dyno web); Juanma encendió el dyno y vuelve a funcionar.
- **Peticiones de Juanma**: 6 abiertas (#114–#119) — 2 en revisión (P-114, P-116), 1 esperando respuesta (P-115), 3 en cola (P-117 Presupuestos, P-118 Web clientes, P-119 Contabilidad).
- **Backlog técnico**: 12 tareas — 0 hechas, 2 en revisión, 1 esperando a Juanma, 5 pendientes, 4 bloqueadas.

## Módulos implementados
Clientes y pedidos (fotos, comentarios, PDF) · Citas con historial · Albaranes y facturas (numeración por empresa, snapshot) · Inventario y stock por lotes · Producción y checklists · Proveedores, gastos y balance · Dashboard de gestión (KPIs, Chart.js) · Multiempresa (tenant, suscripciones, superadmin, incidencias) · Gestores (envío trimestral) · Usuarios, roles, Magic Link, 2FA TOTP/SMS, Google OAuth · Google Drive, notificaciones, soporte · CI en GitHub Actions + auto-deploy Heroku.

## Riesgos
1. 🔴 Credenciales reales en el repositorio y en su historial (T-001).
2. 🟠 Arranque en Heroku dependiente de la configuración automática (T-002) y dyno Eco que se puede apagar (T-006).
3. 🟡 Errores silenciados en `catch` vacíos (T-008).

## Próximo hito
**Hito 1 — Base sana**: T-002 y T-008 en revisión; faltan T-007 (esperando a Juanma), T-003 y T-001 (bloqueado).
**Hito 2 — Nuevas secciones**: Presupuestos (P-117), Web de clientes (P-118) y Contabilidad (P-119), por fases y un PR por fase.
