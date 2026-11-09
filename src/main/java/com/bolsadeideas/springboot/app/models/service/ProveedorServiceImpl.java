package com.bolsadeideas.springboot.app.models.service;

import java.util.List;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import com.bolsadeideas.springboot.app.models.dao.ProveedorDao;
import com.bolsadeideas.springboot.app.models.entity.Proveedor;
import com.bolsadeideas.springboot.app.util.TenantContext;

@Service
public class ProveedorServiceImpl implements ProveedorService {

	@Autowired
	private ProveedorDao proveedorDao;
	@Autowired
	private NumeracionRegistroService numeracionRegistroService;
	
	@PersistenceContext
	private EntityManager em;
	
	@Override
	public List<Proveedor> findAll() {
		return proveedorDao.findByEmpresaId(empresaActual());
	}
	@Override
	public Page<Proveedor> findAll(Pageable pageable) {
		return proveedorDao.findByEmpresaId(empresaActual(), pageable);
	}
	
	@Override
	public Proveedor findOne(Long id) {
		// TODO Auto-generated method stub
		return proveedorDao.findByNproveedorAndEmpresaId(id, empresaActual()).orElse(null);
	}

	@Override
	public void delete(Long id) {
		Proveedor proveedor = findOne(id);
		if (proveedor != null) proveedorDao.delete(proveedor);
	}

	@Override
	public long count() {
		return proveedorDao.countByEmpresaId(empresaActual());
	}

	@Override
	public List<Proveedor> findByNombre(String term) {
		return proveedorDao.findByEmpresaIdAndVnombreContainingIgnoreCase(empresaActual(), term);
	}
	
	@Override
	@org.springframework.transaction.annotation.Transactional
	public Proveedor save(Proveedor proveedor) {
		Long empresaId = empresaActual();
		if (proveedor.getNproveedor() != null) {
			Proveedor existente = proveedorDao.findByNproveedorAndEmpresaId(proveedor.getNproveedor(), empresaId)
					.orElseThrow(() -> new org.springframework.security.access.AccessDeniedException("Proveedor ajeno a esta empresa"));
			proveedor.setNumeroEmpresa(existente.getNumeroEmpresa());
		} else proveedor.setNumeroEmpresa(null);
		com.bolsadeideas.springboot.app.models.entity.Empresa empresa = new com.bolsadeideas.springboot.app.models.entity.Empresa();
		empresa.setId(empresaId);
		proveedor.setEmpresa(empresa);
		numeracionRegistroService.proveedor(proveedor, empresaId);
		return proveedorDao.save(proveedor);
	}
	
	@Override
	public Page<Proveedor> findByNombreListar(String nombre, Pageable pageRequest) {		
		return proveedorDao.findByEmpresaIdAndVnombreContainingIgnoreCase(empresaActual(), nombre, pageRequest);
	}

	private Long empresaActual() {
		Long id = TenantContext.getCurrentTenant();
		if (id == null) throw new org.springframework.security.access.AccessDeniedException("Empresa no identificada");
		return id;
	}


}
