package com.bolsadeideas.springboot.app.models.entity;

import lombok.Getter;
import lombok.Setter;
import javax.persistence.*;
import java.util.Date;

@Getter @Setter @Entity @Table(name = "envios_gestor", uniqueConstraints = @UniqueConstraint(columnNames = {"empresa_id", "ejercicio", "trimestre"}))
public class EnvioGestor {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "empresa_id", nullable = false) private Empresa empresa;
    private Integer ejercicio;
    private Integer trimestre;
    @Temporal(TemporalType.TIMESTAMP) private Date enviadoEn;
    private String destinatario;
}
