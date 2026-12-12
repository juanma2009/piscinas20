package com.bolsadeideas.springboot.app.models.dto.tiendaonline;

import com.bolsadeideas.springboot.app.models.entity.tiendaonline.CategoriaJoya;
import lombok.Getter;
import lombok.Setter;

import javax.validation.constraints.DecimalMax;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Formulario de joya (no se enlaza la entidad). */
@Getter
@Setter
public class TiendaJoyaForm {

    private Long id;

    @Size(max = 30, message = "Maximo 30 caracteres")
    @Pattern(regexp = "^[A-Za-z0-9-]*$", message = "Solo letras, numeros y guion")
    private String referencia;

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 120, message = "Maximo 120 caracteres")
    private String nombre;

    @NotNull(message = "La categoria es obligatoria")
    private CategoriaJoya categoria;

    @Size(max = 2000, message = "Maximo 2000 caracteres")
    private String descripcion;

    @NotNull(message = "El precio base es obligatorio")
    @DecimalMin(value = "0.00", message = "El precio no puede ser negativo")
    @DecimalMax(value = "999999.99", message = "El precio maximo es 999.999,99")
    private BigDecimal precioBase;

    private List<MetalAdmitidoForm> metales = new ArrayList<>();

    private boolean admiteDosMetales;

    @DecimalMin(value = "0.00", message = "El suplemento no puede ser negativo")
    @DecimalMax(value = "999999.99", message = "El suplemento maximo es 999.999,99")
    private BigDecimal suplementoDosMetales = BigDecimal.ZERO;

    @Size(max = 30, message = "Maximo 30 caracteres")
    private String medidaEtiqueta;

    private boolean medidaObligatoria;

    private List<String> medidas = new ArrayList<>();

    private int orden;

    private boolean publicada;
}
