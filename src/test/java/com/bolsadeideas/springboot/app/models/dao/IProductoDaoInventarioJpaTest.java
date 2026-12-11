package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.dto.LineaInventarioValorado;
import com.bolsadeideas.springboot.app.models.dto.TotalMaterialInventario;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Producto;
import com.bolsadeideas.springboot.app.models.entity.Proveedor;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import javax.persistence.EntityManager;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** P-130: consultas agregadas del informe de inventario, con empresa explícita. */
@DataJpaTest
class IProductoDaoInventarioJpaTest {
    private static final double EPS = 0.005;

    @Autowired EmpresaRepository empresas;
    @Autowired ProveedorDao proveedores;
    @Autowired IProductoDao productos;
    @Autowired EntityManager em;
    @MockBean IUploadFileService uploadFileService;

    Empresa a;
    Empresa b;
    Producto anilloOro;
    Producto cadenaPlata;
    Producto cajaSinPrecio;
    Producto brocheNegativo;
    Producto pendienteCuatro;
    Producto hiloMl;
    Producto lingoteB;
    Producto bajoB;

    @BeforeEach
    void datos() {
        // precioCompra es @NotNull en la entidad y Hibernate crea la columna NOT NULL en H2, pero en
        // producción (ddl-auto=update sobre un esquema antiguo) hay nulos. Se reproduce aquí antes de
        // insertar nada (el DDL hace commit implícito en H2).
        em.createNativeQuery("ALTER TABLE productos ALTER COLUMN precio_compra DROP NOT NULL").executeUpdate();
        a = empresa("Taller A");
        b = empresa("Taller B");
        Proveedor provA = proveedor("Proveedor A", a);
        Proveedor provB = proveedor("Proveedor B", b);

        anilloOro = producto(a, provA, "A-ORO", "Anillo oro", "ORO", "GR", 10.0, 50.0, 60.0);
        cadenaPlata = producto(a, null, "A-PLA", "Cadena plata", " plata ", "GR", 20.0, 2.0, null);
        cajaSinPrecio = producto(a, provA, "A-CAJ", "Caja", null, "UDS", 7.0, 1.0, null);
        brocheNegativo = producto(a, provA, "A-NEG", "Broche", "ORO", "UDS", -3.0, 100.0, null);
        pendienteCuatro = producto(a, provA, "A-PEN", "Pendiente", "PLATA", "UDS", 4.0, 10.0, null);
        hiloMl = producto(a, null, "A-HIL", "Hilo", "", "ML", 2.5, 4.0, null);

        lingoteB = producto(b, provB, "B-LIN", "Lingote", "ORO", "GR", 1000.0, 1000.0, 1000.0);
        bajoB = producto(b, provB, "B-BAJ", "Bajo B", "PLATA", "UDS", 1.0, 3.0, null);
        em.flush();
        em.createQuery("update Producto p set p.precioCompra = null where p.id = :id")
                .setParameter("id", cajaSinPrecio.getId()).executeUpdate();
        em.clear();
    }

    @Test
    void lineasValoradasSoloDeLaEmpresaYOrdenadasPorMaterialYNombre() {
        List<LineaInventarioValorado> lineas = productos.lineasValoradasDeEmpresa(a.getId());

        assertEquals(productos.countByEmpresaId(a.getId()), lineas.size());
        // "" (sin clasificar: Caja, Hilo), ORO (Anillo oro, Broche), PLATA (Cadena plata, Pendiente)
        assertEquals(Arrays.asList("A-CAJ", "A-HIL", "A-ORO", "A-NEG", "A-PLA", "A-PEN"), codigos(lineas));

        Map<String, LineaInventarioValorado> porCodigo = lineas.stream()
                .collect(Collectors.toMap(LineaInventarioValorado::getCodigo, Function.identity()));
        LineaInventarioValorado oro = porCodigo.get("A-ORO");
        assertEquals(anilloOro.getId(), oro.getId());
        assertEquals("Anillo oro", oro.getNombre());
        assertEquals("Proveedor A", oro.getProveedor());
        assertEquals("ORO", oro.getTipoMaterial());
        assertEquals("GR", oro.getUnidadMedida());
        assertEquals(10.0, oro.getCantidad(), EPS);
        assertEquals(50.0, oro.getPrecioCompra(), EPS);
        assertEquals(60.0, oro.getPrecioPorGramo(), EPS);
        // LEFT JOIN: sin proveedor también sale.
        assertNull(porCodigo.get("A-PLA").getProveedor());
        assertNull(porCodigo.get("A-CAJ").getPrecioCompra());

        assertEquals(Arrays.asList("B-LIN", "B-BAJ"), codigos(productos.lineasValoradasDeEmpresa(b.getId())));
    }

