package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.AuditoriaEvento;
import com.bolsadeideas.springboot.app.models.entity.CategoriaAuditoria;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.EntidadAuditoria;
import com.bolsadeideas.springboot.app.models.entity.SeccionAuditoria;
import com.bolsadeideas.springboot.app.models.entity.TipoEventoAuditoria;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import org.hibernate.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;

import javax.persistence.EntityManager;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** P-120 F1: tabla auditoria_eventos de solo inserción, filtros y aislamiento por empresa. */
@DataJpaTest
class AuditoriaEventoJpaTest {
    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    @Autowired EmpresaRepository empresas;
    @Autowired AuditoriaEventoRepository auditoria;
    @Autowired EntityManager em;
    @MockBean IUploadFileService uploadFileService;

    Long a;
    Long b;

    @BeforeEach
    void datos() {
        a = empresa("Taller A");
        b = empresa("Taller B");
    }

    @Test
    void guardaYLeeTodasLasColumnas() {
        AuditoriaEvento guardado = auditoria.save(AuditoriaEvento.builder()
                .fecha(T0).empresaId(a).usuarioId(7L).username("ana").usuarioNombre("Ana López")
                .tipo(TipoEventoAuditoria.LOGIN_FALLIDO).motivo("CREDENCIALES")
                .seccion(SeccionAuditoria.FACTURAS).entidad(EntidadAuditoria.FACTURA).entidadId("15")
                .entidadRef("F-2026-000015").detalle("{\"canal\":\"EMAIL\"}").ruta("/login").metodoHttp("POST")
                .ip("2001:db8::1").userAgent("Mozilla/5.0").sesionRef("0123456789abcdef").instancia("company")
                .build());
        em.flush();
        em.clear();

        AuditoriaEvento e = auditoria.findByIdAndEmpresaId(guardado.getId(), a).orElseThrow(AssertionError::new);
        assertEquals(T0, e.getFecha());
        assertEquals(a, e.getEmpresaId());
        assertEquals(7L, e.getUsuarioId());
        assertEquals("ana", e.getUsername());
        assertEquals("Ana López", e.getUsuarioNombre());
        assertEquals(CategoriaAuditoria.ACCESO, e.getCategoria());
        assertEquals(TipoEventoAuditoria.LOGIN_FALLIDO, e.getTipo());
        assertEquals("CREDENCIALES", e.getMotivo());
        assertEquals(SeccionAuditoria.FACTURAS, e.getSeccion());
        assertEquals(EntidadAuditoria.FACTURA, e.getEntidad());
        assertEquals("15", e.getEntidadId());
        assertEquals("F-2026-000015", e.getEntidadRef());
        assertEquals("{\"canal\":\"EMAIL\"}", e.getDetalle());
        assertEquals("/login", e.getRuta());
        assertEquals("POST", e.getMetodoHttp());
        assertEquals("2001:db8::1", e.getIp());
        assertEquals("Mozilla/5.0", e.getUserAgent());
        assertEquals("0123456789abcdef", e.getSesionRef());
        assertEquals("company", e.getInstancia());

        // De otra empresa no se encuentra.
        assertTrue(auditoria.findByIdAndEmpresaId(guardado.getId(), b).isEmpty());
        assertTrue(auditoria.findByIdAndEmpresaId(guardado.getId(), null).isEmpty());
    }

    @Test
    void sinFechaUsaElInstanteDelGuardadoYCategoriaSaleDelTipo() {
        Instant antes = Instant.now().minusSeconds(1);
        AuditoriaEvento e = auditoria.save(AuditoriaEvento.builder().tipo(TipoEventoAuditoria.ALTA).build());
        em.flush();
        assertNotNull(e.getFecha());
        assertFalse(e.getFecha().isBefore(antes));
        assertEquals(CategoriaAuditoria.ACCION, e.getCategoria());
        assertNull(e.getEmpresaId());

        assertThrows(IllegalArgumentException.class, () -> AuditoriaEvento.builder().build());
        assertThrows(IllegalArgumentException.class, () -> AuditoriaEvento.builder()
                .tipo(TipoEventoAuditoria.LOGIN_OK).categoria(CategoriaAuditoria.ACCION).build());
        for (TipoEventoAuditoria t : TipoEventoAuditoria.values()) {
            assertNotNull(t.getCategoria(), t.name());
            assertTrue(t.name().length() <= 40, t.name());
        }
    }

