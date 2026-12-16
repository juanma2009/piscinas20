-- Descripción: facturas cuyo total guardado no cuadra con base + cuota de IVA - retención (diferencia > 0,01), recuento por empresa.
-- Origen: docs/proyecto/bd.md, consultas de diagnóstico, consulta 2, reducida a recuento por empresa (sin id, número ni importes).
with base as (
  select f.id, f.empresa_id, f.total, f.iva, f.iva_total, f.retencion_irpf,
         coalesce(sum(case when i.precio_emitido is not null
                           then i.cantidad * i.precio_emitido * (1 - coalesce(i.descuento_emitido, 0) / 100.0)
                           else i.cantidad * p.precio * (1 - coalesce(p.descuento, 0) / 100.0) end), 0) as base
  from facturas f
  left join facturas_items i on i.factura_id = f.id
  left join productos p on p.id = i.producto_id
  group by f.id, f.empresa_id, f.total, f.iva, f.iva_total, f.retencion_irpf
)
select empresa_id, count(*) as facturas_descuadradas
from base
where total is not null and base <> 0
  and abs(total - (base + coalesce(iva_total, round((base * coalesce(iva, 0) / 100.0)::numeric, 2)) - round((base * coalesce(retencion_irpf, 0) / 100.0)::numeric, 2))) > 0.01
group by empresa_id
order by empresa_id
