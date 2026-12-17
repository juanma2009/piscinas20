package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.ActivationTokenRepository;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.RoleRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.entity.UserStatus;
import com.bolsadeideas.springboot.app.models.service.CustomUserDetails;
import com.bolsadeideas.springboot.app.models.service.IPermisoRolService;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.support.TransactionTemplate;

import javax.mail.Session;
import javax.mail.internet.MimeMessage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * P-134 fase 2c: gestión de usuarios por un no administrador con la sección Usuarios, con la SecurityConfig, los
 * filtros reales (TenantFilter) y H2. Criterios F2c.1–F2c.12 de la spec.
 * <p>
 * Roles de prueba (permisos en {@code permisos_rol}): BASICO = Trabajos·Ver; CONTABLE = Facturas y Configuración.
 * La «Tienda con Usuarios» tiene en la sesión Trabajos·Ver, Clientes·Ver y Usuarios Ver/Crear/Modificar: puede
 * gestionar a BASICO, pero no a CONTABLE (tiene permisos que ella no tiene) ni a un Administrador.
 */
@SpringBootTest
@AutoConfigureMockMvc
@org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase
@TestPropertySource(properties = {
        "spring.mail.host=smtp.test",
        "app.mail.from=no-reply@taller.test",
        "app.base-url=https://app.test"
})
class UserGestionNoAdminTest {

    private static final AtomicInteger SECUENCIA = new AtomicInteger();
    private static final String[] TIENDA_CON_USUARIOS = {"ROLE_TIENDA", "SECCION_TRABAJOS_VER", "SECCION_CLIENTES_VER",
            "SECCION_USUARIOS_VER", "SECCION_USUARIOS_CREAR", "SECCION_USUARIOS_MODIFICAR"};
    private static final String[] TALLER_SIN_USUARIOS = {"ROLE_TALLER", "SECCION_TRABAJOS_VER", "SECCION_TRABAJOS_MODIFICAR"};

    @Autowired MockMvc mvc;
    @Autowired EmpresaRepository empresas;
    @Autowired UserRepository usuarios;
    @Autowired RoleRepository roles;
    @Autowired ActivationTokenRepository tokens;
    @Autowired IPermisoRolService permisos;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired TransactionTemplate tx;
    @MockBean JavaMailSender mailSender;
    @MockBean IUploadFileService uploadFileService;
    @MockBean org.springframework.data.redis.connection.RedisConnectionFactory redisConnectionFactory;

    private Role rolAdmin;
    private Role rolTienda;
    private Role rolBasico;
    private Role rolContable;
    private User adminA;
    private User tiendaA;
    private User tallerA;
    private User basicoA;
    private User contableA;
    private User basicoB;

    @BeforeEach
    void preparar() {
        when(mailSender.createMimeMessage()).thenAnswer(i -> new MimeMessage((Session) null));
        int n = SECUENCIA.incrementAndGet();
        rolAdmin = rol(Role.ADMIN);
        rolTienda = rol(Role.TIENDA);
        Role rolTaller = rol(Role.TALLER);
        rolBasico = rol("ROLE_P2C_BASICO");
        rolContable = rol("ROLE_P2C_CONTABLE");
        permisos.guardar(rolBasico.getId(), casillas(Map.of(SeccionApp.TRABAJOS, new boolean[]{true, false, false})));
        permisos.guardar(rolContable.getId(), casillas(Map.of(
                SeccionApp.FACTURAS, new boolean[]{true, true, true},
                SeccionApp.CONFIGURACION, new boolean[]{true, true, true})));

        Empresa a = empresa("Taller 2c A " + n);
        Empresa b = empresa("Taller 2c B " + n);
        adminA = usuario("adm2c" + n, a, rolAdmin, UserStatus.ACTIVO);
        tiendaA = usuario("tie2c" + n, a, rolTienda, UserStatus.ACTIVO);
        tallerA = usuario("tal2c" + n, a, rolTaller, UserStatus.ACTIVO);
        basicoA = usuario("bas2c" + n, a, rolBasico, UserStatus.ACTIVO);
        contableA = usuario("con2c" + n, a, rolContable, UserStatus.ACTIVO);
        basicoB = usuario("basB2c" + n, b, rolBasico, UserStatus.ACTIVO);
    }

