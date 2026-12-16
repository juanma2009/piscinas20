package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.PermisoRol;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

/**
 * P-134 fase 2: permisos por sección de cada rol. Configuración global (sin empresa_id, D3b):
 * no hay filtro por empresa porque los permisos valen para todos los talleres; solo los escribe
 * el superadministrador. Las filas con {@code seccion == null} (valor desconocido en BD, ver
 * {@code SeccionAppConverter}) deben ignorarse al leer.
 */
public interface PermisoRolRepository extends JpaRepository<PermisoRol, Long> {

    /**
     * Login: filas de todos los roles indicados. No llamar con una colección vacía (en PostgreSQL
     * {@code IN ()} es un error de sintaxis): el llamador devuelve vacío sin consultar.
     */
    List<PermisoRol> findByRole_IdIn(Collection<Long> roleIds);

    /** Pantalla de permisos de un rol (fase 2b). */
    List<PermisoRol> findByRole_Id(Long roleId);

    /** Seeder: solo se siembran los roles sin ninguna fila. */
    boolean existsByRole_Id(Long roleId);

    /**
     * Borra las filas de un rol antes de borrarlo (en H2, ddl-auto no crea el ON DELETE CASCADE).
     * Consulta masiva: no carga las entidades. Requiere transacción.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM PermisoRol p WHERE p.role.id = :roleId")
    void deleteByRole_Id(@Param("roleId") Long roleId);
}
