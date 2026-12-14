package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.service.IRoleService;
import com.bolsadeideas.springboot.app.models.service.UserService;
import nz.net.ultraq.thymeleaf.LayoutDialect;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.thymeleaf.extras.java8time.dialect.Java8TimeDialect;
import org.thymeleaf.spring5.SpringTemplateEngine;
import org.thymeleaf.spring5.view.ThymeleafViewResolver;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P-134 fase 1 (frontend): los selectores de rol del alta y de la ficha de usuario pintan el nombre visible de los
 * roles asignables (valor = id), y el listado de usuarios pinta el nombre visible en el badge. Renderiza las
 * plantillas reales con el modelo de {@link UserController} (MockMvc standalone + Thymeleaf con el layout).
 */
class UserRolesTemplatesTest {

    MockMvc mvc;
    final Principal principal = () -> "ana";

    private static Role rol(Long id, String nombre, String etiqueta) {
        Role r = new Role();
        r.setId(id);
        r.setNombre(nombre);
        r.setEtiqueta(etiqueta);
        return r;
    }

    @BeforeEach
    void preparar() {
        Role admin = rol(1L, Role.ADMIN, "Administrador");
        Role tienda = rol(3L, Role.TIENDA, "Tienda");
        Role contable = rol(9L, "ROLE_CONTABLE", null);

        IRoleService roleService = mock(IRoleService.class);
        when(roleService.asignables()).thenReturn(List.of(admin, contable, tienda));
        UserRepository usuarios = mock(UserRepository.class);
        User ana = new User();
        ana.setId(5L);
        ana.setUsername("ana");
        ana.setEmail("ana@example.test");
        ana.addRole(admin);
        when(usuarios.findByUsername("ana")).thenReturn(ana);

        UserController controller = new UserController();
        ReflectionTestUtils.setField(controller, "userRepository", usuarios);
        ReflectionTestUtils.setField(controller, "userService", mock(UserService.class));
        ReflectionTestUtils.setField(controller, "roleService", roleService);

        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        resolver.setCacheable(false);
        SpringTemplateEngine motor = new SpringTemplateEngine();
        motor.setTemplateResolver(resolver);
        motor.addDialect(new LayoutDialect());
        motor.addDialect(new Java8TimeDialect());
        ThymeleafViewResolver vistas = new ThymeleafViewResolver();
        vistas.setTemplateEngine(motor);
        vistas.setCharacterEncoding("UTF-8");

        mvc = MockMvcBuilders.standaloneSetup(controller).setViewResolvers(vistas).build();
    }

    private String pagina(String url) throws Exception {
        return mvc.perform(get(url).principal(principal)
                        .requestAttr("_csrf", new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "token")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static String selectorDeRoles(String html) {
        Matcher m = Pattern.compile("<select[^>]*name=\"roles\"[^>]*>(.*?)</select>", Pattern.DOTALL).matcher(html);
        assertTrue(m.find(), "No está el selector de roles");
        return m.group(1).replaceAll("\\s+", " ");
    }

    private static void compruebaOpciones(String opciones) {
        assertTrue(opciones.contains("value=\"1\">Administrador</option>"), opciones);
        assertTrue(opciones.contains("value=\"3\">Tienda</option>"), opciones);
        assertTrue(opciones.contains("value=\"9\">CONTABLE</option>"), opciones);
        assertFalse(opciones.contains("ROLE_"), "Sin códigos técnicos en el selector: " + opciones);
        assertFalse(opciones.contains("SUPER_ADMIN"));
    }

    @Test
    void altaDeUsuarioMuestraElNombreVisible() throws Exception {
        String html = pagina("/users/new");
        compruebaOpciones(selectorDeRoles(html));
        assertFalse(html.contains("ROLE_SUPER_ADMIN"));
    }

    @Test
    void fichaDeUsuarioMuestraElNombreVisible() throws Exception {
        String opciones = selectorDeRoles(pagina("/user/profile"));
        compruebaOpciones(opciones.replace(" selected=\"selected\"", ""));
    }
}
