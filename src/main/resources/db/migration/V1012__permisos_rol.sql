-- P-134 fase 2: permisos por sección de cada rol (tabla permisos_rol) y permisos iniciales.
--
-- Lo aplica Flyway en la fase release de Heroku (P-166) ANTES de que arranque la versión nueva, así que
-- Hibernate todavía no ha creado la tabla: este script la crea con los mismos nombres y tipos que la
-- entidad PermisoRol. Si Hibernate la hubiera creado antes (ddl-auto=update), añade la FK con
-- ON DELETE CASCADE y la UNIQUE que falten.
--
-- Configuración global (D3b): sin empresa_id, vale para todos los talleres.
-- ROLE_ADMIN y ROLE_SUPER_ADMIN no tienen filas (el administrador lo recibe todo por código).
--
-- Idempotente: se puede ejecutar varias veces. Solo siembra los roles que no tienen NINGUNA fila, así
-- nunca pisa casillas cambiadas por el superadministrador. No modifica roles ni user_roles.
-- Sin BEGIN/COMMIT: Flyway lo ejecuta en una transacción. RoleSeeder siembra lo mismo al arrancar.

-- =====================================================================
-- 1. Tabla
-- =====================================================================
CREATE TABLE IF NOT EXISTS permisos_rol (
    id        bigserial   PRIMARY KEY,
    role_id   bigint      NOT NULL,
    seccion   varchar(30) NOT NULL,
    ver       boolean     NOT NULL DEFAULT false,
    crear     boolean     NOT NULL DEFAULT false,
    modificar boolean     NOT NULL DEFAULT false
);

-- Por si Hibernate creó la tabla sin DEFAULT (no los pone en columnas que ya existían).
ALTER TABLE permisos_rol ALTER COLUMN ver       SET DEFAULT false;
ALTER TABLE permisos_rol ALTER COLUMN crear     SET DEFAULT false;
ALTER TABLE permisos_rol ALTER COLUMN modificar SET DEFAULT false;

-- =====================================================================
-- 2. FK a roles con ON DELETE CASCADE y UNIQUE (role_id, seccion)
-- =====================================================================
DO $$
DECLARE
    fk record;
BEGIN
    -- Una FK de role_id a roles sin ON DELETE CASCADE (p. ej. la que crea Hibernate con otro nombre)
    -- se sustituye por fk_permisos_rol_role.
    FOR fk IN
        SELECT c.conname
          FROM pg_constraint c
         WHERE c.conrelid = 'permisos_rol'::regclass
           AND c.contype = 'f'
           AND c.confrelid = 'roles'::regclass
           AND (c.conname <> 'fk_permisos_rol_role' OR c.confdeltype <> 'c')
    LOOP
        EXECUTE format('ALTER TABLE permisos_rol DROP CONSTRAINT %I', fk.conname);
    END LOOP;

    IF NOT EXISTS (SELECT 1 FROM pg_constraint
                    WHERE conname = 'fk_permisos_rol_role' AND conrelid = 'permisos_rol'::regclass) THEN
        ALTER TABLE permisos_rol
            ADD CONSTRAINT fk_permisos_rol_role FOREIGN KEY (role_id) REFERENCES roles (id) ON DELETE CASCADE;
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_constraint
                    WHERE conname = 'uk_permisos_rol_role_seccion' AND conrelid = 'permisos_rol'::regclass) THEN
        ALTER TABLE permisos_rol
            ADD CONSTRAINT uk_permisos_rol_role_seccion UNIQUE (role_id, seccion);
    END IF;
END $$;

-- =====================================================================
-- 3. Permisos iniciales (spec P-134 F2.4), solo para roles sin ninguna fila
-- =====================================================================
INSERT INTO permisos_rol (role_id, seccion, ver, crear, modificar)
SELECT r.id, v.seccion, v.ver, v.crear, v.modificar
  FROM roles r
  JOIN (VALUES
        ('ROLE_TIENDA', 'CLIENTES',     true,  true,  true),
        ('ROLE_TIENDA', 'TRABAJOS',     true,  true,  true),
        ('ROLE_TIENDA', 'PRESUPUESTOS', true,  true,  true),
        ('ROLE_TIENDA', 'FACTURAS',     true,  true,  true),
        ('ROLE_TIENDA', 'CITAS',        true,  true,  true),
        ('ROLE_TALLER', 'TRABAJOS',     true,  false, true),
        ('ROLE_USER',   'PANEL',        true,  false, false),
        ('ROLE_USER',   'CLIENTES',     true,  true,  true),
        ('ROLE_USER',   'TRABAJOS',     true,  true,  true),
        ('ROLE_USER',   'PRESUPUESTOS', true,  true,  true),
        ('ROLE_USER',   'FACTURAS',     true,  true,  true)
       ) AS v(nombre, seccion, ver, crear, modificar)
    ON r.nombre = v.nombre
 WHERE NOT EXISTS (SELECT 1 FROM permisos_rol p WHERE p.role_id = r.id)
ON CONFLICT (role_id, seccion) DO NOTHING;

-- =====================================================================
-- 4. Comprobación (solo lectura): Tienda 5 filas, Taller 1, Usuario (antiguo) 5; ninguna de ROLE_ADMIN
-- =====================================================================
-- SELECT r.nombre, p.seccion, p.ver, p.crear, p.modificar
--   FROM permisos_rol p JOIN roles r ON r.id = p.role_id
--  ORDER BY r.nombre, p.seccion;
