-- P-134 fase 1: catálogo de roles (página /superadmin/roles).
--
-- Lo aplica Flyway en la fase release de Heroku (P-166) antes de activar la versión nueva.
-- Si se para (roles sin nombre o duplicados), Heroku no activa el despliegue y el motivo sale en el
-- log de release: corregir los datos a mano y volver a desplegar. Después, comprobar el login de un administrador.
-- Motivo: tras el despliegue, un rol con estado = false deja de conceder su autoridad, y es
-- probable que ROLE_ADMIN se creara con estado = false (UserService). Este script lo deja activo.
--
-- Idempotente: se puede ejecutar varias veces. Flyway lo ejecuta en una transacción (por eso no lleva
-- BEGIN/COMMIT): si se para por nombres duplicados no cambia nada. A mano, ejecutarlo entre BEGIN y COMMIT. NO toca user_roles.
-- RoleSeeder hace lo mismo al arrancar (salvo el renombrado del paso 3).

-- =====================================================================
-- 0. Diagnóstico (solo lectura; ejecutar antes y guardar el resultado)
-- =====================================================================
-- Roles inactivos (tras el script, los del sistema quedan activos):
-- SELECT id, nombre, estado FROM roles WHERE estado IS NOT TRUE ORDER BY id;
-- Códigos sin el prefijo ROLE_ (el paso 3 los renombra a ROLE_<NOMBRE EN MAYÚSCULAS>):
-- SELECT id, nombre FROM roles WHERE upper(nombre) NOT LIKE 'ROLE\_%' ORDER BY id;
-- Duplicados una vez normalizados (si sale alguno, el script se para: hay que fusionarlos a mano
-- moviendo sus filas de user_roles al rol que se queda y borrando el otro):
-- SELECT CASE WHEN upper(nombre) LIKE 'ROLE\_%' THEN upper(nombre) ELSE 'ROLE_' || upper(nombre) END AS codigo,
--        count(*), string_agg(id || ':' || nombre, ', ')
--   FROM roles GROUP BY 1 HAVING count(*) > 1;
-- Usuarios por rol:
-- SELECT r.id, r.nombre, count(ur.user_id) FROM roles r LEFT JOIN user_roles ur ON ur.role_id = r.id
--  GROUP BY r.id, r.nombre ORDER BY r.id;

-- =====================================================================
-- 1. Columnas nuevas
-- =====================================================================
ALTER TABLE roles ADD COLUMN IF NOT EXISTS etiqueta varchar(60);
ALTER TABLE roles ADD COLUMN IF NOT EXISTS sistema boolean NOT NULL DEFAULT false;
ALTER TABLE roles ALTER COLUMN estado SET DEFAULT true;

-- =====================================================================
-- 2. Parar si hay códigos nulos o duplicados una vez normalizados
-- =====================================================================
DO $$
DECLARE
    duplicados text;
BEGIN
    IF EXISTS (SELECT 1 FROM roles WHERE nombre IS NULL OR btrim(nombre) = '') THEN
        RAISE EXCEPTION 'V1011: hay roles sin nombre. Corregirlos a mano antes de aplicar el script.';
    END IF;
    SELECT string_agg(codigo || ' (ids ' || ids || ')', '; ')
      INTO duplicados
      FROM (SELECT CASE WHEN upper(nombre) LIKE 'ROLE\_%' THEN upper(nombre)
                        ELSE 'ROLE_' || upper(nombre) END AS codigo,
                   string_agg(id::text, ',' ORDER BY id) AS ids
              FROM roles
             GROUP BY 1
            HAVING count(*) > 1) d;
    IF duplicados IS NOT NULL THEN
        RAISE EXCEPTION 'V1011: roles duplicados: %. Fusionarlos a mano reasignando user_roles y volver a ejecutar.', duplicados;
    END IF;
END $$;

-- =====================================================================
-- 3. Normalizar códigos: prefijo ROLE_ y mayúsculas (sin colisiones, comprobado arriba)
-- =====================================================================
UPDATE roles
   SET nombre = CASE WHEN upper(nombre) LIKE 'ROLE\_%' THEN upper(nombre) ELSE 'ROLE_' || upper(nombre) END
 WHERE nombre <> CASE WHEN upper(nombre) LIKE 'ROLE\_%' THEN upper(nombre) ELSE 'ROLE_' || upper(nombre) END;

ALTER TABLE roles ALTER COLUMN nombre SET NOT NULL;

-- =====================================================================
-- 4. Roles del sistema: crear los que falten (Tienda y Taller, y cualquier otro ausente)
-- =====================================================================
INSERT INTO roles (nombre, etiqueta, descripcion, estado, sistema)
SELECT v.nombre, v.etiqueta, v.descripcion, true, true
  FROM (VALUES
        ('ROLE_SUPER_ADMIN', 'Superadministrador', 'Gestión de la plataforma'),
        ('ROLE_ADMIN',       'Administrador',      'Administrador del taller'),
        ('ROLE_TIENDA',      'Tienda',             'Personal de tienda'),
        ('ROLE_TALLER',      'Taller',             'Personal de taller (joyero)'),
        ('ROLE_USER',        'Usuario (antiguo)',  'Rol anterior a P-134; se migra en #121')
       ) AS v(nombre, etiqueta, descripcion)
 WHERE NOT EXISTS (SELECT 1 FROM roles r WHERE r.nombre = v.nombre);

-- =====================================================================
-- 5. Roles del sistema: activos, sistema = true y nombre visible (sin pisar uno ya editado)
-- =====================================================================
UPDATE roles r
   SET estado   = true,
       sistema  = true,
       etiqueta = COALESCE(NULLIF(btrim(r.etiqueta), ''), v.etiqueta)
  FROM (VALUES
        ('ROLE_SUPER_ADMIN', 'Superadministrador'),
        ('ROLE_ADMIN',       'Administrador'),
        ('ROLE_TIENDA',      'Tienda'),
        ('ROLE_TALLER',      'Taller'),
        ('ROLE_USER',        'Usuario (antiguo)')
       ) AS v(nombre, etiqueta)
 WHERE r.nombre = v.nombre
   AND (r.estado IS NOT TRUE OR r.sistema IS NOT TRUE OR r.etiqueta IS NULL OR btrim(r.etiqueta) = '');

-- =====================================================================
-- 6. Código único
-- =====================================================================
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint
                    WHERE conname = 'uk_roles_nombre' AND conrelid = 'roles'::regclass) THEN
        ALTER TABLE roles ADD CONSTRAINT uk_roles_nombre UNIQUE (nombre);
    END IF;
END $$;


-- =====================================================================
-- 7. Comprobación (solo lectura): cinco filas, todas con estado = true y sistema = true
-- =====================================================================
-- SELECT id, nombre, etiqueta, estado, sistema FROM roles WHERE sistema ORDER BY id;
-- Y que user_roles no ha cambiado (mismo recuento que en el diagnóstico):
-- SELECT count(*) FROM user_roles;
