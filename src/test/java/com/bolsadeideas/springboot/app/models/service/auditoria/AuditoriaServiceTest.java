package com.bolsadeideas.springboot.app.models.service.auditoria;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.bolsadeideas.springboot.app.models.dao.AuditoriaEventoRepository;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.AuditoriaEvento;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.EntidadAuditoria;
import com.bolsadeideas.springboot.app.models.entity.TipoEventoAuditoria;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.service.CustomUserDetails;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** P-120 D3: el fallo de la auditoría no rompe nada, cola acotada, hilo propio y empresa del contexto. */
class AuditoriaServiceTest {

    private final AuditoriaEventoRepository repo = mock(AuditoriaEventoRepository.class);
    private final UserRepository usuarios = mock(UserRepository.class);
    private final EmpresaRepository empresas = mock(EmpresaRepository.class);

    private AuditoriaService servicio(AuditoriaEjecutor ejecutor) {
        return new AuditoriaService(repo, usuarios, empresas, ejecutor, "company");
    }

    @AfterEach
    void limpiar() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    private static DatosSolicitud datos(String ip) {
        MockHttpServletRequest r = new MockHttpServletRequest("POST", "/login");
        r.setRemoteAddr(ip);
        return DatosSolicitud.de(r);
    }

    private static User usuario(long id, long empresaId, String username, boolean activo) {
        Empresa e = new Empresa();
        e.setId(empresaId);
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setNombre("Nombre");
        u.setEmpresa(e);
        u.setActive(activo);
        return u;
    }

    /** Captura los eventos de log de una clase (Logback). */
    private static final class Captura implements AutoCloseable {
        final Logger logger;
        final ListAppender<ILoggingEvent> appender = new ListAppender<>();

        Captura(Class<?> clase) {
            logger = (Logger) LoggerFactory.getLogger(clase);
            appender.start();
            logger.addAppender(appender);
        }

        List<ILoggingEvent> de(Level nivel) {
            List<ILoggingEvent> l = new ArrayList<>();
            for (ILoggingEvent e : appender.list) {
                if (e.getLevel() == nivel) {
                    l.add(e);
                }
            }
            return l;
        }

        @Override
        public void close() {
            logger.detachAppender(appender);
        }
    }

    @Test
    void siElGuardadoFallaNoSePropagaYQuedaUnErrorSinDatosPersonales() {
        when(usuarios.findByUsernameWithEmpresa("pepe.garcia")).thenReturn(usuario(5, 9, "pepe.garcia", true));
        when(repo.save(any())).thenThrow(new IllegalStateException("BD caída"));
        AuditoriaService s = servicio(AuditoriaEjecutor.sincrono());
        try (Captura log = new Captura(AuditoriaService.class)) {
            assertDoesNotThrow(() -> s.registrarAcceso(TipoEventoAuditoria.LOGIN_FALLIDO, datos("198.51.100.1"),
                    "pepe.garcia", MotivoAuditoria.CREDENCIALES.name()));
            List<ILoggingEvent> errores = log.de(Level.ERROR);
            assertEquals(1, errores.size());
            assertNotNull(errores.get(0).getThrowableProxy());
            String mensaje = errores.get(0).getFormattedMessage();
            assertTrue(mensaje.contains("LOGIN_FALLIDO"), mensaje);
            assertFalse(mensaje.contains("pepe"), mensaje);
            assertFalse(mensaje.contains("198.51.100.1"), mensaje);
        }
    }

    @Test
    void registrarAccionNoLanzaNiConDatosInvalidos() {
        AuditoriaService s = servicio(AuditoriaEjecutor.sincrono());
        assertDoesNotThrow(() -> s.registrarAccion(TipoEventoAuditoria.LOGIN_OK, EntidadAuditoria.PEDIDO, 1, null, null));
        verifyNoInteractions(repo);
    }

