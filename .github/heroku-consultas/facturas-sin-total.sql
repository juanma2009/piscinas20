-- Descripción: facturas sin total guardado, recuento por empresa.
-- Origen: docs/proyecto/bd.md, consultas de diagnóstico, consulta 1.
select f.empresa_id, count(*) as facturas_sin_total
from facturas f
where f.total is null
group by f.empresa_id
order by f.empresa_id
