-- Descripción: consulta trampa SOLO para el CI (P-189): intenta escribir y debe fallar con SQLSTATE 25006.
-- Origen: P-189. El script de producción ignora la carpeta pruebas/.
insert into productos (id, empresa_id, precio, descuento) values (999, 1, 1, 0) returning id
