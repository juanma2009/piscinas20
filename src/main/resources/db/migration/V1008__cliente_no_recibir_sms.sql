-- P-126 fase 2: casilla por cliente "No enviar SMS a este cliente" (clientes.no_recibir_sms).
-- Script de referencia para PostgreSQL. Sin Flyway: se aplica a mano en producción.
-- Idempotente (ADD COLUMN IF NOT EXISTS): se puede ejecutar varias veces.
-- ddl-auto=update también añade la columna gracias al columnDefinition de Cliente.noRecibirSms.
-- No hace falta migrar datos: las filas existentes quedan con false (el cliente sí recibe SMS).
ALTER TABLE clientes ADD COLUMN IF NOT EXISTS no_recibir_sms BOOLEAN NOT NULL DEFAULT false;
