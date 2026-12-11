package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dto.tiendaonline.FotoJoyaDto;
import com.bolsadeideas.springboot.app.models.service.tiendaonline.TiendaJoyaFotoService;
import com.bolsadeideas.springboot.app.models.service.tiendaonline.TiendaOnlineAcceso;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/** Fotos de joyas de la Tienda online (P-118). Fuera de /api/**: con CSRF. */
@RestController
@RequestMapping("/tienda-online/joyas/{id}/fotos")
public class TiendaOnlineFotoController {

    private final TiendaJoyaFotoService service;
    private final TiendaOnlineAcceso acceso;

    public TiendaOnlineFotoController(TiendaJoyaFotoService service, TiendaOnlineAcceso acceso) {
        this.service = service;
        this.acceso = acceso;
    }

    @PostMapping(consumes = "multipart/form-data")
    public ResponseEntity<?> subir(@PathVariable("id") Long id,
                                   @RequestParam("fotos[]") MultipartFile[] fotos,
                                   HttpServletRequest request) {
        acceso.exigirEditar(request);
        return responder(() -> {
            TiendaJoyaFotoService.Resultado r = service.subir(id, fotos);
            return cuerpo(r.fotos(), r.pasadaABorrador());
        });
    }

    @DeleteMapping("/{fotoId}")
    public ResponseEntity<?> borrar(@PathVariable("id") Long id, @PathVariable Long fotoId,
                                    HttpServletRequest request) {
        acceso.exigirEditar(request);
        return responder(() -> {
            TiendaJoyaFotoService.Resultado r = service.borrar(id, fotoId);
            return cuerpo(r.fotos(), r.pasadaABorrador());
        });
    }

    @PutMapping("/{fotoId}/principal")
    public ResponseEntity<?> principal(@PathVariable("id") Long id, @PathVariable Long fotoId,
                                       HttpServletRequest request) {
        acceso.exigirEditar(request);
        return responder(() -> cuerpo(service.marcarPrincipal(id, fotoId), false));
    }

    @PutMapping("/orden")
    public ResponseEntity<?> orden(@PathVariable("id") Long id, @RequestBody List<Long> ids,
                                   HttpServletRequest request) {
        acceso.exigirEditar(request);
        return responder(() -> cuerpo(service.reordenar(id, ids), false));
    }

    private static Map<String, Object> cuerpo(List<FotoJoyaDto> fotos, boolean borrador) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fotos", fotos);
        m.put("pasadaABorrador", borrador);
        return m;
    }

    private ResponseEntity<?> responder(java.util.function.Supplier<Map<String, Object>> accion) {
        try {
            return ResponseEntity.ok(accion.get());
        } catch (IllegalArgumentException e) {
            return error(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (NoSuchElementException e) {
            return error(HttpStatus.NOT_FOUND, e.getMessage());
        } catch (TiendaJoyaFotoService.SubidaFallidaException e) {
            return error(HttpStatus.BAD_GATEWAY, e.getMessage());
        }
    }

    private static ResponseEntity<Map<String, String>> error(HttpStatus s, String msg) {
        return ResponseEntity.status(s).body(Map.of("message", msg == null ? "Error" : msg));
    }
}
