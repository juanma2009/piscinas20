-- Descripción: líneas de factura sin snapshot de precio (su importe depende del precio actual del producto), recuento por empresa.
-- Origen: docs/proyecto/bd.md, consultas de diagnóstico, consulta 3.
select f.empresa_id, count(*) as lineas_sin_snapshot
from facturas_items i
join facturas f on f.id = i.factura_id
where i.precio_emitido is null
group by f.empresa_id
order by f.empresa_id
