-- Descripción: productos con descuento a NULL (Producto.descuento es int: fallarían al cargarse), recuento por empresa.
-- Origen: docs/proyecto/bd.md, consultas de diagnóstico, consulta 4.
select empresa_id, count(*) as productos_descuento_null
from productos
where descuento is null
group by empresa_id
order by empresa_id
