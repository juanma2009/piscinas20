package com.bolsadeideas.springboot.app.models.entity;

import lombok.Getter;
import lombok.Setter;

import javax.persistence.*;

/**
 * P-134 fase 2: permisos de un rol sobre una sección ({@link SeccionApp}). Configuración global
 * (D3b): sin empresa_id ni tenantFilter, vale para todos los talleres. Denegar por defecto: sin fila
 * o con {@code ver = false} no hay acceso. ROLE_ADMIN no tiene filas (lo recibe todo por código).
 *
 * <p>La sección se guarda por nombre (varchar(30)). Si en BD queda un valor que ya no existe en el
 * enum, {@link SeccionAppConverter} lo lee como {@code null} (con WARN) en vez de romper la carga:
 * quien lea estas filas debe ignorar las que tengan {@code seccion == null}.
 */
@Entity
@Table(name = "permisos_rol",
        uniqueConstraints = @UniqueConstraint(name = "uk_permisos_rol_role_seccion",
                columnNames = {"role_id", "seccion"}))
@Getter
@Setter
public class PermisoRol {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "role_id", nullable = false, foreignKey = @ForeignKey(name = "fk_permisos_rol_role"))
    private Role role;

    @Convert(converter = SeccionAppConverter.class)
    @Column(name = "seccion", length = 30, nullable = false)
    private SeccionApp seccion;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean ver;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean crear;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean modificar;

    public PermisoRol() {
        // JPA
    }

    public PermisoRol(Role role, SeccionApp seccion, boolean ver, boolean crear, boolean modificar) {
        this.role = role;
        this.seccion = seccion;
        this.ver = ver;
        this.crear = crear;
        this.modificar = modificar;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PermisoRol)) return false;
        PermisoRol otro = (PermisoRol) o;
        return id != null && id.equals(otro.getId());
    }

    @Override
    public int hashCode() {
        // Constante: no cambia al persistir (igual que Role).
        return PermisoRol.class.hashCode();
    }

    @Override
    public String toString() {
        return "PermisoRol{id=" + id + ", seccion=" + seccion + ", ver=" + ver + ", crear=" + crear
                + ", modificar=" + modificar + "}";
    }
}
