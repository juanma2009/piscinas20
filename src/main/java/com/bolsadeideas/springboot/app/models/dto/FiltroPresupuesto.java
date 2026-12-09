package com.bolsadeideas.springboot.app.models.dto;

import com.bolsadeideas.springboot.app.models.entity.EstadoPresupuesto;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDate;

/**
 * Filtros del listado de presupuestos (P-117). Llega por GET
 * ({@code ?cliente=&estado=&desde=&hasta=&numero=}). La empresa nunca viaja aquí:
 * la pone {@code PresupuestoService} desde {@code TenantContext}.
 */
@Getter
@Setter
@NoArgsConstructor
public class FiltroPresupuesto {

    /** Id del cliente (de la empresa actual; si es de otra, el listado sale vacío). */
    private Long cliente;

    /** Estado, incluido {@code CADUCADO} (calculado). */
    private EstadoPresupuesto estado;

    /** Fecha de emisión mínima (inclusive). */
    private LocalDate desde;

    /** Fecha de emisión máxima (inclusive). */
    private LocalDate hasta;

    /** Texto contenido en el número (por ejemplo "2026-0001"). */
    private String numero;

    public FiltroPresupuesto(Long cliente, EstadoPresupuesto estado, LocalDate desde, LocalDate hasta, String numero) {
        this.cliente = cliente;
        this.estado = estado;
        this.desde = desde;
        this.hasta = hasta;
        this.numero = numero;
    }

    /**
     * URL del listado con los filtros activos, para que la paginación los conserve
     * (el paginador añade {@code &page=N}).
     */
    public String urlListado(String base) {
        UriComponentsBuilder b = UriComponentsBuilder.fromPath(base);
        if (cliente != null) b.queryParam("cliente", cliente);
        if (estado != null) b.queryParam("estado", estado.name());
        if (desde != null) b.queryParam("desde", desde.toString());
        if (hasta != null) b.queryParam("hasta", hasta.toString());
        if (numero != null && !numero.trim().isEmpty()) b.queryParam("numero", numero.trim());
        return b.encode().build().toUriString();
    }
}
