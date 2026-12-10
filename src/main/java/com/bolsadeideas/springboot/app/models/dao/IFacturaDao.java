package com.bolsadeideas.springboot.app.models.dao;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.PagingAndSortingRepository;

import com.bolsadeideas.springboot.app.models.entity.Factura;

public interface IFacturaDao extends PagingAndSortingRepository<Factura, Long>{
	java.util.Optional<Factura> findByIdAndEmpresaId(Long id, Long empresaId);
	@Query(value = "select distinct f from Factura f left join fetch f.cliente where f.empresa.id = ?1 and (f.enviadoagestor is null or f.enviadoagestor = 'NO')",
	       countQuery = "select count(f) from Factura f where f.empresa.id = ?1 and (f.enviadoagestor is null or f.enviadoagestor = 'NO')")
	Page<Factura> pendientesDeEmpresa(Long empresaId, Pageable pageable);
	@Query(value = "select distinct f from Factura f left join fetch f.cliente where f.empresa.id = ?1 and f.enviadoagestor = 'SI'",
	       countQuery = "select count(f) from Factura f where f.empresa.id = ?1 and f.enviadoagestor = 'SI'")
	Page<Factura> contabilizadasDeEmpresa(Long empresaId, Pageable pageable);
	Page<Factura> findByEmpresaId(Long empresaId, Pageable pageable);
	Page<Factura> findByEmpresaIdAndClienteId(Long empresaId, Long clienteId, Pageable pageable);
	@Query("select coalesce(sum(f.total), 0) from Factura f where f.empresa.id = ?1")
	Double totalDeEmpresa(Long empresaId);
	@Query("select coalesce(sum(f.total), 0) from Factura f where f.empresa.id = ?1 and f.createAt between ?2 and ?3")
	Double totalDeEmpresaEnPeriodo(Long empresaId, java.util.Date desde, java.util.Date hasta);

	@Query("select f from Factura f where f.empresa.id = ?1 and (f.enviadoagestor is null or f.enviadoagestor='NO') and f.dfechaFactura between ?2 and ?3")
	java.util.List<Factura> findPendientesPorEmpresaYFechas(Long empresaId, String desde, String hasta);

	@Query("select distinct f from Factura f left join fetch f.empresa left join fetch f.cliente left join fetch f.items i left join fetch i.producto where f.id = ?1")
	java.util.Optional<Factura> findDetalleById(Long id);

	@Query("select coalesce(max(f.numeroSerie), 0) from Factura f where f.empresa.id = ?1 and f.serieFactura = ?2 and f.ejercicioSerie = ?3")
	Integer ultimoNumeroDeSerie(Long empresaId, String serie, Integer ejercicio);
}
