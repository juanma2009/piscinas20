package com.bolsadeideas.springboot.app.models.dto;

/**
 * P-130: totales del inventario valorado por material normalizado
 * ({@code upper(trim(coalesce(tipoMaterial,'')))}; cadena vacía = "Sin clasificar").
 * Todos los importes y cantidades solo suman productos con cantidad > 0.
 */
public interface TotalMaterialInventario {
	/** Material normalizado; "" si el producto no tiene material. */
	String getMaterial();
	/** Número de productos del grupo (incluye los de cantidad <= 0). */
	Long getNumProductos();
	/** Suma de cantidad de los productos con unidad GR. */
	Double getGramos();
	/** Suma de cantidad del resto de unidades (UDS, ML, nula u otras). */
	Double getUnidades();
	/** Suma de cantidad x precioCompra (precio nulo cuenta 0). */
	Double getValorCompra();
	/** Suma de cantidad x precioPorGramo de los productos GR con precio por gramo. */
	Double getValorPorGramo();
	/** Productos GR con cantidad > 0 y sin precio por gramo. */
	Long getSinPrecioPorGramo();
}
