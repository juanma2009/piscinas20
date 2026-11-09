package com.bolsadeideas.springboot.app.models.dao;





import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.PagingAndSortingRepository;

import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Factura;

public interface IClienteDao extends PagingAndSortingRepository<Cliente, Long>{
	java.util.List<Cliente> findByEmpresaId(Long empresaId);
	Page<Cliente> findByEmpresaId(Long empresaId, Pageable pageable);
	java.util.Optional<Cliente> findByIdAndEmpresaId(Long id, Long empresaId);
	Page<Cliente> findByEmpresaIdAndNombreContainingIgnoreCase(Long empresaId, String nombre, Pageable pageable);
	@Query("select coalesce(max(c.numeroEmpresa), 0) from Cliente c where c.empresa.id = ?1")
	Long ultimoNumeroEmpresa(Long empresaId);
	@Query("select count(c) from Cliente c where c.empresa.id = ?1 and c.createAt >= ?2 and c.createAt < ?3")
	long nuevosDeEmpresaEnPeriodo(Long empresaId, java.util.Date desde, java.util.Date hasta);
	@Query("select c from Cliente c where c.empresa.id = ?1 order by c.createAt desc")
	java.util.List<Cliente> recientesDeEmpresa(Long empresaId, Pageable pageable);

	@Query("select p from Cliente p where p.nombre like %?1%")
	public Page<Cliente> findByNombreListar(String cliente, Pageable pageable);


	@Query("select p from Factura p where p.empresa.id = ?1 and p.dfechaFactura between ?2 and ?3 and p.cliente.nombre like %?4% and p.enviadoagestor='SI'")
	public Page<Factura> findByClienteAndProveedorAndLugarAndEnviadoS(Long empresaId, String desde,String hasta,String cliente, Pageable pageable);

	
	@Query("select p from Factura p where p.empresa.id = ?1 and p.dfechaFactura between ?2 and ?3 and p.cliente.nombre like %?4% and p.enviadoagestor='NO'")
	public Page<Factura> findByClienteAndProveedorAndLugarAndEnviadoN(Long empresaId, String desde,String hasta,String cliente,Pageable pageable);

	@Query("select p from Factura p where p.empresa.id = ?1 and p.cliente.nombre like %?2% and p.tipoPedido =?3")
	public Page<Factura> findByClienteAndProveedorAndTipos(Long empresaId, String cliente,String tipo,Pageable pageable);

    //consultar para reposrtes//mirar cual se debe modificar
    @Query("select p from Factura p where p.empresa.id = ?1 and p.cliente.nombre like %?2% and p.tipoPedido =?3")
    public Iterable<Factura> findByClienteAndProveedorAndTipo(Long empresaId, String cliente, String tipo);

    @Query("select p from Factura p where p.empresa.id = ?1 and p.npersonal like %?2%")
    public Factura listarFactuaByNumero(Long empresaId, String numero);

    @Query("select p from Factura p where p.empresa.id = ?1 and p.cliente.id=?2")
    public Page<Factura> findByCliente(Long empresaId, Long id, Pageable pageable);

    @Query("select c from Cliente c where c.nombre=?1")
    Cliente findByUsername(String username);

    @Query("SELECT COUNT(c) FROM Cliente c WHERE c.createAt >= :desde AND c.createAt < :hasta")
    long countNewClientsInPeriod(@org.springframework.data.repository.query.Param("desde") java.util.Date desde,
                                  @org.springframework.data.repository.query.Param("hasta") java.util.Date hasta);

    @Query("SELECT c FROM Cliente c ORDER BY c.createAt DESC")
    java.util.List<Cliente> findTop5ByOrderByCreateAtDesc(org.springframework.data.domain.Pageable pageable);

}
