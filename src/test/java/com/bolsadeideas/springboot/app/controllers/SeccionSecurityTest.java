package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.SecurityConfig;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorMessageService;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorVerificationService;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import com.bolsadeideas.springboot.app.models.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P-134 fase 2a (F2.9.5): reglas por sección con la SecurityConfig real. Un controlador de prueba
 * responde 200 a cualquier ruta, así que un 200 significa "la seguridad deja pasar" y un 403 "la
 * seguridad lo corta". Criterios 3, 5, 6, 7, 8 y 9.
 */
@WebMvcTest(controllers = SeccionSecurityTest.Stub.class)
@Import({SecurityConfig.class, TwoFactorVerificationService.class, SeccionSecurityTest.Stub.class})
@TestPropertySource(properties = "app.access-mode=company")
class SeccionSecurityTest {

    @RestController
    static class Stub {
        @RequestMapping("/**")
        String ok() {
            return "ok";
        }
    }

    @Autowired MockMvc mvc;
    @MockBean EmpresaRepository empresaRepository;
    @MockBean UserRepository userRepository;
    @MockBean UserService userService;
    @MockBean TwoFactorMessageService twoFactorMessageService;
    @MockBean IUploadFileService uploadFileService;

    // ------------------------------------------------------------ usuarios (lo que da el login real)

    private static String[] secciones(String rol, SeccionApp... completas) {
        List<String> a = new ArrayList<>();
        a.add(rol);
        for (SeccionApp s : completas) {
            a.add(s.authorityVer());
            a.add(s.authorityCrear());
            a.add(s.authorityModificar());
        }
        return a.toArray(new String[0]);
    }

    private static final String[] ADMIN = {"ROLE_ADMIN"};
    private static final String[] USUARIO_ANTIGUO = concat(secciones("ROLE_USER", SeccionApp.CLIENTES,
            SeccionApp.TRABAJOS, SeccionApp.PRESUPUESTOS, SeccionApp.FACTURAS), "SECCION_PANEL_VER");
    private static final String[] TIENDA = secciones("ROLE_TIENDA", SeccionApp.CLIENTES, SeccionApp.TRABAJOS,
            SeccionApp.PRESUPUESTOS, SeccionApp.FACTURAS, SeccionApp.CITAS);
    private static final String[] TALLER = {"ROLE_TALLER", "SECCION_TRABAJOS_VER", "SECCION_TRABAJOS_MODIFICAR"};
    private static final String[] SOLO_VER_FACTURAS = {"ROLE_CONTABLE", "SECCION_FACTURAS_VER"};
    private static final String[] TODAS_SIN_ADMIN = secciones("ROLE_GERENTE", SeccionApp.values());
    private static final String[] SIN_SECCIONES = {"ROLE_NADA"};

    private static String[] concat(String[] a, String... b) {
        List<String> l = new ArrayList<>(Arrays.asList(a));
        l.addAll(Arrays.asList(b));
        return l.toArray(new String[0]);
    }

    private static RequestPostProcessor como(String... autoridades) {
        return user("u").authorities(Arrays.stream(autoridades).map(SimpleGrantedAuthority::new)
                .collect(Collectors.toList()));
    }

    private void espera(int estado, String[] quien, String metodo, String... rutas) throws Exception {
        for (String ruta : rutas) {
            MockHttpServletRequestBuilder peticion = request(HttpMethod.valueOf(metodo), ruta).with(como(quien));
            if (!"GET".equals(metodo)) {
                peticion = peticion.with(csrf());
            }
            mvc.perform(peticion).andExpect(r -> {
                if (r.getResponse().getStatus() != estado) {
                    throw new AssertionError(metodo + " " + ruta + " con " + Arrays.toString(quien) + ": esperado "
                            + estado + " y fue " + r.getResponse().getStatus());
                }
            });
        }
    }

    private void ok(String[] quien, String metodo, String... rutas) throws Exception {
        espera(200, quien, metodo, rutas);
    }

    private void prohibido(String[] quien, String metodo, String... rutas) throws Exception {
        espera(403, quien, metodo, rutas);
    }

    private static final String[] RUTAS_NEGOCIO = {"/listar", "/pedidos/listarPedidos", "/presupuestos/listar",
            "/facturas/listarFacturasSinContabilizar", "/albaranes/listarAlbaranes", "/admin/dashboard-gestion",
            "/citas/listar", "/inventario", "/produccion", "/configuracion", "/users", "/metodo/listarMetodo",
            "/gestor", "/materiales/listarMaterial", "/proveedor/listarProveedor", "/api/cliente/listar"};

    // ------------------------------------------------------------ criterio 3: Administrador

    @Test
    void administradorEntraEnTodoAunqueSuSesionNoTengaSecciones() throws Exception {
        ok(ADMIN, "GET", RUTAS_NEGOCIO);
        ok(ADMIN, "GET", "/form", "/form/1", "/pedidos/form", "/pedidos/formEditar/1", "/pedidos/eliminar/1",
                "/facturas/form/1", "/citas/form/editar/1", "/users/new", "/empresa/perfil", "/auditoria",
                "/api/configuracion/mensajes/SMS");
        ok(ADMIN, "POST", "/pedidos/form", "/form", "/facturas/contabilizar/1", "/users/deactivate/1",
                "/api/users/crear-pendiente");
        ok(ADMIN, "PATCH", "/api/workshop/checklist-items/1");
    }

    // ------------------------------------------------------------ criterio 5: Usuario (antiguo)

