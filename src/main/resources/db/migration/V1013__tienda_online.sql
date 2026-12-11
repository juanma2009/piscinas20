-- P-118 F1: Tienda online (gestion). PostgreSQL, idempotente. Aplicar a mano antes de desplegar.
CREATE TABLE IF NOT EXISTS tienda_joyas (
    id bigserial PRIMARY KEY,
    empresa_id bigint NOT NULL REFERENCES empresas(id),
    referencia varchar(30) NOT NULL,
    nombre varchar(120) NOT NULL,
    descripcion varchar(2000),
    categoria varchar(20) NOT NULL,
    precio_base numeric(12,2) NOT NULL CHECK (precio_base >= 0),
    admite_dos_metales boolean NOT NULL DEFAULT false,
    suplemento_dos_metales numeric(12,2) NOT NULL DEFAULT 0 CHECK (suplemento_dos_metales >= 0),
    medida_etiqueta varchar(30),
    medida_obligatoria boolean NOT NULL DEFAULT false,
    publicada boolean NOT NULL DEFAULT false,
    orden int NOT NULL DEFAULT 0,
    pedido_origen_id bigint REFERENCES pedido(npedido) ON DELETE SET NULL,
    created_at timestamp,
    updated_at timestamp,
    CONSTRAINT uk_tienda_joyas_empresa_referencia UNIQUE (empresa_id, referencia)
);
CREATE INDEX IF NOT EXISTS ix_tienda_joyas_empresa_publicada_orden ON tienda_joyas (empresa_id, publicada, orden);

CREATE TABLE IF NOT EXISTS tienda_joya_metales (
    id bigserial PRIMARY KEY,
    joya_id bigint NOT NULL REFERENCES tienda_joyas(id) ON DELETE CASCADE,
    metal_id bigint NOT NULL REFERENCES metal(id) ON DELETE CASCADE,
    suplemento numeric(12,2) NOT NULL DEFAULT 0 CHECK (suplemento >= 0),
    CONSTRAINT uk_tienda_joya_metal UNIQUE (joya_id, metal_id)
);
CREATE INDEX IF NOT EXISTS ix_tienda_joya_metales_metal ON tienda_joya_metales (metal_id);

CREATE TABLE IF NOT EXISTS tienda_joya_medidas (
    id bigserial PRIMARY KEY,
    joya_id bigint NOT NULL REFERENCES tienda_joyas(id) ON DELETE CASCADE,
    valor varchar(20) NOT NULL,
    orden int NOT NULL,
    CONSTRAINT uk_tienda_joya_medida UNIQUE (joya_id, valor)
);

CREATE TABLE IF NOT EXISTS tienda_joya_fotos (
    id bigserial PRIMARY KEY,
    joya_id bigint NOT NULL REFERENCES tienda_joyas(id) ON DELETE CASCADE,
    empresa_id bigint NOT NULL REFERENCES empresas(id),
    url varchar(500) NOT NULL,
    public_id varchar(255) NOT NULL,
    principal boolean NOT NULL DEFAULT false,
    orden int NOT NULL,
    created_at timestamp
);
CREATE INDEX IF NOT EXISTS ix_tienda_joya_fotos_joya ON tienda_joya_fotos (joya_id);
CREATE UNIQUE INDEX IF NOT EXISTS ux_tienda_joya_foto_principal ON tienda_joya_fotos (joya_id) WHERE principal;

-- Comprobacion:
-- select table_name from information_schema.tables where table_name like 'tienda_joya%' order by 1;
