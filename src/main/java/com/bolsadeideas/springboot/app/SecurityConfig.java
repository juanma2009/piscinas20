package com.bolsadeideas.springboot.app;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorAuthenticationFilter;
import com.bolsadeideas.springboot.app.util.TenantFilter;
import com.bolsadeideas.springboot.app.util.AccessModeFilter;
import com.bolsadeideas.springboot.app.util.ReglasAcceso;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.ExpressionUrlAuthorizationConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.*;
import org.springframework.security.web.firewall.HttpFirewall;
import org.springframework.security.web.firewall.StrictHttpFirewall;
import java.time.LocalDateTime;
import com.bolsadeideas.springboot.app.models.entity.User;
import org.springframework.beans.factory.annotation.Value;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, EmpresaRepository empresas, UserRepository usuarios,
            @Value("${app.access-mode:combined}") String accessMode) throws Exception {

        // P-134 fase 2a: reglas por sección desde ReglasAcceso (fuente de verdad, F2.6).
        ExpressionUrlAuthorizationConfigurer<HttpSecurity>.ExpressionInterceptUrlRegistry autorizaciones = http
                .csrf().ignoringAntMatchers("/api/**")
                .and()
                .authorizeRequests();
        for (ReglasAcceso.Regla regla : ReglasAcceso.reglas()) {
            ExpressionUrlAuthorizationConfigurer<HttpSecurity>.AuthorizedUrl url = regla.getMetodo() == null
                    ? autorizaciones.antMatchers(regla.getPatrones())
                    : autorizaciones.antMatchers(regla.getMetodo(), regla.getPatrones());
            url.access(regla.getExpresion());
        }

        autorizaciones
                .anyRequest().access(ReglasAcceso.ANY_REQUEST)
                .and()
                .formLogin()
                .loginPage("/login")
                .failureUrl("/login?error=true")
                .permitAll()
                .successHandler(successHandler(usuarios))
                .failureHandler(failureHandler())
                .and()
                .logout()
                .logoutUrl("/logout")
                .logoutSuccessUrl("/login?logout")
                .invalidateHttpSession(true)
                .deleteCookies("JSESSIONID")
                .permitAll()
                .and()
                .headers()
                .contentSecurityPolicy(
  "default-src 'self'; " +
  "script-src 'self' 'unsafe-inline' https://accounts.google.com https://apis.google.com https://cdn.ckeditor.com https://code.jquery.com https://cdnjs.cloudflare.com https://cdn.jsdelivr.net https://cdn.datatables.net https://stackpath.bootstrapcdn.com; " +
  "style-src 'self' 'unsafe-inline' https://cdnjs.cloudflare.com https://code.jquery.com https://cdn.datatables.net https://stackpath.bootstrapcdn.com; " +
  "img-src 'self' data: https: blob:; " +
  "font-src 'self' https://cdnjs.cloudflare.com; " +
  "connect-src 'self' https://accounts.google.com https://www.googleapis.com https://www.google.com https://upload.cloudinary.com; " +
  "frame-src 'self' https://accounts.google.com https://apis.google.com https://docs.google.com; " +
  "child-src 'self' https://accounts.google.com https://apis.google.com https://docs.google.com;"
)
                .and()
                .addHeaderWriter((request, response) -> {
                    response.addHeader("Permissions-Policy", "identity-credentials-get=()");
                    response.addHeader("X-Content-Type-Options", "nosniff");
                    response.addHeader("X-Frame-Options", "SAMEORIGIN");
                    response.addHeader("X-XSS-Protection", "1; mode=block");
                })
                .and()
                .addFilterBefore(twoFactorAuthenticationFilter(), UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new AccessModeFilter(accessMode), UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(new TenantFilter(empresas, usuarios), UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }


    private AuthenticationSuccessHandler successHandler(UserRepository usuarios) {
        return (request, response, authentication) -> {
            User usuario = usuarios.findByUsername(authentication.getName());
            if (usuario != null) {
                usuario.setUltimaIpAcceso(request.getRemoteAddr());
                usuario.setUltimoAcceso(LocalDateTime.now());
                usuarios.save(usuario);
            }
            // P-134 fase 2a: superadministrador a su panel; el resto, a su primera sección con "Ver".
            response.sendRedirect(request.getContextPath() + ReglasAcceso.destinoTrasLogin(authentication.getAuthorities()));
        };
    }

    @Bean
    public AuthenticationFailureHandler failureHandler() {
        return new SimpleUrlAuthenticationFailureHandler("/login?error=true");
    }

    @Bean
    public TwoFactorAuthenticationFilter twoFactorAuthenticationFilter() {
        return new TwoFactorAuthenticationFilter();
    }



    @Bean
    public HttpFirewall allowDoubleSlashes() {
        StrictHttpFirewall firewall = new StrictHttpFirewall();
        firewall.setAllowUrlEncodedDoubleSlash(true);
        return firewall;
    }
}
