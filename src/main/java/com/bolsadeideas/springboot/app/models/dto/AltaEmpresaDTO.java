package com.bolsadeideas.springboot.app.models.dto;

import lombok.Getter;
import lombok.Setter;
import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.time.LocalDate;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;

@Getter
@Setter
public class AltaEmpresaDTO {
    @NotBlank private String nombre;
    @NotBlank private String nombreFiscal;
    @NotBlank private String nif;
    @NotBlank private String direccion;
    private String codigoPostal;
    private String ciudad;
    private String provincia;
    private String telefono;
    @NotBlank @Email private String email;
    @NotBlank private String administradorNombre;
    private String administradorTelefono;
    @NotBlank private String administradorUsername;
    @NotBlank private String tipoContrato;
    @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) private LocalDate inicioContrato;
    @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) private LocalDate vencimientoContrato;
    @NotNull private BigDecimal importeContrato;
}
