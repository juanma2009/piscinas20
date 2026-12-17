# Estado del proyecto

_Última actualización: 2026-12-16 (daily)._

## Resumen
- **master**: `f170f10` (PR #186, P-140) — CI en verde (2026-12-15).
- **Producción**: Heroku app `taller`, desplegada `f170f10` con éxito (2026-12-15 07:39 UTC); «Prueba tras el despliegue» en verde.
- **PR de encargos esperando a Juanma**: #187 (P-134 fase 2a), #190 (P-189, Heroku en solo lectura) y #191 (P-134 fase 2b, depende de #187); documentación #188 y el de la daily del 16-dic. Dependabot: #105, #107, #108, #109.
- **Desde el 10 dic** se han fusionado y desplegado, entre otros, P-115, P-118 F1, P-120 F1, P-126 F1 y F2, P-130 F1, P-134 F1, P-136, P-139, P-140, P-145 1a y 1b, P-165, P-166, P-167, P-175, P-178, P-180 y P-182.
- **Verificación**: Maven no descarga dependencias en las sesiones en la nube (T-009); se verifica con GitHub Actions.

## Módulos implementados
Clientes y pedidos (fotos, comentarios, PDF) · Citas con historial · Albaranes y facturas (numeración por empresa, snapshot) · Inventario y stock por lotes · Producción y checklists · Proveedores, gastos y balance · Dashboard de gestión (KPIs, Chart.js) · Multiempresa (tenant, suscripciones, superadmin, incidencias) · Gestores (envío trimestral) · Usuarios, roles, Magic Link, 2FA TOTP/SMS, Google OAuth · Google Drive, notificaciones, soporte · CI en GitHub Actions + auto-deploy Heroku.

## Riesgos
1. 🔴 Credenciales reales en el repositorio y en su historial (T-001, #142, #146). El PR de P-145 1a quita las de Gmail, Cloudinary y Google; quedan BD, Infobip, `configVaraiblesEntorno.env` y `service-account.json`. Hay que rotarlas todas.
1b. 🟠 Crear usuarios ya funciona (P-145 1a y 1b), pero los emails no saldrán hasta configurar Brevo (`MAIL_*`) en Heroku.
2. 🟠 Dyno Eco que se puede apagar (T-006).
3. 🟡 Al guardar un pedido se responde éxito aunque falle el guardado (T-015); `/configuracion` abierto a cualquier usuario (T-014: lo cierra P-134 2a, PR #187).

## Próximo hito
**En revisión**: P-134 fase 2a (#187) y 2b (#191), P-189 (#190).
**Siguiente** (orden de Juanma): P-134 fase 2c (Usuarios para no administradores) → #138 (mismo aspecto, por bloques) → #121 (filtro del joyero y migración de ROLE_USER) → resto por número. SonarCloud de master (#171, #172) cuando Juanma lo indique.
**Hito 2 — Nuevas secciones**: Presupuestos (P-117), Web de clientes (P-118) y Contabilidad (P-119), por fases y un PR por fase.
