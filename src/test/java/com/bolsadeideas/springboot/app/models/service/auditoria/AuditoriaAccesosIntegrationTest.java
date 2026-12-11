package com.bolsadeideas.springboot.app.models.service.auditoria;

import com.bolsadeideas.springboot.app.config.TestConfig;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.RoleRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/**
 * P-120 F1, criterios 1–6 y "nada sensible": los eventos de Spring Security llegan con la
 * {@code SecurityConfig} real (sin tocarla) y se guardan con el ejecutor síncrono de {@link TestConfig}.
 */
@SpringBootTest(properties = {"spring.mail.username=pruebas@example.invalid", "app.scheduling.enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestConfig.class)
class AuditoriaAccesosIntegrationTest {

    static final String CLAVE = "Clave-Prueba-987!";
    static final String CLAVE_TECLEADA_MAL = "Clave-Prueba-987!-mal";
    static final String SECRETO_2FA = "424242";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository usuarios;
    @Autowired EmpresaRepository empresas;
    @Autowired RoleRepository roles;
    @Autowired PasswordEncoder encoder;
    @MockBean IUploadFileService uploadFileService;

    Long empresaId;

    @BeforeEach
    void preparar() {
        jdbc.update("delete from auditoria_eventos");
        if (usuarios.findByUsername("aud_admin") != null) {
            empresaId = usuarios.findByUsernameWithEmpresa("aud_admin").getEmpresa().getId();
            return;
        }
        Empresa e = new Empresa();
        e.setNombre("Taller Auditoría");
        e = empresas.save(e);
        empresaId = e.getId();
        Role admin = roles.findByNombre("ROLE_ADMIN");
        if (admin == null) {
            admin = new Role();
            admin.setNombre("ROLE_ADMIN");
            admin.setEstado(true);
            admin = roles.save(admin);
        }
        crear("aud_admin", "Ana", "Pérez", e, admin, true);
        crear("aud_baja", "Bea", null, e, admin, false);
    }

    private void crear(String username, String nombre, String apellido, Empresa e, Role rol, boolean activo) {
        User u = new User();
        u.setUsername(username);
        u.setPassword(encoder.encode(CLAVE));
        u.setNombre(nombre);
        u.setApellido(apellido);
        u.setEmpresa(e);
        u.setActive(activo);
        u.setSecret(SECRETO_2FA);
        u.addRole(rol);
        usuarios.save(u);
    }

    private static RequestPostProcessor ip(String ip) {
        return r -> {
            r.setRemoteAddr("10.0.0.1");
            r.addHeader("X-Forwarded-For", "1.1.1.1, " + ip);
            r.addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/120.0 Safari/537.36");
            return r;
        };
    }

    private static MockHttpServletRequestBuilder login(String url, String usuario, String clave, String ipCliente) {
        return post(url).param("username", usuario).param("password", clave).with(csrf()).with(ip(ipCliente));
    }

    private List<Map<String, Object>> eventos() {
        return jdbc.queryForList("select * from auditoria_eventos order by id");
    }

    @Test
    void loginCorrectoDejaLoginOkConUsuarioEmpresaIpYSesion() throws Exception {
        // Como en el navegador: el GET /login ya ha creado la sesión (token CSRF).
        mvc.perform(login("/login", "aud_admin", CLAVE, "203.0.113.5").session(new MockHttpSession()))
                .andExpect(redirectedUrl("/listar"));

        List<Map<String, Object>> ev = eventos();
        assertEquals(1, ev.size(), "un único LOGIN_OK (sin duplicados): " + ev);
        Map<String, Object> e = ev.get(0);
        assertEquals("LOGIN_OK", e.get("TIPO"));
        assertEquals("ACCESO", e.get("CATEGORIA"));
        assertEquals("aud_admin", e.get("USERNAME"));
        assertEquals("Ana Pérez", e.get("USUARIO_NOMBRE"));
        assertEquals(usuarios.findByUsername("aud_admin").getId(), ((Number) e.get("USUARIO_ID")).longValue());
        assertEquals(empresaId, ((Number) e.get("EMPRESA_ID")).longValue());
        assertEquals("203.0.113.5", e.get("IP"));
        assertEquals("/login", e.get("RUTA"));
        assertEquals("POST", e.get("METODO_HTTP"));
        assertNotNull(e.get("USER_AGENT"));
        assertNotNull(e.get("FECHA"));
        assertNotNull(e.get("INSTANCIA"));
        assertNotNull(e.get("SESION_REF"));
        assertEquals(16, ((String) e.get("SESION_REF")).length());
        assertNotNull(usuarios.findByUsername("aud_admin").getUltimoAcceso(), "ultimo_acceso se sigue actualizando");
    }

    @Test
    void loginFallidoDeUsuarioExistenteGuardaUsuarioYEmpresa() throws Exception {
        mvc.perform(login("/login", "aud_admin", CLAVE_TECLEADA_MAL, "203.0.113.6"))
                .andExpect(redirectedUrl("/login?error=true"));
        Map<String, Object> e = eventos().get(0);
        assertEquals("LOGIN_FALLIDO", e.get("TIPO"));
        assertEquals("CREDENCIALES", e.get("MOTIVO"));
        assertEquals("aud_admin", e.get("USERNAME"));
        assertEquals(empresaId, ((Number) e.get("EMPRESA_ID")).longValue());
        assertNotNull(e.get("USUARIO_ID"));
    }

    @Test
    void loginDeUsuarioDesactivadoTieneMotivoUsuarioDesactivado() throws Exception {
        mvc.perform(login("/login", "aud_baja", CLAVE, "203.0.113.7"))
                .andExpect(redirectedUrl("/login?error=true"));
        Map<String, Object> e = eventos().get(0);
        assertEquals("LOGIN_FALLIDO", e.get("TIPO"));
        assertEquals("USUARIO_DESACTIVADO", e.get("MOTIVO"));
        assertEquals(empresaId, ((Number) e.get("EMPRESA_ID")).longValue());
    }

    @Test
    void loginDeUsuarioInexistenteNoGuardaLoTecleado() throws Exception {
        mvc.perform(login("/login", "no-existe-" + CLAVE, CLAVE, "203.0.113.8"))
                .andExpect(redirectedUrl("/login?error=true"));
        Map<String, Object> e = eventos().get(0);
        assertEquals("LOGIN_FALLIDO", e.get("TIPO"));
        assertNull(e.get("USERNAME"));
        assertNull(e.get("USUARIO_ID"));
        assertNull(e.get("EMPRESA_ID"));
        assertEquals("203.0.113.8", e.get("IP"));
    }

    @Test
    void masDe20FallosPorIpEnUnMinutoSeLimitan() throws Exception {
        for (int i = 0; i < 25; i++) {
            mvc.perform(login("/login", "aud_admin", "mal" + i, "198.51.100.9"))
                    .andExpect(redirectedUrl("/login?error=true"));
        }
        List<Map<String, Object>> ev = eventos();
        assertEquals(20, ev.stream().filter(e -> "LOGIN_FALLIDO".equals(e.get("TIPO"))).count());
        assertEquals(1, ev.stream().filter(e -> "LOGIN_FALLIDO_LIMITADO".equals(e.get("TIPO"))).count());
    }

    @Test
    void logoutPorPostDejaLogoutYNoSesionCaducada() throws Exception {
        MvcResult login = mvc.perform(login("/login", "aud_admin", CLAVE, "203.0.113.10"))
                .andExpect(redirectedUrl("/listar")).andReturn();
        MockHttpSession sesion = (MockHttpSession) login.getRequest().getSession(false);
        assertNotNull(sesion);

        mvc.perform(post("/logout").with(csrf()).with(ip("203.0.113.10")).session(sesion))
                .andExpect(redirectedUrl("/login?logout"));

        List<Map<String, Object>> ev = eventos();
        Map<String, Object> salida = ev.stream().filter(e -> "LOGOUT".equals(e.get("TIPO"))).findFirst()
                .orElseThrow(() -> new AssertionError("no llegó LogoutSuccessEvent: " + ev));
        assertEquals("aud_admin", salida.get("USERNAME"));
        assertEquals(empresaId, ((Number) salida.get("EMPRESA_ID")).longValue());
        assertEquals("/logout", salida.get("RUTA"));
        assertTrue(ev.stream().noneMatch(e -> "SESION_CADUCADA".equals(e.get("TIPO"))));
    }

    @Test
    void ningunaColumnaContieneDatosSensibles() throws Exception {
        mvc.perform(login("/login?token=abc123", "aud_admin", CLAVE_TECLEADA_MAL, "203.0.113.11"));
        mvc.perform(login("/login", CLAVE, CLAVE, "203.0.113.11"));
        String idSesion = "SESION-PRUEBA-7f3a9c1e";
        MvcResult ok = mvc.perform(login("/login", "aud_admin", CLAVE, "203.0.113.11")
                        .session(new MockHttpSession(null, idSesion)))
                .andReturn();
        MockHttpSession sesion = (MockHttpSession) ok.getRequest().getSession(false);
        mvc.perform(post("/logout").with(csrf()).session(sesion).with(ip("203.0.113.11")));

        String hash = usuarios.findByUsername("aud_admin").getPassword();
        List<Map<String, Object>> ev = eventos();
        assertTrue(ev.size() >= 4, "se esperaban 4 eventos: " + ev);
        for (Map<String, Object> fila : ev) {
            for (Map.Entry<String, Object> col : fila.entrySet()) {
                String v = String.valueOf(col.getValue());
                assertFalse(v.contains(CLAVE), col.getKey() + " contiene la contraseña");
                assertFalse(v.contains(hash), col.getKey() + " contiene el hash");
                assertFalse(v.contains(SECRETO_2FA), col.getKey() + " contiene users.secret");
                assertFalse(v.contains(idSesion), col.getKey() + " contiene el id de sesión");
                assertFalse(v.contains("token") || v.contains("abc123"), col.getKey() + " contiene la query string");
            }
        }
    }
}
