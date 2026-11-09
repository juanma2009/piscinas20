ALTER TABLE notificaciones ADD COLUMN IF NOT EXISTS empresa_id BIGINT;
CREATE INDEX IF NOT EXISTS idx_notificaciones_empresa ON notificaciones (empresa_id);
-- Los avisos históricos sin empresa permanecen ocultos hasta revisar su titularidad.
