package com.bolsadeideas.springboot.app.models.service.tiendaonline;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.configuracion.MetalDao;
import com.bolsadeideas.springboot.app.models.dao.tiendaonline.TiendaJoyaFotoRepository;
import com.bolsadeideas.springboot.app.models.dao.tiendaonline.TiendaJoyaMetalRepository;
import com.bolsadeideas.springboot.app.models.dao.tiendaonline.TiendaJoyaRepository;
import com.bolsadeideas.springboot.app.models.dto.tiendaonline.MetalAdmitidoForm;
import com.bolsadeideas.springboot.app.models.dto.tiendaonline.TiendaJoyaForm;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.configuracion.Metal;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.CategoriaJoya;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoya;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoyaFoto;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import com.bolsadeideas.springboot.app.models.service.configuracion.MetalService;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;

import javax.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verify;

@DataJpaTest
@Import({TiendaJoyaService.class, PrecioJoyaService.class, MetalService.class, TiendaMetalLimpiezaService.class})
class TiendaJoyaServiceJpaTest {

    @Autowired TiendaJoyaService service;
    @Autowired MetalService metalService;
    @Autowired EmpresaRepository empresas;
    @Autowired MetalDao metalDao;
    @Autowired TiendaJoyaRepository joyas;
    @Autowired TiendaJoyaFotoRepository fotos;
    @Autowired TiendaJoyaMetalRepository metalesJoya;
    @Autowired EntityManager em;
    @MockBean TiendaJoyaFotoService fotoService;
    @MockBean IUploadFileService uploadFileService;

    Empresa a, b;
    Metal oroA, plataA, oroB;

    @BeforeEach
    void preparar() {
        a = empresa("A");
        b = empresa("B");
        oroA = metal(a, "Oro");
        plataA = metal(a, "Plata");
        oroB = metal(b, "Oro B");
        TenantContext.setCurrentTenant(a.getId());
    }

    @AfterEach
    void limpiar() { TenantContext.clear(); }

    private Empresa empresa(String n) { Empresa e = new Empresa(); e.setNombre(n); return empresas.save(e); }

    private Metal metal(Empresa e, String n) { Metal m = new Metal(); m.setEmpresa(e); m.setNombre(n); return metalDao.save(m); }

    private TiendaJoyaForm form(String ref, String nombre, CategoriaJoya cat, Metal... admitidos) {
        TiendaJoyaForm f = new TiendaJoyaForm();
        f.setReferencia(ref);
        f.setNombre(nombre);
        f.setCategoria(cat);
        f.setPrecioBase(new BigDecimal("400"));
        List<MetalAdmitidoForm> filas = new ArrayList<>();
        for (Metal m : admitidos) filas.add(new MetalAdmitidoForm(m.getId(), m.getNombre(), true, new BigDecimal("10")));
        f.setMetales(filas);
        return f;
    }

    private Long guardar(TiendaJoyaForm f) { return service.guardar(f).joya().getId(); }

    @Test
    void obtenerDesdeOtraEmpresaNoEncuentra() {
        Long id = guardar(form("X-1", "Solitario", CategoriaJoya.ANILLO, oroA));
        em.flush(); em.clear();
        TenantContext.setCurrentTenant(b.getId());
        assertThrows(TiendaJoyaNoEncontradaException.class, () -> service.obtener(id));
        assertThrows(TiendaJoyaNoEncontradaException.class, () -> service.eliminar(id));
        assertEquals(0, service.listar(null, null).getTotalElements());
        TenantContext.setCurrentTenant(a.getId());
        assertEquals(1, service.listar(null, null).getTotalElements());
    }

    @Test
    void referenciaUnicaPorEmpresaSinDistinguirMayusculas() {
        guardar(form("abc-1", "Uno", CategoriaJoya.OTRO, oroA));
        em.flush();
        TiendaJoyaValidacionException ex = assertThrows(TiendaJoyaValidacionException.class,
                () -> service.guardar(form("ABC-1", "Dos", CategoriaJoya.OTRO, oroA)));
        assertTrue(ex.getErrores().containsKey("referencia"));
        TenantContext.setCurrentTenant(b.getId());
        assertNotNull(guardar(form("ABC-1", "Dos", CategoriaJoya.OTRO, oroB)));
    }

    @Test
    void editarSinCambiarSuReferenciaNoChocaConsigoMisma() {
        Long id = guardar(form("R-1", "Uno", CategoriaJoya.OTRO, oroA));
        em.flush();
        TiendaJoyaForm f = service.formularioDe(id);
        f.setNombre("Uno editado");
        assertDoesNotThrow(() -> service.guardar(f));
    }

