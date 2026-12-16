package com.bolsadeideas.springboot.app.models.entity;

import org.springframework.security.core.GrantedAuthority;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * P-134 fase 2: secciones de la aplicación sobre las que se conceden permisos por rol
 * (tabla {@code permisos_rol}). Se persiste por nombre: no renombrar constantes sin script.
 * El orden de declaración es el del menú y el de la pantalla de permisos.
 */
public enum SeccionApp {

    PANEL("Panel", "fa-tachometer-alt", "/admin/dashboard-gestion", Casillas.SOLO_VER),
    CLIENTES("Clientes", "fa-users", "/listar", Casillas.VER_Y_EDITAR),
    TRABAJOS("Trabajos", "fa-gem", "/pedidos/listarPedidos", Casillas.VER_CREAR_MODIFICAR),
    PRESUPUESTOS("Presupuestos", "fa-file-signature", "/presupuestos/listar", Casillas.VER_Y_EDITAR),
    FACTURAS("Facturas y albaranes", "fa-file-invoice", "/facturas/listarFacturasSinContabilizar", Casillas.VER_Y_EDITAR),
    CITAS("Citas", "fa-calendar-alt", "/citas/listar", Casillas.VER_Y_EDITAR),
    INVENTARIO("Inventario y producción", "fa-boxes", "/inventario", Casillas.VER_Y_EDITAR),
    CONFIGURACION("Configuración", "fa-cogs", "/configuracion", Casillas.VER_Y_EDITAR),
    USUARIOS("Usuarios", "fa-user-friends", "/users", Casillas.VER_Y_EDITAR);

    /** Casillas que muestra la pantalla de permisos para la sección. */
    public enum Casillas {
        /** Solo "Ver" (crear y modificar se guardan siempre a false). */
        SOLO_VER,
        /** "Ver" y "Crear / modificar" (crear y modificar se guardan iguales). */
        VER_Y_EDITAR,
        /** "Ver", "Crear" y "Modificar" por separado (Trabajos). */
        VER_CREAR_MODIFICAR
    }

    public static final String PREFIJO_AUTORIDAD = "SECCION_";

    /** URL a la que se envía tras el login a quien no tiene "Ver" en ninguna sección. */
    public static final String URL_SIN_SECCIONES = "/user/profile";

    /** Orden en que se elige la página de entrada tras el login (F2.5). */
    private static final List<SeccionApp> ORDEN_ENTRADA = Collections.unmodifiableList(Arrays.asList(
            CLIENTES, TRABAJOS, PRESUPUESTOS, FACTURAS, CITAS, INVENTARIO, PANEL, CONFIGURACION, USUARIOS));

    /** Todas las autoridades de sección (Ver, Crear y Modificar; Panel solo Ver), en el orden del enum. */
    private static final List<String> TODAS_LAS_AUTORIDADES = Collections.unmodifiableList(calcularTodas());

    private final String nombreVisible;
    private final String icono;
    private final String urlEntrada;
    private final Casillas casillas;

    SeccionApp(String nombreVisible, String icono, String urlEntrada, Casillas casillas) {
        this.nombreVisible = nombreVisible;
        this.icono = icono;
        this.urlEntrada = urlEntrada;
        this.casillas = casillas;
    }

    public String getNombreVisible() {
        return nombreVisible;
    }

    public String getIcono() {
        return icono;
    }

    public String getUrlEntrada() {
        return urlEntrada;
    }

    public Casillas getCasillas() {
        return casillas;
    }

    public String authorityVer() {
        return PREFIJO_AUTORIDAD + name() + "_VER";
    }

    public String authorityCrear() {
        return PREFIJO_AUTORIDAD + name() + "_CREAR";
    }

    public String authorityModificar() {
        return PREFIJO_AUTORIDAD + name() + "_MODIFICAR";
    }

    /**
     * Autoridades {@code SECCION_*} que corresponden a tener todas las casillas marcadas (las del
     * Administrador, F2.5): Ver, Crear y Modificar de cada sección salvo las de {@link Casillas#SOLO_VER},
     * que solo dan Ver. Lista inmutable en el orden del enum. Estático para usarlo sin beans
     * ({@code PermisoRolService.autoridadesDe} y {@code VistaPermisosAdvice}).
     */
    public static List<String> todasLasAutoridades() {
        return TODAS_LAS_AUTORIDADES;
    }

    private static List<String> calcularTodas() {
        List<String> todas = new ArrayList<>();
        for (SeccionApp s : values()) {
            todas.add(s.authorityVer());
            if (s.getCasillas() != Casillas.SOLO_VER) {
                todas.add(s.authorityCrear());
                todas.add(s.authorityModificar());
            }
        }
        return todas;
    }

    /**
     * Sección por su código guardado en BD. Vacío si es nulo o ya no existe en el enum
     * (el llamador lo ignora con WARN: el login no debe fallar).
     */
    public static Optional<SeccionApp> desdeCodigo(String codigo) {
        if (codigo == null) {
            return Optional.empty();
        }
        String limpio = codigo.trim();
        return Arrays.stream(values()).filter(s -> s.name().equals(limpio)).findFirst();
    }

    /**
     * Página de entrada tras el login: la URL de la primera sección con "Ver" en el orden
     * Clientes, Trabajos, Presupuestos, Facturas, Citas, Inventario, Panel, Configuración, Usuarios;
     * si no tiene ninguna, {@link #URL_SIN_SECCIONES}. Estático para no depender de beans.
     */
    public static String urlEntrada(Collection<? extends GrantedAuthority> autoridades) {
        if (autoridades == null || autoridades.isEmpty()) {
            return URL_SIN_SECCIONES;
        }
        Set<String> nombres = autoridades.stream()
                .filter(a -> a != null && a.getAuthority() != null)
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
        return ORDEN_ENTRADA.stream()
                .filter(s -> nombres.contains(s.authorityVer()))
                .map(SeccionApp::getUrlEntrada)
                .findFirst()
                .orElse(URL_SIN_SECCIONES);
    }
}
