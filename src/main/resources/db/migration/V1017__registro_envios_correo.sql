-- P-145 1b: registro de envíos de correo (tabla correo_envios, entidad CorreoEnvio).
-- Script de referencia para PostgreSQL. Sin Flyway: se aplica a mano en producción.
-- Idempotente: se puede ejecutar varias veces sin error. Sin migración de datos.
-- ddl-auto=update crea la tabla igualmente; este script garantiza la FK y el índice (empresa_id, fecha).
-- empresa_id es NULL en los envíos de plataforma (alta de empresa desde superadmin).
-- destinatario se guarda enmascarado (j***@dominio.es) y error recortado a 255, sin token, enlace ni contraseña.
CREATE TABLE IF NOT EXISTS correo_envios (
    id           BIGSERIAL PRIMARY KEY,
    empresa_id   BIGINT,
    fecha        TIMESTAMP    NOT NULL,
    tipo         VARCHAR(30)  NOT NULL,
    destinatario VARCHAR(255),
    resultado    VARCHAR(20)  NOT NULL,
    error        VARCHAR(255)
);

DO $$
BEGIN
    -- Sin FK si ya existe alguna de correo_envios a empresas (también la que crea ddl-auto con el mismo nombre).
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE contype = 'f'
          AND conrelid = 'correo_envios'::regclass
          AND confrelid = 'empresas'::regclass
    ) THEN
        ALTER TABLE correo_envios
            ADD CONSTRAINT fk_correo_envios_empresa FOREIGN KEY (empresa_id) REFERENCES empresas(id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS ix_correo_envios_empresa_fecha ON correo_envios (empresa_id, fecha);

-- Comprobación (solo lectura):
-- SELECT resultado, count(*) FROM correo_envios GROUP BY resultado;
