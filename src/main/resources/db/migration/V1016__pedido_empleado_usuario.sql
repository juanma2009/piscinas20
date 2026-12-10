-- P-115 / #115. Preparado para #121: filtrar pedidos por joyero asignado.
--
-- Columna pedido.empleado_usuario_id (id del usuario al que se asigna el pedido),
-- además del texto pedido.empleado, que no se modifica.
-- Sin Flyway: se aplica a mano en producción (PostgreSQL). Es idempotente: se puede
-- ejecutar varias veces sin error. ddl-auto=update crea la columna, pero no la FK con
-- ON DELETE SET NULL, el índice ni el relleno de los pedidos existentes.

-- 1. Columna (nullable: los pedidos antiguos siguen funcionando).
ALTER TABLE pedido ADD COLUMN IF NOT EXISTS empleado_usuario_id BIGINT NULL;

-- 2. FK a users(id) con ON DELETE SET NULL, para que borrar un usuario no falle
--    por tener pedidos asignados (UserService.deleteUserById).
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_pedido_empleado_usuario') THEN
        ALTER TABLE pedido
            ADD CONSTRAINT fk_pedido_empleado_usuario
            FOREIGN KEY (empleado_usuario_id) REFERENCES users(id) ON DELETE SET NULL;
    END IF;
END $$;

-- 3. Índice para el filtro "mis pedidos" de #121.
CREATE INDEX IF NOT EXISTS idx_pedido_empresa_empleado ON pedido (empresa_id, empleado_usuario_id);

-- 4. Relleno de los pedidos existentes.
--    Nombre visible = misma regla que CustomUserDetails.getNombreCompleto() / User.getNombreVisible():
--      nombre y apellido no en blanco -> nombre || ' ' || apellido
--      solo nombre                    -> nombre
--      sin nombre                     -> username
--    Solo se asigna si trim(pedido.empleado) coincide con el nombre visible de exactamente
--    un usuario de la misma empresa que el pedido. Entran también usuarios inactivos o
--    bloqueados (el pedido sigue siendo suyo; en el formulario saldrá como "(histórico)").
--    Nombres ambiguos o que no son usuarios (p. ej. "Anselmo") quedan con la columna vacía.
--    Nunca se sobrescribe un valor ya puesto ni se toca el texto empleado.
WITH visibles AS (
    SELECT u.id,
           u.empresa_id,
           trim(CASE
                    WHEN u.nombre IS NOT NULL AND trim(u.nombre) <> '' THEN
                        CASE
                            WHEN u.apellido IS NOT NULL AND trim(u.apellido) <> ''
                                THEN u.nombre || ' ' || u.apellido
                            ELSE u.nombre
                        END
                    ELSE u.username
                END) AS nombre_visible
    FROM users u
    WHERE u.empresa_id IS NOT NULL
),
candidatos AS (
    SELECT p.npedido, min(v.id) AS usuario_id
    FROM pedido p
    JOIN visibles v
      ON v.empresa_id = p.empresa_id
     AND v.nombre_visible = trim(p.empleado)
    WHERE p.empleado_usuario_id IS NULL
      AND p.empleado IS NOT NULL
      AND trim(p.empleado) <> ''
    GROUP BY p.npedido
    HAVING count(*) = 1
)
UPDATE pedido p
   SET empleado_usuario_id = c.usuario_id
  FROM candidatos c
 WHERE p.npedido = c.npedido
   AND p.empleado_usuario_id IS NULL;

-- Comprobación (solo lectura): pedidos que se han quedado sin joyero asignado, por empresa.
-- SELECT empresa_id, count(*) FROM pedido
--  WHERE empleado_usuario_id IS NULL AND empleado IS NOT NULL AND trim(empleado) <> ''
--  GROUP BY empresa_id;
