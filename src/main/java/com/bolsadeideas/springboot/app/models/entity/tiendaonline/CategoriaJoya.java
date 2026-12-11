package com.bolsadeideas.springboot.app.models.entity.tiendaonline;

public enum CategoriaJoya {
    ANILLO("AN", "Anillo"), COLLAR("CO", "Collar"), PULSERA("PU", "Pulsera"),
    PENDIENTES("PE", "Pendientes"), OTRO("OT", "Otro");

    private final String prefijo;
    private final String nombre;

    CategoriaJoya(String prefijo, String nombre) { this.prefijo = prefijo; this.nombre = nombre; }

    public String getPrefijo() { return prefijo; }
    public String getNombre() { return nombre; }
}
