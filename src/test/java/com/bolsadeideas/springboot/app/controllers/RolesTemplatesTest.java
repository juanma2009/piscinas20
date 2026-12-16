package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.SecurityConfig;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorMessageService;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorVerificationService;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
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
import com.bolsadeideas.springboot.app.models.service.CustomUserDetails;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * P-134 fase 1 (frontend): la plantilla {@code roles/roles} se renderiza con el modelo real de
 * {@link RoleController} (roles, usuariosPorRol, roleForm, titulo), la SecurityConfig real, el layout de
 * administración, el dialecto de seguridad y el CSRF de Spring, en la instancia superadmin.
 */
@WebMvcTest(controllers = RoleController.class)
@Import({SecurityConfig.class, TwoFactorVerificationService.class})
@TestPropertySource(properties = "app.access-mode=superadmin")
class RolesTemplatesTest {

    private static final String URL = "/superadmin/roles";

    @Autowired MockMvc mvc;
    @MockBean IRoleService roleService;
    @MockBean IPermisoRolService permisoRolService;
    @MockBean EmpresaRepository empresaRepository;
    @MockBean UserRepository userRepository;
    @MockBean UserService userService;
    @MockBean TwoFactorMessageService twoFactorMessageService;
    @MockBean IUploadFileService uploadFileService;

    private static Role rol(Long id, String nombre, String etiqueta, String descripcion, boolean sistema, boolean estado) {
        Role r = new Role();
        r.setId(id);
        r.setNombre(nombre);
        r.setEtiqueta(etiqueta);
        r.setDescripcion(descripcion);
        r.setSistema(sistema);
        r.setEstado(estado);
        return r;
    }

    @BeforeEach
    void preparar() {
        List<Role> roles = List.of(
                rol(1L, Role.ADMIN, "Administrador", "Acceso total", true, true),
                rol(3L, Role.TIENDA, "Tienda", null, true, true),
                rol(9L, "ROLE_CONTABLE", "Contable", "Cuentas <b>y</b> gestor", false, true),
                rol(10L, "ROLE_VIEJO", "Viejo", null, false, false));
        when(roleService.listarGestionables()).thenReturn(roles);
        com.bolsadeideas.springboot.app.models.entity.User superUsuario = new com.bolsadeideas.springboot.app.models.entity.User();
        superUsuario.setUsername("super");
        superUsuario.setActive(true);
        when(userRepository.findByUsername("super")).thenReturn(superUsuario);
        when(roleService.usuariosPorRol(anyList())).thenReturn(Map.of(1L, 2L, 3L, 0L, 10L, 1L));
        when(permisoRolService.seccionesConVer(anyList())).thenReturn(Map.of(
                1L, List.of(SeccionApp.values()),
                3L, List.of(SeccionApp.CLIENTES, SeccionApp.TRABAJOS, SeccionApp.PRESUPUESTOS,
                        SeccionApp.FACTURAS, SeccionApp.CITAS),
                9L, List.of(SeccionApp.PANEL, SeccionApp.FACTURAS),
                10L, List.of()));
    }

