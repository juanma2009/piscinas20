package com.bolsadeideas.springboot.app.models.entity;

import java.io.Serializable;

import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;

@Entity
@Table(name = "facturas_items")
public class ItemFactura implements Serializable {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Integer cantidad;
	private String nombreEmitido;
	private String codigoEmitido;
	private Double precioEmitido;
	private Double descuentoEmitido;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "producto_id")
	private Producto producto;

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public Integer getCantidad() {
		return cantidad;
	}

	public void setCantidad(Integer cantidad) {
		this.cantidad = cantidad;
	}

	public Double calcularImporte() {
		if (precioEmitido != null && cantidad != null) {
			double descuento = descuentoEmitido == null ? 0 : descuentoEmitido;
			return cantidad.doubleValue() * precioEmitido * (1 - descuento / 100);
		}
		if (producto == null || producto.getPrecio() == null || cantidad == null) {
			return 0.0;
		}
		Double descuento = producto.getPrecio() * producto.getDescuento() / 100;
		Double precioConDescuento = producto.getPrecio() - descuento;
		return cantidad.doubleValue() * precioConDescuento;
	}

	public Producto getProducto() {
		return producto;
	}
	public String getNombreEmitido() { return nombreEmitido; }
	public void setNombreEmitido(String valor) { nombreEmitido = valor; }
	public String getCodigoEmitido() { return codigoEmitido; }
	public void setCodigoEmitido(String valor) { codigoEmitido = valor; }
	public Double getPrecioEmitido() { return precioEmitido; }
	public void setPrecioEmitido(Double valor) { precioEmitido = valor; }
	public Double getDescuentoEmitido() { return descuentoEmitido; }
	public void setDescuentoEmitido(Double valor) { descuentoEmitido = valor; }

	public void setProducto(Producto producto) {
		this.producto = producto;
	}
	
	private static final long serialVersionUID = 1L;

}
