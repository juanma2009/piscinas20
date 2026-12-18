package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.SecurityConfig;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorMessageService;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorVerificationService;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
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
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.bolsadeideas.springboot.app.controllers.MenuPermisosTest.ADMIN;
import static com.bolsadeideas.springboot.app.controllers.MenuPermisosTest.TALLER;
import static com.bolsadeideas.springboot.app.controllers.MenuPermisosTest.TIENDA;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P-138 bloque 1 (pedidos): mismo aspecto y accesos rápidos coherentes en el listado de pedidos, la galería,
 * la ficha y el formulario. Se renderizan con la SecurityConfig real, el layout y el dialecto de seguridad.
 * Comprueba la cabecera común, que la barra de escritorio y el FAB de móvil tienen los mismos accesos (y solo
 * los de la pantalla), que siguen condicionados por los permisos de P-134 2b, y en el fuente que no quedan
 * confirm()/alert() nativos y que la columna de acciones no se oculta en móvil.
 */
@WebMvcTest(controllers = PedidosAspectoTemplateTest.Stub.class)
@Import({SecurityConfig.class, TwoFactorVerificationService.class, PedidosAspectoTemplateTest.Stub.class})
@TestPropertySource(properties = "app.access-mode=company")
class PedidosAspectoTemplateTest {

    static Pedido pedido() {
        Cliente c = new Cliente();
        c.setId(5L);
        c.setNombre("Ana");
        c.setApellido("Pérez");
        Pedido p = new Pedido();
        p.setNpedido(8L);
        p.setRef("R-8");
        p.setCliente(c);
        return p;
    }

    @Controller
    static class Stub {
        @GetMapping("/prueba/p138/pedidos")
        String pedidos(Model model) {
            model.addAttribute("tiposPorPieza", Map.of());
            model.addAttribute("clientes", List.of());
            return "pedido/pedidolistar";
        }

        @GetMapping("/prueba/p138/galeria")
        String galeria(Model model) {
            model.addAttribute("tiposPorPieza", Map.of());
            model.addAttribute("clientes", List.of());
            return "pedido/pedidofotolistar";
        }

        @GetMapping("/prueba/p138/ficha")
        String ficha(Model model) {
            model.addAttribute("pedido", pedido());
            model.addAttribute("titulo", "Detalles del Pedido");
            return "pedido/pedidover";
        }
    }

    @Autowired MockMvc mvc;
    @MockBean EmpresaRepository empresaRepository;
    @MockBean UserRepository userRepository;
    @MockBean UserService userService;
    @MockBean TwoFactorMessageService twoFactorMessageService;
    @MockBean IUploadFileService uploadFileService;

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

