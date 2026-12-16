-- Descripción: filas aproximadas por tabla según las estadísticas de PostgreSQL (no recorre las tablas).
-- Origen: P-189 (diagnóstico general).
select relname as tabla, n_live_tup as filas_aprox
from pg_stat_user_tables
order by relname
