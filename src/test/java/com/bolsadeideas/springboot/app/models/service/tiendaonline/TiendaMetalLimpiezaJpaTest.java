package com.bolsadeideas.springboot.app.models.service.tiendaonline;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.configuracion.MetalDao;
import com.bolsadeideas.springboot.app.models.dao.tiendaonline.TiendaJoyaMetalRepository;
import com.bolsadeideas.springboot.app.models.dao.tiendaonline.TiendaJoyaRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.configuracion.Metal;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.CategoriaJoya;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoya;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoyaMetal;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import com.bolsadeideas.springboot.app.models.service.configuracion.MetalService;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;

import javax.persistence.EntityManager;
import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Import({MetalService.class, TiendaMetalLimpiezaService.class})
class TiendaMetalLimpiezaJpaTest {

    @Autowired MetalService metalService;
    @Autowired EmpresaRepository empresas;
    @Autowired MetalDao metalDao;
    @Autowired TiendaJoyaRepository joyas;
    @Autowired TiendaJoyaMetalRepository metalesJoya;
    @Autowired EntityManager em;
    @MockBean IUploadFileService uploadFileService;

    @AfterEach
    void limpiar() { TenantContext.clear(); }

    private TiendaJoya joya(Empresa e, String ref, boolean publicada, Metal... metales) {
        TiendaJoya j = new TiendaJoya();
        j.setEmpresa(e); j.setReferencia(ref); j.setNombre(ref); j.setCategoria(CategoriaJoya.ANILLO);
        j.setPrecioBase(new BigDecimal("100")); j.setPublicada(publicada);
        for (Metal m : metales) {
            TiendaJoyaMetal tm = new TiendaJoyaMetal();
            tm.setJoya(j); tm.setMetal(m); tm.setSuplemento(BigDecimal.TEN);
            j.getMetales().add(tm);
        }
        return joyas.save(j);
    }

    @Test
    void borrarUnMetalAdmitidoLoQuitaYPasaABorradorSiQuedaSinMetales() {
        Empresa e = new Empresa(); e.setNombre("A"); e = empresas.save(e);
        Metal oro = new Metal(); oro.setEmpresa(e); oro.setNombre("Oro"); oro = metalDao.save(oro);
        Metal plata = new Metal(); plata.setEmpresa(e); plata.setNombre("Plata"); plata = metalDao.save(plata);
        TiendaJoya soloOro = joya(e, "AN-001", true, oro);
        TiendaJoya ambos = joya(e, "AN-002", true, oro, plata);
        em.flush(); em.clear();

        TenantContext.setCurrentTenant(e.getId());
        assertDoesNotThrow(() -> metalService.deleteById(metalDao.findByEmpresaId(TenantContext.getCurrentTenant())
                .stream().filter(m -> "Oro".equals(m.getNombre())).findFirst().orElseThrow().getId()));
        em.flush(); em.clear();

        assertTrue(metalDao.findByEmpresaId(e.getId()).stream().noneMatch(m -> "Oro".equals(m.getNombre())));
        TiendaJoya a = joyas.findByIdAndEmpresaId(soloOro.getId(), e.getId()).orElseThrow();
        assertTrue(a.getMetales().isEmpty());
        assertFalse(a.isPublicada());
        TiendaJoya b = joyas.findByIdAndEmpresaId(ambos.getId(), e.getId()).orElseThrow();
        assertEquals(1, b.getMetales().size());
        assertTrue(b.isPublicada());
    }

    @Test
    void borrarMetalDeOtraEmpresaNoHaceNada() {
        Empresa a = new Empresa(); a.setNombre("A"); a = empresas.save(a);
        Empresa b = new Empresa(); b.setNombre("B"); b = empresas.save(b);
        Metal oro = new Metal(); oro.setEmpresa(a); oro.setNombre("Oro"); oro = metalDao.save(oro);
        TiendaJoya j = joya(a, "AN-001", true, oro);
        em.flush(); em.clear();
        TenantContext.setCurrentTenant(b.getId());
        metalService.deleteById(oro.getId());
        em.flush(); em.clear();
        assertEquals(1, metalesJoya.findByMetalId(oro.getId()).size());
        assertTrue(joyas.findByIdAndEmpresaId(j.getId(), a.getId()).orElseThrow().isPublicada());
    }
}
