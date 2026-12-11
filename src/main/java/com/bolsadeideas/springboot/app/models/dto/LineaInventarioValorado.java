package com.bolsadeideas.springboot.app.models.dto;

/**
 * P-130: proyección de una fila del informe de inventario (valorado y stock bajo).
 * Solo las columnas que necesita el informe; no carga la entidad {@code Producto}.
 * El nombre del proveedor llega por LEFT JOIN y puede ser nulo.
 */
public interface LineaInventarioValorado {
	Long getId();
	String getCodigo();
	String getNombre();
	String getProveedor();
	String getTipoMaterial();
	String getPureza();
	String getUnidadMedida();
	Double getCantidad();
	Double getPrecioCompra();
	Double getPrecioPorGramo();
}
