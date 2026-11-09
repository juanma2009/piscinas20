package com.bolsadeideas.springboot.app.models.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.persistence.*;
import java.io.Serializable;
import java.util.Date;
import java.time.LocalDate;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;

import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;

@FilterDef(name = "tenantFilter", parameters = @ParamDef(name = "tenantId", type = "long"))
@Entity
@Data
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "EMPRESAS")
public class Empresa implements Serializable {
    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String nombre;

    private String cif;

    private String nombreFiscal;

    private String codigoPostal;

    private String ciudad;

    private String provincia;

    @Lob
    private byte[] logo;

    private String logoContentType;

    private String direccion;

    private String telefono;

    private String email;

    private String licencia; // Código de licencia vendido

    private String tipoContrato;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate inicioContrato;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate vencimientoContrato;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate pagoCubiertoHasta;

    @Column(precision = 12, scale = 2)
    private BigDecimal importeContrato;

    @Column(nullable = true)
    private boolean activo = true; // Para poder suspender empresas si no pagan

    @Column(length = 500)
    private String motivoDesactivacion;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "create_at")
    private Date createAt;

    @PrePersist
    public void prePersist() {
        createAt = new Date();
    }
}