    // ---------- utilidades ----------

    private static Map<SeccionApp, boolean[]> casillas(Map<SeccionApp, boolean[]> marcadas) {
        Map<SeccionApp, boolean[]> m = new EnumMap<>(SeccionApp.class);
        for (SeccionApp s : SeccionApp.values()) {
            m.put(s, marcadas.getOrDefault(s, new boolean[]{false, false, false}));
        }
        return m;
    }

    private Role rol(String nombre) {
        Role r = roles.findByNombre(nombre);
        if (r != null) return r;
        r = new Role();
        r.setNombre(nombre);
        r.setEstado(true);
        return roles.save(r);
    }

    private Empresa empresa(String nombre) {
        Empresa e = new Empresa();
        e.setNombre(nombre);
        e.setActivo(true);
        return empresas.save(e);
    }

    private User usuario(String username, Empresa empresa, Role rol, UserStatus status) {
        User u = new User();
        u.setUsername(username);
        u.setPassword(passwordEncoder.encode("Clave-Antigua-1"));
        u.setNombre(username);
        u.setEmail(username + "@example.test");
        u.setEmpresa(empresa);
        u.setActive(status == UserStatus.ACTIVO);
        u.setStatus(status);
        u.addRole(rol);
        return usuarios.save(u);
    }

    private static RequestPostProcessor como(User u, String... autoridades) {
        List<SimpleGrantedAuthority> lista = Arrays.stream(autoridades).map(SimpleGrantedAuthority::new)
                .collect(Collectors.toList());
        return user(new CustomUserDetails(u.getUsername(), "x", lista, u.getEmpresa().getId(),
                u.getEmpresa().getNombre()));
    }

    private RequestPostProcessor tienda() {
        return como(tiendaA, TIENDA_CON_USUARIOS);
    }

    private RequestPostProcessor taller() {
        return como(tallerA, TALLER_SIN_USUARIOS);
    }

    private RequestPostProcessor admin() {
        List<String> a = new ArrayList<>(List.of("ROLE_ADMIN"));
        a.addAll(SeccionApp.todasLasAutoridades());
        return como(adminA, a.toArray(new String[0]));
    }

    private Set<String> rolesDe(User u) {
        return tx.execute(s -> usuarios.findById(u.getId()).orElseThrow().getRoles().stream()
                .map(Role::getNombre).collect(Collectors.toSet()));
    }

    private String passwordDe(User u) {
        return usuarios.findById(u.getId()).orElseThrow().getPassword();
    }

    private MvcResult editar(RequestPostProcessor quien, User objetivo, String nombre, Role... rolesElegidos) throws Exception {
        var peticion = post("/user/updateProfile").with(quien).with(csrf())
                .param("userId", String.valueOf(objetivo.getId()))
                .param("username", objetivo.getUsername())
                .param("email", objetivo.getEmail())
                .param("nombre", nombre);
        for (Role r : rolesElegidos) {
            peticion = peticion.param("roles", String.valueOf(r.getId()));
        }
        return mvc.perform(peticion).andReturn();
    }

    private org.springframework.test.web.servlet.ResultActions cambiarPassword(RequestPostProcessor quien, User objetivo)
            throws Exception {
        return mvc.perform(post("/user/changePasswordAjax").with(quien).with(csrf())
                .param("userId", String.valueOf(objetivo.getId()))
                .param("newPassword", "Clave-Nueva-22")
                .param("confirmPassword", "Clave-Nueva-22"));
    }

    // ---------- F2c.1 / F2c.2: Tienda con Usuarios·Modificar edita a quien está por debajo ----------

    @Test
    void tiendaConUsuariosAbreLaFichaDeUnUsuarioPorDebajo() throws Exception {
        mvc.perform(get("/user/profile").with(tienda()).param("userId", String.valueOf(basicoA.getId())))
                .andExpect(status().isOk())
                .andExpect(model().attribute("puedeEditarRoles", true))
                .andExpect(model().attribute("puedeGestionar", true))
                .andExpect(model().attribute("editingOwnProfile", false));
    }

