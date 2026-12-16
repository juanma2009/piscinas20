-- Descripción: consulta lenta SOLO para el CI (P-189): debe cancelarla statement_timeout (SQLSTATE 57014).
-- Origen: P-189. El script de producción ignora la carpeta pruebas/.
select pg_sleep(20) as espera
