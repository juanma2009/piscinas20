package com.bolsadeideas.springboot.app.models.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/**
 * P-134: formulario de alta y edición de roles en {@code /superadmin/roles}. Sustituye al enlace directo de la
 * entidad {@code Role} (regla Sonar S4684): no tiene {@code nombre} (el código técnico se genera al crear y no
 * cambia nunca) ni {@code sistema}.
 *
 * <p>{@code estado}: casilla "Activo" con el marcador {@code _estado} de Spring (sin marcar = false). Si no llega
 * ni la casilla ni el marcador queda {@code null}: al crear, activo; al editar, sin cambios.</p>
 */
@Getter
@Setter
@NoArgsConstructor
public class RoleForm {

    /** Solo en edición. */
    private Long id;

    @NotBlank(message = "Indica el nombre del rol.")
    @Size(max = 60, message = "El nombre del rol no puede tener más de 60 caracteres.")
    private String etiqueta;

    @Size(max = 255, message = "La descripción no puede tener más de 255 caracteres.")
    private String descripcion;

    private Boolean estado;
}
