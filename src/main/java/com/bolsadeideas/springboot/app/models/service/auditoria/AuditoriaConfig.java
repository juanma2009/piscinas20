package com.bolsadeideas.springboot.app.models.service.auditoria;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.web.session.HttpSessionEventPublisher;

/**
 * Configuración de la auditoría (P-120, spec D2/D3). Clase propia para no tocar {@code SecurityConfig}.
 * No usa {@code @EnableAsync}.
 */
@Configuration
public class AuditoriaConfig {

    /** Publica {@code HttpSessionDestroyedEvent} (Spring Boot lo registra como listener de sesión). */
    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    /** Hilo propio con cola acotada. Los tests lo sustituyen por {@code AuditoriaEjecutor.sincrono()} ({@code @Primary}). */
    @Bean
    public AuditoriaEjecutor auditoriaEjecutor() {
        return AuditoriaEjecutor.asincrono();
    }
}
