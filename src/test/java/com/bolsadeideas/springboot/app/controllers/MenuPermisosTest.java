package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.SecurityConfig;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorMessageService;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorVerificationService;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.service.CustomUserDetails;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import com.bolsadeideas.springboot.app.models.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Controller;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P-134 fase 2b (F2b.8.6): menú lateral y cabecera según las autoridades de sección, con la SecurityConfig
 * real, el dialecto de seguridad y {@code VistaPermisosAdvice} (urlInicio). Criterios 1-4 y 19.
 */
@WebMvcTest(controllers = MenuPermisosTest.Stub.class)
@Import({SecurityConfig.class, TwoFactorVerificationService.class, MenuPermisosTest.Stub.class})
@TestPropertySource(properties = "app.access-mode=company")
class MenuPermisosTest {

    @Controller
    static class Stub {
        @GetMapping("/prueba/menu")
        String menu() {
            return "admin/shared/left_side";
        }

        @GetMapping("/prueba/cabecera")
        String cabecera() {
            return "admin/shared/header";
        }
    }

    @Autowired MockMvc mvc;
    @MockBean EmpresaRepository empresaRepository;
    @MockBean UserRepository userRepository;
    @MockBean UserService userService;
    @MockBean TwoFactorMessageService twoFactorMessageService;
    @MockBean IUploadFileService uploadFileService;

    // ------------------------------------------------------------ autoridades de login de cada rol

    static String[] secciones(String rol, SeccionApp... completas) {
        List<String> a = new ArrayList<>();
        a.add(rol);
        for (SeccionApp s : completas) {
            a.add(s.authorityVer());
            if (s.getCasillas() != SeccionApp.Casillas.SOLO_VER) {
                a.add(s.authorityCrear());
                a.add(s.authorityModificar());
            }
        }
        return a.toArray(new String[0]);
    }

    static String[] mas(String[] a, String... b) {
        List<String> l = new ArrayList<>(Arrays.asList(a));
        l.addAll(Arrays.asList(b));
        return l.toArray(new String[0]);
    }

    static final String[] ADMIN = {"ROLE_ADMIN"};
    static final String[] USUARIO_ANTIGUO = secciones("ROLE_USER", SeccionApp.PANEL, SeccionApp.CLIENTES,
            SeccionApp.TRABAJOS, SeccionApp.PRESUPUESTOS, SeccionApp.FACTURAS);
    static final String[] TIENDA = secciones("ROLE_TIENDA", SeccionApp.CLIENTES, SeccionApp.TRABAJOS,
            SeccionApp.PRESUPUESTOS, SeccionApp.FACTURAS, SeccionApp.CITAS);
    static final String[] TALLER = {"ROLE_TALLER", "SECCION_TRABAJOS_VER", "SECCION_TRABAJOS_MODIFICAR"};
    static final String[] CONTABLE = {"ROLE_CONTABLE", "SECCION_FACTURAS_VER", "SECCION_PANEL_VER"};
    static final String[] SOLO_VER_CLIENTES = {"ROLE_CONSULTA", "SECCION_CLIENTES_VER"};
    static final String[] SIN_SECCIONES = {"ROLE_NADA"};

    @BeforeEach
    void preparar() {
        User activo = new User();
        activo.setUsername("ana");
        activo.setActive(true);
        com.bolsadeideas.springboot.app.models.entity.Empresa empresa = new com.bolsadeideas.springboot.app.models.entity.Empresa();
        empresa.setId(7L);
        activo.setEmpresa(empresa);
        when(userRepository.findByUsername(anyString())).thenReturn(activo);
        when(empresaRepository.permiteAcceso(anyLong(), any())).thenReturn(true);
    }

