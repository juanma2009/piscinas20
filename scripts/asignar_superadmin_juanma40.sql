-- Ejecutar una sola vez en la base de datos correcta, tras comprobar la identidad de juanma40.
BEGIN;
DO $$
DECLARE
    usuario_id bigint;
    rol_id bigint;
BEGIN
    SELECT id INTO usuario_id FROM public.users WHERE username = 'juanma40';
    IF usuario_id IS NULL THEN
        RAISE EXCEPTION 'No existe el usuario juanma40; no se asignó ningún privilegio';
    END IF;

    SELECT id INTO rol_id FROM public.roles WHERE nombre = 'ROLE_SUPER_ADMIN';
    IF rol_id IS NULL THEN
        INSERT INTO public.roles (nombre, descripcion, estado)
        VALUES ('ROLE_SUPER_ADMIN', 'Gestión global de la aplicación', true)
        RETURNING id INTO rol_id;
    END IF;

    DELETE FROM public.user_roles WHERE user_id = usuario_id AND role_id <> rol_id;
    INSERT INTO public.user_roles (user_id, role_id)
    SELECT usuario_id, rol_id
    WHERE NOT EXISTS (SELECT 1 FROM public.user_roles WHERE user_id = usuario_id AND role_id = rol_id);
    UPDATE public.users SET empresa_id = NULL WHERE id = usuario_id;
END $$;
COMMIT;
