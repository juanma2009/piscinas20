package com.bolsadeideas.springboot.app.models.entity;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.persistence.AttributeConverter;
import javax.persistence.Converter;

/**
 * P-134 fase 2: guarda {@link SeccionApp} por nombre, como {@code @Enumerated(STRING)}, pero al leer
 * un valor que ya no existe en el enum devuelve {@code null} con un WARN en lugar de lanzar una
 * excepción: una fila antigua de {@code permisos_rol} no debe romper el login.
 */
@Converter
public class SeccionAppConverter implements AttributeConverter<SeccionApp, String> {

    private static final Logger log = LoggerFactory.getLogger(SeccionAppConverter.class);

    @Override
    public String convertToDatabaseColumn(SeccionApp seccion) {
        return seccion == null ? null : seccion.name();
    }

    @Override
    public SeccionApp convertToEntityAttribute(String codigo) {
        if (codigo == null) {
            return null;
        }
        return SeccionApp.desdeCodigo(codigo).orElseGet(() -> {
            log.warn("permisos_rol: sección desconocida '{}' ignorada", codigo);
            return null;
        });
    }
}