    @Test
    void tiendaConUsuariosOfreceSoloRolesQuePuedeDar() throws Exception {
        MvcResult r = mvc.perform(get("/user/profile").with(tienda()).param("userId", String.valueOf(basicoA.getId())))
                .andExpect(status().isOk()).andReturn();
        @SuppressWarnings("unchecked")
        List<Role> ofrecidos = (List<Role>) r.getModelAndView().getModel().get("rolesList");
        Set<String> nombres = ofrecidos.stream().map(Role::getNombre).collect(Collectors.toSet());
        assertTrue(nombres.contains("ROLE_P2C_BASICO"), nombres.toString());
        assertFalse(nombres.contains(Role.ADMIN), nombres.toString());
        assertFalse(nombres.contains("ROLE_P2C_CONTABLE"), nombres.toString());
        assertFalse(nombres.contains(Role.SUPER_ADMIN), nombres.toString());
    }

    @Test
    void tiendaConUsuariosGuardaDatosYRolesDeUnUsuarioPorDebajo() throws Exception {
        MvcResult r = editar(tienda(), basicoA, "Nombre cambiado", rolBasico);
        assertEquals(200, r.getResponse().getStatus());
        assertEquals("Perfil actualizado correctamente", r.getModelAndView().getModel().get("successMessage"));
        assertEquals("Nombre cambiado", usuarios.findById(basicoA.getId()).orElseThrow().getNombre());
        assertEquals(Set.of("ROLE_P2C_BASICO"), rolesDe(basicoA));
    }

    @Test
    void tiendaConUsuariosCambiaLaContrasenaDeUnUsuarioPorDebajo() throws Exception {
        cambiarPassword(tienda(), basicoA)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"));
        assertTrue(passwordEncoder.matches("Clave-Nueva-22", passwordDe(basicoA)));
    }

    // ---------- F2c.3: nunca a un Administrador ----------

    @Test
    void tiendaConUsuariosNoTocaAUnAdministrador() throws Exception {
        String antes = passwordDe(adminA);
        mvc.perform(get("/user/profile").with(tienda()).param("userId", String.valueOf(adminA.getId())))
                .andExpect(status().isForbidden());
        assertEquals(403, editar(tienda(), adminA, "Hackeado", rolAdmin).getResponse().getStatus());
        cambiarPassword(tienda(), adminA).andExpect(status().isForbidden());
        mvc.perform(post("/user/changePassword").with(tienda()).with(csrf())
                        .param("userId", String.valueOf(adminA.getId()))
                        .param("newPassword", "Clave-Nueva-22").param("confirmPassword", "Clave-Nueva-22"))
                .andExpect(status().isForbidden());
        User despues = usuarios.findById(adminA.getId()).orElseThrow();
        assertEquals(antes, despues.getPassword());
        assertEquals(adminA.getUsername(), despues.getNombre());
    }

    // ---------- F2c.4: ni a quien tiene permisos que el actor no tiene ----------

    @Test
    void tiendaConUsuariosNoTocaAUnUsuarioPorEncima() throws Exception {
        String antes = passwordDe(contableA);
        mvc.perform(get("/user/profile").with(tienda()).param("userId", String.valueOf(contableA.getId())))
                .andExpect(status().isForbidden());
        cambiarPassword(tienda(), contableA).andExpect(status().isForbidden());
        assertEquals(antes, passwordDe(contableA));
    }

    // ---------- F2c.5 / F2c.6: no puede escalar a Administrador ni a roles por encima ----------

    @Test
    void tiendaConUsuariosNoAsignaElRolAdministrador() throws Exception {
        MvcResult r = editar(tienda(), basicoA, "x", rolBasico, rolAdmin);
        assertEquals(200, r.getResponse().getStatus());
        assertNotNull(r.getModelAndView().getModel().get("errorMessage"));
        assertEquals(Set.of("ROLE_P2C_BASICO"), rolesDe(basicoA));
        assertEquals(basicoA.getUsername(), usuarios.findById(basicoA.getId()).orElseThrow().getNombre());
    }

