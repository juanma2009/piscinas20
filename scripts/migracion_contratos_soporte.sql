-- PostgreSQL: ejecutar en la base de datos de la aplicación antes de desplegar el panel nuevo.
BEGIN;
ALTER TABLE public.empresas ADD COLUMN IF NOT EXISTS tipo_contrato varchar(255);
ALTER TABLE public.empresas ADD COLUMN IF NOT EXISTS inicio_contrato date;
ALTER TABLE public.empresas ADD COLUMN IF NOT EXISTS vencimiento_contrato date;
ALTER TABLE public.empresas ADD COLUMN IF NOT EXISTS pago_cubierto_hasta date;
ALTER TABLE public.empresas ADD COLUMN IF NOT EXISTS importe_contrato numeric(12,2);
ALTER TABLE public.ingresos_empresa ADD COLUMN IF NOT EXISTS cobertura_hasta date;
ALTER TABLE public.incidencias_app ADD COLUMN IF NOT EXISTS respuesta varchar(4000);
ALTER TABLE public.incidencias_app ADD COLUMN IF NOT EXISTS actualizada_en timestamp;
ALTER TABLE public.incidencias_app ALTER COLUMN descripcion TYPE varchar(4000);
ALTER TABLE public.users ADD COLUMN IF NOT EXISTS telefono varchar(255);
COMMIT;
