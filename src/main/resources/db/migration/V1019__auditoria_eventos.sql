-- P-120 F1: log de auditoría (solo inserción). Idempotente. PostgreSQL 11+.
-- Sin Flyway: se aplica a mano en producción en cuanto se despliegue F1
--   heroku pg:psql -a <app> -f src/main/resources/db/migration/V1019__auditoria_eventos.sql
-- ddl-auto=update crea la tabla desde la entidad AuditoriaEvento, pero no los índices
-- descendentes ni el trigger. Si la tabla ya existe (creada por Hibernate), este script
-- solo añade los índices y el trigger.

CREATE TABLE IF NOT EXISTS auditoria_eventos (
    id              BIGSERIAL PRIMARY KEY,
    fecha           TIMESTAMP     NOT NULL,
    empresa_id      BIGINT        NULL,
    usuario_id      BIGINT        NULL,
    username        VARCHAR(100)  NULL,
    usuario_nombre  VARCHAR(150)  NULL,
    categoria       VARCHAR(20)   NOT NULL,
    tipo            VARCHAR(40)   NOT NULL,
    motivo          VARCHAR(40)   NULL,
    seccion         VARCHAR(40)   NULL,
    entidad         VARCHAR(40)   NULL,
    entidad_id      VARCHAR(64)   NULL,
    entidad_ref     VARCHAR(100)  NULL,
    detalle         VARCHAR(4000) NULL,
    ruta            VARCHAR(255)  NULL,
    metodo_http     VARCHAR(10)   NULL,
    ip              VARCHAR(45)   NULL,
    user_agent      VARCHAR(255)  NULL,
    sesion_ref      VARCHAR(16)   NULL,
    instancia       VARCHAR(12)   NULL
);
-- Sin claves foráneas a propósito (spec D1): si se borra un usuario o una empresa, sus eventos
-- se quedan, y un ON DELETE SET NULL sería un UPDATE, que la tabla prohíbe.

CREATE INDEX IF NOT EXISTS ix_auditoria_empresa_fecha ON auditoria_eventos (empresa_id, fecha DESC);
CREATE INDEX IF NOT EXISTS ix_auditoria_empresa_usuario_fecha ON auditoria_eventos (empresa_id, usuario_id, fecha DESC);
CREATE INDEX IF NOT EXISTS ix_auditoria_empresa_entidad ON auditoria_eventos (empresa_id, entidad, entidad_id);
CREATE INDEX IF NOT EXISTS ix_auditoria_fecha ON auditoria_eventos (fecha);

-- Solo inserción: ningún UPDATE y ningún DELETE de filas de menos de 90 días
-- (mínimo de la política de conservación; solo la purga de F3 borra filas caducadas).
-- fecha se guarda en UTC (Instant).
CREATE OR REPLACE FUNCTION auditoria_solo_insercion() RETURNS trigger AS $$
BEGIN
    IF TG_OP = 'UPDATE' THEN
        RAISE EXCEPTION 'auditoria_eventos es de solo inserción: UPDATE no permitido';
    END IF;
    IF TG_OP = 'DELETE' AND OLD.fecha > (now() AT TIME ZONE 'UTC') - INTERVAL '90 days' THEN
        RAISE EXCEPTION 'auditoria_eventos: no se pueden borrar eventos de menos de 90 días';
    END IF;
    RETURN OLD;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_auditoria_solo_insercion ON auditoria_eventos;
CREATE TRIGGER trg_auditoria_solo_insercion
    BEFORE UPDATE OR DELETE ON auditoria_eventos
    FOR EACH ROW EXECUTE FUNCTION auditoria_solo_insercion();
-- Nota: TRUNCATE no dispara triggers de fila; no se usa en la aplicación.

-- Diagnóstico (solo lectura), para decidir la conservación:
-- select pg_size_pretty(pg_database_size(current_database()));
-- select pg_size_pretty(pg_total_relation_size('auditoria_eventos')), count(*) from auditoria_eventos;
-- select empresa_id, categoria, count(*) from auditoria_eventos
--  where fecha > now() - interval '30 days' group by empresa_id, categoria order by 3 desc;
