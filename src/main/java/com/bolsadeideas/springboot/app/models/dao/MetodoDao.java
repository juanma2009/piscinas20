package com.bolsadeideas.springboot.app.models.dao;



import org.springframework.data.repository.PagingAndSortingRepository;

import com.bolsadeideas.springboot.app.models.entity.MetodoPago;

public interface  MetodoDao  extends PagingAndSortingRepository<MetodoPago, Long> {
	java.util.List<MetodoPago> findByEmpresaId(Long empresaId);
	org.springframework.data.domain.Page<MetodoPago> findByEmpresaId(Long empresaId, org.springframework.data.domain.Pageable pageable);
	java.util.Optional<MetodoPago> findByIdAndEmpresaId(Long id, Long empresaId);

}
