package com.bolsadeideas.springboot.app.models.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bolsadeideas.springboot.app.models.entity.Albaran;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.util.TenantContext;

@Service
public class AlbaranServiceImpl implements AlbaranesService {
	
	@Autowired
	private com.bolsadeideas.springboot.app.models.dao.AlbaranDao AlbaranDao;

	@Override
	@Transactional(readOnly=true)
	public Iterable<Albaran> findAll() {		
		return AlbaranDao.findByEmpresaId(TenantContext.requireTenant());
	}

	@Override
	@Transactional
	public Albaran save(Albaran albaran) {
		Long empresaId = TenantContext.requireTenant();
		if (albaran.getId() != null && AlbaranDao.findByIdAndEmpresaId(albaran.getId(), empresaId).isEmpty())
			throw new org.springframework.security.access.AccessDeniedException("Albarán ajeno a esta empresa");
		if (albaran.getCliente() == null || !empresaId.equals(albaran.getCliente().getEmpresa().getId()))
			throw new org.springframework.security.access.AccessDeniedException("Cliente ajeno a esta empresa");
		Empresa empresa = new Empresa(); empresa.setId(empresaId); albaran.setEmpresa(empresa);
		return AlbaranDao.save(albaran);
	}

	@Override
	@Transactional(readOnly=true)
	public Albaran findOne(Long id) {		
		return AlbaranDao.findByIdAndEmpresaId(id, TenantContext.requireTenant()).orElse(null);
	}


	@Override
	@Transactional
	public void delete(Long id) {			
		Albaran albaran = findOne(id);
		if (albaran != null) AlbaranDao.delete(albaran);
	}

	@Override
	@Transactional(readOnly=true)
	public long count() {			
		return AlbaranDao.countByEmpresaId(TenantContext.requireTenant());
	}

	

	@Override
	@Transactional(readOnly=true)
	public Page<Albaran> findByClienteAndProveedorAndLugar(String cliente, String lugar, String proveedor,Pageable pageable) {		
		return AlbaranDao.findByClienteAndProveedorAndLugar(TenantContext.requireTenant(), cliente, lugar, proveedor, pageable);
	}

	@Override
	@Transactional(readOnly=true)
	public Page<Albaran> findAlbaranCliente(Long idCliente, Pageable pageable) {
		return AlbaranDao.findAlbaranCliente(TenantContext.requireTenant(), idCliente, pageable);
	}

	@Override
	@Transactional(readOnly=true)
	public Page<Albaran> findAll(Pageable pageable) {		
		return AlbaranDao.findByEmpresaId(TenantContext.requireTenant(), pageable);
	}



	
}
