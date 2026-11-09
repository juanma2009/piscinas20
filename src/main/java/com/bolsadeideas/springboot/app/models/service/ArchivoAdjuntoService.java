package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.ArchivoAdjuntoDao;
import com.bolsadeideas.springboot.app.models.entity.ArchivoAdjunto;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.transaction.Transactional;
import java.util.List;
import java.util.Optional;

@Service
public class ArchivoAdjuntoService {

    private final ArchivoAdjuntoDao archivoAdjuntoRepository;

    @Autowired
    public ArchivoAdjuntoService(ArchivoAdjuntoDao archivoAdjuntoRepository) {
        this.archivoAdjuntoRepository = archivoAdjuntoRepository;
    }

    public void eliminarArchivoAdjunto(ArchivoAdjunto archivoAdjunto) {
        if (archivoAdjunto == null || findOne(archivoAdjunto.getId()).isEmpty()) throw new org.springframework.security.access.AccessDeniedException("Foto ajena a esta empresa");
        archivoAdjuntoRepository.delete(archivoAdjunto);
    }

    public void eliminarById(Long id) {
        findOne(id).ifPresent(archivoAdjuntoRepository::delete);
    }

    //metodo guarda
    public void guardar(ArchivoAdjunto archivoAdjunto) {
        if (archivoAdjunto.getId() != null && findOne(archivoAdjunto.getId()).isEmpty()) throw new org.springframework.security.access.AccessDeniedException("Foto ajena a esta empresa");
        if (!archivoAdjuntoRepository.pertenecePedido(archivoAdjunto.getPedidoAdjunto(), empresaActual())) throw new org.springframework.security.access.AccessDeniedException("Pedido ajeno a esta empresa");
        archivoAdjuntoRepository.save(archivoAdjunto);
    }

    public Optional<ArchivoAdjunto> findOne(Long id) {
        return archivoAdjuntoRepository.findPorIdYEmpresa(id, empresaActual());
    }

    public List<ArchivoAdjunto> findArchivosAdjuntosByPedidoId(Long pedidoId) {
        return archivoAdjuntoRepository.findDePedidoYEmpresa(pedidoId, empresaActual());
    }

    public Optional<ArchivoAdjunto> findArchivosAdjuntosByPedidoIdOne(String fileId, Long pedidoId) {
        return archivoAdjuntoRepository.findPorNombrePedidoYEmpresa(fileId, pedidoId, empresaActual());
    }

    public List<String> findArchivosAdjuntos() {
        return archivoAdjuntoRepository.nombresDeEmpresa(empresaActual());
    }

    @Transactional
    public void guardarTodos(List<ArchivoAdjunto> archivos) {
        for (ArchivoAdjunto archivo : archivos) guardar(archivo);
    }

    public boolean puedeVerNombre(String nombre) {
        return !archivoAdjuntoRepository.findPorNombreYEmpresa(nombre, empresaActual()).isEmpty();
    }

    public boolean puedeVerDrive(String fileId) {
        return archivoAdjuntoRepository.existeDriveDeEmpresa(fileId, empresaActual());
    }

    private Long empresaActual() {
        Long id = TenantContext.getCurrentTenant();
        if (id == null) throw new org.springframework.security.access.AccessDeniedException("Empresa no identificada");
        return id;
    }



}