    @Test
    void tiendaConUsuariosNoAsignaUnRolPorEncimaDeLosSuyos() throws Exception {
        MvcResult r = editar(tienda(), basicoA, "x", rolContable);
        assertEquals("No puedes asignar el rol P2C_CONTABLE: tiene permisos que tú no tienes.",
                r.getModelAndView().getModel().get("errorMessage"));
        assertEquals(Set.of("ROLE_P2C_BASICO"), rolesDe(basicoA));
    }

    @Test
    void tiendaConUsuariosNoSeCambiaSusPropiosRoles() throws Exception {
        MvcResult r = editar(tienda(), tiendaA, "Yo mismo", rolAdmin, rolContable);
        assertEquals(200, r.getResponse().getStatus());
        assertEquals("Perfil actualizado correctamente", r.getModelAndView().getModel().get("successMessage"));
        assertEquals(Set.of(Role.TIENDA), rolesDe(tiendaA));
        assertEquals("Yo mismo", usuarios.findById(tiendaA.getId()).orElseThrow().getNombre());
    }

    @Test
    void tiendaConUsuariosNoDaDeAltaConRolAdministradorNiPorEncima() throws Exception {
        mvc.perform(post("/api/users/crear-pendiente").with(tienda())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"alta2c" + SECUENCIA.get() + "\",\"email\":\"a2c@example.test\",\"roles\":["
                                + rolContable.getId() + "]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("No puedes asignar el rol P2C_CONTABLE: tiene permisos que tú no tienes."));
        mvc.perform(post("/api/users/crear-pendiente").with(tienda())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"altb2c" + SECUENCIA.get() + "\",\"email\":\"b2c@example.test\",\"roles\":["
                                + rolAdmin.getId() + "]}"))
                .andExpect(status().isBadRequest());
        assertNull(usuarios.findByUsername("alta2c" + SECUENCIA.get()));
        assertNull(usuarios.findByUsername("altb2c" + SECUENCIA.get()));

        mvc.perform(post("/api/users/crear-pendiente").with(tienda())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"altc2c" + SECUENCIA.get() + "\",\"email\":\"c2c@example.test\",\"roles\":["
                                + rolBasico.getId() + "]}"))
                .andExpect(status().isOk());
    }

    @Test
    void tiendaConUsuariosNoRegistraConRolAdministrador() throws Exception {
        String nuevo = "reg2c" + SECUENCIA.get();
        mvc.perform(post("/register").with(tienda()).with(csrf())
                        .param("username", nuevo).param("email", nuevo + "@example.test").param("password", "Clave-Segura-1")
                        .param("roles", String.valueOf(rolAdmin.getId())))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("errorMessage"));
        assertNull(usuarios.findByUsername(nuevo));
    }

    // ---------- F2c.7: enlaces de activación ----------

    @Test
    void tiendaConUsuariosNoCopiaElEnlaceDeUnAdministradorPendiente() throws Exception {
        User pendienteAdmin = usuario("padm2c" + SECUENCIA.get(), adminA.getEmpresa(), rolAdmin, UserStatus.PENDIENTE_ACTIVACION);
        User pendienteBasico = usuario("pbas2c" + SECUENCIA.get(), adminA.getEmpresa(), rolBasico, UserStatus.PENDIENTE_ACTIVACION);
        mvc.perform(post("/api/users/" + pendienteAdmin.getId() + "/enlace-activacion").with(tienda()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/users/" + pendienteAdmin.getId() + "/reenviar-activacion").with(tienda()))
                .andExpect(status().isForbidden());
        assertTrue(tokens.findByUserId(pendienteAdmin.getId()).isEmpty());
        mvc.perform(post("/api/users/" + pendienteBasico.getId() + "/enlace-activacion").with(tienda()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enlace").isNotEmpty());
    }

    // ---------- F2c.8: multiempresa ----------

    @Test
    void nadieTocaUsuariosDeOtraEmpresa() throws Exception {
        String antes = passwordDe(basicoB);
        mvc.perform(get("/user/profile").with(tienda()).param("userId", String.valueOf(basicoB.getId())))
                .andExpect(status().isForbidden());
        mvc.perform(get("/user/profile").with(admin()).param("userId", String.valueOf(basicoB.getId())))
                .andExpect(status().isForbidden());
        assertEquals(403, editar(tienda(), basicoB, "Ajeno", rolBasico).getResponse().getStatus());
        cambiarPassword(tienda(), basicoB).andExpect(status().isForbidden());
        cambiarPassword(admin(), basicoB).andExpect(status().isForbidden());
        assertEquals(antes, passwordDe(basicoB));
        assertEquals(basicoB.getUsername(), usuarios.findById(basicoB.getId()).orElseThrow().getNombre());
    }

    // ---------- F2c.9: sin Usuarios·Modificar no hay gestión de otros ----------

    @Test
    void tallerSinPermisoNoEditaANadie() throws Exception {
        String antes = passwordDe(basicoA);
        mvc.perform(get("/users").with(taller())).andExpect(status().isForbidden());
        mvc.perform(get("/user/profile").with(taller()).param("userId", String.valueOf(basicoA.getId())))
                .andExpect(status().isForbidden());
        assertEquals(403, editar(taller(), basicoA, "x", rolBasico).getResponse().getStatus());
        cambiarPassword(taller(), basicoA).andExpect(status().isForbidden());
        assertEquals(antes, passwordDe(basicoA));
    }

    @Test
    void soloVerUsuariosNoEditaAOtros() throws Exception {
        RequestPostProcessor soloVer = como(tiendaA, "ROLE_TIENDA", "SECCION_TRABAJOS_VER", "SECCION_USUARIOS_VER");
        mvc.perform(get("/user/profile").with(soloVer).param("userId", String.valueOf(basicoA.getId())))
                .andExpect(status().isForbidden());
        cambiarPassword(soloVer, basicoA).andExpect(status().isForbidden());
    }

    @Test
    void tallerSinPermisoSigueEditandoSuPropioPerfil() throws Exception {
        mvc.perform(get("/user/profile").with(taller()))
                .andExpect(status().isOk())
                .andExpect(model().attribute("editingOwnProfile", true))
                .andExpect(model().attribute("puedeEditarRoles", false));
        MvcResult r = editar(taller(), tallerA, "Joyero", rolAdmin);
        assertEquals("Perfil actualizado correctamente", r.getModelAndView().getModel().get("successMessage"));
        assertEquals(Set.of(Role.TALLER), rolesDe(tallerA));
    }

    // ---------- F2c.10: el Administrador sigue igual ----------

    @Test
    void administradorEditaATodosLosDeSuEmpresa() throws Exception {
        MvcResult r = editar(admin(), contableA, "Contable", rolContable, rolTienda);
        assertEquals("Perfil actualizado correctamente", r.getModelAndView().getModel().get("successMessage"));
        assertEquals(Set.of("ROLE_P2C_CONTABLE", Role.TIENDA), rolesDe(contableA));
        cambiarPassword(admin(), tiendaA).andExpect(status().isOk());
        assertTrue(passwordEncoder.matches("Clave-Nueva-22", passwordDe(tiendaA)));
    }

    // ---------- F2c.11: listado ----------

    @Test
    void listadoMarcaSoloLasFilasQuePuedeEditar() throws Exception {
        MvcResult r = mvc.perform(get("/users").with(tienda())).andExpect(status().isOk()).andReturn();
        @SuppressWarnings("unchecked")
        Set<Long> editables = (Set<Long>) r.getModelAndView().getModel().get("editables");
        assertNotNull(editables);
        assertFalse(editables.contains(adminA.getId()));
        assertFalse(editables.contains(contableA.getId()));
        assertFalse(editables.contains(basicoB.getId()));
        // El listado está paginado (6 por página): basicoA puede no salir en la primera, pero el propio sí si sale.
        List<?> lista = (List<?>) r.getModelAndView().getModel().get("users");
        for (Object o : lista) {
            User u = (User) o;
            if (u.getId().equals(basicoA.getId()) || u.getId().equals(tiendaA.getId())) {
                assertTrue(editables.contains(u.getId()), "Debería poder editar a " + u.getUsername());
            }
        }
    }
}
