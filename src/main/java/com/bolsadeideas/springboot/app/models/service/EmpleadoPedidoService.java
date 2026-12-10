package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.dto.OpcionEmpleado;
import com.bolsadeideas.springboot.app.models.entity.Pedido;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.entity.UserStatus;
import com.bolsadeideas.springboot.app.util.TenantContext;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * P-115 (issue #115): asignacion de un pedido a un joyero de la empresa.
 * <p>
 * Es el unico sitio con las reglas R1-R6 de la spec: quien es asignable, las opciones del
 * desplegable (con preseleccion e historicos) y la validacion del id recibido en alta y edicion.
 * #121 (roles) debe ampliar {@link #asignablesEmpresaActual()} para limitarlo a los joyeros.
 * La empresa sale siempre de {@link TenantContext#requireTenant()}, nunca de la peticion.
 */
@Service
@Log4j2
public class EmpleadoPedidoService {

    public static final String ROLE_SUPER_ADMIN = "ROLE_SUPER_ADMIN";
    public static final String MSG_NO_VALIDO = "Empleado no válido para esta empresa";
    public static final String MSG_SELECCIONA = "Selecciona el joyero asignado";
    public static final String ETIQUETA_VACIA = "— Selecciona joyero —";
    static final String ETIQUETA_SIN_NOMBRE = "Joyero anterior";

    @Autowired
    private UserRepository userRepository;

    /**
     * R1: usuarios activos (status ACTIVO o null) de la empresa del usuario logueado, sin superadmin,
     * ordenados por nombre visible sin distinguir mayusculas.
     */
    @Transactional(readOnly = true)
    public List<User> asignablesEmpresaActual() {
        Long empresaId = TenantContext.requireTenant();
        List<User> usuarios = userRepository.findAsignablesByEmpresaId(empresaId);
        if (usuarios == null) {
            return new ArrayList<>();
        }
        return usuarios.stream()
                .filter(Objects::nonNull)
                .filter(u -> deLaEmpresa(u, empresaId))
                .filter(User::isActive)
                .filter(u -> u.getStatus() == null || u.getStatus() == UserStatus.ACTIVO)
                .filter(u -> !esSuperAdmin(u))
                .sorted(Comparator.comparing((User u) -> nulo(u.getNombreVisible()), String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(u -> nulo(u.getUsername()), String.CASE_INSENSITIVE_ORDER))
                .collect(Collectors.toList());
    }

    /** Username del usuario en sesion (auth.getName()), o null si no hay autenticacion. */
    public String usernameLogueado() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null ? auth.getName() : null;
    }

    /** R4 en alta, alta con cliente y copia: el usuario logueado preseleccionado si es asignable. */
    @Transactional(readOnly = true)
    public List<OpcionEmpleado> opcionesParaAlta(String usernameLogueado) {
        List<User> asignables = asignablesEmpresaActual();
        return opcionesConLogueado(asignables, usernameLogueado);
    }

    /** R4 en edicion: preselecciona el asignado o añade la opcion "(histórico)". */
    @Transactional(readOnly = true)
    public List<OpcionEmpleado> opcionesParaEdicion(Pedido pedido, String usernameLogueado) {
        List<User> asignables = asignablesEmpresaActual();
        Long idGuardado = pedido != null ? pedido.getEmpleadoUsuarioId() : null;
        String textoGuardado = pedido != null && pedido.getEmpleado() != null ? pedido.getEmpleado().trim() : "";

        if (idGuardado != null) {
            if (buscarPorId(asignables, idGuardado) != null) {
                return construirOpciones(asignables, idGuardado);
            }
            List<OpcionEmpleado> opciones = new ArrayList<>();
            String etiqueta = textoGuardado.isEmpty() ? ETIQUETA_SIN_NOMBRE : textoGuardado;
            opciones.add(new OpcionEmpleado(idGuardado, etiqueta, true, true));
            opciones.addAll(construirOpciones(asignables, null));
            return opciones;
        }
        if (!textoGuardado.isEmpty()) {
            List<OpcionEmpleado> opciones = new ArrayList<>();
            opciones.add(new OpcionEmpleado(null, textoGuardado, true, true));
            opciones.addAll(construirOpciones(asignables, null));
            return opciones;
        }
        return opcionesConLogueado(asignables, usernameLogueado);
    }

    /**
     * R5: fija empleadoUsuarioId y empleado en un alta (o copia). Ignora lo que traiga el pedido por binding.
     *
     * @throws EmpleadoNoValidoException si el id no es de un usuario asignable de la empresa, o si llega
     *                                   vacio y el usuario logueado no es asignable. El pedido no se toca.
     */
    @Transactional(readOnly = true)
    public void asignarEnAlta(Pedido pedido, String empleadoUsuarioIdRecibido, String usernameLogueado) {
        List<User> asignables = asignablesEmpresaActual();
        User elegido;
        if (estaVacio(empleadoUsuarioIdRecibido)) {
            elegido = buscarPorUsername(asignables, usernameLogueado);
            if (elegido == null) {
                log.warn("Alta de pedido sin joyero y el usuario logueado no es asignable");
                throw new EmpleadoNoValidoException(MSG_SELECCIONA);
            }
        } else {
            elegido = buscarPorId(asignables, parsearId(empleadoUsuarioIdRecibido));
            if (elegido == null) {
                log.warn("Alta de pedido con joyero no asignable en la empresa actual: {}", empleadoUsuarioIdRecibido);
                throw new EmpleadoNoValidoException(MSG_NO_VALIDO);
            }
        }
        pedido.setEmpleadoUsuarioId(elegido.getId());
        pedido.setEmpleado(elegido.getNombreVisible());
    }

    /**
     * R6: valida y asigna en una edicion. Valida antes de tocar el pedido: si lanza, el pedido queda igual.
     * Vacio o igual al id que ya tenia: se conservan empleado y empleadoUsuarioId.
     *
     * @throws EmpleadoNoValidoException si el id no es numerico o no es de un usuario asignable de la empresa.
     */
    @Transactional(readOnly = true)
    public void validarYAsignarEnEdicion(Pedido existente, String empleadoUsuarioIdRecibido) {
        if (estaVacio(empleadoUsuarioIdRecibido)) {
            return;
        }
        Long id = parsearId(empleadoUsuarioIdRecibido);
        if (id.equals(existente.getEmpleadoUsuarioId())) {
            return;
        }
        User elegido = buscarPorId(asignablesEmpresaActual(), id);
        if (elegido == null) {
            log.warn("Edicion del pedido {} con joyero no asignable en la empresa actual: {}",
                    existente.getNpedido(), empleadoUsuarioIdRecibido);
            throw new EmpleadoNoValidoException(MSG_NO_VALIDO);
        }
        existente.setEmpleadoUsuarioId(elegido.getId());
        existente.setEmpleado(elegido.getNombreVisible());
    }

    // ---------------------------------------------------------------------------------------------

    private List<OpcionEmpleado> opcionesConLogueado(List<User> asignables, String usernameLogueado) {
        User logueado = buscarPorUsername(asignables, usernameLogueado);
        if (logueado != null) {
            return construirOpciones(asignables, logueado.getId());
        }
        List<OpcionEmpleado> opciones = new ArrayList<>();
        opciones.add(new OpcionEmpleado(null, ETIQUETA_VACIA, false, true));
        opciones.addAll(construirOpciones(asignables, null));
        return opciones;
    }

    /** R2: etiqueta = nombre visible; si se repite, "Nombre (username)". */
    private List<OpcionEmpleado> construirOpciones(List<User> asignables, Long seleccionadoId) {
        Map<String, Long> repeticiones = new HashMap<>();
        for (User u : asignables) {
            repeticiones.merge(clave(u.getNombreVisible()), 1L, Long::sum);
        }
        List<OpcionEmpleado> opciones = new ArrayList<>();
        for (User u : asignables) {
            String nombre = nulo(u.getNombreVisible());
            String etiqueta = repeticiones.get(clave(u.getNombreVisible())) > 1
                    ? nombre + " (" + u.getUsername() + ")"
                    : nombre;
            opciones.add(new OpcionEmpleado(u.getId(), etiqueta, false, u.getId() != null && u.getId().equals(seleccionadoId)));
        }
        return opciones;
    }

    private static Long parsearId(String valor) {
        try {
            return Long.valueOf(valor.trim());
        } catch (NumberFormatException e) {
            log.warn("Id de joyero no numerico recibido en el formulario de pedido: {}", valor);
            throw new EmpleadoNoValidoException(MSG_NO_VALIDO);
        }
    }

    private static User buscarPorId(List<User> usuarios, Long id) {
        if (id == null) return null;
        return usuarios.stream().filter(u -> id.equals(u.getId())).findFirst().orElse(null);
    }

    private static User buscarPorUsername(List<User> usuarios, String username) {
        if (username == null) return null;
        return usuarios.stream().filter(u -> username.equals(u.getUsername())).findFirst().orElse(null);
    }

    private static boolean deLaEmpresa(User u, Long empresaId) {
        return u.getEmpresa() != null && empresaId.equals(u.getEmpresa().getId());
    }

    private static boolean esSuperAdmin(User u) {
        return u.getRoles() != null && u.getRoles().stream()
                .anyMatch(r -> r != null && ROLE_SUPER_ADMIN.equals(r.getNombre()));
    }

    private static boolean estaVacio(String valor) {
        return valor == null || valor.trim().isEmpty();
    }

    private static String nulo(String s) {
        return s == null ? "" : s;
    }

    private static String clave(String nombre) {
        return nulo(nombre).trim().toLowerCase(Locale.ROOT);
    }
}
