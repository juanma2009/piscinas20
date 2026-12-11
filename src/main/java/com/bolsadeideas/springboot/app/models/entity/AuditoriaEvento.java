package com.bolsadeideas.springboot.app.models.entity;

import lombok.Getter;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.Immutable;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.PrePersist;
import javax.persistence.Table;
import java.time.Instant;

/**
 * Evento del log de auditoría (P-120, spec D1). Tabla de solo inserción:
 * <ul>
 *   <li>{@link Immutable} y todas las columnas {@code updatable = false}: Hibernate nunca emite UPDATE.</li>
 *   <li>Sin setters: se construye con {@link #builder()}.</li>
 *   <li>Sin claves foráneas: {@code empresa_id} y {@code usuario_id} son ids sueltos y
 *       {@code username}/{@code usuario_nombre} son una foto del momento.</li>
 *   <li>En PostgreSQL, el trigger {@code trg_auditoria_solo_insercion} (V1019) prohíbe UPDATE y
 *       el DELETE de filas de menos de 90 días.</li>
 * </ul>
 * Los textos deben llegar ya saneados y truncados (AuditoriaSaneador, dev-backend):
 * nunca contraseñas, hashes, códigos 2FA, tokens, id de sesión ni query string.
 */
@Entity
@Immutable
@Table(name = "auditoria_eventos")
@Filter(name = "tenantFilter", condition = "empresa_id = :tenantId")
@Getter
public class AuditoriaEvento {

    public static final int LARGO_USERNAME = 100;
    public static final int LARGO_USUARIO_NOMBRE = 150;
    public static final int LARGO_MOTIVO = 40;
    public static final int LARGO_ENTIDAD_ID = 64;
    public static final int LARGO_ENTIDAD_REF = 100;
    public static final int LARGO_DETALLE = 4000;
    public static final int LARGO_RUTA = 255;
    public static final int LARGO_METODO_HTTP = 10;
    public static final int LARGO_IP = 45;
    public static final int LARGO_USER_AGENT = 255;
    public static final int LARGO_SESION_REF = 16;
    public static final int LARGO_INSTANCIA = 12;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(updatable = false)
    private Long id;

    /** Instante del evento (UTC). */
    @Column(nullable = false, updatable = false)
    private Instant fecha;

    @Column(name = "empresa_id", updatable = false)
    private Long empresaId;

    @Column(name = "usuario_id", updatable = false)
    private Long usuarioId;

    @Column(length = LARGO_USERNAME, updatable = false)
    private String username;