    @Test
    void filtrarEmpresaSoloDevuelveLaPropiaYPagina() {
        AuditoriaEvento a1 = guardar(a, 1L, TipoEventoAuditoria.LOGIN_OK, null, T0);
        AuditoriaEvento a2 = guardar(a, 2L, TipoEventoAuditoria.LOGIN_FALLIDO, null, T0.plus(1, ChronoUnit.HOURS));
        AuditoriaEvento a3 = guardar(a, 1L, TipoEventoAuditoria.ALTA, SeccionAuditoria.TRABAJOS, T0.plus(2, ChronoUnit.DAYS));
        guardar(b, 3L, TipoEventoAuditoria.LOGIN_OK, null, T0.plus(1, ChronoUnit.MINUTES));
        guardar(null, null, TipoEventoAuditoria.LOGIN_FALLIDO, null, T0.plus(2, ChronoUnit.MINUTES));
        em.flush();
        em.clear();

        // Más recientes primero; solo la empresa A.
        assertEquals(List.of(a3.getId(), a2.getId(), a1.getId()),
                ids(AuditoriaSpecs.filtrarEmpresa(a, null, null, null, null, null, null)));
        Page<AuditoriaEvento> pagina = auditoria.findAll(
                AuditoriaSpecs.filtrarEmpresa(a, null, null, null, null, null, null), PageRequest.of(0, 2, AuditoriaSpecs.ORDEN));
        assertEquals(3, pagina.getTotalElements());
        assertEquals(2, pagina.getTotalPages());
        assertEquals(List.of(a3.getId(), a2.getId()), pagina.map(AuditoriaEvento::getId).getContent());

        // Filtros combinables.
        assertEquals(List.of(a3.getId(), a1.getId()),
                ids(AuditoriaSpecs.filtrarEmpresa(a, 1L, null, null, null, null, null)));
        assertEquals(List.of(a2.getId(), a1.getId()),
                ids(AuditoriaSpecs.filtrarEmpresa(a, null, null, null, CategoriaAuditoria.ACCESO, null, null)));
        assertEquals(List.of(a1.getId()),
                ids(AuditoriaSpecs.filtrarEmpresa(a, 1L, null, null, CategoriaAuditoria.ACCESO, TipoEventoAuditoria.LOGIN_OK, null)));
        assertEquals(List.of(a3.getId()),
                ids(AuditoriaSpecs.filtrarEmpresa(a, null, null, null, null, null, SeccionAuditoria.TRABAJOS)));
        // desde inclusive, hasta exclusive.
        assertEquals(List.of(a2.getId(), a1.getId()),
                ids(AuditoriaSpecs.filtrarEmpresa(a, null, T0, T0.plus(1, ChronoUnit.DAYS), null, null, null)));
        assertEquals(List.of(a1.getId()),
                ids(AuditoriaSpecs.filtrarEmpresa(a, null, T0, T0.plus(1, ChronoUnit.HOURS), null, null, null)));
        // El usuario de otra empresa no devuelve nada aunque se pase su id.
        assertTrue(ids(AuditoriaSpecs.filtrarEmpresa(a, 3L, null, null, null, null, null)).isEmpty());

        assertThrows(IllegalArgumentException.class,
                () -> AuditoriaSpecs.filtrarEmpresa(null, null, null, null, null, null, null));
    }

    @Test
    void filtrarGlobalDevuelveTodasYSinEmpresa() {
        AuditoriaEvento deA = guardar(a, 1L, TipoEventoAuditoria.LOGIN_OK, null, T0);
        AuditoriaEvento deB = guardar(b, 3L, TipoEventoAuditoria.LOGIN_OK, null, T0.plusSeconds(10));
        AuditoriaEvento sin = guardar(null, null, TipoEventoAuditoria.LOGIN_FALLIDO, null, T0.plusSeconds(20));
        em.flush();
        em.clear();

        assertEquals(List.of(sin.getId(), deB.getId(), deA.getId()),
                ids(AuditoriaSpecs.filtrarGlobal(null, false, null, null, null, null, null, null)));
        assertEquals(List.of(deB.getId()),
                ids(AuditoriaSpecs.filtrarGlobal(b, false, null, null, null, null, null, null)));
        assertEquals(List.of(sin.getId()),
                ids(AuditoriaSpecs.filtrarGlobal(null, true, null, null, null, null, null, null)));
        // "Sin empresa" tiene prioridad sobre el id.
        assertEquals(List.of(sin.getId()),
                ids(AuditoriaSpecs.filtrarGlobal(a, true, null, null, null, null, null, null)));
        assertEquals(List.of(deB.getId(), deA.getId()),
                ids(AuditoriaSpecs.filtrarGlobal(null, false, null, null, null, null, TipoEventoAuditoria.LOGIN_OK, null)));
    }

    @Test
    void elFiltroDeHibernateDeLaEmpresaTambienSeAplica() {
        AuditoriaEvento deA = guardar(a, 1L, TipoEventoAuditoria.LOGIN_OK, null, T0);
        guardar(b, 3L, TipoEventoAuditoria.LOGIN_OK, null, T0.plusSeconds(10));
        guardar(null, null, TipoEventoAuditoria.LOGIN_FALLIDO, null, T0.plusSeconds(20));
        em.flush();
        em.clear();

        Session sesion = em.unwrap(Session.class);
        sesion.enableFilter("tenantFilter").setParameter("tenantId", a);
        try {
            assertEquals(List.of(deA.getId()),
                    ids(AuditoriaSpecs.filtrarGlobal(null, false, null, null, null, null, null, null)));
        } finally {
            sesion.disableFilter("tenantFilter");
        }
    }

