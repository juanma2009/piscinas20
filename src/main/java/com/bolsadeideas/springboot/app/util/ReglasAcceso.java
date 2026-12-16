package com.bolsadeideas.springboot.app.util;

import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.util.AntPathMatcher;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * P-134 fase 2a: reglas de acceso por URL de la instancia de empresas. Es la fuente de verdad de
 * los permisos por sección (F2.6): {@code SecurityConfig} recorre esta lista en orden con
 * {@code antMatchers(metodo, patrones).access(expresion)} y termina con {@link #ANY_REQUEST}.
 * Los tests evalúan la misma lista con {@link AntPathMatcher} sin levantar contexto.
 *
 * <p>Gana la primera regla que casa. Orden: públicas y superadministrador, solo Administrador,
 * siempre permitidas, endpoints de apoyo y, por último, cada sección (filas específicas, escrituras
 * con "Modificar" y el resto con "Ver"). El Administrador entra siempre ({@code hasRole('ADMIN')}
 * en cada expresión de sección) aunque su sesión no tenga autoridades {@code SECCION_*}.
 *
 * <p>Los patrones de una sola ruta fuera de un prefijo de sección se escriben con {@code /**}
 * (p. ej. {@code /listar/**}) para que {@code /listar/} no caiga en {@link #ANY_REQUEST}: Spring MVC
 * atiende la barra final con el mismo controlador. Por lo mismo, las reglas de alta con ruta exacta llevan
 * también su variante con barra final (fase 2b, QA 3): {@code /presupuestos/form/} exige Crear, no Ver.
 */
public final class ReglasAcceso {

    public static final String PUBLICO = "permitAll";
    public static final String AUTENTICADO = "isAuthenticated()";
    public static final String SOLO_SUPER_ADMIN = "hasRole('SUPER_ADMIN')";
    /** Rutas no configurables (F2.6 lista 2, pregunta P2). */
    public static final String SOLO_ADMIN = "hasRole('ADMIN') and !hasRole('SUPER_ADMIN')";
    /** Cualquier usuario de empresa (F2.6 lista 3). */
    public static final String USUARIO_EMPRESA = "isAuthenticated() and !hasRole('SUPER_ADMIN')";
    /** Expresión de {@code anyRequest()} (sin cambios respecto a la fase 1). */
    public static final String ANY_REQUEST = USUARIO_EMPRESA;

    public static final String URL_SUPER_ADMIN = "/superadmin/dashboard";

    private static final String ROLE_SUPER_ADMIN = "ROLE_SUPER_ADMIN";
    private static final String ROLE_ADMIN = "ROLE_ADMIN";

    private static final List<GrantedAuthority> TODAS_VER = Arrays.stream(SeccionApp.values())
            .map(s -> (GrantedAuthority) new SimpleGrantedAuthority(s.authorityVer())).toList();

    private static final HttpMethod[] ESCRITURAS = {HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE};

    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    private static final List<Regla> REGLAS = Collections.unmodifiableList(construir());

    private ReglasAcceso() {
    }

    /** Una regla: método HTTP ({@code null} = cualquiera), patrones Ant y expresión SpEL de Spring Security. */
    public static final class Regla {
        private final HttpMethod metodo;
        private final String[] patrones;
        private final String expresion;

        Regla(HttpMethod metodo, String[] patrones, String expresion) {
            this.metodo = metodo;
            this.patrones = patrones.clone();
            this.expresion = expresion;
        }

        public HttpMethod getMetodo() {
            return metodo;
        }

        public String[] getPatrones() {
            return patrones.clone();
        }

        public String getExpresion() {
            return expresion;
        }

        /** Misma semántica que {@code AntPathRequestMatcher} (sensible a mayúsculas). */
        public boolean casa(HttpMethod metodoPeticion, String ruta) {
            if (metodo != null && metodo != metodoPeticion) {
                return false;
            }
            for (String patron : patrones) {
                if (MATCHER.match(patron, ruta)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public String toString() {
            return (metodo == null ? "*" : metodo.name()) + " " + Arrays.toString(patrones) + " -> " + expresion;
        }
    }

    /** Lista ordenada (inmutable) de reglas, sin la final de {@code anyRequest()}. */
    public static List<Regla> reglas() {
        return REGLAS;
    }

    /** Primera regla que casa, o {@code null} si la petición caería en {@code anyRequest()}. */
    public static Regla reglaPara(HttpMethod metodo, String ruta) {
        for (Regla regla : REGLAS) {
            if (regla.casa(metodo, ruta)) {
                return regla;
            }
        }
        return null;
    }

    /** Expresión que se aplica a la petición (la de {@code anyRequest()} si ninguna regla casa). */
    public static String expresionPara(HttpMethod metodo, String ruta) {
        Regla regla = reglaPara(metodo, ruta);
        return regla == null ? ANY_REQUEST : regla.getExpresion();
    }

    /**
     * Página tras el login (formulario y verificación en dos pasos): el superadministrador va a su
     * panel; el resto, a la primera sección con "Ver" ({@link SeccionApp#urlEntrada}).
     */
    public static String destinoTrasLogin(Collection<? extends GrantedAuthority> autoridades) {
        if (tiene(autoridades, ROLE_SUPER_ADMIN)) {
            return URL_SUPER_ADMIN;
        }
        if (tiene(autoridades, ROLE_ADMIN)) {
            // El Administrador entra en cualquier sección aunque su sesión no tuviera SECCION_* (doble salvaguarda).
            return SeccionApp.urlEntrada(TODAS_VER);
        }
        return SeccionApp.urlEntrada(autoridades);
    }

    private static boolean tiene(Collection<? extends GrantedAuthority> autoridades, String nombre) {
        return autoridades != null && autoridades.stream().anyMatch(a -> a != null && nombre.equals(a.getAuthority()));
    }

    // ---------------------------------------------------------------- expresiones

    /** Administrador o cualquiera de las autoridades indicadas (nunca el superadministrador). */
    static String adminO(String... autoridades) {
        String lista = Arrays.stream(autoridades).map(a -> "'" + a + "'").collect(Collectors.joining(","));
        String permiso = autoridades.length == 1 ? "hasAuthority(" + lista + ")" : "hasAnyAuthority(" + lista + ")";
        return "!hasRole('SUPER_ADMIN') and (hasRole('ADMIN') or " + permiso + ")";
    }

    public static String ver(SeccionApp s) {
        return adminO(s.authorityVer());
    }

    public static String crear(SeccionApp s) {
        return adminO(s.authorityCrear());
    }

    public static String modificar(SeccionApp s) {
        return adminO(s.authorityModificar());
    }

    public static String crearOModificar(SeccionApp s) {
        return adminO(s.authorityCrear(), s.authorityModificar());
    }

    /** "Ver" en cualquiera de las secciones (endpoints de apoyo). */
    public static String verAlguna(SeccionApp... secciones) {
        return adminO(Arrays.stream(secciones).map(SeccionApp::authorityVer).toArray(String[]::new));
    }

    // ---------------------------------------------------------------- construcción

    private static Regla regla(HttpMethod metodo, String expresion, String... patrones) {
        return new Regla(metodo, patrones, expresion);
    }

    private static Regla todas(String expresion, String... patrones) {
        return regla(null, expresion, patrones);
    }

    private static Regla get(String expresion, String... patrones) {
        return regla(HttpMethod.GET, expresion, patrones);
    }

    private static Regla post(String expresion, String... patrones) {
        return regla(HttpMethod.POST, expresion, patrones);
    }

    /**
     * Reglas de una sección: primero las específicas (en el orden dado), después cualquier
     * escritura sobre sus patrones exige "Modificar" y, por último, cualquier método exige "Ver".
     */
    private static void seccion(List<Regla> r, SeccionApp s, String[] patrones, Regla... especificas) {
        r.addAll(Arrays.asList(especificas));
        for (HttpMethod m : ESCRITURAS) {
            r.add(regla(m, modificar(s), patrones));
        }
        r.add(todas(ver(s), patrones));
    }

    private static String[] p(String... patrones) {
        return patrones;
    }

    private static List<Regla> construir() {
        List<Regla> r = new ArrayList<>();
        SeccionApp clientes = SeccionApp.CLIENTES;
        SeccionApp trabajos = SeccionApp.TRABAJOS;
        SeccionApp presupuestos = SeccionApp.PRESUPUESTOS;
        SeccionApp facturas = SeccionApp.FACTURAS;
        SeccionApp citas = SeccionApp.CITAS;
        SeccionApp inventario = SeccionApp.INVENTARIO;
        SeccionApp configuracion = SeccionApp.CONFIGURACION;
        SeccionApp usuarios = SeccionApp.USUARIOS;

        // 1. Públicas, suscripción y superadministrador (sin cambios).
        r.add(todas(PUBLICO, "/css/**", "/js/**", "/images/**", "/admin/dist/**", "/admin/plugins/**",
                "/style.css", "/sw.js", "/favicon.ico"));
        r.add(todas(PUBLICO, "/login", "/logout", "/signup", "/activar-cuenta**"));
        // P-180: página de error (para que un 404 no acabe en el login) y versión desplegada
        r.add(todas(PUBLICO, "/error", "/version"));
        r.add(todas(AUTENTICADO, "/suscripcion/**"));
        r.add(todas(PUBLICO, "/api/auth/**"));
        r.add(todas(PUBLICO, "/verify_2fa"));
        // Reenviar el código: cualquiera con sesión iniciada pendiente de verificar (también el superadministrador,
        // que AccessModeFilter ya deja llegar a esta ruta en su instancia).
        r.add(todas(AUTENTICADO, "/verify_2fa/reenviar"));
        r.add(todas(SOLO_SUPER_ADMIN, "/superadmin/**"));

        // 2. Solo Administrador (no configurables en esta fase, P2). Van antes de las secciones
        //    porque algunas comparten prefijo (/api/configuracion/mensajes, /api/workshop/debug).
        r.add(todas(SOLO_ADMIN, "/empresa/perfil/**", "/api/configuracion/mensajes/**", "/auditoria/**",
                "/correo/**", "/api/correo/**", "/api/checklist-admin/**", "/api/workshop/debug/**",
                "/tienda-online/**"));

        // 3. Siempre permitidas a usuarios de empresa (Mi perfil, soporte, avisos, sesión, Google...).
        r.add(todas(USUARIO_EMPRESA, "/user/**", "/soporte/**", "/notifications/**", "/api/session-ping",
                "/api/google/**", "/upload/**", "/clear-cookies"));

        // 4. Endpoints de apoyo (solo lectura) que usan pantallas de varias secciones.
        r.add(get(verAlguna(clientes, trabajos, presupuestos, facturas, citas), "/api/cliente/**"));
        r.add(todas(modificar(clientes), "/api/cliente/**"));
        r.add(get(ver(clientes), "/api/pedido/estadisticas/**"));
        r.add(get(verAlguna(clientes, trabajos), "/api/pedido/listarPedidosClientes", "/api/pedido/listarPedidos",
                "/api/pedido/listarPedidos/**"));
        r.add(get(verAlguna(clientes, facturas), "/api/factura/listarPorCliente"));
        r.add(get(verAlguna(clientes, presupuestos), "/api/presupuesto/listarPorCliente"));
        r.add(get(verAlguna(clientes, citas), "/api/citas/listarPorCliente"));

        // 5. Secciones.
        seccion(r, SeccionApp.PANEL, p("/admin/dashboard-gestion/**"));

        seccion(r, clientes,
                p("/", "/listar/**", "/ver/**", "/form/**", "/eliminar/**", "/buscar/**", "/uploads/**", "/fotos/**"),
                post(ver(clientes), "/buscar"),
                get(crear(clientes), "/form", "/form/"),
                get(modificar(clientes), "/form/**", "/eliminar/**"));

        seccion(r, trabajos,
                p("/pedidos/**", "/workshop/**", "/api/pedido/**", "/api/pedidos/**", "/api/comentarios/**",
                        "/api/workshop/**"),
                post(ver(trabajos), "/pedidos/buscar", "/pedidos/buscarFoto", "/pedidos/report", "/api/pedido/buscar"),
                // P1: borrar un trabajo cuenta como "Crear" (el joyero, que solo modifica, no borra).
                get(crear(trabajos), "/pedidos/form", "/pedidos/form/**", "/pedidos/copiar/**", "/pedidos/eliminar/**"),
                post(crear(trabajos), "/pedidos/api/cliente-rapido"),
                get(modificar(trabajos), "/pedidos/formEditar/**", "/pedidos/pedidos/form/**", "/pedidos/reactivar/**",
                        "/pedidos/eliminarFoto/**", "/pedidos/cloudinary-signature/**"),
                // Alta y edición comparten POST /pedidos/form: PedidoController.guardar decide.
                post(crearOModificar(trabajos), "/pedidos/form"));

        seccion(r, presupuestos, p("/presupuestos/**", "/api/presupuesto/**"),
                get(crear(presupuestos), "/presupuestos/form", "/presupuestos/form/"),
                get(modificar(presupuestos), "/presupuestos/editar/**"));

        seccion(r, facturas, p("/facturas/**", "/albaranes/**", "/balance/**", "/api/factura/**", "/api/albaran/**"),
                post(ver(facturas), "/facturas/buscar", "/facturas/buscarCon", "/albaranes/buscar", "/albaranes/report"),
                get(crear(facturas), "/facturas/form/**", "/albaranes/form/**"),
                get(modificar(facturas), "/facturas/eliminar/**", "/albaranes/eliminar/**"));

        seccion(r, citas, p("/citas/**", "/api/citas/**"),
                post(ver(citas), "/citas/buscar"),
                // Editar va antes que /citas/form/** (alta).
                get(modificar(citas), "/citas/form/editar/**", "/citas/eliminar/**"),
                get(crear(citas), "/citas/form", "/citas/form/**"));

        seccion(r, inventario, p("/inventario/**", "/produccion/**", "/materiales/**", "/proveedor/**"),
                post(ver(inventario), "/materiales/buscar", "/proveedor/buscar"),
                get(crear(inventario), "/inventario/compras/nueva", "/inventario/compras/nueva/", "/produccion/nueva",
                        "/produccion/nueva/", "/materiales/form", "/proveedor/form"),
                get(modificar(inventario), "/produccion/*/cerrar", "/materiales/form/**", "/materiales/eliminar/**",
                        "/proveedor/form/**", "/proveedor/eliminar/**"));

        seccion(r, configuracion, p("/configuracion/**", "/api/configuracion/**", "/metodo/**", "/gestor/**"),
                get(crear(configuracion), "/metodo/form"),
                get(modificar(configuracion), "/metodo/form/**", "/metodo/eliminar/**"));

        seccion(r, usuarios, p("/users/**", "/register/**", "/api/users/**"),
                get(crear(usuarios), "/users/new", "/users/new/"),
                post(crear(usuarios), "/register", "/api/users/crear-pendiente"));

        return r;
    }
}
