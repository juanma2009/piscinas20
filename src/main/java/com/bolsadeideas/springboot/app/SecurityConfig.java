package com.bolsadeideas.springboot.app;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorAuthenticationFilter;
import com.bolsadeideas.springboot.app.util.TenantFilter;
import com.bolsadeideas.springboot.app.util.AccessModeFilter;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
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

        http
                .csrf().ignoringAntMatchers("/api/**")
                .and()
                .authorizeRequests()
                .antMatchers("/css/**", "/js/**", "/images/**", "/admin/dist/**", "/admin/plugins/**", "/style.css", "/sw.js", "/favicon.ico").permitAll()
                .antMatchers("/login", "/logout", "/signup", "/activar-cuenta**").permitAll()
                // P-180: página de error (para que un 404 no acabe en el login) y versión desplegada
                .antMatchers("/error", "/version").permitAll()
                .antMatchers("/suscripcion/**").authenticated()
                .antMatchers("/empresa/perfil/**").hasRole("ADMIN")
                .antMatchers("/admin/dashboard-gestion/**").hasAnyRole("ADMIN", "USER")
                // P-145: alta de usuarios y enlaces de activacion, solo ADMIN de empresa (antes de /api/**)
                .antMatchers("/api/users/**").access("hasRole('ADMIN') and !hasRole('SUPER_ADMIN')")
                .antMatchers("/superadmin/**").hasRole("SUPER_ADMIN")
                .antMatchers("/admin/roles/**").hasRole("SUPER_ADMIN")
                .antMatchers("/users/**", "/register", "/roles/**").hasRole("ADMIN")
                .antMatchers("/workshop/**", "/pedidos/**").access("isAuthenticated() and !hasRole('SUPER_ADMIN')")
                .antMatchers("/api/auth/**").permitAll()
                // P-126: configuración de mensajes al cliente, solo ADMIN (debe ir antes de /api/**)
                .antMatchers("/api/configuracion/mensajes/**").hasRole("ADMIN")
                .antMatchers("/api/**").access("isAuthenticated() and !hasRole('SUPER_ADMIN')")
                .antMatchers("/verify_2fa").permitAll()
                .antMatchers(HttpMethod.GET, "/api/google/drive/preview/**").authenticated()
                .antMatchers("/inventario/**").hasRole("ADMIN")
                .antMatchers("/produccion/**").hasRole("ADMIN")
                .antMatchers("/citas/**").hasRole("ADMIN")
                .anyRequest().access("isAuthenticated() and !hasRole('SUPER_ADMIN')")
                .and()
                .formLogin()
                .loginPage("/login")
                .defaultSuccessUrl("/listar", true)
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
            boolean superAdmin = authentication.getAuthorities().stream()
                    .anyMatch(authority -> "ROLE_SUPER_ADMIN".equals(authority.getAuthority()));
            response.sendRedirect(request.getContextPath() + (superAdmin ? "/superadmin/dashboard" : "/listar"));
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
