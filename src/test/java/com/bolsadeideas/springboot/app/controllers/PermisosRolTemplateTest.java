package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.SecurityConfig;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorMessageService;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorVerificationService;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.dto.FilaPermiso;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
import com.bolsadeideas.springboot.app.models.service.CustomUserDetails;
import com.bolsadeideas.springboot.app.models.service.IPermisoRolService;
import com.bolsadeideas.springboot.app.models.service.IRoleService;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import com.bolsadeideas.springboot.app.models.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * P-134 fase 2b (F2b.8.8): la pantalla de casillas {@code roles/permisos} con el modelo real de
 * {@link PermisoRolController}, la SecurityConfig real, el layout, el dialecto de seguridad y el CSRF.
 * Criterios 5 y 8 en lo que pinta la plantilla.
 */
@WebMvcTest(controllers = PermisoRolController.class)
@Import({SecurityConfig.class, TwoFactorVerificationService.class})
@TestPropertySource(properties = "app.access-mode=superadmin")
class PermisosRolTemplateTest {

    @Autowired MockMvc mvc;
    @MockBean IRoleService roleService;
    @MockBean IPermisoRolService permisoRolService;
    @MockBean EmpresaRepository empresaRepository;
    @MockBean UserRepository userRepository;
    @MockBean UserService userService;
    @MockBean TwoFactorMessageService twoFactorMessageService;
    @MockBean IUploadFileService uploadFileService;

    private static Role rol(Long id, String nombre, String etiqueta) {
        Role r = new Role();
        r.setId(id);
        r.setNombre(nombre);
        r.setEtiqueta(etiqueta);
        r.setSistema(true);
        r.setEstado(true);
        return r;
    }

    /** Filas del Taller: Trabajos Ver y Modificar, sin Crear; el resto a false. */
    private static List<FilaPermiso> filasTaller() {
        List<FilaPermiso> filas = new ArrayList<>();
        for (SeccionApp s : SeccionApp.values()) {
            boolean trabajos = s == SeccionApp.TRABAJOS;
            filas.add(new FilaPermiso(s, trabajos, false, trabajos));
        }
        return filas;
    }

    private static List<FilaPermiso> filasTodas() {
        List<FilaPermiso> filas = new ArrayList<>();
        for (SeccionApp s : SeccionApp.values()) {
            boolean edita = s.getCasillas() != SeccionApp.Casillas.SOLO_VER;
            filas.add(new FilaPermiso(s, true, edita, edita));
        }
        return filas;
    }

    @BeforeEach
    void preparar() {
        when(roleService.buscarGestionable(4L)).thenReturn(rol(4L, Role.TALLER, "Taller"));
        when(roleService.buscarGestionable(1L)).thenReturn(rol(1L, Role.ADMIN, "Administrador"));
        when(permisoRolService.permisosDe(4L)).thenReturn(filasTaller());
        when(permisoRolService.permisosDe(1L)).thenReturn(filasTodas());
        com.bolsadeideas.springboot.app.models.entity.User superUsuario = new com.bolsadeideas.springboot.app.models.entity.User();
        superUsuario.setUsername("super");
        superUsuario.setActive(true);
        when(userRepository.findByUsername("super")).thenReturn(superUsuario);
    }

