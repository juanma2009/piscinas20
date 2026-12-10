package com.bolsadeideas.springboot.app.models.dto;

import java.util.Objects;

/**
 * P-115: una opcion del desplegable "Joyero asignado" del formulario de pedido.
 * Clase con getters (no record) para que Thymeleaf/SpEL lea {@code id}, {@code etiqueta},
 * {@code historico} y {@code seleccionada}.
 */
public class OpcionEmpleado {

    /** Id del usuario; null en la opcion vacia y en el historico sin usuario (value=""). */
    private final Long id;
    /** Texto visible, sin el sufijo " (histórico)" (lo añade la plantilla si historico=true). */
    private final String etiqueta;
    private final boolean historico;
    private final boolean seleccionada;

    public OpcionEmpleado(Long id, String etiqueta, boolean historico, boolean seleccionada) {
        this.id = id;
        this.etiqueta = etiqueta;
        this.historico = historico;
        this.seleccionada = seleccionada;
    }

    public Long getId() { return id; }

    public String getEtiqueta() { return etiqueta; }

    public boolean isHistorico() { return historico; }

    public boolean isSeleccionada() { return seleccionada; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof OpcionEmpleado)) return false;
        OpcionEmpleado that = (OpcionEmpleado) o;
        return historico == that.historico && seleccionada == that.seleccionada
                && Objects.equals(id, that.id) && Objects.equals(etiqueta, that.etiqueta);
    }

    @Override
    public int hashCode() { return Objects.hash(id, etiqueta, historico, seleccionada); }

    @Override
    public String toString() {
        return "OpcionEmpleado{id=" + id + ", etiqueta='" + etiqueta + "', historico=" + historico
                + ", seleccionada=" + seleccionada + "}";
    }
}
