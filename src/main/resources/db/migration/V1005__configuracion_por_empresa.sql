-- Los registros anteriores sin empresa quedan sin asignar hasta revisión manual.
ALTER TABLE servicio ADD COLUMN IF NOT EXISTS empresa_id bigint REFERENCES empresas(id);
ALTER TABLE metal ADD COLUMN IF NOT EXISTS empresa_id bigint REFERENCES empresas(id);
ALTER TABLE subgrupo ADD COLUMN IF NOT EXISTS empresa_id bigint REFERENCES empresas(id);
ALTER TABLE estado ADD COLUMN IF NOT EXISTS empresa_id bigint REFERENCES empresas(id);
ALTER TABLE grupo ADD COLUMN IF NOT EXISTS empresa_id bigint REFERENCES empresas(id);
ALTER TABLE metodo_pago ADD COLUMN IF NOT EXISTS empresa_id bigint REFERENCES empresas(id);
CREATE INDEX IF NOT EXISTS ix_servicio_empresa ON servicio (empresa_id);
CREATE INDEX IF NOT EXISTS ix_metal_empresa ON metal (empresa_id);
CREATE INDEX IF NOT EXISTS ix_subgrupo_empresa ON subgrupo (empresa_id);
CREATE INDEX IF NOT EXISTS ix_estado_empresa ON estado (empresa_id);
CREATE INDEX IF NOT EXISTS ix_grupo_empresa ON grupo (empresa_id);
CREATE INDEX IF NOT EXISTS ix_metodo_pago_empresa ON metodo_pago (empresa_id);
