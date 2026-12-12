-- Las claves internas siguen siendo globales; estos números son visibles por empresa.
-- P-166 (idempotente): solo numera filas con numero_empresa NULL, a continuación del máximo de su
-- empresa. En la primera ejecución (todo NULL) da los mismos números que la versión original;
-- al repetirla no choca con los números ya asignados.
-- facturas.npedido es bigint en unas bases y texto en otras: se comparan los dos lados como texto.
ALTER TABLE clientes ADD COLUMN IF NOT EXISTS numero_empresa bigint;
ALTER TABLE pedido ADD COLUMN IF NOT EXISTS numero_empresa bigint;
ALTER TABLE proveedor ADD COLUMN IF NOT EXISTS numero_empresa bigint;
ALTER TABLE facturas ADD COLUMN IF NOT EXISTS numero_pedido_emitido bigint;

WITH numerados AS (
    SELECT t.id,
           COALESCE((SELECT max(x.numero_empresa) FROM clientes x WHERE x.empresa_id = t.empresa_id), 0)
           + ROW_NUMBER() OVER (PARTITION BY t.empresa_id ORDER BY t.id) AS numero
    FROM clientes t WHERE t.empresa_id IS NOT NULL AND t.numero_empresa IS NULL
)
UPDATE clientes c SET numero_empresa = n.numero FROM numerados n
WHERE c.id = n.id AND c.numero_empresa IS NULL;

WITH numerados AS (
    SELECT t.npedido,
           COALESCE((SELECT max(x.numero_empresa) FROM pedido x WHERE x.empresa_id = t.empresa_id), 0)
           + ROW_NUMBER() OVER (PARTITION BY t.empresa_id ORDER BY t.npedido) AS numero
    FROM pedido t WHERE t.empresa_id IS NOT NULL AND t.numero_empresa IS NULL
)
UPDATE pedido p SET numero_empresa = n.numero FROM numerados n
WHERE p.npedido = n.npedido AND p.numero_empresa IS NULL;

UPDATE facturas f SET numero_pedido_emitido = p.numero_empresa
FROM pedido p WHERE f.npedido::text = p.npedido::text AND f.empresa_id = p.empresa_id
AND f.numero_pedido_emitido IS NULL;

WITH numerados AS (
    SELECT t.nproveedor,
           COALESCE((SELECT max(x.numero_empresa) FROM proveedor x WHERE x.empresa_id = t.empresa_id), 0)
           + ROW_NUMBER() OVER (PARTITION BY t.empresa_id ORDER BY t.nproveedor) AS numero
    FROM proveedor t WHERE t.empresa_id IS NOT NULL AND t.numero_empresa IS NULL
)
UPDATE proveedor p SET numero_empresa = n.numero FROM numerados n
WHERE p.nproveedor = n.nproveedor AND p.numero_empresa IS NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_clientes_empresa_numero ON clientes (empresa_id, numero_empresa);
CREATE UNIQUE INDEX IF NOT EXISTS uq_pedido_empresa_numero ON pedido (empresa_id, numero_empresa);
CREATE UNIQUE INDEX IF NOT EXISTS uq_proveedor_empresa_numero ON proveedor (empresa_id, numero_empresa);
