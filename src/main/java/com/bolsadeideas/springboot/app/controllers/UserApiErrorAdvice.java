package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.service.UsuarioNoEncontradoException;
import com.bolsadeideas.springboot.app.models.service.UsuarioNoPendienteException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/**
 * P-145: errores de {@code /api/users/**} siempre como JSON {@code {"message": ...}}, nunca la pagina HTML de error.
 * Limitado a {@link UserRegistrationRestController} para no cambiar el resto de la aplicacion.
 */
@RestControllerAdvice(assignableTypes = UserRegistrationRestController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class UserApiErrorAdvice {

    private static final Logger log = LoggerFactory.getLogger(UserApiErrorAdvice.class);

    static final String MENSAJE_500 = "Error inesperado al gestionar el usuario. Inténtalo de nuevo o avisa a soporte.";

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> datosNoValidos(IllegalArgumentException ex) {
        return respuesta(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> cuerpoIlegible(HttpMessageNotReadableException ex) {
        log.warn("Peticion de usuario con cuerpo no legible: {}", ex.getClass().getSimpleName());
        return respuesta(HttpStatus.BAD_REQUEST, "Los datos del usuario no son válidos.");
    }

    @ExceptionHandler(UsuarioNoEncontradoException.class)
    public ResponseEntity<Map<String, Object>> noExiste(UsuarioNoEncontradoException ex) {
        return respuesta(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(UsuarioNoPendienteException.class)
    public ResponseEntity<Map<String, Object>> noPendiente(UsuarioNoPendienteException ex) {
        return respuesta(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> sinPermiso(AccessDeniedException ex) {
        return respuesta(HttpStatus.FORBIDDEN, "No tienes permiso para gestionar usuarios de esta empresa.");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> inesperado(Exception ex) {
        log.error("Error inesperado en /api/users", ex);
        return respuesta(HttpStatus.INTERNAL_SERVER_ERROR, MENSAJE_500);
    }

    private static ResponseEntity<Map<String, Object>> respuesta(HttpStatus estado, String mensaje) {
        return ResponseEntity.status(estado).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("message", mensaje == null ? "Datos no válidos." : mensaje));
    }
}
