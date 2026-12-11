-- S-2FA: reforzar la verificación en dos pasos.
--
-- Deja a NULL los códigos de verificación en dos pasos guardados en users.secret
-- (la columna deja de usarse para este fin). No toca clientes.secret.
-- Sin Flyway: se aplica a mano en producción (PostgreSQL). Es idempotente: se puede
-- ejecutar varias veces sin error. La columna no se borra (User.secret sigue mapeado).

UPDATE users SET secret = NULL WHERE secret IS NOT NULL;

-- Comprobación (solo lectura): debe devolver 0.
-- SELECT count(*) FROM users WHERE secret IS NOT NULL;
