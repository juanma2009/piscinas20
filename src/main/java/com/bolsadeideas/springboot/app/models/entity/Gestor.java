package com.bolsadeideas.springboot.app.models.entity;

import lombok.Getter;
import lombok.Setter;
import javax.persistence.*;
import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import java.math.BigDecimal;
import java.util.Date;

@Getter @Setter @Entity @Table(name = "gestores", uniqueConstraints = @UniqueConstraint(columnNames = "empresa_id"))
public class Gestor {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @OneToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "empresa_id", nullable = false) private Empresa empresa;
    @NotBlank private String nombre;
    private String direccion;
    private String telefono;
    private String web;
    @NotBlank @Email private String email;
    @Column(length = 2000) private String observaciones;
    @Column(precision = 12, scale = 2) private BigDecimal cuota = BigDecimal.ZERO;
    private Integer diasAntelacionCierre = 7;
    private boolean activo = true;
    @Temporal(TemporalType.TIMESTAMP) private Date creadoEn;
    @Temporal(TemporalType.TIMESTAMP) private Date actualizadoEn;
    @PrePersist void crear() { creadoEn = actualizadoEn = new Date(); if (diasAntelacionCierre == null) diasAntelacionCierre = 7; }
    @PreUpdate void actualizar() { actualizadoEn = new Date(); }
}