    @Test
    void generaReferenciasPorCategoria() {
        assertEquals("AN-001", service.guardar(form("", "A1", CategoriaJoya.ANILLO, oroA)).joya().getReferencia());
        em.flush();
        assertEquals("AN-002", service.guardar(form(null, "A2", CategoriaJoya.ANILLO, oroA)).joya().getReferencia());
        em.flush();
        assertEquals("CO-001", service.guardar(form(" ", "C1", CategoriaJoya.COLLAR, oroA)).joya().getReferencia());
    }

    @Test
    void metalDeOtraEmpresaSeRechaza() {
        TiendaJoyaValidacionException ex = assertThrows(TiendaJoyaValidacionException.class,
                () -> service.guardar(form("M-1", "Ajeno", CategoriaJoya.OTRO, oroB)));
        assertTrue(ex.getErrores().containsKey("metales"));
    }

    @Test
    void dosMetalesExigeAlMenosDosAdmitidos() {
        TiendaJoyaForm f = form("D-1", "Bicolor", CategoriaJoya.ANILLO, oroA);
        f.setAdmiteDosMetales(true);
        assertTrue(assertThrows(TiendaJoyaValidacionException.class, () -> service.guardar(f))
                .getErrores().containsKey("admiteDosMetales"));
    }

    @Test
    void suplementoNegativoSeRechaza() {
        TiendaJoyaForm f = form("S-1", "Neg", CategoriaJoya.OTRO, oroA);
        f.getMetales().get(0).setSuplemento(new BigDecimal("-1"));
        assertThrows(TiendaJoyaValidacionException.class, () -> service.guardar(f));
    }

    @Test
    void publicadaSinFotoQuedaEnBorradorConLaFalta() {
        TiendaJoyaForm f = form("P-1", "Publicable", CategoriaJoya.OTRO, oroA);
        f.setPublicada(true);
        TiendaJoyaService.Guardado g = service.guardar(f);
        assertFalse(g.joya().isPublicada());
        assertTrue(g.faltas().stream().anyMatch(s -> s.contains("foto")));
        assertTrue(g.nueva());
    }

    @Test
    void publicadaConFotoYMetalSePublica() {
        Long id = guardar(form("P-2", "Con foto", CategoriaJoya.OTRO, oroA));
        em.flush();
        TiendaJoya j = joyas.findByIdAndEmpresaId(id, a.getId()).orElseThrow();
        TiendaJoyaFoto foto = new TiendaJoyaFoto();
        foto.setJoya(j); foto.setEmpresa(a); foto.setUrl("https://x.test/1.jpg"); foto.setPublicId("p1"); foto.setPrincipal(true);
        j.getFotos().add(foto);
        em.flush(); em.clear();
        TiendaJoyaForm f = service.formularioDe(id);
        f.setPublicada(true);
        TiendaJoyaService.Guardado g = service.guardar(f);
        assertTrue(g.faltas().isEmpty());
        assertTrue(g.joya().isPublicada());
    }

    @Test
    void sincronizaMetalesYMedidasAlEditar() {
        TiendaJoyaForm f = form("E-1", "Edit", CategoriaJoya.ANILLO, oroA, plataA);
        f.setMedidaEtiqueta("Talla");
        f.setMedidas(new ArrayList<>(List.of("10", "11", "12")));
        Long id = guardar(f);
        em.flush(); em.clear();
        TiendaJoyaForm g = service.formularioDe(id);
        g.getMetales().forEach(m -> m.setAdmite(m.getMetalId().equals(oroA.getId())));
        g.setMedidas(new ArrayList<>(List.of("12", "13")));
        service.guardar(g);
        em.flush(); em.clear();
        TiendaJoya j = service.obtener(id);
        assertEquals(1, j.getMetales().size());
        assertEquals(List.of("12", "13"), j.getMedidas().stream().map(m -> m.getValor()).collect(java.util.stream.Collectors.toList()));
    }

    @Test
    void eliminarBorraMetalesMedidasYFotos() {
        TiendaJoyaForm f = form("B-1", "Borrar", CategoriaJoya.ANILLO, oroA);
        f.setMedidaEtiqueta("Talla");
        f.setMedidas(new ArrayList<>(List.of("10")));
        Long id = guardar(f);
        em.flush();
        TiendaJoya j = joyas.findByIdAndEmpresaId(id, a.getId()).orElseThrow();
        TiendaJoyaFoto foto = new TiendaJoyaFoto();
        foto.setJoya(j); foto.setEmpresa(a); foto.setUrl("https://x.test/1.jpg"); foto.setPublicId("p1"); foto.setPrincipal(true);
        j.getFotos().add(foto);
        em.flush(); em.clear();
        service.eliminar(id);
        em.flush(); em.clear();
        assertTrue(joyas.findByIdAndEmpresaId(id, a.getId()).isEmpty());
        assertEquals(0, fotos.countByJoyaId(id));
        assertTrue(metalesJoya.findByMetalId(oroA.getId()).isEmpty());
        verify(fotoService).borrarTodas(org.mockito.ArgumentMatchers.any());
    }
}
