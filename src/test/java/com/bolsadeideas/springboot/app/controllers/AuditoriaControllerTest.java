package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.config.TestConfig;
import com.bolsadeideas.springboot.app.models.dao.AuditoriaEventoRepository;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.AuditoriaEvento;
import com.bolsadeideas.springboot.app.models.entity.CategoriaAuditoria;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.EntidadAuditoria;
import com.bolsadeideas.springboot.app.models.entity.TipoEventoAuditoria;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.service.CustomUserDetails;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import com.bolsadeideas.springboot.app.models.service.auditoria.AuditoriaEventoVista;
import com.bolsadeideas.springboot.app.models.service.auditoria.AuditoriaService;
import com.bolsadeideas.springboot.app.models.service.auditoria.CambioCampo;
import com.bolsadeideas.springboot.app.models.service.auditoria.FiltroAuditoria;
import com.bolsadeideas.springboot.app.models.service.auditoria.OpcionUsuario;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.ui.ExtendedModelMap;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-120 criterios 10, 12, 13 y 16: aislamiento por empresa en {@code /auditoria}, vista global del
 * superadministrador, filtros combinados y API para #119 ({@code registrarEnTransaccion}, {@code historial}).
 * Misma configuración que {@code AuditoriaAccesosIntegrationTest} para reutilizar el contexto.
 */
