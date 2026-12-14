package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.ActivationTokenRepository;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.RoleRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.entity.UserStatus;
import com.bolsadeideas.springboot.app.models.service.CustomUserDetails;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import com.bolsadeideas.springboot.app.models.service.InvitacionUsuarioService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import javax.mail.Session;
import javax.mail.internet.MimeMessage;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * P-145 (paso 1a): alta de usuarios PENDIENTE, errores JSON, reenviar y copiar enlace de activacion, con la
 * SecurityConfig y los filtros reales (TenantFilter), H2 y JavaMailSender mockeado (sin SMTP real).
 */
@SpringBootTest
@AutoConfigureMockMvc
@org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase // H2 embebida como en @DataJpaTest
@TestPropertySource(properties = {
        "spring.mail.host=smtp.test",
        "spring.mail.username=login-tecnico",
        "spring.mail.password=clave-de-prueba",
        "app.mail.from=no-reply@taller.test",
        "app.base-url=https://app.test"
})
class UserRegistrationRestControllerTest {

    private static final AtomicInteger SECUENCIA = new AtomicInteger();

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired EmpresaRepository empresas;
    @Autowired UserRepository usuarios;
    @Autowired RoleRepository roles;
    @Autowired ActivationTokenRepository tokens;
    @MockBean JavaMailSender mailSender;
    @MockBean IUploadFileService uploadFileService;
    /** La app crea plantillas de Redis; en los tests Redis esta excluido (cache Caffeine). */
    @MockBean org.springframework.data.redis.connection.RedisConnectionFactory redisConnectionFactory;
    @SpyBean InvitacionUsuarioService invitaciones;

    private Empresa empresaA;
    private Empresa empresaB;
    private User adminA;
    private User adminB;
    private Role rolUser;

    @BeforeEach
    void preparar() {
        when(mailSender.createMimeMessage()).thenAnswer(i -> new MimeMessage((Session) null));
        rolUser = rol("ROLE_USER");
        Role rolAdmin = rol("ROLE_ADMIN");
        int n = SECUENCIA.incrementAndGet();
        empresaA = empresa("Taller A " + n);
        empresaB = empresa("Taller B " + n);
        adminA = usuario("adminA" + n, empresaA, rolAdmin, true, UserStatus.ACTIVO);
        adminB = usuario("adminB" + n, empresaB, rolAdmin, true, UserStatus.ACTIVO);
    }

    @AfterEach
    void limpiar() {
        reset(mailSender);
    }

    // ---------- utilidades ----------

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

    private User usuario(String username, Empresa empresa, Role rol, boolean activo, UserStatus status) {
        User u = new User();
        u.setUsername(username);
        u.setPassword("x");
        u.setNombre(username);
        u.setEmail(username + "@example.test");
        u.setEmpresa(empresa);
        u.setActive(activo);
        u.setStatus(status);
        u.addRole(rol);
        return usuarios.save(u);
    }

    private static RequestPostProcessor como(User u, String... roles) {
        List<SimpleGrantedAuthority> autoridades = Arrays.stream(roles).map(SimpleGrantedAuthority::new)
                .collect(Collectors.toList());
        return user(new CustomUserDetails(u.getUsername(), "x", autoridades, u.getEmpresa().getId(),
                u.getEmpresa().getNombre()));
    }

    private static RequestPostProcessor admin(User u) {
        return como(u, "ROLE_ADMIN");
    }

    private String cuerpoAlta(String username, String email) {
        return "{\"username\":\"" + username + "\",\"email\":\"" + email + "\",\"nombre\":\"Ana\","
                + "\"roles\":[" + rolUser.getId() + "]}";
    }

