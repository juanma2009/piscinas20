-- Descripción: últimas 30 filas del historial de Flyway (sin installed_by).
-- Origen: docs/proyecto/bd.md, «Migraciones automáticas al desplegar» (P-166).
select installed_rank, version, description, type, installed_on, execution_time, success
from flyway_schema_history
order by installed_rank desc
limit 30