    @Test
    void usuarioAntiguoConservaSuAcceso() throws Exception {
        ok(USUARIO_ANTIGUO, "GET", "/listar", "/pedidos/listarPedidos", "/presupuestos/listar",
                "/facturas/listarFacturasSinContabilizar", "/albaranes/listarAlbaranes", "/admin/dashboard-gestion",
                "/balance/listarBalance", "/ver/1", "/api/pedido/estadisticas/anios", "/api/citas/listarPorCliente");
        // crear y editar en sus secciones
        ok(USUARIO_ANTIGUO, "GET", "/form", "/form/1", "/pedidos/form", "/pedidos/formEditar/1",
                "/presupuestos/form", "/presupuestos/editar/1", "/facturas/form/1", "/albaranes/form/1");
        ok(USUARIO_ANTIGUO, "POST", "/form", "/pedidos/form", "/presupuestos/form", "/facturas/form",
                "/facturas/contabilizar/1");
        prohibido(USUARIO_ANTIGUO, "GET", "/citas/listar", "/inventario", "/users", "/empresa/perfil",
                "/configuracion", "/gestor", "/metodo/listarMetodo", "/materiales/listarMaterial",
                "/proveedor/listarProveedor", "/produccion");
    }

    // ------------------------------------------------------------ criterio 6: Tienda

    @Test
    void tiendaEntraYEscribeEnSusCincoSecciones() throws Exception {
        ok(TIENDA, "GET", "/listar", "/pedidos/listarPedidos", "/presupuestos/listar",
                "/facturas/listarFacturasSinContabilizar", "/citas/listar", "/form", "/pedidos/form",
                "/citas/form/editar/1", "/citas/form");
        ok(TIENDA, "POST", "/form", "/pedidos/form", "/presupuestos/form", "/facturas/form", "/citas/form");
        prohibido(TIENDA, "GET", "/admin/dashboard-gestion", "/inventario", "/configuracion", "/users", "/auditoria");
    }

    // ------------------------------------------------------------ criterio 7: Taller

    @Test
    void tallerVeYModificaTrabajosPeroNoDaDeAlta() throws Exception {
        ok(TALLER, "GET", "/pedidos/listarPedidos", "/pedidos/ver/1", "/workshop/checklist/1",
                "/pedidos/formEditar/1", "/api/cliente/listar");
        ok(TALLER, "PATCH", "/api/workshop/checklist-items/1");
        ok(TALLER, "POST", "/api/comentarios");
        // POST /pedidos/form pasa la URL; el controlador decide alta (403) o edición (PedidoGuardarPermisoTest).
        ok(TALLER, "POST", "/pedidos/form");
        prohibido(TALLER, "GET", "/pedidos/form", "/pedidos/form/1", "/pedidos/copiar/1", "/pedidos/eliminar/1",
                "/listar", "/listar/", "/", "/facturas/listarFacturasSinContabilizar", "/citas/listar",
                "/presupuestos/listar", "/admin/dashboard-gestion", "/api/pedido/estadisticas/anios");
        prohibido(TALLER, "POST", "/pedidos/api/cliente-rapido", "/facturas/form", "/citas/form", "/presupuestos/form");
    }

    // ------------------------------------------------------------ criterio 8: solo Ver

    @Test
    void soloVerFacturasNoEscribe() throws Exception {
        ok(SOLO_VER_FACTURAS, "GET", "/facturas/listarFacturasSinContabilizar", "/facturas/ver/1",
                "/api/factura/listarPorCliente");
        ok(SOLO_VER_FACTURAS, "POST", "/facturas/buscar");
        prohibido(SOLO_VER_FACTURAS, "GET", "/facturas/form/1", "/facturas/eliminar/1", "/listar");
        prohibido(SOLO_VER_FACTURAS, "POST", "/facturas/form", "/facturas/contabilizar/1");
    }

    // ------------------------------------------------------------ criterio 9

    @Test
    void rutasSoloAdministradorAunqueTengaTodasLasSecciones() throws Exception {
        ok(TODAS_SIN_ADMIN, "GET", RUTAS_NEGOCIO);
        prohibido(TODAS_SIN_ADMIN, "GET", "/empresa/perfil", "/api/configuracion/mensajes/SMS", "/auditoria",
                "/correo/envios", "/api/correo/envios", "/tienda-online/joyas", "/api/workshop/debug/orders/1/checklists-info");
        prohibido(TODAS_SIN_ADMIN, "POST", "/api/checklist-admin/cleanup-duplicates");
    }

    @Test
    void rutasSiemprePermitidasSinSecciones() throws Exception {
        ok(SIN_SECCIONES, "GET", "/user/profile", "/soporte", "/notifications/count", "/api/session-ping",
                "/api/google/oauth/status", "/clear-cookies");
        ok(SIN_SECCIONES, "POST", "/user/changePassword", "/soporte");
        prohibido(SIN_SECCIONES, "GET", RUTAS_NEGOCIO);
    }

    @Test
    void elSuperadministradorNoEntraEnRutasDeNegocio() throws Exception {
        String[] superAdmin = {"ROLE_SUPER_ADMIN"};
        prohibido(superAdmin, "GET", "/listar", "/pedidos/listarPedidos", "/user/profile");
    }

    @Test
    void anonimoVaAlLogin() throws Exception {
        mvc.perform(request(HttpMethod.GET, "/pedidos/listarPedidos"))
                .andExpect(status().is3xxRedirection());
    }
}