    @Test
    void totalesPorMaterialNormalizadoConNegativosYPrecioNuloACero() {
        Map<String, TotalMaterialInventario> totales = productos.totalesPorMaterialDeEmpresa(a.getId()).stream()
                .collect(Collectors.toMap(TotalMaterialInventario::getMaterial, Function.identity()));
        assertEquals(3, totales.size());
        assertTrue(totales.keySet().containsAll(Arrays.asList("", "ORO", "PLATA")));

        TotalMaterialInventario oro = totales.get("ORO");
        assertEquals(2L, oro.getNumProductos());
        assertEquals(10.0, oro.getGramos(), EPS);
        assertEquals(0.0, oro.getUnidades(), EPS);
        assertEquals(500.0, oro.getValorCompra(), EPS); // el broche negativo suma 0
        assertEquals(600.0, oro.getValorPorGramo(), EPS);
        assertEquals(0L, oro.getSinPrecioPorGramo());

        TotalMaterialInventario plata = totales.get("PLATA"); // " plata " + "PLATA"
        assertEquals(2L, plata.getNumProductos());
        assertEquals(20.0, plata.getGramos(), EPS);
        assertEquals(4.0, plata.getUnidades(), EPS);
        assertEquals(80.0, plata.getValorCompra(), EPS);
        assertEquals(0.0, plata.getValorPorGramo(), EPS);
        assertEquals(1L, plata.getSinPrecioPorGramo());

        TotalMaterialInventario sinClasificar = totales.get(""); // null + ""
        assertEquals(2L, sinClasificar.getNumProductos());
        assertEquals(0.0, sinClasificar.getGramos(), EPS);
        assertEquals(9.5, sinClasificar.getUnidades(), EPS); // UDS + ML
        assertEquals(10.0, sinClasificar.getValorCompra(), EPS); // la caja sin precio suma 0
        assertEquals(0L, sinClasificar.getSinPrecioPorGramo());

        double sumaGrupos = totales.values().stream().mapToDouble(TotalMaterialInventario::getValorCompra).sum();
        assertEquals(590.0, productos.valorCompraDeEmpresa(a.getId()), EPS);
        assertEquals(productos.valorCompraDeEmpresa(a.getId()), sumaGrupos, EPS);
        long numProductos = totales.values().stream().mapToLong(TotalMaterialInventario::getNumProductos).sum();
        assertEquals(productos.countByEmpresaId(a.getId()), numProductos);
    }

    @Test
    void valorCompraCuadraConLaSumaDeLineas() {
        double porLineas = productos.lineasValoradasDeEmpresa(a.getId()).stream()
                .filter(l -> l.getCantidad() != null && l.getCantidad() > 0)
                .mapToDouble(l -> l.getCantidad() * (l.getPrecioCompra() == null ? 0.0 : l.getPrecioCompra()))
                .sum();
        assertEquals(porLineas, productos.valorCompraDeEmpresa(a.getId()), EPS);
    }

    @Test
    void stockBajoCoincideConLaConsultaDeLaPaginaYOrdenaPorCantidad() {
        List<LineaInventarioValorado> bajo = productos.stockBajoDeEmpresa(a.getId(), 5.0);
        assertEquals(Arrays.asList("A-NEG", "A-HIL", "A-PEN"), codigos(bajo));

        List<Long> idsPagina = productos.findByEmpresaIdAndCantidadLessThan(a.getId(), 5.0).stream()
                .map(Producto::getId).sorted().collect(Collectors.toList());
        List<Long> idsInforme = bajo.stream().map(LineaInventarioValorado::getId).sorted().collect(Collectors.toList());
        assertEquals(idsPagina, idsInforme);
    }

    @Test
    void ningunaConsultaVeNiSumaProductosDeOtraEmpresa() {
        List<String> codigosA = codigos(productos.lineasValoradasDeEmpresa(a.getId()));
        assertFalse(codigosA.contains("B-LIN"));
        assertFalse(codigosA.contains("B-BAJ"));
        assertFalse(codigos(productos.stockBajoDeEmpresa(a.getId(), 5.0)).contains("B-BAJ"));
        assertEquals(Arrays.asList("B-BAJ"), codigos(productos.stockBajoDeEmpresa(b.getId(), 5.0)));

        assertEquals(1_000_003.0, productos.valorCompraDeEmpresa(b.getId()), EPS);
        Map<String, TotalMaterialInventario> totalesB = productos.totalesPorMaterialDeEmpresa(b.getId()).stream()
                .collect(Collectors.toMap(TotalMaterialInventario::getMaterial, Function.identity()));
        assertEquals(1L, totalesB.get("ORO").getNumProductos());
        assertEquals(1000.0, totalesB.get("ORO").getGramos(), EPS);
        assertFalse(totalesB.containsKey(""));
    }

    @Test
    void empresaSinProductosDevuelveCeroYListasVacias() {
        Empresa vacia = empresa("Taller vacío");
        em.flush();
        assertEquals(0.0, productos.valorCompraDeEmpresa(vacia.getId()), EPS);
        assertTrue(productos.totalesPorMaterialDeEmpresa(vacia.getId()).isEmpty());
        assertTrue(productos.lineasValoradasDeEmpresa(vacia.getId()).isEmpty());
        assertTrue(productos.stockBajoDeEmpresa(vacia.getId(), 5.0).isEmpty());
    }

    private static List<String> codigos(List<LineaInventarioValorado> lineas) {
        return lineas.stream().map(LineaInventarioValorado::getCodigo).collect(Collectors.toList());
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
        return productos.save(p);
    }
}
