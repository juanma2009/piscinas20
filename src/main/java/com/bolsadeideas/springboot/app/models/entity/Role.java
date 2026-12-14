package com.bolsadeideas.springboot.app.models.entity;

import lombok.Getter;
import lombok.Setter;

import javax.persistence.*;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Rol de usuario (P-134). Configuración global del producto: sin empresa_id ni tenantFilter
 * (decisión D2). El código técnico ({@code nombre}, p. ej. ROLE_TIENDA) no cambia nunca;
 * lo que se edita es el nombre visible ({@code etiqueta}).
 */
@Entity
@Table(name = "roles", uniqueConstraints = @UniqueConstraint(name = "uk_roles_nombre", columnNames = "nombre"))
@Getter
@Setter
public class Role {

    public static final String PREFIJO = "ROLE_";
    public static final String SUPER_ADMIN = "ROLE_SUPER_ADMIN";
    public static final String ADMIN = "ROLE_ADMIN";
    public static final String TIENDA = "ROLE_TIENDA";
    public static final String TALLER = "ROLE_TALLER";
    public static final String USER = "ROLE_USER";

    /** Roles del sistema (D7) y su nombre visible por defecto, en orden de presentación. */
    public static final Map<String, String> ROLES_SISTEMA;

    static {
        Map<String, String> m = new LinkedHashMap<>();
        m.put(SUPER_ADMIN, "Superadministrador");
        m.put(ADMIN, "Administrador");
        m.put(TIENDA, "Tienda");
        m.put(TALLER, "Taller");
        m.put(USER, "Usuario (antiguo)");
        ROLES_SISTEMA = Collections.unmodifiableMap(m);
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Código técnico (ROLE_X). Único (uk_roles_nombre); no se cambia al editar. */
    @Column(length = 50, nullable = false)
    private String nombre;

    /** Nombre visible ("Tienda", "Contable"...). */
    @Column(length = 60)
    private String etiqueta;

    private String descripcion;

    /** Rol del sistema: no se puede eliminar ni desactivar. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean sistema;

    /** Activo por defecto: un rol inactivo no concede su autoridad (P-134, criterio 10). */
    @Column(columnDefinition = "boolean default true")
    private boolean estado = true;

    /** Nombre para mostrar: la etiqueta o, si está vacía, el código sin el prefijo ROLE_. */
    public String getNombreVisible() {
        if (etiqueta != null && !etiqueta.trim().isEmpty()) {
            return etiqueta.trim();
        }
        if (nombre == null) {
            return "";
        }
        return nombre.startsWith(PREFIJO) ? nombre.substring(PREFIJO.length()) : nombre;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Role)) return false;
        Role otro = (Role) o;
        return id != null && id.equals(otro.getId());
    }

    @Override
    public int hashCode() {
        // Constante: no cambia al persistir (los roles viven en el HashSet<Role> de User).
        return Role.class.hashCode();
    }

    @Override
    public String toString() {
        return "Role{id=" + id + ", nombre=" + nombre + ", estado=" + estado + ", sistema=" + sistema + "}";
    }
}
