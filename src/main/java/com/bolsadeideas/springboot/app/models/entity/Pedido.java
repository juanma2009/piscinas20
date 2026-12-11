package com.bolsadeideas.springboot.app.models.entity;

import lombok.*;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;
import org.springframework.format.annotation.DateTimeFormat;

import javax.persistence.*;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

@Entity
@Data
@AllArgsConstructor
@NoArgsConstructor
@ToString(exclude = {"archivosAdjuntos", "comentarios", "empresa"})
@EqualsAndHashCode(exclude = {"archivosAdjuntos", "comentarios", "empresa"})
@Table(name = "PEDIDO")
@Filter(name = "tenantFilter", condition = "empresa_id = :tenantId")
public class Pedido implements Serializable {
    private static final long serialVersionUID = 1456456L;

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "IDENTIFICADOR")
    @SequenceGenerator(sequenceName = "pedido_seq", allocationSize = 1, name = "IDENTIFICADOR")
    private Long npedido;

    @Column(name = "numero_empresa")
    private Long numeroEmpresa;

    @ManyToOne(fetch = FetchType.EAGER)
    private Cliente cliente;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    @Temporal(TemporalType.DATE)
    private Date dfecha;

    private String observacion;

    //se añade el estado del pedido con un valor por defecto de PENDIENTE
    private String estado;

    private String tipoPedido;

    private Boolean facturado = false;//defecto es false

    private Boolean enviadoSms = false;//defecto es false

    private String grupo;

    private String subgrupo;

    private String pieza;

    private String tipo;

    private Double peso;

    private String ref;

    private String horas;

    private Double cobrado;

    private String empleado;

    /**
     * P-115: id del usuario (joyero) al que está asignado el pedido. Nulo en pedidos
     * antiguos cuyo texto {@code empleado} no corresponde a un único usuario de la empresa.
     * Es un Long simple, sin relación JPA con User, para no serializar el usuario en el
     * JSON de RestPedidoController. FK con ON DELETE SET NULL en V1016.
     */
    @Column(name = "empleado_usuario_id")
    private Long empleadoUsuarioId;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private Date fechaFinalizado;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private Date fechaEntrega;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "empresa_id")
    private Empresa empresa;

    //fecha de envio de sms
    @Temporal(TemporalType.DATE)
    private Date fechaEnvioSms;

    //estado de envio del sms (enviado, no enviado)
    private String estadoEnvioSms;

    private String borrador;

    private String observaciones;

    //añadir una variable que guarde los archivos adjuntos en un arraylist

    @OneToMany(mappedBy = "pedido", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ArchivoAdjunto> archivosAdjuntos = new ArrayList<>();

    @PrePersist
    public void prePersist() {
        dfecha = new Date();
        if (this.empresa == null && com.bolsadeideas.springboot.app.util.TenantContext.getCurrentTenant() != null) {
            Empresa e = new Empresa();
            e.setId(com.bolsadeideas.springboot.app.util.TenantContext.getCurrentTenant());
            this.empresa = e;
        }
    }

    // Relación con Comentario
    @OneToMany(mappedBy = "pedido", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Comentario> comentarios = new ArrayList<>();

    public String getClientes() {
      return  this.cliente != null ? this.cliente.getNombre():"---";


    }

    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean activo = true;  // Valor por defecto: true (todos los existentes quedan activos)
//----metodos /

    // Método útil para dar de baja
    public void darDeBaja() {
        this.activo = false;
    }

    // Método para reactivar (por si acaso)
    public void reactivar() {
        this.activo = true;
    }

    /**
     * Estado normalizado del SMS de pedido terminado (P-126): ENVIADO, ERROR, SIN_TELEFONO, DESACTIVADO_CLIENTE,
     * DESACTIVADO o NO_ENVIADO.
     * Interpreta también los valores antiguos ("Mensaje: 200 OK", "Error en el envío: ...").
     */
    @Transient
    public String getEstadoSmsClave() {
        if (Boolean.TRUE.equals(enviadoSms)) {
            return "ENVIADO";
        }
        String e = estadoEnvioSms != null ? estadoEnvioSms.trim() : "";
        if (e.regionMatches(true, 0, "ERROR", 0, 5)) {
            return "ERROR";
        }
        if ("SIN_TELEFONO".equals(e)) {
            return "SIN_TELEFONO";
        }
        if ("DESACTIVADO_CLIENTE".equals(e)) {
            return "DESACTIVADO_CLIENTE";
        }
        if ("DESACTIVADO".equals(e)) {
            return "DESACTIVADO";
        }
        return "NO_ENVIADO";
    }

    /** Etiqueta para pantalla del estado del SMS: Enviado, Error, Sin teléfono, Desactivado por el cliente, Desactivado o No enviado. */
    @Transient
    public String getEstadoSmsTexto() {
        switch (getEstadoSmsClave()) {
            case "ENVIADO": return "Enviado";
            case "ERROR": return "Error";
            case "SIN_TELEFONO": return "Sin teléfono";
            case "DESACTIVADO_CLIENTE": return "Desactivado por el cliente";
            case "DESACTIVADO": return "Desactivado";
            default: return "No enviado";
        }
    }

    // Métodos para agregar y eliminar comentarios
    public void addComentario(Comentario comentario) {
        comentarios.add(comentario);
        comentario.setPedido(this);
    }

    public void removeComentario(Comentario comentario) {
        comentarios.remove(comentario);
        comentario.setPedido(null);
    }



}



