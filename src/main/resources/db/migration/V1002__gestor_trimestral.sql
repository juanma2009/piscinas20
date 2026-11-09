ALTER TABLE compras_inventario
    ADD COLUMN IF NOT EXISTS enviado_gestor BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE proveedor
    ADD COLUMN IF NOT EXISTS clasificacion_fiscal VARCHAR(255) NOT NULL DEFAULT 'LOTE';

CREATE TABLE IF NOT EXISTS gestores (
    id BIGSERIAL PRIMARY KEY,
    empresa_id BIGINT NOT NULL UNIQUE REFERENCES empresas(id),
    nombre VARCHAR(255) NOT NULL,
    direccion VARCHAR(255),
    telefono VARCHAR(255),
    web VARCHAR(255),
    email VARCHAR(255) NOT NULL,
    observaciones VARCHAR(2000),
    cuota NUMERIC(12,2) NOT NULL DEFAULT 0,
    dias_antelacion_cierre INTEGER NOT NULL DEFAULT 7,
    activo BOOLEAN NOT NULL DEFAULT TRUE,
    creado_en TIMESTAMP,
    actualizado_en TIMESTAMP
);

CREATE TABLE IF NOT EXISTS gastos_taller (
    id BIGSERIAL PRIMARY KEY,
    empresa_id BIGINT NOT NULL REFERENCES empresas(id),
    proveedor_id BIGINT REFERENCES proveedor(nproveedor),
    fecha DATE NOT NULL,
    concepto VARCHAR(255) NOT NULL,
    importe NUMERIC(12,2) NOT NULL,
    referencia_factura VARCHAR(255),
    observaciones VARCHAR(2000),
    enviado_gestor BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE IF NOT EXISTS envios_gestor (
    id BIGSERIAL PRIMARY KEY,
    empresa_id BIGINT NOT NULL REFERENCES empresas(id),
    ejercicio INTEGER,
    trimestre INTEGER,
    enviado_en TIMESTAMP,
    destinatario VARCHAR(255),
    CONSTRAINT uk_envio_gestor_trimestre UNIQUE (empresa_id, ejercicio, trimestre)
);
