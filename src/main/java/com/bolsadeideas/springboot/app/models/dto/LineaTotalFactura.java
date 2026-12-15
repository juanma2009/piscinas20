package com.bolsadeideas.springboot.app.models.dto;

/**
 * P-140: una fila por línea de factura (o una fila con los campos de línea a null si la factura no tiene líneas)
 * con los importes necesarios para calcular el total a pagar sin cargar la entidad {@code Factura}
 * (que trae {@code pdfEmitido}). La rellenan las consultas {@code IFacturaDao.lineasParaTotalesDeEmpresa[EnPeriodo]}.
 */
public class LineaTotalFactura {

	private final Long facturaId;
	private final Double total;
	private final Double iva;
	private final Double ivaTotal;
	private final Double retencionIrpf;
	private final Integer cantidad;
	private final Double precioEmitido;
	private final Double descuentoEmitido;
	private final Double precioProducto;
	private final Integer descuentoProducto;

	@SuppressWarnings("java:S107") // constructor de proyección JPQL: un argumento por columna.
	public LineaTotalFactura(Long facturaId, Double total, Double iva, Double ivaTotal, Double retencionIrpf,
			Integer cantidad, Double precioEmitido, Double descuentoEmitido, Double precioProducto, Integer descuentoProducto) {
		this.facturaId = facturaId;
		this.total = total;
		this.iva = iva;
		this.ivaTotal = ivaTotal;
		this.retencionIrpf = retencionIrpf;
		this.cantidad = cantidad;
		this.precioEmitido = precioEmitido;
		this.descuentoEmitido = descuentoEmitido;
		this.precioProducto = precioProducto;
		this.descuentoProducto = descuentoProducto;
	}

	public Long getFacturaId() { return facturaId; }
	public Double getTotal() { return total; }
	public Double getIva() { return iva; }
	public Double getIvaTotal() { return ivaTotal; }
	public Double getRetencionIrpf() { return retencionIrpf; }
	public Integer getCantidad() { return cantidad; }
	public Double getPrecioEmitido() { return precioEmitido; }
	public Double getDescuentoEmitido() { return descuentoEmitido; }
	public Double getPrecioProducto() { return precioProducto; }
	public Integer getDescuentoProducto() { return descuentoProducto; }
}
