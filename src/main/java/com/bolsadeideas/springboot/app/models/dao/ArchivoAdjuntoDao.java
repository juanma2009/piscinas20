package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.ArchivoAdjunto;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.PagingAndSortingRepository;

import java.util.List;
import java.util.Optional;

public interface ArchivoAdjuntoDao extends PagingAndSortingRepository<ArchivoAdjunto, Long> {

    @Query("select a from ArchivoAdjunto a where exists (select p from Pedido p where p.npedido = ?1 and p.empresa.id = ?2 and (p.npedido = a.pedidoAdjunto or p = a.pedido))")
    List<ArchivoAdjunto> findDePedidoYEmpresa(Long pedidoId, Long empresaId);

    @Query("select a from ArchivoAdjunto a where a.id = ?1 and exists (select p from Pedido p where p.empresa.id = ?2 and (p.npedido = a.pedidoAdjunto or p = a.pedido))")
    Optional<ArchivoAdjunto> findPorIdYEmpresa(Long id, Long empresaId);

    @Query("select a from ArchivoAdjunto a where a.nombre = ?1 and exists (select p from Pedido p where p.npedido = ?2 and p.empresa.id = ?3 and (p.npedido = a.pedidoAdjunto or p = a.pedido))")
    Optional<ArchivoAdjunto> findPorNombrePedidoYEmpresa(String nombre, Long pedidoId, Long empresaId);

    @Query("select a from ArchivoAdjunto a where a.nombre = ?1 and exists (select p from Pedido p where p.empresa.id = ?2 and (p.npedido = a.pedidoAdjunto or p = a.pedido))")
    List<ArchivoAdjunto> findPorNombreYEmpresa(String nombre, Long empresaId);

    @Query("select count(a) > 0 from ArchivoAdjunto a where a.setUrlDrive = ?1 and exists (select p from Pedido p where p.empresa.id = ?2 and (p.npedido = a.pedidoAdjunto or p = a.pedido))")
    boolean existeDriveDeEmpresa(String fileId, Long empresaId);

    @Query("select count(p) > 0 from Pedido p where p.npedido = ?1 and p.empresa.id = ?2")
    boolean pertenecePedido(Long pedidoId, Long empresaId);

    @Query("select a.nombre from ArchivoAdjunto a where exists (select p from Pedido p where p.empresa.id = ?1 and (p.npedido = a.pedidoAdjunto or p = a.pedido))")
    List<String> nombresDeEmpresa(Long empresaId);

    @Query("select a from ArchivoAdjunto a where a.pedidoAdjunto = ?1")
    public List<ArchivoAdjunto> findArchivoAdjuntoById(Long pedidoId);

    @Query("select a.nombre from ArchivoAdjunto a")
    public List<String> findArchivoAdjunto();

    @Query("select a from ArchivoAdjunto a where  a.nombre = ?1 and a.pedidoAdjunto = ?2")
    public Optional<ArchivoAdjunto> findArchivoAdjuntoByIdOne(String fileId, Long pedidoId);

}
