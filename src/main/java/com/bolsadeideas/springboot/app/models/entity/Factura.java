package com.bolsadeideas.springboot.app.models.entity;

import com.fasterxml.jackson.annotation.JsonBackReference;
import lombok.Data;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;
import org.springframework.format.annotation.DateTimeFormat;

import javax.persistence.*;
import javax.validation.constraints.NotBlank;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

@Entity
@Data
@Table(name = "facturas", uniqueConstraints = @UniqueConstraint(columnNames = {"empresa_id", "serie_factura", "ejercicio_serie", "numero_serie"}))
@FilterDef(name = "tenantFilter", parameters = @ParamDef(name = "tenantId", type = "long"))
@Filter(name = "tenantFilter", condition = "empresa_id = :tenantId")
public class Factura implements Serializable {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@NotBlank(message = "La descripción del trabajo es obligatoria.")
	private String descripcion;

	private String observacion;

	@Temporal(TemporalType.DATE)
	@Column(name = "create_at")
	private Date createAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JsonBackReference
	private Cliente cliente;

	@OneToMany(fetch = FetchType.LAZY, cascade = CascadeType.ALL)
	@JoinColumn(name = "factura_id")
	@BatchSize(size = 50)
	private List<ItemFactura> items;

	private Long npedido;
	private Long numeroPedidoEmitido;

	private String dfechaAlbaran;

	private String tipoPedido;

	private String nfactura;

	@Column(name = "serie_factura")
	private String serieFactura;

	@Column(name = "ejercicio_serie")
	private Integer ejercicioSerie;

	@Column(name = "numero_serie")
	private Integer numeroSerie;

	private String tipoFactura;

	private String claseOperacion;

	private Boolean identificacionDestinatarioSolicitada;

	private String territorioOperacion;

	private String regimenEmisor;

	private String nifCliente;

	private String domicilioCliente;
	private String nombreClienteEmitido;
	private String nombreEmisorEmitido;
	private String nifEmisorEmitido;
	private String domicilioEmisorEmitido;
	@Column(name = "pdf_emitido", columnDefinition = "bytea")
	private byte[] pdfEmitido;

	private String fechaOperacion;

	private String fechaVencimiento;

	private String iban;

	private String condicionesPago;

	@DateTimeFormat(pattern = "yyyy-MM-dd")
	@NotBlank(message = "La fecha de emisión es obligatoria.")
	private String dfechaFactura;

	@NotBlank(message = "La forma de pago es obligatoria.")
	private String formapago;

	private Double nanticipo;

	private Double iva;

	private Double retencionIrpf;

	private Double total;

	private String foto;

	private String enviadoagestor;


	private String npagadaFactura;

	private Double ivaTotal;

	private String nfacturaCliente;

	private String npersonal;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "empresa_id")
	private Empresa empresa;

	public Factura() {
		this.items = new ArrayList<ItemFactura>();
	}

	@PrePersist
	public void prePersist() {
		createAt = new Date();
		if (this.empresa == null && com.bolsadeideas.springboot.app.util.TenantContext.getCurrentTenant() != null) {
			Empresa e = new Empresa();
			e.setId(com.bolsadeideas.springboot.app.util.TenantContext.getCurrentTenant());
			this.empresa = e;
		}
	}

	public void addItemFactura(ItemFactura item) {
		this.items.add(item);
	}

	/**
	 * Base imponible: suma de los importes de las líneas (precio con descuento x cantidad).
	 * Devuelve 0 si no hay líneas. Necesita las líneas cargadas (fuera de sesión, cárguelas antes).
	 * El getter de {@code total} lo genera Lombok y devuelve el total guardado tal cual (puede no incluir IVA en facturas antiguas).
	 */
	public Double getBaseImponible() {
		double base = 0.0;
		if (items == null) {
			return base;
		}
		for (ItemFactura item : items) {
			if (item != null) {
				Double importe = item.calcularImporte();
				if (importe != null) {
					base += importe;
				}
			}
		}
		return base;
	}

	/**
	 * Total a pagar: base imponible (líneas con snapshot) + cuota de IVA − retención IRPF,
	 * redondeado a 2 decimales (HALF_UP) igual que FacturaFiscalService.calcularImpuestos.
	 * Se calcula siempre y no se confía en el {@code total} guardado: hay facturas (p. ej. la 68 en
	 * producción) con el total guardado sin IVA. Cuota: {@code ivaTotal} si existe; si no, base × iva / 100;
	 * si tampoco hay porcentaje, 0. Solo si la factura no tiene líneas (base 0) y hay total guardado
	 * se devuelve el total guardado (facturas antiguas sin líneas).
	 */
	public Double getTotalAPagar() {
		return calcularTotalAPagar(getBaseImponible(), total, iva, ivaTotal, retencionIrpf);
	}

	/**
	 * Cuota de IVA que suma en el total a pagar: {@code ivaTotal} si existe; si no, base × iva / 100;
	 * null si no hay ni cuota ni porcentaje. La usa el PDF (P-140) para pintar siempre la cuota que suma.
	 */
	public Double getCuotaIva() {
		BigDecimal cuota = calcularCuotaIva(BigDecimal.valueOf(getBaseImponible()), iva, ivaTotal);
		return cuota == null ? null : cuota.doubleValue();
	}

	/**
	 * Regla única de la cuota de IVA (P-140): {@code ivaTotal} si no es null; si no, base × iva / 100
	 * a 2 decimales HALF_UP si hay {@code iva}; si no, null.
	 */
	public static BigDecimal calcularCuotaIva(BigDecimal base, Double iva, Double ivaTotal) {
		if (ivaTotal != null) {
			return BigDecimal.valueOf(ivaTotal);
		}
		if (iva != null) {
			return base.multiply(BigDecimal.valueOf(iva)).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
		}
		return null;
	}

	/**
	 * Regla única del total a pagar (P-140): la usan {@link #getTotalAPagar()} y el panel de inicio.
	 * Base + cuota de IVA (null = 0) − retención IRPF, a 2 decimales HALF_UP. Si la base es 0 y hay
	 * total guardado, devuelve el total guardado (facturas antiguas sin líneas).
	 */
	public static double calcularTotalAPagar(double baseImponible, Double total, Double iva, Double ivaTotal, Double retencionIrpf) {
		BigDecimal base = BigDecimal.valueOf(baseImponible);
		if (base.signum() == 0 && total != null) {
			return total;
		}
		BigDecimal cuota = calcularCuotaIva(base, iva, ivaTotal);
		if (cuota == null) {
			cuota = BigDecimal.ZERO;
		}
		BigDecimal retencion = retencionIrpf == null ? BigDecimal.ZERO
				: base.multiply(BigDecimal.valueOf(retencionIrpf)).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
		return base.add(cuota).subtract(retencion).setScale(2, RoundingMode.HALF_UP).doubleValue();
	}

	/** @deprecated usar {@link #getBaseImponible()} o {@link #getTotalAPagar()}. Se mantiene por JSON y plantillas antiguas. */
	@Deprecated
	public Double getSubTotal() {
		return getBaseImponible();
	}

	private static final long serialVersionUID = 1L;

}
