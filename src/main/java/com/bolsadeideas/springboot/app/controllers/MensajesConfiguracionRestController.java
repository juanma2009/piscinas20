package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.PlantillaMensaje;
import com.bolsadeideas.springboot.app.models.entity.TipoMensaje;
import com.bolsadeideas.springboot.app.models.service.PlantillaMensajeService;
import com.bolsadeideas.springboot.app.util.TenantContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Configuración de los mensajes al cliente de la empresa autenticada (P-126).
 * Solo ADMIN (regla en SecurityConfig, antes de /api/**). La empresa sale siempre de
 * {@link TenantContext}, nunca de la petición.
 */
@Slf4j
@RestController
@RequestMapping("/api/configuracion/mensajes")
public class MensajesConfiguracionRestController {

    private final PlantillaMensajeService plantillaMensajeService;
    private final EmpresaRepository empresaRepository;

    public MensajesConfiguracionRestController(PlantillaMensajeService plantillaMensajeService,
                                               EmpresaRepository empresaRepository) {
        this.plantillaMensajeService = plantillaMensajeService;
        this.empresaRepository = empresaRepository;
    }

    @GetMapping("/{tipo}")
    public ResponseEntity<Map<String, Object>> obtener(@PathVariable("tipo") String tipo) {
        TipoMensaje tipoMensaje = parseTipo(tipo);
        if (tipoMensaje == null) {
            return tipoDesconocido(tipo);
        }
        Long empresaId = TenantContext.requireTenant();
        return ResponseEntity.ok(aJson(plantillaMensajeService.obtener(empresaId, tipoMensaje), empresaId));
    }

    /**
     * Cambia {@code activa} y/o {@code texto} (P-126 fases 1 y 2). Lo que no llega no se toca.
     * 400 si no llega ninguno, si {@code activa} no es booleano o si el texto está vacío o supera 1000 caracteres.
     * Un {@code empresaId} en el cuerpo se ignora.
     */
    @PutMapping("/{tipo}")
    public ResponseEntity<Map<String, Object>> guardar(@PathVariable("tipo") String tipo,
                                                       @RequestBody(required = false) Map<String, Object> cuerpo) {
        TipoMensaje tipoMensaje = parseTipo(tipo);
        if (tipoMensaje == null) {
            return tipoDesconocido(tipo);
        }
        boolean llegaActiva = cuerpo != null && cuerpo.containsKey("activa");
        boolean llegaTexto = cuerpo != null && cuerpo.containsKey("texto");
        if (!llegaActiva && !llegaTexto) {
            return error("Hay que indicar 'activa' y/o 'texto'");
        }
        Object activa = llegaActiva ? cuerpo.get("activa") : null;
        if (llegaActiva && !(activa instanceof Boolean)) {
            return error("El campo 'activa' debe ser true o false");
        }
        Object texto = llegaTexto ? cuerpo.get("texto") : null;
        if (llegaTexto && !(texto instanceof String)) {
            return error(PlantillaMensajeService.ERROR_TEXTO_VACIO);
        }
        Long empresaId = TenantContext.requireTenant();
        try {
            PlantillaMensaje guardada = llegaTexto
                    ? plantillaMensajeService.guardar(empresaId, tipoMensaje, (Boolean) activa, (String) texto)
                    : plantillaMensajeService.cambiarActiva(empresaId, tipoMensaje, (Boolean) activa);
            return ResponseEntity.ok(aJson(guardada, empresaId));
        } catch (IllegalArgumentException e) {
            log.warn("Plantilla {} de la empresa {} no guardada: {}", tipoMensaje, empresaId, e.getMessage());
            return error(e.getMessage());
        }
    }

    /** Vuelve al texto por defecto sin tocar {@code activa} (P-126 fase 2). */
    @PostMapping("/{tipo}/restaurar")
    public ResponseEntity<Map<String, Object>> restaurar(@PathVariable("tipo") String tipo) {
        TipoMensaje tipoMensaje = parseTipo(tipo);
        if (tipoMensaje == null) {
            return tipoDesconocido(tipo);
        }
        Long empresaId = TenantContext.requireTenant();
        return ResponseEntity.ok(aJson(plantillaMensajeService.restaurarTexto(empresaId, tipoMensaje), empresaId));
    }

    private Map<String, Object> aJson(PlantillaMensaje p, Long empresaId) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("tipo", p.getTipo().name());
        json.put("activa", p.isActiva());
        json.put("texto", plantillaMensajeService.textoEfectivo(p));
        json.put("textoPorDefecto", p.getTipo().getTextoPorDefecto());
        json.put("personalizado", plantillaMensajeService.esPersonalizada(p));
        json.put("marcadores", PlantillaMensajeService.MARCADORES);
        // El taller del ejemplo es siempre el de la empresa autenticada, nunca uno de la petición.
        Empresa empresa = empresaRepository.findById(empresaId).orElse(null);
        Map<String, String> taller = PlantillaMensajeService.valoresTaller(empresa);
        Map<String, Object> ejemplo = new LinkedHashMap<>();
        ejemplo.put(PlantillaMensajeService.MARCADOR_CLIENTE, PlantillaMensajeService.MARCADOR_EJEMPLO_CLIENTE);
        ejemplo.put(PlantillaMensajeService.MARCADOR_PEDIDO, PlantillaMensajeService.MARCADOR_EJEMPLO_PEDIDO);
        ejemplo.put(PlantillaMensajeService.MARCADOR_TALLER, taller.get(PlantillaMensajeService.MARCADOR_TALLER));
        ejemplo.put(PlantillaMensajeService.MARCADOR_TELEFONO_TALLER,
                taller.get(PlantillaMensajeService.MARCADOR_TELEFONO_TALLER));
        json.put("ejemplo", ejemplo);
        return json;
    }

    private static ResponseEntity<Map<String, Object>> error(String mensaje) {
        return ResponseEntity.badRequest().body(Collections.singletonMap("error", mensaje));
    }

    private static TipoMensaje parseTipo(String tipo) {
        if (tipo == null) {
            return null;
        }
        try {
            return TipoMensaje.valueOf(tipo.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static ResponseEntity<Map<String, Object>> tipoDesconocido(String tipo) {
        log.warn("Tipo de mensaje desconocido en /api/configuracion/mensajes");
        return ResponseEntity.badRequest().body(Collections.singletonMap("error", "Tipo de mensaje desconocido"));
    }
}
