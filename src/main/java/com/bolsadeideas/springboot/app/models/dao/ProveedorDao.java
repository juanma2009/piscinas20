package com.bolsadeideas.springboot.app.models.dao;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.PagingAndSortingRepository;

import com.bolsadeideas.springboot.app.models.entity.Proveedor;



public interface ProveedorDao extends PagingAndSortingRepository<Proveedor, Long> {
	@Query("select coalesce(max(p.numeroEmpresa), 0) from Proveedor p where p.empresa.id = ?1")
	Long ultimoNumeroEmpresa(Long empresaId);

Page<Proveedor> findByEmpresaId(Long empresaId, Pageable pageable);
List<Proveedor> findByEmpresaId(Long empresaId);
java.util.Optional<Proveedor> findByNproveedorAndEmpresaId(Long id, Long empresaId);
long countByEmpresaId(Long empresaId);
List<Proveedor> findByEmpresaIdAndVnombreContainingIgnoreCase(Long empresaId, String nombre);
Page<Proveedor> findByEmpresaIdAndVnombreContainingIgnoreCase(Long empresaId, String nombre, Pageable pageable);

@Query("select p from Proveedor p where p.vnombre like %?1%")
public List<Proveedor> findByvNombreLikeIgnoreCase(String string);


@Query("select  COUNT(*) FROM Proveedor")
public long count();

@Query("select p from Proveedor p where p.vnombre like %?1%")
public Page<Proveedor> findByNombreListar(String nombre, Pageable pageRequest);
}