    @Test
    void historialEsPorEmpresaYEntidad() {
        AuditoriaEvento alta = auditoria.save(accion(a, TipoEventoAuditoria.ALTA, EntidadAuditoria.MOVIMIENTO_CONTABLE, "5", T0));
        AuditoriaEvento mod = auditoria.save(accion(a, TipoEventoAuditoria.MODIFICACION, EntidadAuditoria.MOVIMIENTO_CONTABLE, "5", T0.plusSeconds(60)));
        auditoria.save(accion(a, TipoEventoAuditoria.ALTA, EntidadAuditoria.MOVIMIENTO_CONTABLE, "6", T0));
        auditoria.save(accion(a, TipoEventoAuditoria.ALTA, EntidadAuditoria.FACTURA, "5", T0));
        auditoria.save(accion(b, TipoEventoAuditoria.ALTA, EntidadAuditoria.MOVIMIENTO_CONTABLE, "5", T0));
        em.flush();
        em.clear();

        assertEquals(List.of(mod.getId(), alta.getId()),
                auditoria.historial(a, EntidadAuditoria.MOVIMIENTO_CONTABLE, "5").stream()
                        .map(AuditoriaEvento::getId).collect(Collectors.toList()));
        assertEquals(1, auditoria.historial(b, EntidadAuditoria.MOVIMIENTO_CONTABLE, "5").size());
        assertTrue(auditoria.historial(null, EntidadAuditoria.MOVIMIENTO_CONTABLE, "5").isEmpty());
    }

    @Test
    void elRepositorioNoTieneMetodosDeBorrarNiModificar() {
        List<String> prohibidos = Arrays.stream(AuditoriaEventoRepository.class.getMethods())
                .map(Method::getName)
                .filter(n -> {
                    String m = n.toLowerCase(Locale.ROOT);
                    return m.startsWith("delete") || m.startsWith("remove") || m.startsWith("update")
                            || m.startsWith("modify") || m.startsWith("purge") || m.contains("truncate");
                })
                .collect(Collectors.toList());
        assertTrue(prohibidos.isEmpty(), "Métodos prohibidos: " + prohibidos);
        assertFalse(org.springframework.data.repository.CrudRepository.class.isAssignableFrom(AuditoriaEventoRepository.class));
    }

    @Test
    void laEntidadNoTieneSettersPublicos() {
        List<String> setters = Arrays.stream(AuditoriaEvento.class.getMethods())
                .filter(m -> m.getName().startsWith("set") && Modifier.isPublic(m.getModifiers()))
                .map(Method::getName).collect(Collectors.toList());
        assertTrue(setters.isEmpty(), "Setters públicos: " + setters);
    }

    @Test
    void cambiarUnEventoCargadoYHacerFlushNoCambiaLaFila() throws Exception {
        AuditoriaEvento e = guardar(a, 1L, TipoEventoAuditoria.LOGIN_OK, null, T0);
        em.flush();
        em.clear();

        AuditoriaEvento cargado = auditoria.findByIdAndEmpresaId(e.getId(), a).orElseThrow(AssertionError::new);
        poner(cargado, "username", "manipulado");
        poner(cargado, "empresaId", b);
        poner(cargado, "tipo", TipoEventoAuditoria.LOGOUT);
        em.flush();
        // Volver a guardarlo tampoco lo cambia.
        auditoria.save(cargado);
        em.flush();
        em.clear();

        AuditoriaEvento releido = auditoria.findByIdAndEmpresaId(e.getId(), a).orElseThrow(AssertionError::new);
        assertEquals("u1", releido.getUsername());
        assertEquals(TipoEventoAuditoria.LOGIN_OK, releido.getTipo());
        assertTrue(auditoria.findByIdAndEmpresaId(e.getId(), b).isEmpty());
    }

    private static void poner(Object objeto, String campo, Object valor) throws Exception {
        Field f = AuditoriaEvento.class.getDeclaredField(campo);
        f.setAccessible(true);
        f.set(objeto, valor);
    }

    private List<Long> ids(Specification<AuditoriaEvento> spec) {
        return auditoria.findAll(spec, AuditoriaSpecs.ORDEN).stream()
                .map(AuditoriaEvento::getId).collect(Collectors.toList());
    }

    private AuditoriaEvento guardar(Long empresaId, Long usuarioId, TipoEventoAuditoria tipo,
                                    SeccionAuditoria seccion, Instant fecha) {
        return auditoria.save(AuditoriaEvento.builder()
                .empresaId(empresaId).usuarioId(usuarioId)
                .username(usuarioId == null ? null : "u" + usuarioId)
                .tipo(tipo).seccion(seccion).fecha(fecha).build());
    }

    private static AuditoriaEvento accion(Long empresaId, TipoEventoAuditoria tipo, EntidadAuditoria entidad,
                                          String entidadId, Instant fecha) {
        return AuditoriaEvento.builder().empresaId(empresaId).tipo(tipo).entidad(entidad).entidadId(entidadId)
                .fecha(fecha).build();
    }

    private Long empresa(String nombre) {
        Empresa e = new Empresa();
        e.setNombre(nombre);
        return empresas.save(e).getId();
    }
}