@SpringBootTest(properties = {"spring.mail.username=pruebas@example.invalid", "app.scheduling.enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestConfig.class)
class AuditoriaControllerTest {

    @Autowired AuditoriaController controller;
    @Autowired SuperAdminAuditoriaController superController;
    @Autowired AuditoriaService auditoria;
    @Autowired AuditoriaEventoRepository repo;
    @Autowired EmpresaRepository empresas;
    @Autowired UserRepository usuarios;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;
    @MockBean IUploadFileService uploadFileService;

    private static final java.util.concurrent.atomic.AtomicLong SECUENCIA = new java.util.concurrent.atomic.AtomicLong();

    Long a;
    Long b;
    User ua1;
    User ua2;
    User ub1;

    @BeforeEach
    void preparar() {
        jdbc.update("delete from auditoria_eventos");
        long n = SECUENCIA.incrementAndGet();
        a = empresa("ctl_A_" + n);
        b = empresa("ctl_B_" + n);
        ua1 = usuario("ctl_a1_" + a, a);
        ua2 = usuario("ctl_a2_" + a, a);
        ub1 = usuario("ctl_b1_" + b, b);
        Instant ahora = Instant.now();
        evento(a, ua1, TipoEventoAuditoria.LOGIN_OK, ahora.minus(1, ChronoUnit.HOURS));
        evento(a, ua2, TipoEventoAuditoria.LOGIN_FALLIDO, ahora.minus(2, ChronoUnit.HOURS));
        evento(a, ua1, TipoEventoAuditoria.LOGIN_OK, ahora.minus(10, ChronoUnit.DAYS));
        evento(b, ub1, TipoEventoAuditoria.LOGIN_OK, ahora.minus(1, ChronoUnit.HOURS));
        evento(null, null, TipoEventoAuditoria.LOGIN_FALLIDO, ahora.minus(1, ChronoUnit.HOURS));
    }

    @AfterEach
    void limpiar() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    private Long empresa(String nombre) {
        Empresa e = new Empresa();
        e.setNombre(nombre);
        return empresas.save(e).getId();
    }

    private User usuario(String username, Long empresaId) {
        User u = new User();
        u.setUsername(username);
        u.setPassword("x");
        u.setNombre(username);
        u.setEmpresa(empresas.findById(empresaId).orElseThrow());
        return usuarios.save(u);
    }

    private void evento(Long empresaId, User u, TipoEventoAuditoria tipo, Instant fecha) {
        repo.save(AuditoriaEvento.builder().fecha(fecha).empresaId(empresaId).tipo(tipo)
                .usuarioId(u == null ? null : u.getId()).username(u == null ? null : u.getUsername())
                .ip("192.0.2.1").build());
    }

    private void comoAdmin(Long empresaId, String... roles) {
        TenantContext.setCurrentTenant(empresaId);
        CustomUserDetails p = new CustomUserDetails("admin", "x", true, true, true, true,
                AuthorityUtils.createAuthorityList(roles), empresaId, "Taller", "Admin", null);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(p, null, p.getAuthorities()));
    }

    private void comoSuperadmin() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("root", null,
                AuthorityUtils.createAuthorityList("ROLE_SUPER_ADMIN")));
    }

    @SuppressWarnings("unchecked")
    private static Page<AuditoriaEventoVista> eventos(ExtendedModelMap model) {
        return (Page<AuditoriaEventoVista>) model.get("eventos");
    }

    private static Set<Long> empresasDe(Page<AuditoriaEventoVista> p) {
        return p.getContent().stream().map(AuditoriaEventoVista::getEmpresaId).collect(Collectors.toSet());
    }

    @Test
    void adminDeAVeSoloASuEmpresaAunqueMandeEmpresaIdDeB() {
        comoAdmin(a, "ROLE_ADMIN", "ROLE_USER");
        FiltroAuditoria f = new FiltroAuditoria();
        f.setEmpresaId(b);
        ExtendedModelMap model = new ExtendedModelMap();
        assertEquals("auditoria/listar", controller.listar(f, 0, model));

        Page<AuditoriaEventoVista> p = eventos(model);
        assertEquals(Set.of(a), empresasDe(p));
        assertEquals(2, p.getTotalElements(), "por defecto, últimos 7 días");
        assertTrue(p.getContent().get(0).getFecha().isAfter(p.getContent().get(1).getFecha()), "más recientes primero");
        assertEquals(AuditoriaService.TAMANO_PAGINA, p.getSize());

        @SuppressWarnings("unchecked")
        List<OpcionUsuario> opciones = (List<OpcionUsuario>) model.get("usuarios");
        Set<Long> ids = opciones.stream().map(OpcionUsuario::getId).collect(Collectors.toSet());
        assertTrue(ids.containsAll(Set.of(ua1.getId(), ua2.getId())));
        assertFalse(ids.contains(ub1.getId()), "el desplegable solo tiene usuarios de la empresa");
        assertNotNull(model.get("page"));
        assertFalse(String.valueOf(((com.bolsadeideas.springboot.app.util.paginator.PageRender<?>) model.get("page"))
                .getUrl()).contains("empresaId"));
    }

    @Test
    void filtrosSeCombinan() {
        comoAdmin(a, "ROLE_ADMIN");
        FiltroAuditoria f = new FiltroAuditoria();
        f.setUsuarioId(ua1.getId());
        f.setTipo(TipoEventoAuditoria.LOGIN_OK);
        f.setDesde(LocalDate.now(AuditoriaEventoVista.MADRID).minusDays(15));
        ExtendedModelMap model = new ExtendedModelMap();
        controller.listar(f, 0, model);
        assertEquals(2, eventos(model).getTotalElements());

        f.setHasta(LocalDate.now(AuditoriaEventoVista.MADRID).minusDays(5));
        model = new ExtendedModelMap();
        controller.listar(f, 0, model);
        assertEquals(1, eventos(model).getTotalElements());

        FiltroAuditoria acciones = new FiltroAuditoria();
        acciones.setCategoria(CategoriaAuditoria.ACCION);
        model = new ExtendedModelMap();
        controller.listar(acciones, 0, model);
        assertEquals(0, eventos(model).getTotalElements());

        FiltroAuditoria fallidos = new FiltroAuditoria();
        fallidos.setCategoria(CategoriaAuditoria.ACCESO);
        fallidos.setTipo(TipoEventoAuditoria.LOGIN_FALLIDO);
        model = new ExtendedModelMap();
        controller.listar(fallidos, 0, model);
        assertEquals(1, eventos(model).getTotalElements());
        assertEquals(ua2.getId(), eventos(model).getContent().get(0).getUsuarioId());
    }

    @Test
    void paginaDe50() {
        for (int i = 0; i < 55; i++) {
            evento(a, ua1, TipoEventoAuditoria.LOGOUT, Instant.now().minusSeconds(60L + i));
        }
        comoAdmin(a, "ROLE_ADMIN");
        ExtendedModelMap model = new ExtendedModelMap();
        controller.listar(new FiltroAuditoria(), 1, model);
        assertEquals(57, eventos(model).getTotalElements());
        assertEquals(7, eventos(model).getNumberOfElements());
    }

    @Test
    void usuarioSinRolAdminRecibeAccesoDenegado() {
        comoAdmin(a, "ROLE_USER");
        assertThrows(AccessDeniedException.class,
                () -> controller.listar(new FiltroAuditoria(), 0, new ExtendedModelMap()));
        SecurityContextHolder.clearContext();
        assertThrows(AccessDeniedException.class,
                () -> controller.listar(new FiltroAuditoria(), 0, new ExtendedModelMap()));
    }

    @Test
    void adminNoPuedeUsarLaVistaGlobal() {
        comoAdmin(a, "ROLE_ADMIN");
        assertThrows(AccessDeniedException.class,
                () -> superController.listar(new FiltroAuditoria(), 0, new ExtendedModelMap()));
    }

    @Test
    void superadminVeTodasLasEmpresasYFiltra() {
        comoSuperadmin();
        ExtendedModelMap model = new ExtendedModelMap();
        assertEquals("superadmin/auditoria", superController.listar(new FiltroAuditoria(), 0, model));
        assertEquals(Set.of(a, b), empresasDe(eventos(model)).stream().filter(Objects::nonNull).collect(Collectors.toSet()));
        assertTrue(empresasDe(eventos(model)).contains(null), "incluye 'Sin empresa'");
        assertNotNull(model.get("empresas"));

        FiltroAuditoria soloB = new FiltroAuditoria();
        soloB.setEmpresaId(b);
        model = new ExtendedModelMap();
        superController.listar(soloB, 0, model);
        assertEquals(Set.of(b), empresasDe(eventos(model)));

        FiltroAuditoria sinEmpresa = new FiltroAuditoria();
        sinEmpresa.setSinEmpresa(true);
        sinEmpresa.setEmpresaId(a);
        model = new ExtendedModelMap();
        superController.listar(sinEmpresa, 0, model);
        assertEquals(1, eventos(model).getTotalElements());
        assertNull(eventos(model).getContent().get(0).getEmpresaId());
    }

    @Test
    void registrarEnTransaccionExigeTransaccionYSeDeshaceConElla() {
        comoAdmin(a, "ROLE_ADMIN");
        Map<String, CambioCampo> cambios = Map.of("importe", CambioCampo.de("1", "2"));

        assertThrows(IllegalTransactionStateException.class, () -> auditoria.registrarEnTransaccion(
                TipoEventoAuditoria.ALTA, EntidadAuditoria.MOVIMIENTO_CONTABLE, 42L, "M-42", cambios));

        AuditoriaEvento guardado = tx.execute(s -> auditoria.registrarEnTransaccion(
                TipoEventoAuditoria.ALTA, EntidadAuditoria.MOVIMIENTO_CONTABLE, 42L, "M-42", cambios));
        assertNotNull(guardado.getId());
        assertEquals(a, guardado.getEmpresaId());

        assertThrows(IllegalStateException.class, () -> tx.execute(s -> {
            auditoria.registrarEnTransaccion(TipoEventoAuditoria.ANULACION, EntidadAuditoria.MOVIMIENTO_CONTABLE,
                    42L, "M-42", null);
            throw new IllegalStateException("el movimiento falla");
        }));

        List<AuditoriaEventoVista> historial = auditoria.historial(EntidadAuditoria.MOVIMIENTO_CONTABLE, 42L);
        assertEquals(1, historial.size(), "la anulación se deshizo con su transacción");
        assertEquals("ALTA", historial.get(0).getTipo());
        assertEquals("admin", historial.get(0).getUsername());
    }

    @Test
    void registrarAccionEHistorialSonDeLaEmpresaDelContexto() {
        comoAdmin(a, "ROLE_ADMIN");
        auditoria.registrarAccion(TipoEventoAuditoria.MODIFICACION, EntidadAuditoria.MOVIMIENTO_CONTABLE, 7L,
                "M-7", Map.of("concepto", CambioCampo.de("x", "y")));
        TenantContext.setCurrentTenant(b);
        auditoria.registrarAccion(TipoEventoAuditoria.ALTA, EntidadAuditoria.MOVIMIENTO_CONTABLE, 7L, "M-7", null);

        assertEquals(1, auditoria.historial(EntidadAuditoria.MOVIMIENTO_CONTABLE, 7L).size());
        TenantContext.setCurrentTenant(a);
        List<AuditoriaEventoVista> deA = auditoria.historial(EntidadAuditoria.MOVIMIENTO_CONTABLE, 7L);
        assertEquals(1, deA.size());
        assertEquals("MODIFICACION", deA.get(0).getTipo());
        assertEquals("y", deA.get(0).getCambios().get(0).getDespues());
    }
}