    private static RequestPostProcessor superAdmin() {
        return user(new CustomUserDetails("super", "x",
                List.of(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN")), null, "Plataforma"));
    }

    private String pagina(long id) throws Exception {
        return mvc.perform(get("/superadmin/roles/" + id + "/permisos").with(superAdmin()))
                .andExpect(status().isOk())
                .andExpect(view().name("roles/permisos"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static String fila(String html, String seccion) {
        Matcher m = Pattern.compile("<tr [^>]*data-seccion=\"" + seccion + "\"[^>]*>(.*?)</tr>", Pattern.DOTALL).matcher(html);
        assertTrue(m.find(), "No está la fila " + seccion);
        return m.group(1);
    }

    private static int cuenta(String texto, String trozo) {
        return texto.split(Pattern.quote(trozo), -1).length - 1;
    }

    @Test
    void nueveFilasEnElOrdenDelEnumConSusCasillas() throws Exception {
        String html = pagina(4);

        assertTrue(html.contains("Permisos de Taller"));
        assertTrue(html.contains("fa-key"));
        assertTrue(html.contains("id=\"permisosTabla\""));
        assertEquals(9, cuenta(html, "class=\"js-permiso-fila\""));
        int anterior = -1;
        for (SeccionApp s : SeccionApp.values()) {
            int pos = html.indexOf("data-seccion=\"" + s.name() + "\"");
            assertTrue(pos > anterior, "Orden del enum en " + s);
            anterior = pos;
        }

        String panel = fila(html, "PANEL");
        assertEquals(1, cuenta(panel, "type=\"checkbox\""), "Panel: solo Ver");
        assertEquals(2, cuenta(panel, "&mdash;") + cuenta(panel, "—"));
        assertEquals(3, cuenta(fila(html, "TRABAJOS"), "type=\"checkbox\""), "Trabajos: tres casillas");
        for (String s : new String[]{"CLIENTES", "PRESUPUESTOS", "FACTURAS", "CITAS", "INVENTARIO", "CONFIGURACION", "USUARIOS"}) {
            String f = fila(html, s);
            assertEquals(2, cuenta(f, "type=\"checkbox\""), "Dos casillas en " + s);
            assertTrue(f.contains("colspan=\"2\""));
            assertTrue(f.contains("name=\"filas[" + SeccionApp.valueOf(s).ordinal() + "].modificar\""));
        }
        assertTrue(fila(html, "USUARIOS").contains("Solo podrá gestionar usuarios sin el rol Administrador y con permisos que él también tenga."));
        assertFalse(html.contains("sigue reservado al Administrador"));
    }

    @Test
    void reflejaLoGuardadoYCadaCasillaTieneSuEtiqueta() throws Exception {
        String html = pagina(4);
        String trabajos = fila(html, "TRABAJOS");

        assertTrue(trabajos.contains("name=\"filas[2].seccion\" value=\"TRABAJOS\""));
        assertTrue(Pattern.compile("id=\"permiso_TRABAJOS_ver\"[^>]*checked").matcher(trabajos).find(), "Ver marcado");
        assertTrue(Pattern.compile("id=\"permiso_TRABAJOS_modificar\"[^>]*checked").matcher(trabajos).find(), "Modificar marcado");
        assertFalse(Pattern.compile("id=\"permiso_TRABAJOS_crear\"[^>]*checked").matcher(trabajos).find(), "Crear sin marcar");
        assertFalse(Pattern.compile("id=\"permiso_CLIENTES_ver\"[^>]*checked").matcher(html).find());

        Matcher ids = Pattern.compile("<input type=\"checkbox\"[^>]*id=\"([^\"]+)\"").matcher(html);
        int n = 0;
        while (ids.find()) {
            n++;
            assertTrue(html.contains("for=\"" + ids.group(1) + "\""), "Sin label for en " + ids.group(1));
        }
        assertEquals(1 + 3 + 7 * 2, n);
        assertTrue(html.contains("aria-label=\"Ver Clientes\""));
        assertTrue(html.contains("aria-label=\"Crear Trabajos\""));
    }

    @Test
    void formularioConCsrfAvisoDeSesionYGuardar() throws Exception {
        String html = pagina(4);

        Matcher form = Pattern.compile("<form id=\"permisosForm\"[^>]*action=\"/superadmin/roles/4/permisos\"[^>]*>(.*?)</form>",
                Pattern.DOTALL).matcher(html);
        assertTrue(form.find(), "Falta el formulario");
        assertTrue(form.group(1).contains("name=\"_csrf\""), "Sin CSRF");
        assertTrue(html.contains("form=\"permisosForm\""));
        assertTrue(html.contains("id=\"permisosBtnGuardar\""));
        assertTrue(html.contains("Los cambios se aplican a todos los talleres cuando cada usuario vuelva a iniciar sesión."));
        assertTrue(html.contains("id=\"avisoTrabajosSinModificar\""));
        assertTrue(html.contains("href=\"/superadmin/roles\""));
        assertFalse(html.contains("confirm('"));
        assertFalse(html.contains("alert('"));
    }

    @Test
    void administradorBloqueadoSinFormulario() throws Exception {
        String html = pagina(1);

        assertTrue(html.contains("El Administrador tiene siempre todos los permisos"));
        assertFalse(html.contains("id=\"permisosForm\""), "Sin formulario");
        assertFalse(html.contains("id=\"permisosBtnGuardar\""), "Sin Guardar");
        assertFalse(html.contains("name=\"filas["), "No se envía nada");
        Matcher casillas = Pattern.compile("<input type=\"checkbox\"[^>]*>").matcher(html);
        int n = 0;
        while (casillas.find()) {
            n++;
            assertTrue(casillas.group().contains("disabled"), casillas.group());
            assertTrue(casillas.group().contains("checked"), casillas.group());
        }
        assertEquals(1 + 3 + 7 * 2, n);
    }

    /** Criterio 1: el superadministrador solo ve su menú (nada de las secciones de empresa). */
    @Test
    void superadministradorSoloVeSuMenu() throws Exception {
        String html = pagina(4);
        assertTrue(html.contains("href=\"/superadmin/roles\""));
        for (String h : new String[]{"/listar", "/form", "/pedidos/listarPedidos", "/pedidos/form", "/citas/listar",
                "/admin/dashboard-gestion", "/facturas/listarFacturasSinContabilizar", "/configuracion", "/users"}) {
            assertFalse(html.contains("href=\"" + h + "\""), "Sobra " + h);
        }
    }

    @Test
    void mensajeFlashEscapado() throws Exception {
        String html = mvc.perform(get("/superadmin/roles/4/permisos").with(superAdmin())
                        .flashAttr("successMessage", "Permisos de <b>Taller</b> guardados."))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(html.contains("js-permisos-flash"));
        assertTrue(html.contains("Permisos de &lt;b&gt;Taller&lt;/b&gt; guardados."));
    }
}
