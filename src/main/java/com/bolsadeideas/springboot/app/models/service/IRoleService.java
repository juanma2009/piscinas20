package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.entity.Role;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * P-134: catálogo de roles (configuración global, sin empresa). Solo el superadministrador lo gestiona
 * ({@code /superadmin/roles}); los administradores de empresa solo asignan roles a sus usuarios.
 * Los errores de negocio se lanzan como {@link RoleValidacionException}.
 */
public interface IRoleService {

    /** Roles de la página de gestión: todos salvo ROLE_SUPER_ADMIN, primero los del sistema. */
    List<Role> listarGestionables();

    /** Número de usuarios (de todas las empresas) por id de rol. Solo para el superadministrador. */
    Map<Long, Long> usuariosPorRol(Collection<Role> roles);

    /**
     * P-134 fase 2b: un rol de la página de gestión por id (pantalla de permisos).
     *
     * @throws RoleValidacionException «El rol no existe.» si el id es nulo, no existe o es ROLE_SUPER_ADMIN
     */
    Role buscarGestionable(Long id);

    /** Roles que un administrador de empresa puede asignar: activos y sin ROLE_SUPER_ADMIN. */
    List<Role> asignables();

    Role crear(String etiqueta, String descripcion, boolean estado);

    /** Cambia nombre visible, descripción y, si {@code estado != null}, el estado. Nunca el código. */
    Role actualizar(Long id, String etiqueta, String descripcion, Boolean estado);

    /** Activa o desactiva un rol personalizado. */
    Role cambiarEstado(Long id);

    void eliminar(Long id);

    /** Valida y carga los roles pedidos: rechaza inexistentes, inactivos y ROLE_SUPER_ADMIN. */
    Set<Role> validarAsignables(Collection<Long> ids);

    /**
     * Como {@link #validarAsignables(Collection)}, pero deja conservar un rol inactivo que el usuario ya tenía
     * (editar su ficha no le obliga a perder un rol desactivado; asignarlo de nuevo sí se rechaza).
     */
    Set<Role> validarAsignables(Collection<Long> ids, Collection<Role> actuales);

    /**
     * Decisión 3 de Juanma: solo un Administrador puede dar o quitar el rol Administrador.
     *
     * @throws RoleValidacionException si cambia ROLE_ADMIN entre {@code antes} y {@code despues} y el actor no es
     *                                 Administrador
     */
    void comprobarCambioAdministrador(Collection<Role> antes, Collection<Role> despues, boolean actorEsAdmin);
}
