-- P-126: plantillas de mensaje al cliente por empresa (SMS de pedido terminado; después WhatsApp).
-- Script de referencia para PostgreSQL. Sin Flyway: se aplica a mano en producción.
-- ddl-auto=update crea la tabla igualmente; este script garantiza la restricción única y el índice.
-- No hace falta migrar datos: si una empresa no tiene fila, se usan los valores por defecto de TipoMensaje.
CREATE TABLE IF NOT EXISTS plantillas_mensaje (
    id                 BIGSERIAL PRIMARY KEY,
    empresa_id         BIGINT       NOT NULL REFERENCES empresas(id),
    tipo               VARCHAR(50)  NOT NULL,
    activa             BOOLEAN      NOT NULL,
    texto              VARCHAR(1000),
    fecha_modificacion TIMESTAMP,
    CONSTRAINT uk_plantillas_mensaje_empresa_tipo UNIQUE (empresa_id, tipo)
);
CREATE INDEX IF NOT EXISTS ix_plantillas_mensaje_empresa ON plantillas_mensaje (empresa_id);
