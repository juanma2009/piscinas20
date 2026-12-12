package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.CorreoEnvioRepository;
import com.bolsadeideas.springboot.app.models.entity.CorreoEnvio;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * P-145 1b (decisión provisional P5): el ADMIN de la empresa consulta los últimos envíos de correo de su empresa,
 * solo lectura y paginado. La empresa sale de {@link TenantContext}, nunca de la petición. Seguridad: la regla
 * existente de {@code /api/**} (autenticado y no SUPER_ADMIN) y aquí se exige ROLE_ADMIN (403 si no).
 * El destinatario ya está enmascarado en BD y el error no lleva tokens, enlaces ni contraseñas.
 */
@RestController
@RequestMapping("/api/correo")
public class CorreoEnvioRestController {

    static final int TAMANO_PAGINA = 20;
    private static final DateTimeFormatter ISO = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final CorreoEnvioRepository envios;

    public CorreoEnvioRestController(CorreoEnvioRepository envios) {
        this.envios = envios;
    }

    @GetMapping("/envios")
    public ResponseEntity<Map<String, Object>> listar(@RequestParam(name = "page", defaultValue = "0") int page,
                                                      HttpServletRequest request) {
        if (!request.isUserInRole("ADMIN") || request.isUserInRole("SUPER_ADMIN")) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Collections.singletonMap("message", "Solo el administrador de la empresa puede ver los envíos de correo."));
        }
        Long empresaId = TenantContext.requireTenant();
        Page<CorreoEnvio> pagina = envios.findByEmpresaId(empresaId, PageRequest.of(Math.max(0, page), TAMANO_PAGINA));
        List<Map<String, Object>> contenido = pagina.getContent().stream().map(CorreoEnvioRestController::aJson)
                .collect(Collectors.toList());
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("contenido", contenido);
        json.put("pagina", pagina.getNumber());
        json.put("tamano", pagina.getSize());
        json.put("totalElementos", pagina.getTotalElements());
        json.put("totalPaginas", pagina.getTotalPages());
        return ResponseEntity.ok(json);
    }

    private static Map<String, Object> aJson(CorreoEnvio c) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("id", c.getId());
        json.put("fecha", c.getFecha() == null ? null
                : c.getFecha().toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime().withNano(0).format(ISO));
        json.put("tipo", c.getTipo() == null ? null : c.getTipo().name());
        json.put("tipoTexto", c.getTipo() == null ? null : c.getTipo().getEtiqueta());
        json.put("destinatario", c.getDestinatario());
        json.put("resultado", c.getResultado() == null ? null : c.getResultado().name());
        json.put("error", c.getError());
        return json;
    }
}
