package com.bolsadeideas.springboot.app.controllers;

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

    public MensajesConfiguracionRestController(PlantillaMensajeService plantillaMensajeService) {
        this.plantillaMensajeService = plantillaMensajeService;
    }

    @GetMapping("/{tipo}")
    public ResponseEntity<Map<String, Object>> obtener(@PathVariable("tipo") String tipo) {
        TipoMensaje tipoMensaje = parseTipo(tipo);
        if (tipoMensaje == null) {
            return tipoDesconocido(tipo);
        }
        Long empresaId = TenantContext.requireTenant();
        return ResponseEntity.ok(aJson(plantillaMensajeService.obtener(empresaId, tipoMensaje)));
    }

    @PutMapping("/{tipo}")
    public ResponseEntity<Map<String, Object>> guardar(@PathVariable("tipo") String tipo,
                                                       @RequestBody(required = false) Map<String, Object> cuerpo) {
        TipoMensaje tipoMensaje = parseTipo(tipo);
        if (tipoMensaje == null) {
            return tipoDesconocido(tipo);
        }
        Object activa = cuerpo != null ? cuerpo.get("activa") : null;
        if (!(activa instanceof Boolean)) {
            return ResponseEntity.badRequest()
                    .body(Collections.singletonMap("error", "El campo 'activa' es obligatorio y debe ser true o false"));
        }
        Long empresaId = TenantContext.requireTenant();
        PlantillaMensaje guardada = plantillaMensajeService.cambiarActiva(empresaId, tipoMensaje, (Boolean) activa);
        return ResponseEntity.ok(aJson(guardada));
    }

    private Map<String, Object> aJson(PlantillaMensaje p) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("tipo", p.getTipo().name());
        json.put("activa", p.isActiva());
        json.put("texto", plantillaMensajeService.textoEfectivo(p));
        json.put("textoPorDefecto", p.getTipo().getTextoPorDefecto());
        json.put("personalizado", plantillaMensajeService.esPersonalizada(p));
        return json;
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
