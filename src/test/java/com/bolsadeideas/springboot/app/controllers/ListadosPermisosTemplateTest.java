package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.SecurityConfig;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorMessageService;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorVerificationService;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Cita;
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Factura;
import com.bolsadeideas.springboot.app.models.entity.Pedido;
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
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Controller;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.bolsadeideas.springboot.app.controllers.MenuPermisosTest.ADMIN;
import static com.bolsadeideas.springboot.app.controllers.MenuPermisosTest.TALLER;
import static com.bolsadeideas.springboot.app.controllers.MenuPermisosTest.TIENDA;
import static com.bolsadeideas.springboot.app.controllers.MenuPermisosTest.USUARIO_ANTIGUO;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P-134 fase 2b (F2b.8.7): botones de los listados y de las pantallas de detalle según las autoridades de
 * sección (SecurityConfig real, layout y dialecto de seguridad). Criterios 11-13, 16 y 19 en lo que se pinta en
 * el servidor; para las filas pintadas con JS se comprueba que cada botón va envuelto en {@code tienePermiso}.
 */
@WebMvcTest(controllers = ListadosPermisosTemplateTest.Stub.class)
@Import({SecurityConfig.class, TwoFactorVerificationService.class, ListadosPermisosTemplateTest.Stub.class})
@TestPropertySource(properties = "app.access-mode=company")
class ListadosPermisosTemplateTest {

    static Cliente cliente() {
        Cliente c = new Cliente();
        c.setId(5L);
        c.setNombre("Ana");
        c.setApellido("Pérez");
        return c;
    }

    @Controller
    static class Stub {
        @GetMapping("/prueba/clientes")
        String clientes(Model model) {
            model.addAttribute("clientes", List.of(cliente()));
            return "listar";
        }

        @GetMapping("/prueba/pedidos")
        String pedidos(Model model) {
            model.addAttribute("tiposPorPieza", Map.of());
            model.addAttribute("clientes", List.of());
            return "pedido/pedidolistar";
        }

        @GetMapping("/prueba/citas")
        String citas(Model model) {
            Pedido p = new Pedido();
            p.setNpedido(8L);
            p.setRef("R-8");
            Cita cita = new Cita();
            cita.setId(3L);
            cita.setFechaCita(LocalDateTime.of(2026, 12, 16, 10, 0));
            cita.setCliente(cliente());
            cita.setPedido(p);
            model.addAttribute("titulo", "Citas");
            model.addAttribute("citas", List.of(cita));
            return "citas/listar";
        }

        @GetMapping("/prueba/factura")
        String factura(Model model) {
            Factura f = new Factura();
            f.setId(11L);
            f.setCliente(cliente());
            f.setEnviadoagestor("NO");
            model.addAttribute("titulo", "Factura");
            model.addAttribute("factura", f);
            model.addAttribute("clienteEmpresa", false);
            return "factura/ver";
        }
    }

    @Autowired MockMvc mvc;
    @MockBean EmpresaRepository empresaRepository;
    @MockBean UserRepository userRepository;
    @MockBean UserService userService;
    @MockBean TwoFactorMessageService twoFactorMessageService;
    @MockBean IUploadFileService uploadFileService;

    static final String[] SOLO_VER = {"ROLE_CONSULTA", "SECCION_CLIENTES_VER", "SECCION_TRABAJOS_VER",
            "SECCION_FACTURAS_VER", "SECCION_CITAS_VER", "SECCION_PRESUPUESTOS_VER"};