    private String contenido(String url, String... autoridades) throws Exception {
        List<GrantedAuthority> lista = new ArrayList<>();
        for (String a : autoridades) {
            lista.add(new SimpleGrantedAuthority(a));
        }
        String html = mvc.perform(get(url).with(user(new CustomUserDetails("ana", "x", lista, 7L, "Joyería Ana"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        int i = html.indexOf("class=\"content-wrapper");
        return i >= 0 ? html.substring(i) : html;
    }

    private static String fuente(String ruta) throws Exception {
        return new String(new ClassPathResource("templates/" + ruta).getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }

    private static String entre(String html, String desde, String hasta) {
        int i = html.indexOf(desde);
        assertTrue(i >= 0, "No está: " + desde);
        int j = html.indexOf(hasta, i + desde.length());
        assertTrue(j > i, "No está: " + hasta);
        return html.substring(i, j);
    }

    private static Set<String> enlaces(String html) {
        Set<String> r = new LinkedHashSet<>();
        Matcher m = Pattern.compile("href=\"([^\"]+)\"").matcher(html);
        while (m.find()) r.add(m.group(1));
        return r;
    }

    private static String barra(String html) {
        return entre(html, "<div class=\"toolbar", "</div>");
    }

    private static String fab(String html, String id) {
        return entre(html, "id=\"" + id + "-fab-menu\"", "id=\"" + id + "-fab\"");
    }

    // ------------------------------------------------------------ listado de pedidos

    @Test
    void listadoConCabeceraComunYLosMismosAccesosEnBarraYFab() throws Exception {
        String html = contenido("/prueba/p138/pedidos", ADMIN);
        assertTrue(html.contains("<div class=\"card-header\">"), "Cabecera común");
        assertTrue(html.contains("fa-list"), "Icono de la cabecera");
        assertEquals(1, html.split("class=\"toolbar", -1).length - 1, "Una sola barra");
        assertTrue(barra(html).contains("data-mobile-fab=\"static\""), "El layout no genera otro FAB");

        Set<String> enBarra = enlaces(barra(html));
        Set<String> enFab = enlaces(fab(html, "pedidosFiltros"));
        assertEquals(List.of("/pedidos/form", "/pedidos/listarFotosPedidos", "/form", "/listar"), new ArrayList<>(enBarra));
        assertEquals(enBarra, enFab, "Mismos accesos en escritorio y en móvil");
        assertFalse(html.contains("href=\"/materiales/form\""), "Crear Material no es de esta pantalla");

        // Filtros plegables del fragmento común, en la barra y en el FAB
        assertTrue(barra(html).contains("id=\"pedidosFiltros-toggle\""));
        assertTrue(html.contains("id=\"pedidosFiltros-fab-filtros\""));
        assertTrue(html.contains("id=\"pedidosFiltros-panel\" class=\"listado-filtros\""));
        assertTrue(html.contains("/js/listado-plegable.js"));
        String src = fuente("pedido/pedidolistar.html");
        assertTrue(src.contains("@{/css/listados.css}"));
        assertFalse(src.contains("class=\"fab-wrapper"), "Sin el FAB antiguo (el layout lo borraba)");
    }

    @Test
    void listadoDelTallerSinAccesosQueNoPuedeUsar() throws Exception {
        String html = contenido("/prueba/p138/pedidos", TALLER);
        Set<String> enBarra = enlaces(barra(html));
        assertEquals(Set.of("/pedidos/listarFotosPedidos"), enBarra);
        assertEquals(enBarra, enlaces(fab(html, "pedidosFiltros")));
    }

    @Test
    void listadoSinDialogosNativosYConAccionesSiempreVisibles() throws Exception {
        String js = fuente("pedido/pedidolistar.html");
        assertFalse(Pattern.compile("(?<![.\\w])(confirm|alert)\\(").matcher(js).find(), "Sin confirm()/alert()");
        assertTrue(js.contains("window.mostrarConfirmacion(titulo, cuerpo)"));
        assertTrue(js.contains("data-pedido-confirmar=\"baja\""));
        assertTrue(js.contains("data-pedido-confirmar=\"reactivar\""));
        assertTrue(js.contains("title: \"Acciones\", className: \"all text-center\""), "Acciones nunca se oculta");
        assertTrue(js.contains("btn btn-outline-primary btn-sm accion-listado"), "Botones de acción btn-outline");
        assertFalse(js.contains("btn-link"), "Sin botones btn-link");
        assertTrue(js.contains("avisarError(xhr, \"cargar los pedidos\")"), "Error de carga con mostrarMensaje");
        // Los datos del pedido van escapados en la confirmación
        assertTrue(js.contains("data-ref=\"${esc(ref)}\""));
    }

    // ------------------------------------------------------------ galería

    @Test
    void galeriaConLosMismosAccesosQueElListadoYPermisos() throws Exception {
        String admin = contenido("/prueba/p138/galeria", ADMIN);
        assertTrue(admin.contains("<div class=\"card-header\">"));
        Set<String> enBarra = enlaces(barra(admin));
        assertEquals(List.of("/pedidos/form", "/pedidos/listarPedidos", "/form", "/listar"), new ArrayList<>(enBarra));
        assertEquals(enBarra, enlaces(fab(admin, "galeriaFiltros")));
        assertTrue(admin.contains("id=\"galeriaFiltros-panel\" class=\"listado-filtros\""));
        assertFalse(fuente("pedido/pedidofotolistar.html").contains("class=\"fab-wrapper"), "Sin el FAB antiguo");

        String taller = contenido("/prueba/p138/galeria", TALLER);
        assertEquals(Set.of("/pedidos/listarPedidos"), enlaces(barra(taller)), "Antes veía Nuevo pedido y Clientes sin permiso");
        assertEquals(Set.of("/pedidos/listarPedidos"), enlaces(fab(taller, "galeriaFiltros")));

        String js = fuente("pedido/pedidofotolistar.html");
        assertFalse(Pattern.compile("(?<![.\\w])(confirm|alert)\\(").matcher(js).find());
        assertTrue(js.contains("${esc(p.clienteNombre)}"), "Tarjetas cargadas por scroll con datos escapados");
    }

    // ------------------------------------------------------------ ficha del pedido

    @Test
    void fichaConAccesosDeLaFichaSegunPermisos() throws Exception {
        String admin = contenido("/prueba/p138/ficha", ADMIN);
        assertTrue(admin.contains("<div class=\"card-header\">"));
        assertEquals(List.of("/pedidos/listarPedidos", "/ver/5", "/pedidos/formEditar/8", "/pedidos/copiar/8",
                "/workshop/checklist/8", "/produccion/nueva?pedidoId=8"), new ArrayList<>(enlaces(barra(admin))));
        assertTrue(barra(admin).contains("id=\"pedidoVerBtnTutorial\""), "El FAB dinámico encuentra el botón por id");
        assertFalse(barra(admin).contains("data-mobile-fab"), "FAB dinámico: copia la barra en móvil");

        String taller = contenido("/prueba/p138/ficha", TALLER);
        assertEquals(List.of("/pedidos/listarPedidos", "/pedidos/formEditar/8", "/workshop/checklist/8"),
                new ArrayList<>(enlaces(barra(taller))));

        String tienda = contenido("/prueba/p138/ficha", TIENDA);
        assertTrue(enlaces(barra(tienda)).contains("/ver/5"), "Ficha del cliente con CLIENTES_VER");
        assertFalse(enlaces(barra(tienda)).contains("/produccion/nueva?pedidoId=8"), "Abrir Orden sigue solo para ADMIN");
    }

    // ------------------------------------------------------------ formulario (fuente: el modelo completo es costoso)

    @Test
    void formularioConAccesosDelFormulario() throws Exception {
        String src = fuente("pedido/pedidoform.html");
        String barra = entre(src, "<div class=\"toolbar\">", "<div class=\"container-fluid mt-3 px-3\">");
        assertTrue(barra.contains("@{/pedidos/listarPedidos}"));
        assertTrue(barra.contains("@{/pedidos/ver/{id}(id=${pedido.npedido})}"));
        assertTrue(barra.contains("@{/workshop/checklist/{id}(id=${pedido.npedido})}"));
        assertTrue(barra.contains("th:if=\"${pedido.npedido != null}\""), "Ficha y checklist solo al editar");
        for (String fuera : new String[]{"listarFotosPedidos", "@{/listar}", "@{/pedidos/form}"}) {
            assertFalse(barra.contains(fuera), "No es un acceso del formulario: " + fuera);
        }
        assertTrue(src.contains("fragmentos/pantalla :: cabecera('fa-edit', ${titulo})"));
    }

    // ------------------------------------------------------------ checklist de taller (fuente)

    @Test
    void checklistConAccesosDelPedido() throws Exception {
        for (String ruta : new String[]{"workshop/checklist.html", "workshop/checklist-detail.html"}) {
            String barra = entre(fuente(ruta), "<div class=\"toolbar p-3\">", "<div class=\"card-body\">");
            assertTrue(barra.contains("@{/pedidos/ver/{id}(id=${pedido.npedido})}"), ruta + ": ficha del pedido");
            assertTrue(barra.contains("@{/pedidos/listarPedidos}"), ruta + ": listado de pedidos");
            for (String fuera : new String[]{"listarFotosPedidos", "@{/listar}", "@{/pedidos/form"}) {
                assertFalse(barra.contains(fuera), ruta + ": no es un acceso del checklist: " + fuera);
            }
        }
    }
}
