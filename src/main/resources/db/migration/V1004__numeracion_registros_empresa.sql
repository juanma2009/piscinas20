-- Las claves internas siguen siendo globales; estos números son visibles por empresa.
ALTER TABLE clientes ADD COLUMN IF NOT EXISTS numero_empresa bigint;
ALTER TABLE pedido ADD COLUMN IF NOT EXISTS numero_empresa bigint;
ALTER TABLE proveedor ADD COLUMN IF NOT EXISTS numero_empresa bigint;
ALTER TABLE facturas ADD COLUMN IF NOT EXISTS numero_pedido_emitido bigint;

WITH numerados AS (
    SELECT id, ROW_NUMBER() OVER (PARTITION BY empresa_id ORDER BY id) AS numero
    FROM clientes WHERE empresa_id IS NOT NULL
)
UPDATE clientes c SET numero_empresa = n.numero FROM numerados n
WHERE c.id = n.id AND c.numero_empresa IS NULL;

WITH numerados AS (
    SELECT npedido, ROW_NUMBER() OVER (PARTITION BY empresa_id ORDER BY npedido) AS numero
    FROM pedido WHERE empresa_id IS NOT NULL
)
UPDATE pedido p SET numero_empresa = n.numero FROM numerados n
WHERE p.npedido = n.npedido AND p.numero_empresa IS NULL;

UPDATE facturas f SET numero_pedido_emitido = p.numero_empresa
FROM pedido p WHERE f.npedido = p.npedido::text AND f.empresa_id = p.empresa_id
AND f.numero_pedido_emitido IS NULL;

WITH numerados AS (
    SELECT nproveedor, ROW_NUMBER() OVER (PARTITION BY empresa_id ORDER BY nproveedor) AS numero
    FROM proveedor WHERE empresa_id IS NOT NULL
)
UPDATE proveedor p SET numero_empresa = n.numero FROM numerados n
WHERE p.nproveedor = n.nproveedor AND p.numero_empresa IS NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_clientes_empresa_numero ON clientes (empresa_id, numero_empresa);
CREATE UNIQUE INDEX IF NOT EXISTS uq_pedido_empresa_numero ON pedido (empresa_id, numero_empresa);
CREATE UNIQUE INDEX IF NOT EXISTS uq_proveedor_empresa_numero ON proveedor (empresa_id, numero_empresa);
