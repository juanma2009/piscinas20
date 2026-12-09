-- P-117 fase 1: presupuestos y sus líneas.
-- Sin Flyway: se aplica a mano en producción (PostgreSQL). Es idempotente.
-- ddl-auto=update crea también las tablas, pero este script es la referencia
-- (clave única con nombre, índices, ON DELETE CASCADE y DEFAULT).

CREATE TABLE IF NOT EXISTS presupuestos (
    id               BIGSERIAL PRIMARY KEY,
    empresa_id       BIGINT        NOT NULL REFERENCES empresas(id),
    cliente_id       BIGINT        NOT NULL REFERENCES clientes(id),
    pedido_id        BIGINT        NULL     REFERENCES pedido(npedido),
    numero           VARCHAR(20)   NOT NULL,
    ejercicio        INTEGER       NOT NULL,
    numero_serie     INTEGER       NOT NULL,
    fecha_emision    DATE          NOT NULL,
    fecha_validez    DATE          NOT NULL,
    estado           VARCHAR(20)   NOT NULL,
    concepto         VARCHAR(255),
    observaciones    VARCHAR(2000),
    condiciones      VARCHAR(2000),
    iva_porcentaje   NUMERIC(5,2)  NOT NULL,
    retencion_irpf   NUMERIC(5,2)  NULL,
    cuota_retencion  NUMERIC(12,2) NOT NULL DEFAULT 0,
    base_imponible   NUMERIC(12,2) NOT NULL,
    cuota_iva        NUMERIC(12,2) NOT NULL,
    total            NUMERIC(12,2) NOT NULL,
    creado_por       VARCHAR(100),
    create_at        TIMESTAMP,
    update_at        TIMESTAMP,
    fecha_envio      TIMESTAMP     NULL,
    fecha_respuesta  TIMESTAMP     NULL,
    CONSTRAINT uk_presupuestos_empresa_ejercicio_numero UNIQUE (empresa_id, ejercicio, numero_serie)
);

CREATE INDEX IF NOT EXISTS ix_presupuestos_empresa_fecha   ON presupuestos (empresa_id, fecha_emision);
CREATE INDEX IF NOT EXISTS ix_presupuestos_empresa_cliente ON presupuestos (empresa_id, cliente_id);
CREATE INDEX IF NOT EXISTS ix_presupuestos_empresa_estado  ON presupuestos (empresa_id, estado);

CREATE TABLE IF NOT EXISTS presupuestos_items (
    id               BIGSERIAL PRIMARY KEY,
    presupuesto_id   BIGINT        NOT NULL REFERENCES presupuestos(id) ON DELETE CASCADE,
    producto_id      BIGINT        NOT NULL REFERENCES productos(id),
    orden            INTEGER       NOT NULL,
    concepto         VARCHAR(500)  NOT NULL,
    cantidad         NUMERIC(12,3) NOT NULL,
    precio_unitario  NUMERIC(12,2) NOT NULL,
    descuento        NUMERIC(5,2)  NOT NULL DEFAULT 0,
    importe          NUMERIC(12,2) NOT NULL
);

CREATE INDEX IF NOT EXISTS ix_presupuestos_items_presupuesto ON presupuestos_items (presupuesto_id);

-- Si ddl-auto=update creó las tablas antes de aplicar este script, faltarán la clave
-- única con este nombre y los DEFAULT. Se añaden sin fallar si ya existen:
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_presupuestos_empresa_ejercicio_numero') THEN
        ALTER TABLE presupuestos
            ADD CONSTRAINT uk_presupuestos_empresa_ejercicio_numero UNIQUE (empresa_id, ejercicio, numero_serie);
    END IF;
END $$;
ALTER TABLE presupuestos ALTER COLUMN cuota_retencion SET DEFAULT 0;
ALTER TABLE presupuestos_items ALTER COLUMN descuento SET DEFAULT 0;
