package com.bolsadeideas.springboot.app.models.service;

import java.util.List;

import org.hibernate.boot.Metadata;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import com.bolsadeideas.springboot.app.models.dao.MetodoDao;
import com.bolsadeideas.springboot.app.models.entity.MetodoPago;

@Service
public class ServiceMetodo implements IMetodo {

	@Autowired
	private MetodoDao metodo;
	
	@Override
	public List<MetodoPago> findAll() {
		// TODO Auto-generated method stub
		return metodo.findByEmpresaId(com.bolsadeideas.springboot.app.util.TenantContext.requireTenant());
	}

	@Override
	public Page<MetodoPago> findAll(Pageable pageable) {
		// TODO Auto-generated method stub
		return metodo.findByEmpresaId(com.bolsadeideas.springboot.app.util.TenantContext.requireTenant(), pageable);
	}


	

	@Override
	public MetodoPago findOne(Long id) {
		// TODO Auto-generated method stub
		return metodo.findByIdAndEmpresaId(id, com.bolsadeideas.springboot.app.util.TenantContext.requireTenant()).orElse(null);
	}

	@Override
	public void delete(Long id) {
		MetodoPago existente = findOne(id);
		if (existente != null) metodo.delete(existente);
	}

	@Override
	public MetodoPago save(MetodoPago metodos) {
		if (metodos.getId() != null && findOne(metodos.getId()) == null)
			throw new org.springframework.security.access.AccessDeniedException("Método ajeno a esta empresa");
		com.bolsadeideas.springboot.app.models.entity.Empresa empresa = new com.bolsadeideas.springboot.app.models.entity.Empresa();
		empresa.setId(com.bolsadeideas.springboot.app.util.TenantContext.requireTenant());
		metodos.setEmpresa(empresa);
		return metodo.save(metodos);
	}

}
