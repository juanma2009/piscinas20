package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.entity.Role;
import org.springframework.security.core.GrantedAuthority;

import java.util.Collection;
import java.util.Set;

/** P-134 fase 2: permisos por sección de los roles (tabla {@code permisos_rol}). */
public interface IPermisoRolService {

    /**
     * Autoridades {@code SECCION_*} que dan los roles al iniciar sesión (F2.5): solo roles activos;
     * {@code ROLE_ADMIN} recibe todas sin consultar la tabla; {@code ROLE_SUPER_ADMIN}, ninguna; el resto,
     * la unión normalizada de las filas de sus roles. Se calculan una vez por login (D6).
     */
    Set<GrantedAuthority> autoridadesDe(Collection<Role> roles);
}
