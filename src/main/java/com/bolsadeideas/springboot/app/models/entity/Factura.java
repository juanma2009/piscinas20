package com.bolsadeideas.springboot.app.models.entity;

import com.fasterxml.jackson.annotation.JsonBackReference;
import lombok.Data;
import org.hibernate.annotations.Filter;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;
import org.springframework.format.annotation.DateTimeFormat;

import javax.persistence.*;
import javax.validation.constraints.NotBlank;
import java.io.Serializable;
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

	public Double getTotal() {
		Double total = 0.0;

		int size = items.size();

		for (int i = 0; i < size; i++) {
			total += items.get(i).calcularImporte();
		}
		return total;
	}

	public Double getSubTotal() {
		return getTotal();
	}

	private static final long serialVersionUID = 1L;

}
