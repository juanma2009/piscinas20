package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Roles: configuración global (sin empresa_id, decisión D2 de P-134). Solo se escriben desde la
 * instancia superadmin; la asignación a usuarios sigue limitada a la propia empresa en UserController.
 */
public interface RoleRepository extends JpaRepository<Role, Long> {

    Role findByNombre(String nombre);

    /** P-134: busca por código sin distinguir mayúsculas (comprobar duplicados al crear). */
    Optional<Role> findByNombreIgnoreCase(String nombre);

    /** P-134: roles asignables a usuarios: activos y sin el excluido (ROLE_SUPER_ADMIN). */
    List<Role> findByEstadoTrueAndNombreNotOrderByEtiquetaAsc(String excluido);

    /** P-134: roles de la página de gestión: todos salvo el excluido, primero los del sistema. */
    List<Role> findByNombreNotOrderBySistemaDescEtiquetaAsc(String excluido);

    @Query("SELECT u FROM User u JOIN FETCH u.roles WHERE u.username = :username")
    Optional<User> findByUsernameWithRoles(@Param("username") String username);

    boolean existsByNombre(String nombre);


}
