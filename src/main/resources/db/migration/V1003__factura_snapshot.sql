-- Aplicar en despliegues con migraciones SQL. El perfil actual usa ddl-auto=update.
ALTER TABLE facturas_items ADD COLUMN IF NOT EXISTS nombre_emitido varchar(255);
ALTER TABLE facturas_items ADD COLUMN IF NOT EXISTS codigo_emitido varchar(255);
ALTER TABLE facturas_items ADD COLUMN IF NOT EXISTS precio_emitido double precision;
ALTER TABLE facturas_items ADD COLUMN IF NOT EXISTS descuento_emitido double precision;
ALTER TABLE facturas ADD COLUMN IF NOT EXISTS nombre_cliente_emitido varchar(255);
ALTER TABLE facturas ADD COLUMN IF NOT EXISTS nombre_emisor_emitido varchar(255);
ALTER TABLE facturas ADD COLUMN IF NOT EXISTS nif_emisor_emitido varchar(255);
ALTER TABLE facturas ADD COLUMN IF NOT EXISTS domicilio_emisor_emitido varchar(255);
ALTER TABLE facturas ADD COLUMN IF NOT EXISTS pdf_emitido bytea;