    private String render(String url, String... autoridades) throws Exception {
        List<GrantedAuthority> lista = new ArrayList<>();
        for (String a : autoridades) {
            lista.add(new SimpleGrantedAuthority(a));
        }
        return mvc.perform(get(url).with(user(new CustomUserDetails("ana", "x", lista, 7L, "Joyería Ana"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    /** Solo el bloque de navegación (sin el logo, que enlaza a la URL de entrada). */
    private String menu(String... autoridades) throws Exception {
        String html = render("/prueba/menu", autoridades);
        Matcher m = Pattern.compile("<nav class=\"mt-2\">(.*?)</nav>", Pattern.DOTALL).matcher(html);
        assertTrue(m.find(), "Sin menú");
        return m.group(1);
    }

    private String logo(String... autoridades) throws Exception {
        Matcher m = Pattern.compile("<a href=\"([^\"]*)\" class=\"brand-link\"").matcher(render("/prueba/menu", autoridades));
        assertTrue(m.find(), "Sin logo");
        return m.group(1);
    }

    private static boolean enlace(String html, String href) {
        return html.contains("href=\"" + href + "\"");
    }

    private static void tiene(String html, String... hrefs) {
        for (String h : hrefs) {
            assertTrue(enlace(html, h), "Falta " + h);
        }
    }

    private static void noTiene(String html, String... hrefs) {
        for (String h : hrefs) {
            assertFalse(enlace(html, h), "Sobra " + h);
        }
    }

    private static final String[] TODO_EMPRESA = {"/admin/dashboard-gestion", "/form", "/listar", "/pedidos/form",
            "/pedidos/listarPedidos", "/pedidos/listarFotosPedidos", "/facturas/listarFacturasSinContabilizar",
            "/presupuestos/listar", "/citas/listar", "/inventario", "/inventario/compras/nueva", "/inventario/compras",
            "/produccion", "/produccion/nueva", "/materiales/listarMaterial", "/proveedor/listarProveedor",
            "/users/new", "/users", "/auditoria", "/configuracion", "/gestor", "/user/profile", "/empresa/perfil",
            "/soporte"};

    @Test
    void administradorSinSeccionesVeTodoComoHoy() throws Exception {
        String m = menu(ADMIN);
        tiene(m, TODO_EMPRESA);
        noTiene(m, "/superadmin/roles");
        assertEquals("/listar", logo(ADMIN));
    }

    @Test
    void tallerSoloVePedidosListadoYFotos() throws Exception {
        String m = menu(TALLER);
        tiene(m, "/pedidos/listarPedidos", "/pedidos/listarFotosPedidos", "/user/profile", "/soporte");
        noTiene(m, "/admin/dashboard-gestion", "/form", "/listar", "/pedidos/form", "/facturas/listarFacturasSinContabilizar",
                "/presupuestos/listar", "/citas/listar", "/inventario", "/users", "/configuracion", "/gestor",
                "/auditoria", "/empresa/perfil");
        assertFalse(m.contains("nav-icon fas fa-gem"), "Sin Compras / Joyería");
        assertFalse(m.contains("nav-icon fas fa-cog\""), "Sin Administración");
        assertFalse(m.contains("nav-icon fas fa-folder"), "Sin grupo Clientes");
        assertEquals("/pedidos/listarPedidos", logo(TALLER));
    }

    @Test
    void tiendaVeClientesPedidosYCitas() throws Exception {
        String m = menu(TIENDA);
        tiene(m, "/form", "/listar", "/pedidos/form", "/pedidos/listarPedidos", "/pedidos/listarFotosPedidos",
                "/facturas/listarFacturasSinContabilizar", "/presupuestos/listar", "/citas/listar", "/user/profile", "/soporte");
        noTiene(m, "/admin/dashboard-gestion", "/inventario", "/users", "/configuracion", "/gestor", "/auditoria",
                "/empresa/perfil");
        assertFalse(m.contains("nav-icon fas fa-gem"), "Sin Compras / Joyería");
        assertFalse(m.contains("nav-icon fas fa-cog\""), "Sin Administración");
        assertEquals("/listar", logo(TIENDA));
    }

    @Test
    void usuarioAntiguoSinCitasNiAdministracion() throws Exception {
        String m = menu(USUARIO_ANTIGUO);
        tiene(m, "/admin/dashboard-gestion", "/form", "/listar", "/pedidos/form", "/pedidos/listarPedidos",
                "/pedidos/listarFotosPedidos", "/facturas/listarFacturasSinContabilizar", "/presupuestos/listar",
                "/user/profile", "/soporte");
        noTiene(m, "/citas/listar", "/inventario", "/users", "/configuracion", "/gestor", "/auditoria");
        assertEquals("/listar", logo(USUARIO_ANTIGUO));
    }

    @Test
    void contableSoloDashboardYFacturas() throws Exception {
        String m = menu(CONTABLE);
        tiene(m, "/admin/dashboard-gestion", "/facturas/listarFacturasSinContabilizar", "/user/profile", "/soporte");
        noTiene(m, "/form", "/listar", "/pedidos/form", "/pedidos/listarPedidos", "/pedidos/listarFotosPedidos",
                "/presupuestos/listar", "/citas/listar", "/inventario", "/users", "/configuracion");
        assertEquals("/facturas/listarFacturasSinContabilizar", logo(CONTABLE));
    }

    @Test
    void soloVerNoMuestraEnlacesDeAlta() throws Exception {
        String m = menu(SOLO_VER_CLIENTES);
        tiene(m, "/listar");
        noTiene(m, "/form", "/pedidos/form", "/inventario/compras/nueva", "/produccion/nueva", "/users/new");
        assertFalse(m.contains("nav-icon fas fa-copy"), "Sin grupo Pedidos vacío");
    }

    @Test
    void sinSeccionesSoloPerfilYSoporte() throws Exception {
        String m = menu(SIN_SECCIONES);
        tiene(m, "/user/profile", "/soporte");
        noTiene(m, TODO_EMPRESA[0], "/listar", "/pedidos/listarPedidos", "/citas/listar");
        assertFalse(m.contains("nav-treeview"), "Ningún grupo desplegable vacío");
        assertEquals("/user/profile", logo(SIN_SECCIONES));
    }

    @Test
    void cabeceraConUrlDeEntradaYPersonalizarSoloConConfiguracion() throws Exception {
        Pattern marca = Pattern.compile("<a class=\"navbar-brand[^>]*href=\"([^\"]*)\"");

        String taller = render("/prueba/cabecera", TALLER);
        Matcher m = marca.matcher(taller);
        assertTrue(m.find());
        assertEquals("/pedidos/listarPedidos", m.group(1));
        assertFalse(enlace(taller, "/configuracion"));

        String admin = render("/prueba/cabecera", ADMIN);
        m = marca.matcher(admin);
        assertTrue(m.find());
        assertEquals("/listar", m.group(1));
        assertTrue(enlace(admin, "/configuracion"));

        assertTrue(enlace(render("/prueba/cabecera", mas(TALLER, "SECCION_CONFIGURACION_VER")), "/configuracion"));
    }
}
