package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dto.FilaPermiso;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
import org.springframework.security.core.GrantedAuthority;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** P-134 fase 2: permisos por sección de los roles (tabla {@code permisos_rol}). */
public interface IPermisoRolService {

    /**
     * Autoridades {@code SECCION_*} que dan los roles al iniciar sesión (F2.5): solo roles activos;
     * {@code ROLE_ADMIN} recibe todas sin consultar la tabla; {@code ROLE_SUPER_ADMIN}, ninguna; el resto,
     * la unión normalizada de las filas de sus roles. Se calculan una vez por login (D6).
     */
    Set<GrantedAuthority> autoridadesDe(Collection<Role> roles);

    /**
     * Fase 2b: casillas de un rol para la pantalla de permisos. Una fila por {@link SeccionApp} en el orden del
     * enum, normalizada; las secciones sin fila salen a {@code false} y las filas con sección desconocida se
     * ignoran. {@code ROLE_ADMIN} sale con todo marcado (no tiene filas: lo recibe todo por código).
     *
     * @throws RoleValidacionException «El rol no existe.» si el id es nulo o no existe
     */
    List<FilaPermiso> permisosDe(Long roleId);

    /**
     * Fase 2b: guarda las casillas de un rol ({@code [ver, crear, modificar]} por sección). Normaliza cada
     * sección y escribe una fila por cada sección del enum (las no enviadas, a {@code false}): actualiza las
     * existentes y crea las que falten. Nunca borra filas (así {@code RoleSeeder} no vuelve a sembrar un rol del
     * sistema que se quede sin permisos). Un rol desactivado se puede editar.
     *
     * @throws RoleValidacionException si el rol no existe o es {@code ROLE_ADMIN} / {@code ROLE_SUPER_ADMIN}
     */
    void guardar(Long roleId, Map<SeccionApp, boolean[]> casillas);

    /**
     * Fase 2b: secciones con "Ver" de cada rol (resumen de {@code /superadmin/roles}), en el orden del enum.
     * Una sola consulta para todos los roles; {@code ROLE_ADMIN} recibe todas sin consultar. Cada rol con id
     * tiene entrada (lista vacía si no tiene ninguna).
     */
    Map<Long, List<SeccionApp>> seccionesConVer(Collection<Role> roles);
}