    @Test
    void colaLlenaDescartaYAvisa() throws Exception {
        AuditoriaEjecutor ejecutor = AuditoriaEjecutor.asincrono(1);
        CountDownLatch bloqueo = new CountDownLatch(1);
        CountDownLatch empezado = new CountDownLatch(1);
        try (Captura log = new Captura(AuditoriaEjecutor.class)) {
            ejecutor.ejecutar(() -> {
                empezado.countDown();
                try {
                    bloqueo.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            assertTrue(empezado.await(5, TimeUnit.SECONDS));
            ejecutor.ejecutar(() -> { });       // ocupa la cola (capacidad 1)
            assertDoesNotThrow(() -> ejecutor.ejecutar(() -> { }));   // descartado
            assertDoesNotThrow(() -> ejecutor.ejecutar(() -> { }));   // descartado, sin segundo aviso
            assertEquals(2, ejecutor.getDescartados());
            List<ILoggingEvent> avisos = log.de(Level.WARN);
            assertEquals(1, avisos.size(), "como mucho un aviso por minuto");
            assertTrue(avisos.get(0).getFormattedMessage().contains("cola llena"));
        } finally {
            bloqueo.countDown();
            ejecutor.cerrar();
        }
    }

    @Test
    void elGuardadoOcurreEnElHiloAuditoria() throws Exception {
        AuditoriaEjecutor ejecutor = AuditoriaEjecutor.asincrono();
        CountDownLatch guardado = new CountDownLatch(1);
        List<String> hilos = new ArrayList<>();
        when(repo.save(any())).thenAnswer(inv -> {
            hilos.add(Thread.currentThread().getName());
            guardado.countDown();
            return inv.getArgument(0);
        });
        try {
            servicio(ejecutor).registrarAcceso(TipoEventoAuditoria.LOGIN_FALLIDO, datos("198.51.100.2"), "x", "OTRO");
            assertTrue(guardado.await(5, TimeUnit.SECONDS));
            assertEquals(List.of(AuditoriaEjecutor.NOMBRE_HILO), hilos);
            assertNotEquals(AuditoriaEjecutor.NOMBRE_HILO, Thread.currentThread().getName());
        } finally {
            ejecutor.cerrar();
        }
    }

    @Test
    void loginFallidoDeUsuarioInexistenteQuedaSinUsuarioNiEmpresa() {
        AuditoriaService s = servicio(AuditoriaEjecutor.sincrono());
        s.registrarAcceso(TipoEventoAuditoria.LOGIN_FALLIDO, datos("198.51.100.3"), "MiClave123", "CREDENCIALES");
        ArgumentCaptor<AuditoriaEvento> c = ArgumentCaptor.forClass(AuditoriaEvento.class);
        verify(repo).save(c.capture());
        assertNull(c.getValue().getUsername());
        assertNull(c.getValue().getUsuarioId());
        assertNull(c.getValue().getEmpresaId());
        assertEquals("198.51.100.3", c.getValue().getIp());
    }

    @Test
    void registrarAccionTomaUsuarioYEmpresaDelContextoYOcultaCamposSensibles() {
        TenantContext.setCurrentTenant(7L);
        CustomUserDetails principal = new CustomUserDetails("ana", "x", true, true, true, true,
                AuthorityUtils.createAuthorityList("ROLE_ADMIN"), 7L, "Taller", "Ana", "Pérez");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        when(usuarios.findByUsernameWithEmpresa("ana")).thenReturn(usuario(3, 7, "ana", true));

        servicio(AuditoriaEjecutor.sincrono()).registrarAccion(TipoEventoAuditoria.MODIFICACION,
                EntidadAuditoria.MOVIMIENTO_CONTABLE, 42L, "AS-2026-0042",
                Map.of("importe", CambioCampo.de("10.00", "12.50"), "apiKey", CambioCampo.de("k1", "k2")));

        ArgumentCaptor<AuditoriaEvento> c = ArgumentCaptor.forClass(AuditoriaEvento.class);
        verify(repo).save(c.capture());
        AuditoriaEvento e = c.getValue();
        assertEquals(7L, e.getEmpresaId());
        assertEquals(3L, e.getUsuarioId());
        assertEquals("ana", e.getUsername());
        assertEquals("Ana Pérez", e.getUsuarioNombre());
        assertEquals(EntidadAuditoria.MOVIMIENTO_CONTABLE, e.getEntidad());
        assertEquals("42", e.getEntidadId());
        assertEquals("AS-2026-0042", e.getEntidadRef());
        assertTrue(e.getDetalle().contains("\"despues\":\"12.50\""));
        assertFalse(e.getDetalle().contains("k1"));
        assertFalse(e.getDetalle().contains("k2"));
    }

    @Test
    void registrarAccionSinUsuarioEsSistemaConEmpresaExplicita() {
        servicio(AuditoriaEjecutor.sincrono()).registrarAccion(TipoEventoAuditoria.ENVIO, EntidadAuditoria.GESTOR,
                1L, null, null, 4L);
        ArgumentCaptor<AuditoriaEvento> c = ArgumentCaptor.forClass(AuditoriaEvento.class);
        verify(repo).save(c.capture());
        assertEquals("sistema", c.getValue().getUsername());
        assertEquals(4L, c.getValue().getEmpresaId());
        verifyNoInteractions(usuarios);
    }

    @Test
    @SuppressWarnings("unchecked")
    void buscarEmpresaIgnoraLaEmpresaDelFiltro() {
        TenantContext.setCurrentTenant(1L);
        when(repo.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());
        FiltroAuditoria f = new FiltroAuditoria();
        f.setEmpresaId(2L);
        f.setSinEmpresa(true);
        servicio(AuditoriaEjecutor.sincrono()).buscarEmpresa(f, PageRequest.of(0, 10));
        assertNull(f.getEmpresaId());
        assertFalse(f.isSinEmpresa());
        ArgumentCaptor<Pageable> p = ArgumentCaptor.forClass(Pageable.class);
        verify(repo).findAll(any(Specification.class), p.capture());
        assertEquals(AuditoriaService.TAMANO_PAGINA, p.getValue().getPageSize());
    }

    @Test
    void sinEmpresaEnElContextoSeDeniega() {
        AuditoriaService s = servicio(AuditoriaEjecutor.sincrono());
        assertThrows(AccessDeniedException.class, () -> s.buscarEmpresa(new FiltroAuditoria(), PageRequest.of(0, 50)));
        assertThrows(AccessDeniedException.class, () -> s.historial(EntidadAuditoria.PEDIDO, 1L));
        assertThrows(AccessDeniedException.class, s::usuariosDeMiEmpresa);
    }

    @Test
    void buscarGlobalSoloParaSuperadmin() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("a", null,
                AuthorityUtils.createAuthorityList("ROLE_ADMIN")));
        AuditoriaService s = servicio(AuditoriaEjecutor.sincrono());
        assertThrows(AccessDeniedException.class, () -> s.buscarGlobal(new FiltroAuditoria(), PageRequest.of(0, 50)));
        assertThrows(AccessDeniedException.class, () -> s.usuariosDeEmpresa(1L));
        assertThrows(AccessDeniedException.class, s::empresasParaFiltro);
    }

    @Test
    void normalizarRangoDeFechas() {
        AuditoriaService s = servicio(AuditoriaEjecutor.sincrono());
        LocalDate hoy = LocalDate.of(2026, 12, 11);
        FiltroAuditoria porDefecto = new FiltroAuditoria();
        assertFalse(s.normalizar(porDefecto, hoy));
        assertEquals(hoy, porDefecto.getHasta());
        assertEquals(LocalDate.of(2026, 12, 5), porDefecto.getDesde());

        FiltroAuditoria largo = new FiltroAuditoria();
        largo.setDesde(LocalDate.of(2020, 1, 1));
        largo.setHasta(hoy);
        assertTrue(s.normalizar(largo, hoy));
        assertEquals(hoy.minusDays(365), largo.getDesde());

        FiltroAuditoria invertido = new FiltroAuditoria();
        invertido.setDesde(LocalDate.of(2026, 12, 10));
        invertido.setHasta(LocalDate.of(2026, 12, 1));
        assertFalse(s.normalizar(invertido, hoy));
        assertEquals(LocalDate.of(2026, 12, 1), invertido.getDesde());
        assertEquals(LocalDate.of(2026, 12, 10), invertido.getHasta());
    }

    @Test
    void vistaMuestraHoraDeMadridYDetalleComoLineas() {
        AuditoriaEvento e = AuditoriaEvento.builder()
                .tipo(TipoEventoAuditoria.LOGIN_FALLIDO).motivo("CREDENCIALES")
                .fecha(java.time.Instant.parse("2026-07-01T10:00:00Z"))
                .detalle("{\"estado\":{\"antes\":\"A\",\"despues\":\"<script>\"}}")
                .build();
        AuditoriaEventoVista v = AuditoriaEventoVista.de(e);
        assertEquals("01/07/2026 12:00:00", v.getFechaTexto());
        assertEquals("Desconocido", v.getUsuarioTexto());
        assertEquals("Entrada fallida (Usuario o contraseña incorrectos)", v.getEventoTexto());
        assertEquals(1, v.getCambios().size());
        assertEquals("<script>", v.getCambios().get(0).getDespues());
        assertEquals(1, AuditoriaEventoVista.lineas("{no es json").size());
        assertTrue(new PageImpl<>(List.of(v)).hasContent());
    }
}
