package com.bolsadeideas.springboot.app.models.entity;

import com.bolsadeideas.springboot.app.models.service.TipoCorreo;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.Filter;

import javax.persistence.*;
import java.io.Serializable;
import java.util.Date;
import java.util.regex.Pattern;

/**
 * P-145 1b: registro de cada intento de envío de correo (tabla {@code correo_envios}).
 * {@code empresa} es nula en los envíos de plataforma (p. ej. alta de empresa desde superadmin).
 * El destinatario se guarda enmascarado y el error recortado y limpio: nunca contraseñas, tokens ni enlaces.
 * Usar {@link #registrar} para crear filas: aplica el enmascarado y la limpieza.
 */
@Getter
@Setter
@NoArgsConstructor
@ToString(exclude = "empresa")
@EqualsAndHashCode(of = "id")
@Entity
@Table(name = "correo_envios",
        indexes = @Index(name = "ix_correo_envios_empresa_fecha", columnList = "empresa_id, fecha"))
@Filter(name = "tenantFilter", condition = "empresa_id = :tenantId")
public class CorreoEnvio implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final int DESTINATARIO_MAX = 255;
    public static final int ERROR_MAX = 255;

    /** URLs completas (los enlaces de activación llevan el token). */
    private static final Pattern URL = Pattern.compile("(?i)\\b(?:https?|ftp)://\\S+");
    /** Pares clave=valor o clave: valor sensibles (token=..., password: ..., etc.). */
    private static final Pattern SECRETO = Pattern.compile(
            "(?iu)\\b(token|password|passwd|pwd|contrase(?:ñ|n)a|secret|apikey|api[-_]key|authorization)\\b\\s*[=:]\\s*\\S+");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "empresa_id", foreignKey = @ForeignKey(name = "fk_correo_envios_empresa"))
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Empresa empresa;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha", nullable = false)
    private Date fecha;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 30)
    private TipoCorreo tipo;

    @Column(name = "destinatario", length = DESTINATARIO_MAX)
    private String destinatario;

    @Enumerated(EnumType.STRING)
    @Column(name = "resultado", nullable = false, length = 20)
    private ResultadoCorreo resultado;

    @Column(name = "error", length = ERROR_MAX)
    private String error;

    /**
     * Crea una fila lista para guardar. {@code destinatarioPlano} se enmascara y {@code error} se limpia
     * (sin URLs ni valores de token/contraseña) y se recorta a {@value #ERROR_MAX} caracteres.
     */
    public static CorreoEnvio registrar(Empresa empresa, TipoCorreo tipo, String destinatarioPlano,
                                        ResultadoCorreo resultado, String error) {
        CorreoEnvio c = new CorreoEnvio();
        c.empresa = empresa;
        c.tipo = tipo;
        c.destinatario = enmascarar(destinatarioPlano);
        c.resultado = resultado;
        c.error = limpiarError(error);
        c.fecha = new Date();
        return c;
    }

    /** "juan.perez@taller.es" → "j***@taller.es". Nulo o vacío → nulo; sin "@" → "***". */
    public static String enmascarar(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        String e = email.trim();
        int arroba = e.lastIndexOf('@');
        if (arroba <= 0 || arroba == e.length() - 1) {
            return "***";
        }
        String enmascarado = e.charAt(0) + "***" + e.substring(arroba);
        return enmascarado.length() > DESTINATARIO_MAX ? enmascarado.substring(0, DESTINATARIO_MAX) : enmascarado;
    }

    /** Quita URLs y valores de token/contraseña y recorta a {@value #ERROR_MAX}. Nulo o vacío → nulo. */
    public static String limpiarError(String error) {
        if (error == null || error.isBlank()) {
            return null;
        }
        String limpio = URL.matcher(error).replaceAll("[enlace]");
        limpio = SECRETO.matcher(limpio).replaceAll("$1=[oculto]");
        limpio = limpio.replaceAll("\\s+", " ").trim();
        return limpio.length() > ERROR_MAX ? limpio.substring(0, ERROR_MAX) : limpio;
    }

    @PrePersist
    void antesDeGuardar() {
        if (fecha == null) {
            fecha = new Date();
        }
        error = limpiarError(error);
        if (destinatario != null && destinatario.length() > DESTINATARIO_MAX) {
            destinatario = destinatario.substring(0, DESTINATARIO_MAX);
        }
    }
}
