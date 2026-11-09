package com.bolsadeideas.springboot.app.models.entity;

import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Filter;
import javax.persistence.*;
import javax.validation.constraints.NotBlank;
import java.math.BigDecimal;
import java.time.LocalDate;

@Getter @Setter @Entity @Table(name = "gastos_taller") @Filter(name = "tenantFilter", condition = "empresa_id = :tenantId")
public class GastoTaller {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "empresa_id", nullable = false) private Empresa empresa;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "proveedor_id") private Proveedor proveedor;
    private LocalDate fecha;
    @NotBlank private String concepto;
    @Column(precision = 12, scale = 2, nullable = false) private BigDecimal importe;
    private String referenciaFactura;
    @Column(length = 2000) private String observaciones;
    private boolean enviadoGestor;
    @PrePersist void preparar() { if (fecha == null) fecha = LocalDate.now(); if (empresa == null && com.bolsadeideas.springboot.app.util.TenantContext.getCurrentTenant() != null) { Empresa e = new Empresa(); e.setId(com.bolsadeideas.springboot.app.util.TenantContext.getCurrentTenant()); empresa = e; } }
}
