package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.CorreoEnvio;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.ResultadoCorreo;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import com.bolsadeideas.springboot.app.models.service.TipoCorreo;
import org.hibernate.Session;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import javax.persistence.EntityManager;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** P-145 1b: registro de envíos de correo, aislamiento por empresa y datos sensibles. */
@DataJpaTest
class CorreoEnvioJpaTest {
    @Autowired EmpresaRepository empresas;
    @Autowired CorreoEnvioRepository envios;
    @Autowired EntityManager em;
    @MockBean IUploadFileService uploadFileService;

    private Empresa empresa(String nombre) {
        Empresa e = new Empresa(); e.setNombre(nombre);
        return empresas.save(e);
    }

    private CorreoEnvio guardar(Empresa e, String destino, ResultadoCorreo r, long fechaMs) {
        CorreoEnvio c = CorreoEnvio.registrar(e, TipoCorreo.ACTIVACION, destino, r, null);
        c.setFecha(new Date(fechaMs));
        return envios.save(c);
    }

    @Test
    void cadaEmpresaSoloVeSusEnviosPaginadosYOrdenados() {
        Empresa a = empresa("Taller A");
        Empresa b = empresa("Taller B");
        Empresa vacia = empresa("Taller C");
        guardar(a, "uno@a.es", ResultadoCorreo.ENVIADO, 1_000);
        guardar(a, "dos@a.es", ResultadoCorreo.ERROR, 3_000);
        guardar(a, "tres@a.es", ResultadoCorreo.SIN_CONFIGURAR, 2_000);
        guardar(b, "otro@b.es", ResultadoCorreo.ENVIADO, 5_000);
        guardar(null, "plataforma@x.es", ResultadoCorreo.ENVIADO, 4_000);
        em.flush(); em.clear();

        Page<CorreoEnvio> p0 = envios.findByEmpresaId(a.getId(), PageRequest.of(0, 2));
        assertEquals(3, p0.getTotalElements());
        assertEquals(2, p0.getContent().size());
        assertEquals("d***@a.es", p0.getContent().get(0).getDestinatario());
        assertEquals("t***@a.es", p0.getContent().get(1).getDestinatario());
        Page<CorreoEnvio> p1 = envios.findByEmpresaId(a.getId(), PageRequest.of(1, 2));
        assertEquals(1, p1.getContent().size());
        assertEquals("u***@a.es", p1.getContent().get(0).getDestinatario());
        assertTrue(p0.getContent().stream().allMatch(c -> c.getEmpresa().getId().equals(a.getId())));

        Page<CorreoEnvio> deB = envios.findByEmpresaId(b.getId(), PageRequest.of(0, 10));
        assertEquals(1, deB.getTotalElements());
        assertEquals("o***@b.es", deB.getContent().get(0).getDestinatario());

        assertTrue(envios.findByEmpresaId(vacia.getId(), PageRequest.of(0, 10)).isEmpty());
        assertTrue(envios.findTop50ByEmpresaIdOrderByFechaDescIdDesc(vacia.getId()).isEmpty());
        List<CorreoEnvio> top = envios.findTop50ByEmpresaIdOrderByFechaDescIdDesc(a.getId());
        assertEquals(3, top.size());
        assertEquals(ResultadoCorreo.ERROR, top.get(0).getResultado());

        Page<CorreoEnvio> plataforma = envios.findDePlataforma(PageRequest.of(0, 10));
        assertEquals(1, plataforma.getTotalElements());
        assertNull(plataforma.getContent().get(0).getEmpresa());
    }

    @Test
    void elFiltroDeTenantOcultaLosEnviosDeOtrasEmpresasYLosDePlataforma() {
        Empresa a = empresa("Filtro A");
        Empresa b = empresa("Filtro B");
        guardar(a, "a@a.es", ResultadoCorreo.ENVIADO, 1_000);
        guardar(b, "b@b.es", ResultadoCorreo.ENVIADO, 2_000);
        guardar(null, "p@p.es", ResultadoCorreo.ERROR, 3_000);
        em.flush(); em.clear();

        Session session = em.unwrap(Session.class);
        session.enableFilter("tenantFilter").setParameter("tenantId", a.getId());
        try {
            List<CorreoEnvio> visibles = envios.findAll();
            assertEquals(1, visibles.size());
            assertEquals("a***@a.es", visibles.get(0).getDestinatario());
        } finally {
            session.disableFilter("tenantFilter");
        }
    }

    @Test
    void noGuardaDestinatarioEnClaroNiTokensEnlacesOContrasenas() {
        Empresa a = empresa("Taller sensible");
        String error = "javax.mail.AuthenticationFailedException: 535 fallo password=Secreta123 al enviar "
                + "https://app.example.test/activar-cuenta?token=abcDEF123456 token: XYZ987";
        CorreoEnvio c = envios.saveAndFlush(CorreoEnvio.registrar(a, TipoCorreo.ACTIVACION,
                "  juan.perez@taller.es ", ResultadoCorreo.ERROR, error));
        em.clear();

        CorreoEnvio leido = envios.findById(c.getId()).orElseThrow();
        assertEquals("j***@taller.es", leido.getDestinatario());
        assertNotNull(leido.getFecha());
        assertEquals(TipoCorreo.ACTIVACION, leido.getTipo());
        assertTrue(leido.getError().startsWith("javax.mail.AuthenticationFailedException: 535"));
        assertFalse(leido.getError().contains("Secreta123"));
        assertFalse(leido.getError().contains("abcDEF123456"));
        assertFalse(leido.getError().contains("XYZ987"));
        assertFalse(leido.getError().contains("http"));

        CorreoEnvio largo = envios.saveAndFlush(CorreoEnvio.registrar(a, TipoCorreo.ACTIVACION, "x@y.es",
                ResultadoCorreo.ERROR, "E".repeat(1000)));
        assertEquals(CorreoEnvio.ERROR_MAX, largo.getError().length());
    }

    @Test
    void enmascarar() {
        assertNull(CorreoEnvio.enmascarar(null));
        assertNull(CorreoEnvio.enmascarar(" "));
        assertEquals("***", CorreoEnvio.enmascarar("sinarroba"));
        assertEquals("***", CorreoEnvio.enmascarar("@dominio.es"));
        assertEquals("a***@b.c", CorreoEnvio.enmascarar("a@b.c"));
    }
}
