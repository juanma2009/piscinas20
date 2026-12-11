package com.bolsadeideas.springboot.app.apisms.d2fa;

import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import java.util.Set;

/**
 * Exige la verificación en dos pasos a los usuarios que la tienen activada antes de dejarles acceder a la aplicación.
 * La lógica vive en {@link TwoFactorVerificationService}; aquí solo se decide si la petición pasa o se redirige.
 * <p>
 * Se mantiene el constructor sin argumentos y la inyección por campo porque {@code SecurityConfig} lo crea con
 * {@code new}. Su registro como filtro de servlet está desactivado en {@code TwoFactorFilterRegistrationConfig}.
 */
public class TwoFactorAuthenticationFilter extends OncePerRequestFilter {

    /** Rutas exactas (sin context path) que un usuario pendiente de verificar puede usar. */
    static final Set<String> RUTAS_EXENTAS = Set.of(
            TwoFactorController.VERIFY_PATH, TwoFactorController.RESEND_PATH, "/error");

    @Autowired
    private UserService userRepository;

    @Autowired
    private TwoFactorVerificationService verificationService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (RUTAS_EXENTAS.contains(path)) {
            filterChain.doFilter(request, response);
            return;
        }

        String username = auth.getName();
        User user = userRepository.findByUsername(username);
        if (user == null || !user.isTwoFactorEnabled()) {
            filterChain.doFilter(request, response);
            return;
        }

        HttpSession session = request.getSession();
        if (verificationService.estaVerificado(session, username)) {
            filterChain.doFilter(request, response);
            return;
        }

        if (!verificationService.tieneReto(session, username)) {
            TwoFactorVerificationService.ResultadoEnvio envio = verificationService.emitir(session, user);
            if (envio == TwoFactorVerificationService.ResultadoEnvio.SIN_EMAIL) {
                cerrarSesion(request, response, "sin-email");
                return;
            }
            if (envio != TwoFactorVerificationService.ResultadoEnvio.ENVIADO) {
                cerrarSesion(request, response, "error-envio");
                return;
            }
        }

        response.sendRedirect(request.getContextPath() + TwoFactorController.VERIFY_PATH);
    }

    private void cerrarSesion(HttpServletRequest request, HttpServletResponse response, String motivo) throws IOException {
        TwoFactorController.cerrarSesion(request);
        response.sendRedirect(request.getContextPath() + "/login?2fa=" + motivo);
    }
}
