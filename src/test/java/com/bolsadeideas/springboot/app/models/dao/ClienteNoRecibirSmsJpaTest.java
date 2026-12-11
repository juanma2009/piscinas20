package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import javax.persistence.EntityManager;

import static org.junit.jupiter.api.Assertions.*;

/** P-126 fase 2: columna clientes.no_recibir_sms (NOT NULL, por defecto false). */
@DataJpaTest
class ClienteNoRecibirSmsJpaTest {
    @Autowired EmpresaRepository empresas;
    @Autowired IClienteDao clientes;
    @Autowired EntityManager em;
    @MockBean IUploadFileService uploadFileService;

    private Empresa empresa(String nombre) {
        Empresa e = new Empresa(); e.setNombre(nombre);
        return empresas.save(e);
    }

    private Cliente cliente(Empresa e, String nombre) {
        Cliente c = new Cliente();
        c.setNombre(nombre);
        c.setApellido("Prueba");
        c.setEmail(nombre.toLowerCase() + "@example.com");
        c.setEmpresa(e);
        return c;
    }

    @Test
    void porDefectoElClienteRecibeSms() {
        Cliente c = clientes.save(cliente(empresa("Taller A"), "Ana"));
        em.flush(); em.clear();
        assertFalse(clientes.findById(c.getId()).orElseThrow().isNoRecibirSms());
    }

    @Test
    void seGuardaYSeDesmarcaLaCasilla() {
        Empresa a = empresa("Taller A");
        Cliente c = cliente(a, "Berta");
        c.setNoRecibirSms(true);
        c = clientes.save(c);
        em.flush(); em.clear();

        Cliente leido = clientes.findByIdAndEmpresaId(c.getId(), a.getId()).orElseThrow();
        assertTrue(leido.isNoRecibirSms());
        leido.setNoRecibirSms(false);
        clientes.save(leido);
        em.flush(); em.clear();
        assertFalse(clientes.findById(c.getId()).orElseThrow().isNoRecibirSms());
    }

    @Test
    void laColumnaTomaFalsePorDefectoEnFilasInsertadasSinElla() {
        Empresa a = empresa("Taller SQL");
        em.flush();
        // Simula una fila antigua insertada sin la columna: el DEFAULT false de la BD la rellena.
        em.createNativeQuery("INSERT INTO clientes (nombre, apellido, email, empresa_id) VALUES ('Carlos', 'Antiguo', 'carlos@example.com', ?1)")
                .setParameter(1, a.getId())
                .executeUpdate();
        em.clear();
        Cliente antiguo = clientes.findByEmpresaId(a.getId()).get(0);
        assertFalse(antiguo.isNoRecibirSms());
    }

    @Test
    void laCasillaDeUnaEmpresaNoAfectaALaOtra() {
        Empresa a = empresa("Taller A");
        Empresa b = empresa("Taller B");
        Cliente deA = cliente(a, "Dora");
        deA.setNoRecibirSms(true);
        deA = clientes.save(deA);
        Cliente deB = clientes.save(cliente(b, "Elena"));
        em.flush(); em.clear();

        assertTrue(clientes.findByIdAndEmpresaId(deA.getId(), b.getId()).isEmpty());
        assertEquals(1, clientes.findByEmpresaId(b.getId()).size());
        assertFalse(clientes.findByEmpresaId(b.getId()).get(0).isNoRecibirSms());
        assertTrue(clientes.findByEmpresaId(a.getId()).get(0).isNoRecibirSms());
        assertEquals(deB.getId(), clientes.findByEmpresaId(b.getId()).get(0).getId());
    }
}
