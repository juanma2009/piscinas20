package com.bolsadeideas.springboot.app.models.dao;


import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.PagingAndSortingRepository;

import com.bolsadeideas.springboot.app.models.entity.Albaran;


public interface AlbaranDao extends PagingAndSortingRepository<Albaran, Long> {
	java.util.Optional<Albaran> findByIdAndEmpresaId(Long id, Long empresaId);
	java.util.List<Albaran> findByEmpresaId(Long empresaId);
	Page<Albaran> findByEmpresaId(Long empresaId, Pageable pageable);
	long countByEmpresaId(Long empresaId);

	
	@Query("select p from Albaran p where p.empresa.id = ?1 and p.cliente.nombre like %?2% and p.lugar like %?3% and p.proveedor.vnombre like %?4%")
	public Page<Albaran> findByClienteAndProveedorAndLugar(Long empresaId, String cliente,String lugar,String proveedor, Pageable pageable);

	@Query("select  COUNT(*) FROM Albaran")
	public  long count();

	@Query("select p from Albaran p where p.empresa.id = ?1 and p.cliente.id = ?2")
	public Page<Albaran> findAlbaranCliente(Long empresaId, Long cliente, Pageable pageable);



}
