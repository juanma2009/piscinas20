package com.bolsadeideas.springboot.app.models.service.tiendaonline;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.configuracion.MetalDao;
import com.bolsadeideas.springboot.app.models.dao.tiendaonline.TiendaJoyaFotoRepository;
import com.bolsadeideas.springboot.app.models.dao.tiendaonline.TiendaJoyaMetalRepository;
import com.bolsadeideas.springboot.app.models.dao.tiendaonline.TiendaJoyaRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.configuracion.Metal;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.*;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.PageRequest;

import javax.persistence.EntityManager;
import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
class TiendaJoyaRepositoryJpaTest {
    @Autowired EmpresaRepository empresas;
    @Autowired TiendaJoyaRepository joyas;
    @Autowired TiendaJoyaFotoRepository fotos;
    @Autowired TiendaJoyaMetalRepository metales;
    @Autowired MetalDao metalDao;
    @Autowired EntityManager em;
    @MockBean IUploadFileService uploadFileService;

    private Empresa empresa(String n) { Empresa e = new Empresa(); e.setNombre(n); return empresas.save(e); }

    private TiendaJoya joya(Empresa e, String ref, String nombre) {
        TiendaJoya j = new TiendaJoya();
        j.setEmpresa(e); j.setReferencia(ref); j.setNombre(nombre);
        j.setCategoria(CategoriaJoya.ANILLO); j.setPrecioBase(new BigDecimal("400.00"));
        return joyas.save(j);
    }

    @Test
    void joyasDeUnaEmpresaNoSeVenDesdeOtra() {
        Empresa a = empresa("A"); Empresa b = empresa("B");
        TiendaJoya ja = joya(a, "AN-001", "Solitario");
        TiendaJoyaFoto f = new TiendaJoyaFoto();
        f.setJoya(ja); f.setEmpresa(a); f.setUrl("https://x.test/1.jpg"); f.setPublicId("p1"); f.setPrincipal(true);
        fotos.save(f);
        em.flush(); em.clear();

        assertTrue(joyas.findByIdAndEmpresaId(ja.getId(), b.getId()).isEmpty());
        assertTrue(joyas.findByIdAndEmpresaId(ja.getId(), a.getId()).isPresent());
        assertEquals(0, joyas.buscar(b.getId(), null, null, null, PageRequest.of(0, 10)).getTotalElements());
        assertEquals(1, joyas.buscar(a.getId(), CategoriaJoya.ANILLO, false, "solit", PageRequest.of(0, 10)).getTotalElements());
        assertEquals(1, joyas.buscar(a.getId(), null, null, "an-0", PageRequest.of(0, 10)).getTotalElements());
        assertTrue(joyas.findReferenciasByEmpresaIdAndPrefijo(b.getId(), "AN-").isEmpty());
        assertEquals(1, joyas.findReferenciasByEmpresaIdAndPrefijo(a.getId(), "AN-").size());
        assertTrue(fotos.findByIdAndJoyaIdAndEmpresaId(f.getId(), ja.getId(), b.getId()).isEmpty());
        assertTrue(fotos.findByJoyaIdAndEmpresaIdOrderByOrdenAsc(ja.getId(), b.getId()).isEmpty());
        assertEquals(1, fotos.countByJoyaId(ja.getId()));
    }

    @Test
    void referenciaUnicaPorEmpresaSinDistinguirMayusculas() {
        Empresa a = empresa("A"); Empresa b = empresa("B");
        TiendaJoya ja = joya(a, "AN-001", "Uno");
        joya(b, "AN-001", "Otro");
        em.flush(); em.clear();
        assertTrue(joyas.existsByEmpresaIdAndReferenciaIgnoreCase(a.getId(), "an-001"));
        assertFalse(joyas.existsByEmpresaIdAndReferenciaIgnoreCaseAndIdNot(a.getId(), "an-001", ja.getId()));
        assertFalse(joyas.existsByEmpresaIdAndReferenciaIgnoreCase(a.getId(), "AN-002"));
    }

    @Test
    void metalesAdmitidosSeBuscanYSeBorranPorMetal() {
        Empresa a = empresa("A");
        Metal oro = new Metal(); oro.setNombre("Oro"); oro.setEmpresa(a); oro = metalDao.save(oro);
        TiendaJoya j = joya(a, "AN-001", "Uno");
        TiendaJoyaMetal m = new TiendaJoyaMetal();
        m.setJoya(j); m.setMetal(oro); m.setSuplemento(new BigDecimal("150.00"));
        j.getMetales().add(m);
        TiendaJoyaMedida md = new TiendaJoyaMedida(); md.setJoya(j); md.setValor("12"); md.setOrden(0);
        j.getMedidas().add(md);
        joyas.save(j); em.flush(); em.clear();

        assertEquals(1, metales.findByMetalId(oro.getId()).size());
        assertEquals(1, metales.deleteByMetalId(oro.getId()));
        em.flush(); em.clear();
        assertTrue(metales.findByMetalId(oro.getId()).isEmpty());

        joyas.deleteById(j.getId()); em.flush();
        assertEquals(0, fotos.countByJoyaId(j.getId()));
    }
}
