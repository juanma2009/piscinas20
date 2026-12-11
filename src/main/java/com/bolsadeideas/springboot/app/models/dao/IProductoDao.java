package com.bolsadeideas.springboot.app.models.dao;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.PagingAndSortingRepository;

import com.bolsadeideas.springboot.app.models.dto.LineaInventarioValorado;
import com.bolsadeideas.springboot.app.models.dto.TotalMaterialInventario;
import com.bolsadeideas.springboot.app.models.entity.Producto;
import org.springframework.data.repository.query.Param;

public interface IProductoDao extends PagingAndSortingRepository<Producto, Long> {
	java.util.List<Producto> findByEmpresaId(Long empresaId);
	Page<Producto> findByEmpresaId(Long empresaId, Pageable pageable);
	long countByEmpresaId(Long empresaId);
	List<Producto> findByEmpresaIdAndCantidadLessThan(Long empresaId, Double cantidad);
	java.util.Optional<Producto> findByIdAndEmpresaId(Long id, Long empresaId);
	java.util.List<Producto> findByEmpresaIdAndCodigoContainingIgnoreCase(Long empresaId, String codigo);
	@Query("select p from Producto p where p.empresa.id = ?1 and lower(p.nombre) like lower(concat('%', ?2, '%')) and lower(p.nproveedor.vnombre) like lower(concat('%', ?3, '%'))")
	Page<Producto> buscarDeEmpresa(Long empresaId, String nombre, String proveedor, Pageable pageable);
	@Query("select p from Producto p where p.empresa.id = ?1 and p.nproveedor.vnombre = ?2")
	List<Producto> porProveedorDeEmpresa(Long empresaId, String nombre);

	// --- P-130: informe de inventario. Empresa explícita, sin depender de tenantFilter. ---

	String LINEA_INVENTARIO = "select p.id as id, p.codigo as codigo, p.nombre as nombre, pr.vnombre as proveedor, "
			+ "p.tipoMaterial as tipoMaterial, p.pureza as pureza, p.unidadMedida as unidadMedida, "
			+ "p.cantidad as cantidad, p.precioCompra as precioCompra, p.precioPorGramo as precioPorGramo "
			+ "from Producto p left join p.nproveedor pr where p.empresa.id = :empresaId ";

	/** Todas las líneas del inventario de la empresa, ordenadas por material normalizado y nombre. */
	@Query(LINEA_INVENTARIO
			+ "order by upper(trim(coalesce(p.tipoMaterial, ''))), p.nombre, p.id")
	List<LineaInventarioValorado> lineasValoradasDeEmpresa(@Param("empresaId") Long empresaId);

	/** Totales por material normalizado (valor a precio de compra y por gramo; cantidades <= 0 no suman). */
	@Query("select upper(trim(coalesce(p.tipoMaterial, ''))) as material, count(p) as numProductos, "
			+ "sum(case when p.unidadMedida = 'GR' and p.cantidad > 0 then p.cantidad else 0.0 end) as gramos, "
			+ "sum(case when (p.unidadMedida is null or p.unidadMedida <> 'GR') and p.cantidad > 0 then p.cantidad else 0.0 end) as unidades, "
			+ "sum(case when p.cantidad > 0 then (p.cantidad * coalesce(p.precioCompra, 0.0)) else 0.0 end) as valorCompra, "
			+ "sum(case when p.unidadMedida = 'GR' and p.cantidad > 0 and p.precioPorGramo is not null "
			+ "then (p.cantidad * p.precioPorGramo) else 0.0 end) as valorPorGramo, "
			+ "sum(case when p.unidadMedida = 'GR' and p.cantidad > 0 and p.precioPorGramo is null then 1 else 0 end) as sinPrecioPorGramo "
			+ "from Producto p where p.empresa.id = :empresaId "
			+ "group by upper(trim(coalesce(p.tipoMaterial, ''))) "
			+ "order by upper(trim(coalesce(p.tipoMaterial, '')))")
	List<TotalMaterialInventario> totalesPorMaterialDeEmpresa(@Param("empresaId") Long empresaId);

	/** Valor total a precio de compra (misma regla que los totales por material); 0 si no hay productos. */
	@Query("select coalesce(sum(case when p.cantidad > 0 then (p.cantidad * coalesce(p.precioCompra, 0.0)) else 0.0 end), 0.0) "
			+ "from Producto p where p.empresa.id = :empresaId")
	Double valorCompraDeEmpresa(@Param("empresaId") Long empresaId);

	/** Productos con cantidad < umbral, por cantidad ascendente y nombre. */
	@Query(LINEA_INVENTARIO
			+ "and p.cantidad < :umbral order by p.cantidad, p.nombre, p.id")
	List<LineaInventarioValorado> stockBajoDeEmpresa(@Param("empresaId") Long empresaId, @Param("umbral") Double umbral);


	List<Producto> findByCantidadLessThan(Double cantidad);

	@Query("select p from Producto p where p.codigo like %?1%")
	public List<Producto> findByCodigo(String term);
	
	@Query("select p from Producto p where p.codigo like %?1%")
	public List<Producto> findByCodigoLikeIgnoreCase(String term);
	
	@Query("select p from Producto p where p.nombre like %?1% and p.nproveedor.vnombre like %?2%" )
	public Page<Producto> findByClienteOrProveedor(String cliente,String proveedor, Pageable pageable);

	@Query("select  COUNT(*) FROM Producto")
	public  long count();

	@Query("select count(i) from ItemFactura i where i.producto.id = ?1")
	long countFacturasByProductoId(Long productoId);
	
	
	@Query("select p from Producto p where p.nproveedor.vnombre= ?1")
	public List<Producto> findMaterialByProveedor(String term);

}
