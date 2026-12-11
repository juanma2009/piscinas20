package com.bolsadeideas.springboot.app.apisms.d2fa;

import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorVerificationService.ResultadoEnvio;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorVerificationService.ResultadoVerificacion;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

/**
 * Pantalla de verificación en dos pasos. El código se valida siempre para el usuario que inicia sesión
 * (el de la autenticación actual); la lógica está en {@link TwoFactorVerificationService}.
 */
@Controller
public class TwoFactorController {

    public static final String VERIFY_PATH = "/verify_2fa";
    public static final String RESEND_PATH = "/verify_2fa/reenviar";

    private static final Logger log = LoggerFactory.getLogger(TwoFactorController.class);

    @Autowired
    private UserService userService;

    @Autowired
    private TwoFactorVerificationService verificationService;

    @GetMapping(VERIFY_PATH)
    public String showVerificationPage(HttpServletRequest request, Model model) {
        Authentication auth = autenticacionActual();
        if (auth == null) {
            return "redirect:/login";
        }
        HttpSession session = request.getSession();
        String username = auth.getName();
        if (!requiereVerificacion(username, session)) {
            return "redirect:" + destino(auth);
        }
        if (!verificationService.tieneReto(session, username)) {
            // Sin código pendiente: la ruta de destino hace que el filtro emita uno nuevo.
            return "redirect:" + destino(auth);
        }
        model.addAttribute("intentosRestantes", verificationService.intentosRestantes(session, username));
        model.addAttribute("reenviosRestantes", verificationService.reenviosRestantes(session, username));
        model.addAttribute("caducidadMinutos", verificationService.getCaducidadMinutos());
        return "verify_2fa";
    }

    @PostMapping(VERIFY_PATH)
    public String verify2fa(@RequestParam(value = "code", required = false) String code,
                            HttpServletRequest request,
                            RedirectAttributes redirectAttributes) {
        Authentication auth = autenticacionActual();
        if (auth == null) {
            return "redirect:/login";
        }
        HttpSession session = request.getSession();
        String username = auth.getName();
        if (!requiereVerificacion(username, session)) {
            return "redirect:" + destino(auth);
        }

        ResultadoVerificacion resultado = verificationService.verificar(session, username, code);
        switch (resultado) {
            case OK:
                request.changeSessionId();
                log.info("Verificación en dos pasos completada para el usuario {}", username);
                return "redirect:" + destino(auth);
            case INCORRECTO:
                log.warn("Código de verificación incorrecto para el usuario {}", username);
                redirectAttributes.addFlashAttribute("error", "El código es incorrecto. Intentos restantes: "
                        + verificationService.intentosRestantes(session, username));
                return "redirect:" + VERIFY_PATH;
            case BLOQUEADO:
                log.warn("Verificación en dos pasos bloqueada por intentos para el usuario {}", username);
                cerrarSesion(request);
                return "redirect:/login?2fa=bloqueado";
            case CADUCADO:
            case SIN_RETO:
            default:
                log.info("Código de verificación caducado o inexistente para el usuario {}", username);
                cerrarSesion(request);
                return "redirect:/login?2fa=caducado";
        }
    }

    @PostMapping(RESEND_PATH)
    public String reenviar(HttpServletRequest request, RedirectAttributes redirectAttributes) {
        Authentication auth = autenticacionActual();
        if (auth == null) {
            return "redirect:/login";
        }
        HttpSession session = request.getSession();
        String username = auth.getName();
        User user = userService.findByUsername(username);
        if (user == null || !user.isTwoFactorEnabled() || verificationService.estaVerificado(session, username)) {
            return "redirect:" + destino(auth);
        }

        ResultadoEnvio resultado = verificationService.reenviar(session, user);
        switch (resultado) {
            case ENVIADO:
                redirectAttributes.addFlashAttribute("info", "Te hemos enviado un código nuevo.");
                return "redirect:" + VERIFY_PATH;
            case LIMITE_REENVIOS:
                redirectAttributes.addFlashAttribute("error", "Has alcanzado el número máximo de reenvíos.");
                return "redirect:" + VERIFY_PATH;
            case ERROR_ENVIO:
                redirectAttributes.addFlashAttribute("error", "No se pudo enviar el código. Inténtalo de nuevo más tarde.");
                return "redirect:" + VERIFY_PATH;
            case SIN_EMAIL:
                cerrarSesion(request);
                return "redirect:/login?2fa=sin-email";
            case SIN_RETO:
            default:
                cerrarSesion(request);
                return "redirect:/login?2fa=caducado";
        }
    }

    /** Invalida la sesión y la autenticación para obligar a iniciar sesión de nuevo. */
    static void cerrarSesion(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
    }

    private boolean requiereVerificacion(String username, HttpSession session) {
        User user = userService.findByUsername(username);
        return user != null && user.isTwoFactorEnabled() && !verificationService.estaVerificado(session, username);
    }

    /** Usuario autenticado de la petición, o {@code null} si es anónima. */
    private static Authentication autenticacionActual() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return null;
        }
        return auth;
    }

    /** Misma regla de destino que el inicio de sesión. */
    private static String destino(Authentication auth) {
        boolean superAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_SUPER_ADMIN".equals(a.getAuthority()));
        return superAdmin ? "/superadmin/dashboard" : "/listar";
    }
}
