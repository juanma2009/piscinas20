package com.bolsadeideas.springboot.app.models.dto.tiendaonline;

import com.bolsadeideas.springboot.app.models.entity.tiendaonline.CategoriaJoya;
import lombok.Getter;
import lombok.Setter;

/** Filtros del listado. {@code estado}: PUBLICADA, BORRADOR o vacio. */
@Getter
@Setter
public class FiltroTiendaJoya {
    private CategoriaJoya categoria;
    private String estado;
    private String q;
    private int page;
}