    private JsonNode crear(String username, String email) throws Exception {
        String respuesta = mvc.perform(post("/api/users/crear-pendiente").with(admin(adminA))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpoAlta(username, email)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        return json.readTree(respuesta);
    }

    private String tokenDe(String enlace) {
        assertTrue(enlace.startsWith("https://app.test/activar-cuenta?token="), enlace);
        return enlace.substring(enlace.indexOf("token=") + "token=".length());
    }

    private String copiarEnlace(Long userId, User como) throws Exception {
        String respuesta = mvc.perform(post("/api/users/" + userId + "/enlace-activacion").with(admin(como)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(jsonPath("$.caduca").isNotEmpty())
                .andExpect(jsonPath("$.message").value("Enlace generado. Caduca en 24 horas. El enlace enviado antes por email ya no sirve."))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        return tokenDe(json.readTree(respuesta).get("enlace").asText());
    }

    // ---------- criterios 1, 2, 4, 5 ----------

    @Test
    void altaConEmailEnviadoDejaUsuarioPendienteConToken() throws Exception {
        JsonNode r = crear("ana" + SECUENCIA.get(), "ana@example.test");

        assertEquals("Usuario creado. Se ha enviado el email de activación.", r.get("message").asText());
        assertTrue(r.get("emailEnviado").asBoolean());
        User creado = usuarios.findById(r.get("userId").asLong()).orElseThrow();
        assertEquals(UserStatus.PENDIENTE_ACTIVACION, creado.getStatus());
        assertFalse(creado.isActive());
        assertEquals(empresaA.getId(), usuarios.findByIdAndEmpresaId(creado.getId(), empresaA.getId()).orElseThrow().getEmpresa().getId());
        assertTrue(tokens.findByUserId(creado.getId()).isPresent());
        verify(mailSender).send(any(MimeMessage.class));
    }

    @Test
    void altaConFalloDeEnvioResponde200YConservaUsuarioYToken() throws Exception {
        doThrow(new MailSendException("connection refused")).when(mailSender).send(any(MimeMessage.class));

        JsonNode r = crear("bea" + SECUENCIA.get(), "bea@example.test");

        assertEquals("Usuario creado, pero el email no se pudo enviar", r.get("message").asText());
        assertFalse(r.get("emailEnviado").asBoolean());
        assertEquals("No se pudo conectar con el servidor de correo o rechazó el envío.", r.get("motivo").asText());
        Long id = r.get("userId").asLong();
        assertEquals(UserStatus.PENDIENTE_ACTIVACION, usuarios.findById(id).orElseThrow().getStatus());
        assertTrue(tokens.findByUserId(id).isPresent());
    }

    @Test
    void usuarioRepetidoResponde400JsonYNoGuardaNada() throws Exception {
        long antes = usuarios.count();
        mvc.perform(post("/api/users/crear-pendiente").with(admin(adminA))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpoAlta(adminB.getUsername(), "x@example.test")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.message").value("El nombre de usuario ya está registrado en el sistema."));
        assertEquals(antes, usuarios.count());
        verifyNoInteractions(mailSender);
    }

    @Test
    void emailInvalidoResponde400() throws Exception {
        mvc.perform(post("/api/users/crear-pendiente").with(admin(adminA))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpoAlta("sinemail" + SECUENCIA.get(), "no-valido")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
        assertNull(usuarios.findByUsername("sinemail" + SECUENCIA.get()));
    }

    @Test
    void errorInesperadoResponde500EnJson() throws Exception {
        String username = "falla" + SECUENCIA.get();
        doThrow(new RuntimeException("fallo de base de datos")).when(invitaciones).crearPendiente(any(), anyString());
        try (LogCaptura log = new LogCaptura(UserApiErrorAdvice.class)) {
            mvc.perform(post("/api/users/crear-pendiente").with(admin(adminA))
                            .contentType(MediaType.APPLICATION_JSON).content(cuerpoAlta(username, "f@example.test")))
                    .andExpect(status().isInternalServerError())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.message").value(UserApiErrorAdvice.MENSAJE_500));
            assertTrue(log.hayEventoConTraza(ch.qos.logback.classic.Level.ERROR));
        } finally {
            reset(invitaciones);
        }
    }

    // ---------- criterios 9, 10, 11 ----------

    @Test
    void reenviarYCopiarAnulanElEnlaceAnteriorYElNuevoActivaLaCuenta() throws Exception {
        Long id = crear("carla" + SECUENCIA.get(), "carla@example.test").get("userId").asLong();

        String enlace1 = copiarEnlace(id, adminA);
        mvc.perform(get("/api/auth/validar-activacion").param("token", enlace1)).andExpect(status().isOk());

        mvc.perform(post("/api/users/" + id + "/reenviar-activacion").with(admin(adminA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Enlace de activación reenviado."))
                .andExpect(jsonPath("$.emailEnviado").value(true));
        mvc.perform(get("/api/auth/validar-activacion").param("token", enlace1)).andExpect(status().isBadRequest());

        String enlace2 = copiarEnlace(id, adminA);
        mvc.perform(get("/api/auth/validar-activacion").param("token", enlace2)).andExpect(status().isOk());

        mvc.perform(post("/api/auth/activar-perfil").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + enlace2 + "\",\"password\":\"Clave-Segura-123\"}"))
                .andExpect(status().isOk());
        User activado = usuarios.findById(id).orElseThrow();
        assertEquals(UserStatus.ACTIVO, activado.getStatus());
        assertTrue(activado.isActive());

        // Criterio 13: ya activo -> 409
        mvc.perform(post("/api/users/" + id + "/enlace-activacion").with(admin(adminA)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("El usuario ya está activo; no necesita enlace de activación."));
        mvc.perform(post("/api/users/" + adminA.getId() + "/reenviar-activacion").with(admin(adminA)))
                .andExpect(status().isConflict());
    }

    @Test
    void reenviarConFalloDeEnvioResponde200ConMotivo() throws Exception {
        Long id = crear("dani" + SECUENCIA.get(), "dani@example.test").get("userId").asLong();
        doThrow(new MailSendException("down")).when(mailSender).send(any(MimeMessage.class));

        mvc.perform(post("/api/users/" + id + "/reenviar-activacion").with(admin(adminA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Se ha generado un enlace nuevo, pero el email no se pudo enviar"))
                .andExpect(jsonPath("$.emailEnviado").value(false))
                .andExpect(jsonPath("$.motivo").isNotEmpty());
    }

    // ---------- criterios 12 y 14 ----------

    @Test
    void usuarioDeOtraEmpresaOInexistenteResponde404SinTocarNada() throws Exception {
        Long id = crear("eva" + SECUENCIA.get(), "eva@example.test").get("userId").asLong();
        String hashAntes = tokens.findByUserId(id).orElseThrow().getTokenHash();
        reset(mailSender);

        mvc.perform(post("/api/users/" + id + "/reenviar-activacion").with(admin(adminB)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.message").value("El usuario no existe"));
        mvc.perform(post("/api/users/" + id + "/enlace-activacion").with(admin(adminB)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/users/999999/enlace-activacion").with(admin(adminA)))
                .andExpect(status().isNotFound());

        assertEquals(hashAntes, tokens.findByUserId(id).orElseThrow().getTokenHash());
        verifyNoInteractions(mailSender);
    }

    @Test
    void sinRolAdminOSuperadminResponde403() throws Exception {
        User empleado = usuario("empleado" + SECUENCIA.get(), empresaA, rolUser, true, UserStatus.ACTIVO);

        mvc.perform(post("/api/users/crear-pendiente").with(como(empleado, "ROLE_USER"))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpoAlta("x" + SECUENCIA.get(), "x@example.test")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/users/" + empleado.getId() + "/enlace-activacion").with(como(empleado, "ROLE_USER")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/users/" + empleado.getId() + "/enlace-activacion")
                        .with(como(adminA, "ROLE_ADMIN", "ROLE_SUPER_ADMIN")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(mailSender);
    }

    // ---------- P-134 criterio 11: roles asignables en el alta ----------

    private org.springframework.test.web.servlet.ResultActions altaConRol(Role rol) throws Exception {
        String username = "rol" + SECUENCIA.incrementAndGet();
        String cuerpo = "{\"username\":\"" + username + "\",\"email\":\"" + username + "@example.test\","
                + "\"nombre\":\"Ana\",\"roles\":[" + rol.getId() + "]}";
        return mvc.perform(post("/api/users/crear-pendiente").with(admin(adminA))
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    @Test
    void altaConTallerOConRolPersonalizadoActivoCreaElUsuario() throws Exception {
        Role taller = rol(Role.TALLER);
        Role contable = rol("ROLE_CONTABLE_" + SECUENCIA.incrementAndGet());

        for (Role r : List.of(taller, contable)) {
            String respuesta = altaConRol(r).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            User creado = usuarios.findByIdAndEmpresaId(json.readTree(respuesta).get("userId").asLong(),
                    empresaA.getId()).orElseThrow();
            assertEquals(List.of(r.getNombre()), creado.getRoles().stream().map(Role::getNombre)
                    .collect(Collectors.toList()));
        }
    }

    @Test
    void altaConSuperAdminOConRolInactivoResponde400() throws Exception {
        long antes = usuarios.count();
        altaConRol(rol(Role.SUPER_ADMIN)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Rol no permitido para un usuario de empresa."));

        Role inactivo = rol("ROLE_INACTIVO_" + SECUENCIA.incrementAndGet());
        inactivo.setEstado(false);
        inactivo = roles.save(inactivo);
        altaConRol(inactivo).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("desactivado")));

        assertEquals(antes, usuarios.count());
        verifyNoInteractions(mailSender);
    }
}
