package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.CitaHistorialDao;
import com.bolsadeideas.springboot.app.models.dao.CitaRepository;
import com.bolsadeideas.springboot.app.models.entity.Cita;
import com.bolsadeideas.springboot.app.models.entity.CitaHistorial;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class CitaServiceImpl implements ICitaService {

    @Autowired
    private CitaRepository citaRepository;
    
    @Autowired
    private CitaHistorialDao citaHistorialDao;

    @Autowired private IClienteService clientes;
    @Autowired private PedidoService pedidos;

    @Override
    @Transactional(readOnly = true)
    public List<Cita> findAll() {
        return citaRepository.findByEmpresaId(empresaActual());
    }

    @Override
    @Transactional(readOnly = true)
    public List<Cita> findAllWithEntities() {
        return citaRepository.findDeEmpresaConEntidades(empresaActual());
    }

    @Override
    @Transactional(readOnly = true)
    public Cita findById(Long id) {
        return citaRepository.findByIdAndEmpresaId(id, empresaActual()).orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public Cita findByIdWithEntities(Long id) {
        return citaRepository.findPorIdYEmpresaConEntidades(id, empresaActual());
    }

    @Override
    @Transactional
    public Cita save(Cita cita) {
        preparar(cita);
        return citaRepository.save(cita);
    }

    @Override
    @Transactional
    public Cita save(Cita cita, String username) {
        if (cita.getId() != null) {
            Cita citaAnterior = citaRepository.findByIdAndEmpresaId(cita.getId(), empresaActual())
                    .orElseThrow(() -> new org.springframework.security.access.AccessDeniedException("Cita ajena a esta empresa"));
            if (citaAnterior != null) {
                CitaHistorial historial = new CitaHistorial();
                historial.setCita(citaAnterior);
                historial.setFechaCita(citaAnterior.getFechaCita());
                historial.setTipo(citaAnterior.getTipo());
                historial.setEstado(citaAnterior.getEstado());
                historial.setObservacion(citaAnterior.getObservacion());
                historial.setFechaModificacion(LocalDateTime.now());
                historial.setUsuarioModificacion(username != null ? username : "Sistema");
                citaHistorialDao.save(historial);
            }
        }
        preparar(cita);
        return citaRepository.save(cita);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        citaRepository.findByIdAndEmpresaId(id, empresaActual()).ifPresent(citaRepository::delete);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Cita> findByCliente(Long clienteId) {
        return citaRepository.findByEmpresaIdAndClienteIdOrderByFechaCitaDesc(empresaActual(), clienteId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Cita> findByPedido(Long pedidoId) {
        return citaRepository.findByEmpresaIdAndPedidoNpedido(empresaActual(), pedidoId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Cita> findByRangoFechas(LocalDateTime inicio, LocalDateTime fin) {
        return citaRepository.findByEmpresaIdAndFechaCitaBetweenOrderByFechaCitaAsc(empresaActual(), inicio, fin);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Cita> findByFiltros(Long clienteId, Cita.EstadoCita estado, Cita.TipoCita tipo, LocalDateTime inicio, LocalDateTime fin) {
        // Filtramos en Java para evitar el error de PostgreSQL con parámetros nulos en JPQL
        // ERROR: could not determine data type of parameter $N (con LocalDateTime null)
        return citaRepository.findDeEmpresaConEntidades(empresaActual()).stream()
            .filter(c -> clienteId == null || (c.getCliente() != null && clienteId.equals(c.getCliente().getId())))
            .filter(c -> estado == null || estado.equals(c.getEstado()))
            .filter(c -> tipo == null || tipo.equals(c.getTipo()))
            .filter(c -> inicio == null || (c.getFechaCita() != null && !c.getFechaCita().isBefore(inicio)))
            .filter(c -> fin == null || (c.getFechaCita() != null && !c.getFechaCita().isAfter(fin)))
            .sorted(java.util.Comparator.comparing(Cita::getFechaCita, java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
            .collect(java.util.stream.Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<CitaHistorial> getHistorialByCitaId(Long citaId) {
        if (findById(citaId) == null) return java.util.Collections.emptyList();
        return citaHistorialDao.findByCitaIdOrderByFechaModificacionDesc(citaId);
    }

    private void preparar(Cita cita) {
        Long empresaId = empresaActual();
        if (cita.getId() != null && findById(cita.getId()) == null)
            throw new org.springframework.security.access.AccessDeniedException("Cita ajena a esta empresa");
        if (cita.getCliente() == null || clientes.findOne(cita.getCliente().getId()) == null)
            throw new org.springframework.security.access.AccessDeniedException("Cliente ajeno a esta empresa");
        if (cita.getPedido() != null && pedidos.findOne(cita.getPedido().getNpedido()) == null)
            throw new org.springframework.security.access.AccessDeniedException("Pedido ajeno a esta empresa");
        Empresa empresa = new Empresa(); empresa.setId(empresaId); cita.setEmpresa(empresa);
    }

    private Long empresaActual() {
        Long id = TenantContext.getCurrentTenant();
        if (id == null) throw new org.springframework.security.access.AccessDeniedException("Empresa no identificada");
        return id;
    }
}