    @Column(name = "usuario_nombre", length = LARGO_USUARIO_NOMBRE, updatable = false)
    private String usuarioNombre;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private CategoriaAuditoria categoria;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40, updatable = false)
    private TipoEventoAuditoria tipo;

    /** Código del motivo de un fallo (CREDENCIALES, USUARIO_DESACTIVADO...). Nunca el mensaje de la excepción. */
    @Column(length = LARGO_MOTIVO, updatable = false)
    private String motivo;

    @Enumerated(EnumType.STRING)
    @Column(length = 40, updatable = false)
    private SeccionAuditoria seccion;

    @Enumerated(EnumType.STRING)
    @Column(length = 40, updatable = false)
    private EntidadAuditoria entidad;

    @Column(name = "entidad_id", length = LARGO_ENTIDAD_ID, updatable = false)
    private String entidadId;

    @Column(name = "entidad_ref", length = LARGO_ENTIDAD_REF, updatable = false)
    private String entidadRef;

    /** JSON de cambios o datos del envío, ya truncado a 4000. */
    @Column(length = LARGO_DETALLE, updatable = false)
    private String detalle;

    /** Ruta sin query string. */
    @Column(length = LARGO_RUTA, updatable = false)
    private String ruta;

    @Column(name = "metodo_http", length = LARGO_METODO_HTTP, updatable = false)
    private String metodoHttp;

    @Column(length = LARGO_IP, updatable = false)
    private String ip;

    @Column(name = "user_agent", length = LARGO_USER_AGENT, updatable = false)
    private String userAgent;

    /** Primeros 16 hex del SHA-256 del id de sesión (nunca el id de sesión). */
    @Column(name = "sesion_ref", length = LARGO_SESION_REF, updatable = false)
    private String sesionRef;

    /** {@code company}, {@code superadmin} o {@code combined}. */
    @Column(length = LARGO_INSTANCIA, updatable = false)
    private String instancia;

    /** Solo para JPA. */
    protected AuditoriaEvento() {
    }

    private AuditoriaEvento(Builder b) {
        if (b.tipo == null) {
            throw new IllegalArgumentException("tipo es obligatorio");
        }
        if (b.categoria != null && b.categoria != b.tipo.getCategoria()) {
            throw new IllegalArgumentException("La categoría no corresponde al tipo " + b.tipo);
        }
        this.fecha = b.fecha;
        this.empresaId = b.empresaId;
        this.usuarioId = b.usuarioId;
        this.username = b.username;
        this.usuarioNombre = b.usuarioNombre;
        this.tipo = b.tipo;
        this.categoria = b.tipo.getCategoria();
        this.motivo = b.motivo;
        this.seccion = b.seccion;
        this.entidad = b.entidad;
        this.entidadId = b.entidadId;
        this.entidadRef = b.entidadRef;
        this.detalle = b.detalle;
        this.ruta = b.ruta;
        this.metodoHttp = b.metodoHttp;
        this.ip = b.ip;
        this.userAgent = b.userAgent;
        this.sesionRef = b.sesionRef;
        this.instancia = b.instancia;
    }

    @PrePersist
    void prePersist() {
        if (fecha == null) {
            fecha = Instant.now();
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Constructor de eventos. La categoría se deduce del tipo. */
    public static final class Builder {
        private Instant fecha;
        private Long empresaId;
        private Long usuarioId;
        private String username;
        private String usuarioNombre;
        private CategoriaAuditoria categoria;
        private TipoEventoAuditoria tipo;
        private String motivo;
        private SeccionAuditoria seccion;
        private EntidadAuditoria entidad;
        private String entidadId;
        private String entidadRef;
        private String detalle;
        private String ruta;
        private String metodoHttp;
        private String ip;
        private String userAgent;
        private String sesionRef;
        private String instancia;

        private Builder() {
        }

        /** Opcional: si es nulo se usa el instante del guardado. */
        public Builder fecha(Instant v) { this.fecha = v; return this; }
        public Builder empresaId(Long v) { this.empresaId = v; return this; }
        public Builder usuarioId(Long v) { this.usuarioId = v; return this; }
        public Builder username(String v) { this.username = v; return this; }
        public Builder usuarioNombre(String v) { this.usuarioNombre = v; return this; }
        /** Opcional: si se indica, debe coincidir con la del tipo. */
        public Builder categoria(CategoriaAuditoria v) { this.categoria = v; return this; }
        public Builder tipo(TipoEventoAuditoria v) { this.tipo = v; return this; }
        public Builder motivo(String v) { this.motivo = v; return this; }
        public Builder seccion(SeccionAuditoria v) { this.seccion = v; return this; }
        public Builder entidad(EntidadAuditoria v) { this.entidad = v; return this; }
        public Builder entidadId(String v) { this.entidadId = v; return this; }
        public Builder entidadRef(String v) { this.entidadRef = v; return this; }
        public Builder detalle(String v) { this.detalle = v; return this; }
        public Builder ruta(String v) { this.ruta = v; return this; }
        public Builder metodoHttp(String v) { this.metodoHttp = v; return this; }
        public Builder ip(String v) { this.ip = v; return this; }
        public Builder userAgent(String v) { this.userAgent = v; return this; }
        public Builder sesionRef(String v) { this.sesionRef = v; return this; }
        public Builder instancia(String v) { this.instancia = v; return this; }

        public AuditoriaEvento build() {
            return new AuditoriaEvento(this);
        }
    }
}
