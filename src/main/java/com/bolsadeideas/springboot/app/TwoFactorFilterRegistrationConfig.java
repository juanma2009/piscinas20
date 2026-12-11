package com.bolsadeideas.springboot.app;

import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorAuthenticationFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * El filtro de verificación en dos pasos es un bean (para la inyección de sus dependencias) y actúa dentro de la
 * cadena de Spring Security. Este registro evita que Spring Boot lo añada además como filtro de servlet suelto.
 */
@Configuration
public class TwoFactorFilterRegistrationConfig {

    @Bean
    public FilterRegistrationBean<TwoFactorAuthenticationFilter> twoFactorFilterServletRegistration(
            TwoFactorAuthenticationFilter twoFactorAuthenticationFilter) {
        FilterRegistrationBean<TwoFactorAuthenticationFilter> registro =
                new FilterRegistrationBean<>(twoFactorAuthenticationFilter);
        registro.setEnabled(false);
        return registro;
    }
}
