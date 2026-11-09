package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.Pedido;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PedidoDao extends PagingAndSortingRepository<Pedido, Long> {
	List<Pedido> findByEmpresaId(Long empresaId);
	List<Pedido> findByEmpresaIdOrderByNpedidoDesc(Long empresaId);
	Page<Pedido> findByEmpresaId(Long empresaId, Pageable pageable);
	java.util.Optional<Pedido> findByNpedidoAndEmpresaId(Long id, Long empresaId);
	long countByEmpresaId(Long empresaId);
	Pedido findTopByEmpresaIdOrderByNpedidoDesc(Long empresaId);
	Pedido findTopByEmpresaIdAndNumeroEmpresaIsNotNullOrderByNumeroEmpresaDesc(Long empresaId);
	Page<Pedido> findByEmpresaIdAndClienteId(Long empresaId, Long clienteId, Pageable pageable);
	List<Pedido> findByEmpresaIdAndClienteId(Long empresaId, Long clienteId);
	long countByEmpresaIdAndClienteId(Long empresaId, Long clienteId);
	@Query("select p from Pedido p where p.empresa.id = ?1 and p.cliente.id = ?2 and p.estado = 'TERMINADO' and p.facturado = false")
	Page<Pedido> terminadosSinFacturaDeEmpresa(Long empresaId, Long clienteId, Pageable pageable);
	@Query("select p from Pedido p where p.empresa.id = ?1 and p.cliente.nombre = ?2 and p.estado = ?3")
	List<Pedido> porClienteYEstadoDeEmpresa(Long empresaId, String cliente, String estado);
	@Query("select count(p) from Pedido p where p.empresa.id = ?1 and p.estado in ('PENDIENTE', 'EN PROCESO', 'EN_PROCESO')")
	long countActivosDeEmpresa(Long empresaId);
	@Query("select p from Pedido p where p.empresa.id = ?1 and p.activo = true order by p.npedido desc")
	List<Pedido> recientesDeEmpresa(Long empresaId, Pageable pageable);
	@Query("select p.estado, count(p) from Pedido p where p.empresa.id = ?1 and p.activo = true group by p.estado")
	List<Object[]> estadosDeEmpresa(Long empresaId);
	@Query("select coalesce(max(p.numeroEmpresa), 0) from Pedido p where p.empresa.id = ?1")
	Long ultimoNumeroEmpresa(Long empresaId);

	@Query("select p from Pedido p where p.cliente.nombre =?1 and p.estado = ?2")
	Iterable<Pedido> findByClienteOrEstadoReport(String cliente, String estado);

	/**
	 *
	 * @param id
	 * @param pageable
	 * @return
	 */
	@Query("SELECT p FROM Pedido p WHERE p.npedido = :id")
	Page<Pedido> findPedidoById(Long id, Pageable pageable);

	@Query("SELECT COUNT(p) FROM Pedido p WHERE p.npedido = :id")
	long countPedidoById(Long id);



	@Query("select p from Pedido p where p.cliente.id = ?1")
	Page<Pedido> findByClienteId(Long cliente, Pageable pageable);

	@Query("select p from Pedido p where p.cliente.id = ?1")
	List<Pedido> findByClienteIds(Long cliente);

	Pedido findTopByOrderByNpedidoDesc();

	@Query("select COUNT(p) FROM Pedido p")
	long count();

	@Query("select p from Pedido p where p.cliente.id = ?1 and p.estado = 'TERMINADO' and p.facturado=false")
	Page<Pedido> findPedidosByIdClienteAndTerminado(Long idCliente, Pageable pageable);

	@Query(
			value = "SELECT p FROM Pedido p JOIN FETCH p.cliente where p.activo=true",  // Carga cliente junto con pedido
			countQuery = "SELECT COUNT(p) FROM Pedido p"
	)
	Page<Pedido> findAllWithCliente(Pageable pageable);

	@Query("SELECT p FROM Pedido p JOIN FETCH p.cliente WHERE p.npedido = :id")
	Pedido findByIdWithCliente(Long id);

	@Query("SELECT p FROM Pedido p JOIN FETCH p.cliente ORDER BY p.npedido DESC")
	List<Pedido> findAllOrderByNpedidoDesc();

	@Query("SELECT COUNT(p) FROM Pedido p WHERE p.estado IN ('PENDIENTE', 'EN PROCESO', 'EN_PROCESO')")
	long countActivePedidos();

	@Query("SELECT p FROM Pedido p JOIN FETCH p.cliente WHERE p.activo = true ORDER BY p.npedido DESC")
	List<Pedido> findTop5RecentOrderByNpedidoDesc(org.springframework.data.domain.Pageable pageable);

	@Query("SELECT p.estado, COUNT(p) FROM Pedido p WHERE p.activo = true GROUP BY p.estado")
	List<Object[]> countOrdersByStatus();

	Pedido findByNpedido(String npedido);
}
