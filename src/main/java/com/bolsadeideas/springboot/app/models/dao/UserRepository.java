package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {


    @Query("SELECT u FROM User u WHERE u.username = ?1")
    User findByUsername(String username);

    @Query("SELECT u FROM User u WHERE u.username = ?1 and u.active = true")
    User findByUsernameisActive(String username);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    @Query("SELECT DISTINCT u FROM User u LEFT JOIN FETCH u.empresa LEFT JOIN FETCH u.roles WHERE u.empresa.id = :empresaId")
    List<User> findByEmpresaId(@Param("empresaId") Long empresaId);
    java.util.Optional<User> findByIdAndEmpresaId(Long id, Long empresaId);

    @Query("SELECT u FROM User u LEFT JOIN FETCH u.empresa WHERE u.username = :username")
    User findByUsernameWithEmpresa(@Param("username") String username);

    @Query("SELECT u FROM User u LEFT JOIN FETCH u.empresa WHERE u.id = :id")
    Optional<User> findByIdWithEmpresa(@Param("id") Long id);

    @Query("SELECT u FROM User u WHERE u.active = true")
    Page<User> findActiveUsers(Pageable pageable);

    @Query("SELECT u FROM User u WHERE u.active = true AND u.empresa.id = :empresaId")
    Page<User> findActiveUsersByEmpresa(@Param("empresaId") Long empresaId, Pageable pageable);

    /**
     * P-145: listado de usuarios de la empresa para el admin: activos y pendientes de activacion
     * (los dados de baja, active=false con otro estado, no aparecen). Filtro por empresa explicito.
     */
    @Query("SELECT u FROM User u WHERE u.empresa.id = :empresaId AND (u.active = true "
            + "OR u.status = com.bolsadeideas.springboot.app.models.entity.UserStatus.PENDIENTE_ACTIVACION)")
    Page<User> findListadoByEmpresa(@Param("empresaId") Long empresaId, Pageable pageable);

    @Query("SELECT u FROM User u JOIN FETCH u.roles WHERE u.username = :username")
    Optional<User> findByUsernameWithRoles(@Param("username") String username);

    /**
     * P-115: usuarios a los que se puede asignar un pedido en la empresa indicada (activos y con
     * estado ACTIVO o sin estado). El filtro por empresa es explicito y no depende de tenantFilter.
     * La exclusion de ROLE_SUPER_ADMIN la hace EmpleadoPedidoService.
     */
    @Query("SELECT DISTINCT u FROM User u LEFT JOIN FETCH u.roles "
            + "WHERE u.empresa.id = :empresaId AND u.active = true "
            + "AND (u.status IS NULL OR u.status = com.bolsadeideas.springboot.app.models.entity.UserStatus.ACTIVO)")
    List<User> findAsignablesByEmpresaId(@Param("empresaId") Long empresaId);

    /**
     * P-134: numero de usuarios que tienen el rol. Recuento global (todas las empresas) a proposito:
     * solo lo ve el superadministrador en /superadmin/roles y nunca devuelve usuarios.
     */
    long countByRoles_Id(Long roleId);

}