    @BeforeEach
    void preparar() {
        User activo = new User();
        activo.setUsername("ana");
        activo.setActive(true);
        Empresa empresa = new Empresa();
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

    /** Contenido de la página sin el menú lateral ni la cabecera (que tienen sus propios enlaces). */
    private String contenido(String url, String... autoridades) throws Exception {
        String html = render(url, autoridades);
        int i = html.indexOf("class=\"content-wrapper");
        return i >= 0 ? html.substring(i) : html;
    }

    private static boolean enlace(String html, String href) {
        return html.contains("href=\"" + href + "\"");
    }

    private static String plantilla(String ruta) throws Exception {
        return new String(new ClassPathResource("templates/" + ruta).getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------ pedidolistar (criterio 11)

    @Test
    void pedidosDelTallerSinAccesosDeAltaNiClientes() throws Exception {
        String html = contenido("/prueba/pedidos", TALLER);
        assertFalse(enlace(html, "/listar"), "Sin Clientes");
        assertFalse(enlace(html, "/materiales/form"), "Sin Crear Material");
        assertFalse(enlace(html, "/pedidos/form"), "Sin Nuevo Pedido");
        assertFalse(enlace(html, "/form"), "Sin Nuevo Cliente");
        assertTrue(enlace(html, "/pedidos/listarFotosPedidos"), "Galería sí");
    }

    @Test
    void pedidosDelAdministradorComoHoyYUsuarioAntiguoSinCrearMaterial() throws Exception {
        String admin = contenido("/prueba/pedidos", ADMIN);
        for (String h : new String[]{"/listar", "/pedidos/form", "/form"}) {
            assertTrue(enlace(admin, h), "Administrador: falta " + h);
        }
        // P-138: "Crear Material" no es un acceso de la pantalla de pedidos (tampoco para el Administrador)
        assertFalse(enlace(admin, "/materiales/form"), "P-138: sin Crear Material");
        String antiguo = contenido("/prueba/pedidos", USUARIO_ANTIGUO);
        assertFalse(enlace(antiguo, "/materiales/form"), "QA 1: sin Crear Material");
        assertTrue(enlace(antiguo, "/pedidos/form"));
        assertTrue(enlace(antiguo, "/form"));
    }

    @Test
    void filasDePedidosEnvueltasEnTienePermiso() throws Exception {
        String js = plantilla("pedido/pedidolistar.html");
        assertTrue(js.contains("const puedeModificar = puede('TRABAJOS_MODIFICAR');"));
        assertTrue(js.contains("const puedeCrear = puede('TRABAJOS_CREAR');"));
        assertTrue(js.contains("const puedeFacturar = puede('FACTURAS_CREAR');"));
        assertTrue(js.contains("const puedeOrden = puede('INVENTARIO_CREAR');"));
        assertTrue(js.contains("const puedeCita = puede('CITAS_CREAR');"));
        assertTrue(js.contains("window.tienePermiso(p)"));
        // Cada acción va dentro de su condición
        assertTrue(Pattern.compile("if \\(puedeCrear\\) \\{\\s*menuHtml \\+= `<a class=\"dropdown-item\" href=\"/pedidos/copiar/").matcher(js).find(), "Copiar");
        assertTrue(Pattern.compile("if \\(puedeOrden\\) \\{\\s*menuHtml \\+= `<a class=\"dropdown-item\" href=\"/produccion/nueva").matcher(js).find(), "Crear Orden");
        assertTrue(Pattern.compile("if \\(puedeCita\\) \\{\\s*menuHtml \\+= `<a class=\"dropdown-item\" href=\"/citas/form/pedido/").matcher(js).find(), "Programar Cita");
        assertTrue(Pattern.compile("if \\(puedeModificar\\) \\{\\s*menuHtml \\+= `\\s*<div class=\"dropdown-divider\"></div>\\s*<a class=\"dropdown-item text-success\" href=\"/pedidos/reactivar/").matcher(js).find(), "Reactivar");
        assertTrue(Pattern.compile("if \\(puedeCrear\\) \\{\\s*menuHtml \\+= `\\s*<div class=\"dropdown-divider\"></div>\\s*<a class=\"dropdown-item text-danger\" href=\"/pedidos/eliminar/").matcher(js).find(), "Dar de baja (P1)");
        // Fuera de las condiciones solo quedan Ver y Checklist
        assertEquals(2, js.split("href=\"/pedidos/formEditar/", -1).length - 1);
        assertEquals(2, js.split("href=\"/facturas/form/", -1).length - 1);
    }

    // ------------------------------------------------------------ listar.html (criterio 11)

    @Test
    void clientesSoloVerSinAltasNiEdicion() throws Exception {
        String html = contenido("/prueba/clientes", SOLO_VER);
        assertFalse(enlace(html, "/form"), "Sin Nuevo Cliente");
        assertFalse(enlace(html, "/form/5"), "Sin Editar Cliente");
        assertFalse(enlace(html, "/pedidos/form/5"), "Sin Nuevo Pedido en la fila");
        assertFalse(enlace(html, "/pedidos/form"), "Sin Nuevo Pedido");
        assertFalse(enlace(html, "/materiales/form"), "Sin Crear Material");
        assertTrue(enlace(html, "/pedidos/listarPedidos"), "Pedidos sí (Ver)");

        String admin = contenido("/prueba/clientes", ADMIN);
        for (String h : new String[]{"/form", "/form/5", "/pedidos/form/5", "/pedidos/form", "/materiales/form"}) {
            assertTrue(enlace(admin, h), "Administrador: falta " + h);
        }
        assertFalse(enlace(contenido("/prueba/clientes", USUARIO_ANTIGUO), "/materiales/form"), "QA 1");
        assertTrue(plantilla("listar.html").contains("window.tienePermiso('TRABAJOS_VER')"));
    }

    // ------------------------------------------------------------ citas (criterio 13)

    @Test
    void citasSoloVerSinNuevaEditarNiEliminar() throws Exception {
        String html = contenido("/prueba/citas", SOLO_VER);
        assertFalse(enlace(html, "/citas/form"), "Sin Nueva cita");
        assertFalse(enlace(html, "/citas/form/editar/3"), "Sin Editar");
        assertFalse(enlace(html, "/citas/eliminar/3"), "Sin Eliminar");
        assertTrue(enlace(html, "/ver/5"));
        assertTrue(enlace(html, "/pedidos/ver/8"));

        String tienda = contenido("/prueba/citas", TIENDA);
        assertTrue(enlace(tienda, "/citas/form"));
        assertTrue(enlace(tienda, "/citas/form/editar/3"));
        assertTrue(enlace(tienda, "/citas/eliminar/3"));
        assertFalse(enlace(tienda, "/proveedor/listarProveedor"), "Sin Inventario");
    }

    @Test
    void citasSinClientesNiTrabajosPintanTexto() throws Exception {
        String html = contenido("/prueba/citas", "ROLE_AGENDA", "SECCION_CITAS_VER");
        assertFalse(enlace(html, "/ver/5"));
        assertFalse(enlace(html, "/pedidos/ver/8"));
        assertTrue(html.contains("Ana Pérez"), "El nombre del cliente como texto");
        assertTrue(html.contains(">R-8<"), "La referencia del pedido como texto");
    }

    // ------------------------------------------------------------ factura/ver (criterios 12 y QA 1)

    @Test
    void facturaSinGestorParaUsuarioAntiguoYSinEnvioConSoloVer() throws Exception {
        String antiguo = contenido("/prueba/factura", USUARIO_ANTIGUO);
        assertFalse(enlace(antiguo, "/gestor"), "QA 1: sin Gestor ni Revisar gestor");
        assertTrue(antiguo.contains("Pide al administrador que configure el gestor."));
        assertTrue(antiguo.contains("Contabilizar y enviar al gestor"), "Sigue pudiendo contabilizar");

        String soloVer = contenido("/prueba/factura", "ROLE_CONTABLE", "SECCION_FACTURAS_VER");
        assertFalse(soloVer.contains("Contabilizar y enviar al gestor"));
        assertFalse(enlace(soloVer, "/pedidos/listarPedidos"));
        assertFalse(enlace(soloVer, "/ver/5"));

        String admin = contenido("/prueba/factura", ADMIN);
        assertTrue(enlace(admin, "/gestor"));
        assertTrue(enlace(admin, "/ver/5"));
        assertTrue(admin.contains("Contabilizar y enviar al gestor"));
        assertTrue(plantilla("factura/detalle.html").contains("window.tienePermiso('CONFIGURACION_VER')"));
    }

    // ------------------------------------------------------------ JS de la ficha del cliente (criterio 15)

    @Test
    void fichaDelClienteEnvuelveLosBotonesDeOtrasSecciones() throws Exception {
        String js = plantilla("ver.html");
        for (String p : new String[]{"TRABAJOS_VER", "TRABAJOS_MODIFICAR", "FACTURAS_VER", "FACTURAS_CREAR",
                "PRESUPUESTOS_VER", "CITAS_MODIFICAR"}) {
            assertTrue(js.contains("puedeEnFicha('" + p + "')"), "Falta " + p);
        }
        assertTrue(js.contains("typeof window.tienePermiso !== 'function' || window.tienePermiso(p)"));
    }

    @Test
    void layoutPublicaLosPermisosDeSeccion() throws Exception {
        String html = render("/prueba/pedidos", TALLER);
        Matcher m = Pattern.compile("window\\.PERMISOS_SECCION = (\\[[^\\]]*\\]);").matcher(html);
        assertTrue(m.find(), "Sin PERMISOS_SECCION");
        assertTrue(m.group(1).contains("\"SECCION_TRABAJOS_VER\""));
        assertTrue(m.group(1).contains("\"SECCION_TRABAJOS_MODIFICAR\""));
        assertFalse(m.group(1).contains("SECCION_TRABAJOS_CREAR"));
        assertTrue(html.contains("window.tienePermiso = function (p)"));

        Matcher admin = Pattern.compile("window\\.PERMISOS_SECCION = (\\[[^\\]]*\\]);").matcher(render("/prueba/pedidos", ADMIN));
        assertTrue(admin.find());
        assertTrue(admin.group(1).contains("\"SECCION_TRABAJOS_CREAR\""), "Administrador: todas");
    }
}
