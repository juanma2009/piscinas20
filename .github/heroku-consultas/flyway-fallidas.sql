-- Descripción: scripts de Flyway que fallaron (versión y número de filas con success = false).
-- Origen: docs/proyecto/bd.md, «Migraciones automáticas al desplegar» (P-166).
select version, count(*) as fallos
from flyway_schema_history
where not success
group by version
order by version
