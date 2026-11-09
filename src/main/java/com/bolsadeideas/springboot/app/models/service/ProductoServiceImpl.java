package com.bolsadeideas.springboot.app.models.service;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bolsadeideas.springboot.app.models.dao.IProductoDao;
import com.bolsadeideas.springboot.app.models.entity.Producto;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.util.TenantContext;



@Service
public class ProductoServiceImpl implements ProductoService {

	@Autowired
	private IProductoDao productoDao;
	@Autowired
	private ProveedorService proveedorService;

	@Override
	@Transactional(readOnly=true)
	public Iterable<Producto> findAll() {
		
		return productoDao.findByEmpresaId(empresaActual());
	}

	@Override
	@Transactional(readOnly=true)
	public Page<Producto> findAll(Pageable pageable) {		
		return productoDao.findByEmpresaId(empresaActual(), pageable);
	}

	@Override
	@Transactional
	public Producto save(Producto material) {
		Long empresaId = empresaActual();
		if (material.getId() != null && productoDao.findByIdAndEmpresaId(material.getId(), empresaId).isEmpty())
			throw new org.springframework.security.access.AccessDeniedException("Producto ajeno a esta empresa");
		if (material.getNproveedor() != null && material.getNproveedor().getNproveedor() != null
				&& proveedorService.findOne(material.getNproveedor().getNproveedor()) == null)
			throw new org.springframework.security.access.AccessDeniedException("Proveedor ajeno a esta empresa");
		Empresa empresa = new Empresa(); empresa.setId(empresaId); material.setEmpresa(empresa);
		return productoDao.save(material);
	}

	@Override
	@Transactional(readOnly=true)
	public Producto findOne(Long id) {
		
		return productoDao.findByIdAndEmpresaId(id, empresaActual()).orElse(null);
	}

	@Override
	@Transactional
	public void delete(Long id) {
		Producto producto = findOne(id);
		if (producto != null) productoDao.delete(producto);
		
	}

	@Override
	@Transactional(readOnly=true)
	public boolean tieneFacturas(Long id) {
		return productoDao.countFacturasByProductoId(id) > 0;
	}

	@Override
	@Transactional(readOnly=true)
	public long count() {
		
		return productoDao.countByEmpresaId(empresaActual());
	}

	@Override
	@Transactional(readOnly=true)
	public List<Producto> findByNombre(String term) {
		
		return productoDao.findByEmpresaIdAndCodigoContainingIgnoreCase(empresaActual(), term);
	}

	

	@Override
	@Transactional(readOnly=true)
	public Page<Producto> findByNombreListar(String cliente, String proveedor, Pageable pageable) {
		
		return productoDao.buscarDeEmpresa(empresaActual(), cliente, proveedor, pageable);
	}

	@Override
	@Transactional(readOnly=true)
	public List<Producto> findMaterialByProveedor(String term) {
		return productoDao.porProveedorDeEmpresa(empresaActual(), term);
	}

	@Override
	@Transactional(readOnly=true)
	public List<Producto> findByNombreLikeIgnoreCase(String term) {
		return productoDao.findByEmpresaIdAndCodigoContainingIgnoreCase(empresaActual(), term);

	}

	private Long empresaActual() {
		Long id = TenantContext.getCurrentTenant();
		if (id == null) throw new org.springframework.security.access.AccessDeniedException("Empresa no identificada");
		return id;
	}


	
	
	

}
