package com.bolsadeideas.springboot.app.models.dao;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.PagingAndSortingRepository;

import com.bolsadeideas.springboot.app.models.entity.Producto;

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
