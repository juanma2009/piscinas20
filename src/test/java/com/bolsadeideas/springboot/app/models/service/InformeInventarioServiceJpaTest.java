package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.IProductoDao;
import com.bolsadeideas.springboot.app.models.dao.ProveedorDao;
import com.bolsadeideas.springboot.app.models.dto.InformeInventario;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Producto;
import com.bolsadeideas.springboot.app.models.entity.Proveedor;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;

import javax.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** P-130: servicio del informe de inventario (criterios 3, 4, 5, 7, 8 y 10). */
@DataJpaTest
@Import({InformeInventarioService.class, InformeInventarioServiceJpaTest.RelojFijo.class})
class InformeInventarioServiceJpaTest {
    private static final double EPS = 0.005;

    @TestConfiguration
    static class RelojFijo {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-12-11T09:32:00Z"), ZoneId.of("UTC"));
        }
    }

    @Autowired InformeInventarioService servicio;
    @Autowired EmpresaRepository empresas;
    @Autowired ProveedorDao proveedores;
    @Autowired IProductoDao productos;
    @Autowired EntityManager em;
    @MockBean IUploadFileService uploadFileService;

    Empresa a;
    Empresa b;

    @BeforeEach
    void datos() {
        em.createNativeQuery("ALTER TABLE productos ALTER COLUMN precio_compra DROP NOT NULL").executeUpdate();
        a = empresa("Taller A");
        b = empresa("Taller B");
        Proveedor provA = proveedor("Proveedor A", a);
        Proveedor provB = proveedor("Proveedor B", b);
        producto(a, provA, "A-ORO", "Anillo oro", "ORO", "GR", 10.0, 50.0, 60.0);
        producto(a, null, "A-PLA", "Cadena plata", " plata ", "GR", 20.0, 2.0, null);
        Producto caja = producto(a, provA, "A-CAJ", "Caja", null, "UDS", 7.0, 1.0, null);
        producto(a, provA, "A-NEG", "Broche", "ORO", "UDS", -3.0, 100.0, null);
        producto(a, provA, "A-PEN", "Pendiente", "PLATA", "UDS", 4.0, 10.0, null);
        producto(a, null, "A-HIL", "Hilo", "", "ML", 2.5, 4.0, null);
        producto(a, null, "A-PLT", "Chapa platino", "platino", "GR", 1.0, 30.0, 35.0);
        producto(a, null, "A-COB", "Hilo cobre", "COBRE", "UDS", 6.0, 0.5, null);
        producto(b, provB, "B-LIN", "Lingote", "ORO", "GR", 1000.0, 1000.0, 1000.0);
        producto(b, provB, "B-BAJ", "Bajo B", "PLATA", "UDS", 1.0, 3.0, null);
        em.flush();
        em.createQuery("update Producto p set p.precioCompra = null where p.id = :id")
                .setParameter("id", caja.getId()).executeUpdate();
        em.clear();
    }

    @AfterEach
    void limpiar() {
        TenantContext.clear();
    }

    @Test
    void cuadraConLaPaginaYEntreTotales() {
        TenantContext.setCurrentTenant(a.getId());
        InformeInventario informe = servicio.generar(true, true, true, "admin");

        assertEquals(productos.countByEmpresaId(a.getId()), informe.getNumLineasValoradas());
        long lineas = informe.getGrupos().stream().mapToLong(g -> g.getLineas().size()).sum();
        assertEquals(productos.countByEmpresaId(a.getId()), lineas);
        assertEquals(productos.findByEmpresaIdAndCantidadLessThan(a.getId(), InformeInventarioService.UMBRAL_STOCK_BAJO).size(),
                informe.getLineasStockBajo().size());
        assertEquals(servicio.stockBajoCount(a.getId()), informe.getLineasStockBajo().size());

        double sumaSubtotales = informe.getGrupos().stream().mapToDouble(InformeInventario.Grupo::getValorCompra).sum();
        double sumaLineas = informe.getGrupos().stream().flatMap(g -> g.getLineas().stream())
                .mapToDouble(InformeInventario.Linea::getValorCompra).sum();
        assertEquals(servicio.valorTotal(a.getId()), informe.getValorTotal(), EPS);
        assertEquals(informe.getValorTotal(), sumaSubtotales, EPS);
        assertEquals(informe.getValorTotal(), sumaLineas, EPS);
        // 10*50 + 20*2 + 0 (sin precio) + 0 (negativo) + 4*10 + 2.5*4 + 1*30 + 6*0.5
        assertEquals(623.0, informe.getValorTotal(), EPS);
        // Por gramo: ORO 600 + PLATINO 35; PLATA/GR sin precio por gramo
        assertEquals(635.0, informe.getValorPorGramoTotal(), EPS);
        assertEquals(1L, informe.getSinPrecioPorGramoTotal());
        assertTrue(informe.isHayMl());
        assertEquals(LocalDateTime.of(2026, 12, 11, 9, 32), informe.getFechaHora());
        assertEquals("Taller A", informe.getEmpresaNombre());
        assertEquals("admin", informe.getUsuario());
    }

    @Test
    void agrupaYOrdenaMaterialesConSinClasificarAlFinal() {
        TenantContext.setCurrentTenant(a.getId());
        InformeInventario informe = servicio.generar(true, false, false, "admin");
        List<String> etiquetas = informe.getGrupos().stream().map(InformeInventario.Grupo::getEtiqueta).collect(Collectors.toList());
        assertEquals(Arrays.asList("ORO", "PLATA", "PLATINO", "COBRE", "Sin clasificar"), etiquetas);
        InformeInventario.Grupo oro = informe.getGrupos().get(0);
        assertEquals(Arrays.asList("Anillo oro", "Broche"), oro.getLineas().stream().map(InformeInventario.Linea::getNombre).collect(Collectors.toList()));
        assertEquals(2L, oro.getNumProductos());
        assertEquals(10.0, oro.getGramos(), EPS);
        assertEquals(0.0, oro.getUnidades(), EPS);
        InformeInventario.Linea broche = oro.getLineas().get(1);
        assertTrue(broche.isSinStock());
        assertEquals(0.0, broche.getValorCompra(), EPS);
        InformeInventario.Grupo sin = informe.getGrupos().get(4);
        assertEquals(Arrays.asList("Caja", "Hilo"), sin.getLineas().stream().map(InformeInventario.Linea::getNombre).collect(Collectors.toList()));
        assertTrue(sin.getLineas().get(0).isSinPrecio());
        assertEquals(9.5, sin.getUnidades(), EPS);
        assertTrue(informe.getLineasStockBajo().isEmpty());
    }

    @Test
    void stockBajoOrdenadoPorCantidadYNombre() {
        TenantContext.setCurrentTenant(a.getId());
        InformeInventario informe = servicio.generar(false, true, false, "admin");
        assertTrue(informe.getGrupos().isEmpty());
        assertEquals(Arrays.asList("A-NEG", "A-PLT", "A-HIL", "A-PEN"),
                informe.getLineasStockBajo().stream().map(InformeInventario.Linea::getCodigo).collect(Collectors.toList()));
    }

    @Test
    void conTenantBNoApareceNadaDeA() {
        TenantContext.setCurrentTenant(b.getId());
        InformeInventario informe = servicio.generar(true, true, true, "admin");
        List<String> codigos = new ArrayList<>();
        informe.getGrupos().forEach(g -> g.getLineas().forEach(l -> codigos.add(l.getCodigo())));
        informe.getLineasStockBajo().forEach(l -> codigos.add(l.getCodigo()));
        assertTrue(codigos.stream().allMatch(c -> c.startsWith("B-")), codigos.toString());
        assertEquals(1_000_003.0, informe.getValorTotal(), EPS);
        assertEquals(b.getId(), informe.getEmpresaId());
    }

    @Test
    void sinTenantLanzaAccessDenied() {
        TenantContext.clear();
        assertThrows(AccessDeniedException.class, () -> servicio.generar(true, true, false, "admin"));
    }

    @Test
    void sinSeccionesEsUnaPeticionInvalida() {
        TenantContext.setCurrentTenant(a.getId());
        assertThrows(IllegalArgumentException.class, () -> servicio.generar(false, false, false, "admin"));
    }

    @Test
    void cincoMilProductosGeneraInformeYPdf() {
        Empresa grande = empresa("Taller grande");
        Proveedor prov = proveedor("Proveedor grande", grande);
        String[] materiales = {"ORO", "PLATA", "PLATINO", "OTRO", null};
        List<Producto> lote = new ArrayList<>();
        for (int i = 0; i < 5_000; i++) {
            lote.add(nuevo(grande, i % 3 == 0 ? null : prov, "G-" + i, "Producto " + i, materiales[i % 5],
                    i % 2 == 0 ? "GR" : "UDS", (double) (i % 20) - 2, 1.5, i % 4 == 0 ? null : 2.0));
        }
        productos.saveAll(lote);
        em.flush();
        em.clear();
        TenantContext.setCurrentTenant(grande.getId());

        InformeInventario informe = servicio.generar(true, true, true, "admin");
        assertEquals(5_000L, informe.getNumLineasValoradas());
        assertEquals(servicio.valorTotal(grande.getId()), informe.getValorTotal(), EPS);
        byte[] pdf = new InformeInventarioPdfService().generar(informe);
        assertTrue(pdf.length > 0);
    }

    private Empresa empresa(String nombre) {
        Empresa e = new Empresa();
        e.setNombre(nombre);
        return empresas.save(e);
    }

    private Proveedor proveedor(String nombre, Empresa empresa) {
        Proveedor p = new Proveedor();
        p.setVnombre(nombre);
        p.setEmpresa(empresa);
        return proveedores.save(p);
    }

    private Producto producto(Empresa empresa, Proveedor proveedor, String codigo, String nombre, String material,
                              String unidad, Double cantidad, Double precioCompra, Double precioPorGramo) {
        return productos.save(nuevo(empresa, proveedor, codigo, nombre, material, unidad, cantidad, precioCompra, precioPorGramo));
    }

    private static Producto nuevo(Empresa empresa, Proveedor proveedor, String codigo, String nombre, String material,
                                  String unidad, Double cantidad, Double precioCompra, Double precioPorGramo) {
        Producto p = new Producto();
        p.setEmpresa(empresa);
        p.setNproveedor(proveedor);
        p.setCodigo(codigo);
        p.setNombre(nombre);
        p.setPrecio(1.0);
        p.setPrecioCompra(precioCompra);
        p.setCantidad(cantidad);
        p.setTipoMaterial(material);
        p.setUnidadMedida(unidad);
        p.setPrecioPorGramo(precioPorGramo);
        return p;
    }
}