    /** Superadministrador con el principal real (la cabecera del layout lee principal.empresaNombre). */
    private static RequestPostProcessor superAdmin() {
        return user(new CustomUserDetails("super", "x",
                List.of(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN")), null, "Plataforma"));
    }

    private String pagina() throws Exception {
        return mvc.perform(get(URL).with(superAdmin()))
                .andExpect(status().isOk())
                .andExpect(view().name("roles/roles"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    /** HTML de la fila del rol (data-rol-id) hasta el cierre de su tr. */
    private static String fila(String html, long id) {
        Matcher m = Pattern.compile("<tr data-rol-id=\"" + id + "\">(.*?)</tr>", Pattern.DOTALL).matcher(html);
        assertTrue(m.find(), "No está la fila del rol " + id);
        return m.group(1);
    }

    @Test
    void pintaLaTablaConCodigoUsuariosEstadoYBadgeSistema() throws Exception {
        String html = pagina();

        assertTrue(html.contains("Gestión de roles"));
        assertTrue(html.contains("id=\"rolesTabla\""));
        assertTrue(html.contains("table table-striped table-bordered datatable"));
        assertTrue(html.contains("<th scope=\"col\" class=\"all text-center\" data-priority=\"1\">Acciones</th>"));
        assertFalse(html.matches("(?s).*<table id=\"rolesTabla\"[^>]*data-dt-control.*"), "La columna de acciones nunca es la de control de Responsive");

        String admin = fila(html, 1);
        assertTrue(admin.contains("Administrador"));
        assertTrue(admin.contains("ROLE_ADMIN"));
        assertTrue(admin.contains(">Sistema<"));
        assertTrue(admin.contains("title=\"2 usuarios\">2<"));
        assertTrue(admin.contains("badge-success"));

        String contable = fila(html, 9);
        assertFalse(contable.contains(">Sistema<"));
        assertTrue(contable.contains("title=\"0 usuarios\">0<"));
        // La descripción va escapada
        assertTrue(contable.contains("Cuentas &lt;b&gt;y&lt;/b&gt; gestor"));
        assertFalse(contable.contains("<b>y</b>"));

        String viejo = fila(html, 10);
        assertTrue(viejo.contains("title=\"1 usuario\">1<"));
        assertTrue(viejo.contains(">Inactivo<"));
    }

    @Test
    void rolesDelSistemaSoloSeEditan() throws Exception {
        String html = pagina();

        for (long id : new long[]{1L, 3L}) {
            String f = fila(html, id);
            assertTrue(f.contains("js-rol-editar"), "Editar en el rol " + id);
            assertTrue(f.contains("data-sistema=\"true\""));
            assertFalse(f.contains("js-rol-toggle"), "Sin activar/desactivar en el rol del sistema " + id);
            assertFalse(f.contains("fa-trash-alt"), "Sin eliminar en el rol del sistema " + id);
        }
        assertTrue(html.contains("Rol del sistema: no se puede desactivar ni eliminar."));
    }

    @Test
    void rolesPersonalizadosSeActivanDesactivanYSeEliminanSiNoTienenUsuarios() throws Exception {
        String html = pagina();

        String contable = fila(html, 9);
        assertTrue(contable.contains("js-rol-editar"));
        assertTrue(contable.contains("data-sistema=\"false\""));
        assertTrue(contable.contains("data-codigo=\"ROLE_CONTABLE\""));
        assertTrue(contable.contains("aria-label=\"Desactivar Contable\""));
        assertTrue(contable.contains("data-activo=\"true\""));
        assertTrue(contable.contains("js-rol-eliminar"));
        assertTrue(contable.contains("aria-label=\"Eliminar Contable\""));

        String viejo = fila(html, 10);
        assertTrue(viejo.contains("aria-label=\"Activar Viejo\""));
        assertTrue(viejo.contains("data-activo=\"false\""));
        assertFalse(viejo.contains("js-rol-eliminar"), "Un rol con usuarios no se puede eliminar");
        assertTrue(viejo.contains("disabled=\"disabled\""));
        assertTrue(viejo.contains("title=\"Tiene 1 usuario\""));
    }

    @Test
    void formulariosFueraDeLaTablaConCsrfYCasillaDeEstado() throws Exception {
        String html = pagina();

        Matcher tabla = Pattern.compile("<table id=\"rolesTabla\".*?</table>", Pattern.DOTALL).matcher(html);
        assertTrue(tabla.find());
        assertFalse(tabla.group().contains("<form"), "Sin <form> dentro de la tabla");

        for (String accion : new String[]{"/superadmin/roles\"", "/superadmin/roles/update\"",
                "/superadmin/roles/toggle\"", "/superadmin/roles/delete\""}) {
            Matcher form = Pattern.compile("<form[^>]*action=\"" + Pattern.quote(accion) + "[^>]*>(.*?)</form>",
                    Pattern.DOTALL).matcher(html);
            assertTrue(form.find(), "Falta el formulario " + accion);
            assertTrue(form.group(1).contains("name=\"_csrf\""), "Sin CSRF en " + accion);
        }
        assertTrue(html.contains("id=\"rolNuevoEstado\" name=\"estado\" value=\"true\""));
        assertTrue(html.contains("id=\"rolEditarEstado\" name=\"estado\" value=\"true\""));
        assertTrue(html.contains("name=\"_estado\""));
        assertTrue(html.contains("name=\"etiqueta\""));
        assertTrue(html.contains("name=\"descripcion\""));
        assertFalse(html.contains("name=\"nombre\""), "El código no se envía");
    }

    @Test
    void accesoRapidoSinAvisoDeFase2YSinConfirmNiAlert() throws Exception {
        String html = pagina();

        assertTrue(html.contains("id=\"rolesBtnNuevo\""));
        assertTrue(html.contains("id=\"rolesFabNuevo\""));
        // P-134 2b: el aviso de la fase 2 se quita (ya hay permisos por sección)
        assertFalse(html.contains("rolesAvisoFase2"));
        assertFalse(html.contains("los permisos por sección llegan en la fase 2"));
        assertTrue(html.contains("mostrarConfirmacion"));
        assertFalse(html.contains("confirm('"));
        assertFalse(html.contains("alert('"));
        assertFalse(html.contains("href=\"/users\" class=\"btn"), "Sin enlace a Usuarios en la barra");
        // Menú del superadministrador: enlace a la página nueva
        assertTrue(html.contains("href=\"/superadmin/roles\""));
    }

    @Test
    void mensajesFlashEscapadosParaMostrarMensaje() throws Exception {
        String html = mvc.perform(get(URL).with(superAdmin()).flashAttr("errorMessage", "El rol <i>X</i> tiene 2 usuarios."))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(html.contains("js-rol-flash"));
        assertTrue(html.contains("El rol &lt;i&gt;X&lt;/i&gt; tiene 2 usuarios."));

        String ok = mvc.perform(get(URL).with(superAdmin()).flashAttr("successMessage", "Rol Contable creado con el código ROLE_CONTABLE."))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(ok.contains("Rol Contable creado con el código ROLE_CONTABLE."));
        assertTrue(ok.contains("data-tipo=\"success\""));
    }

    /** P-134 2b criterio 10: botón «Permisos» en cada fila (también Administrador) y resumen de secciones con Ver. */
    @Test
    void botonPermisosYResumenDeSecciones() throws Exception {
        String html = pagina();
        assertTrue(html.contains("<th scope=\"col\" class=\"col-hide-mobile\">Permisos</th>"));

        for (long id : new long[]{1L, 3L, 9L, 10L}) {
            String f = fila(html, id);
            assertTrue(f.contains("href=\"/superadmin/roles/" + id + "/permisos\""), "Permisos en el rol " + id);
            assertTrue(f.contains("fa-key"));
        }
        assertTrue(fila(html, 1).contains("aria-label=\"Permisos de Administrador\""));

        assertTrue(fila(html, 1).contains(">Todas<"), "Administrador: Todas");
        String tienda = fila(html, 3);
        assertTrue(tienda.contains(">Clientes, Trabajos, +3<"), tienda);
        assertTrue(tienda.contains("title=\"Clientes, Trabajos, Presupuestos, Facturas y albaranes, Citas\""));
        assertTrue(fila(html, 9).contains(">Panel, Facturas y albaranes<"));
        assertTrue(fila(html, 10).contains(">Ninguna<"));
    }

    /** Criterio 2: el menú de empresa ya no enlaza a la ruta antigua /admin/roles. */
    @Test
    void menuSinEnlaceAntiguoDeRoles() throws Exception {
        String menu = new String(new org.springframework.core.io.ClassPathResource("templates/admin/shared/left_side.html")
                .getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertFalse(menu.contains("/admin/roles"));
        assertEquals(1, menu.split("@\\{/superadmin/roles}", -1).length - 1);
    }
}
