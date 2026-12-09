package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.Presupuesto;
import com.bolsadeideas.springboot.app.models.service.PresupuestoService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * JSON de presupuestos para la ficha del cliente (P-117, criterio 14). La empresa sale de
 * {@code PresupuestoService} (TenantContext); un cliente de otra empresa devuelve {@code data} vacío.
 * Devuelve mapas (las entidades llevan {@code @JsonIgnore} en sus relaciones).
 */
@RestController
@RequestMapping("/api/presupuesto/")
public class RestPresupuestoController {

    static final int MAX_TAMANO = 500;

    private final PresupuestoService presupuestoService;

    public RestPresupuestoController(PresupuestoService presupuestoService) {
        this.presupuestoService = presupuestoService;
    }

    @GetMapping("/listarPorCliente")
    public Map<String, Object> listarPorCliente(@RequestParam(name = "clienteId") Long clienteId,
                                                @RequestParam(name = "page", defaultValue = "0") int page,
                                                @RequestParam(name = "size", defaultValue = "" + MAX_TAMANO) int size) {
        int tamano = Math.min(Math.max(size, 1), MAX_TAMANO);
        Page<Presupuesto> presupuestos = presupuestoService.listarPorCliente(clienteId, PageRequest.of(Math.max(page, 0), tamano));
        List<Map<String, Object>> data = presupuestos.getContent().stream()
                .map(RestPresupuestoController::fila)
                .collect(Collectors.toList());
        Map<String, Object> respuesta = new HashMap<>();
        respuesta.put("recordsTotal", presupuestos.getTotalElements());
        respuesta.put("recordsFiltered", presupuestos.getTotalElements());
        respuesta.put("data", data);
        return respuesta;
    }

    static Map<String, Object> fila(Presupuesto p) {
        Map<String, Object> fila = new LinkedHashMap<>();
        fila.put("id", p.getId());
        fila.put("numero", p.getNumero());
        fila.put("fechaEmision", p.getFechaEmision() == null ? null : p.getFechaEmision().toString());
        fila.put("fechaValidez", p.getFechaValidez() == null ? null : p.getFechaValidez().toString());
        fila.put("concepto", p.getConcepto());
        fila.put("baseImponible", p.getBaseImponible());
        fila.put("total", p.getTotal());
        fila.put("estado", p.getEstadoVisible() == null ? null : p.getEstadoVisible().name());
        fila.put("estadoEtiqueta", p.getEstadoVisible() == null ? null : p.getEstadoVisible().getEtiqueta());
        fila.put("caducado", p.isCaducado());
        return fila;
    }
}
