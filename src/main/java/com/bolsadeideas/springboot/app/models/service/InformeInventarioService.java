package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.IProductoDao;
import com.bolsadeideas.springboot.app.models.dto.InformeInventario;
import com.bolsadeideas.springboot.app.models.dto.LineaInventarioValorado;
import com.bolsadeideas.springboot.app.models.dto.TotalMaterialInventario;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * P-130: informe de inventario valorado a precio de compra y stock bajo.
 * La empresa sale siempre de {@link TenantContext#requireTenant()}; las consultas llevan la empresa
 * explícita. Como mucho 4 consultas: líneas valoradas, totales por material, stock bajo y empresa.
 */
@Service
@Transactional(readOnly = true)
public class InformeInventarioService {

    /** Umbral único de stock bajo (página, api/kpi e informe) hasta que exista el mínimo por producto (#125). */
    public static final double UMBRAL_STOCK_BAJO = 5.0;
    public static final String SIN_CLASIFICAR = "Sin clasificar";
    private static final List<String> ORDEN_MATERIALES = Arrays.asList("ORO", "PLATA", "PLATINO", "OTRO");
    private static final String GR = "GR";

    private final IProductoDao productoDao;
    private final EmpresaRepository empresaRepository;
    private final Clock clock;

    public InformeInventarioService(IProductoDao productoDao, EmpresaRepository empresaRepository,
                                    ObjectProvider<Clock> clock) {
        this.productoDao = productoDao;
        this.empresaRepository = empresaRepository;
        this.clock = clock.getIfAvailable(Clock::systemDefaultZone);
    }

    /** Valor del inventario a precio de compra (KPI de la página); misma regla que los subtotales del informe. */
    public double valorTotal(Long empresaId) {
        Double valor = productoDao.valorCompraDeEmpresa(empresaId);
        return valor == null ? 0.0 : valor;
    }

    /** Número de productos con cantidad &lt; {@link #UMBRAL_STOCK_BAJO}. */
    public long stockBajoCount(Long empresaId) {
        return productoDao.stockBajoDeEmpresa(empresaId, UMBRAL_STOCK_BAJO).size();
    }

    public InformeInventario generar(boolean valorado, boolean stockBajo, boolean porGramo, String usuario) {
        if (!valorado && !stockBajo) {
            throw new IllegalArgumentException("El informe necesita al menos una sección");
        }
        Long empresaId = TenantContext.requireTenant();
        Empresa empresa = empresaRepository.findById(empresaId)
                .orElseThrow(() -> new AccessDeniedException("Empresa no identificada"));

        InformeInventario informe = new InformeInventario();
        informe.setFechaHora(LocalDateTime.now(clock));
        informe.setEmpresaId(empresaId);
        informe.setEmpresaNombre(vacio(empresa.getNombreFiscal()) ? empresa.getNombre() : empresa.getNombreFiscal());
        informe.setEmpresaCif(empresa.getCif());
        informe.setEmpresaDireccion(empresa.getDireccion());
        informe.setLogo(empresa.getLogo());
        informe.setUsuario(usuario);
        informe.setValorado(valorado);
        informe.setStockBajo(stockBajo);
        informe.setPorGramo(porGramo);

        if (valorado) {
            rellenarValorado(informe, empresaId);
        }
        if (stockBajo) {
            informe.setLineasStockBajo(productoDao.stockBajoDeEmpresa(empresaId, UMBRAL_STOCK_BAJO).stream()
                    .map(InformeInventarioService::linea).collect(Collectors.toList()));
        }
        return informe;
    }

    private void rellenarValorado(InformeInventario informe, Long empresaId) {
        Map<String, InformeInventario.Grupo> grupos = new LinkedHashMap<>();
        long lineas = 0;
        for (LineaInventarioValorado fila : productoDao.lineasValoradasDeEmpresa(empresaId)) {
            String clave = normalizar(fila.getTipoMaterial());
            grupos.computeIfAbsent(clave, InformeInventarioService::grupo).getLineas().add(linea(fila));
            if ("ML".equals(fila.getUnidadMedida())) informe.setHayMl(true);
            lineas++;
        }
        for (TotalMaterialInventario total : productoDao.totalesPorMaterialDeEmpresa(empresaId)) {
            // La BD ya agrupa por upper(trim(coalesce(...))); se normaliza otra vez por si el motor
            // trata distinto los espacios, sumando grupos que coincidan.
            InformeInventario.Grupo g = grupos.computeIfAbsent(normalizar(total.getMaterial()), InformeInventarioService::grupo);
            g.setNumProductos(g.getNumProductos() + nz(total.getNumProductos()));
            g.setGramos(g.getGramos() + nz(total.getGramos()));
            g.setUnidades(g.getUnidades() + nz(total.getUnidades()));
            g.setValorCompra(g.getValorCompra() + nz(total.getValorCompra()));
            g.setValorPorGramo(g.getValorPorGramo() + nz(total.getValorPorGramo()));
            g.setSinPrecioPorGramo(g.getSinPrecioPorGramo() + nz(total.getSinPrecioPorGramo()));
        }
        List<InformeInventario.Grupo> ordenados = grupos.values().stream()
                .sorted(Comparator.comparingInt((InformeInventario.Grupo g) -> rango(g.getClave()))
                        .thenComparing(InformeInventario.Grupo::getClave))
                .collect(Collectors.toList());
        informe.setGrupos(ordenados);
        informe.setNumLineasValoradas(lineas);
        for (InformeInventario.Grupo g : ordenados) {
            informe.setValorTotal(informe.getValorTotal() + g.getValorCompra());
            informe.setValorPorGramoTotal(informe.getValorPorGramoTotal() + g.getValorPorGramo());
            informe.setSinPrecioPorGramoTotal(informe.getSinPrecioPorGramoTotal() + g.getSinPrecioPorGramo());
            informe.setGramosTotal(informe.getGramosTotal() + g.getGramos());
            informe.setUnidadesTotal(informe.getUnidadesTotal() + g.getUnidades());
            if (g.getClave().isEmpty()) informe.setSinClasificar(g.getLineas().size());
        }
    }

    private static InformeInventario.Grupo grupo(String clave) {
        InformeInventario.Grupo g = new InformeInventario.Grupo();
        g.setClave(clave);
        g.setEtiqueta(clave.isEmpty() ? SIN_CLASIFICAR : clave);
        return g;
    }

    static InformeInventario.Linea linea(LineaInventarioValorado fila) {
        InformeInventario.Linea l = new InformeInventario.Linea();
        double cantidad = fila.getCantidad() == null ? 0.0 : fila.getCantidad();
        l.setId(fila.getId());
        l.setCodigo(fila.getCodigo());
        l.setNombre(fila.getNombre());
        l.setProveedor(fila.getProveedor());
        l.setUnidadMedida(fila.getUnidadMedida());
        l.setCantidad(cantidad);
        l.setPrecioCompra(fila.getPrecioCompra());
        l.setPrecioPorGramo(fila.getPrecioPorGramo());
        l.setValorCompra(cantidad > 0 && fila.getPrecioCompra() != null ? cantidad * fila.getPrecioCompra() : 0.0);
        if (GR.equals(fila.getUnidadMedida()) && fila.getPrecioPorGramo() != null && cantidad > 0) {
            l.setValorPorGramo(cantidad * fila.getPrecioPorGramo());
        }
        return l;
    }

    /** upper(trim(material)); nulo o vacío = "". */
    static String normalizar(String material) {
        return material == null ? "" : material.trim().toUpperCase(Locale.ROOT);
    }

    /** ORO, PLATA, PLATINO, OTRO; después el resto (alfabético) y "Sin clasificar" al final. */
    private static int rango(String clave) {
        if (clave.isEmpty()) return ORDEN_MATERIALES.size() + 1;
        int i = ORDEN_MATERIALES.indexOf(clave);
        return i >= 0 ? i : ORDEN_MATERIALES.size();
    }

    private static double nz(Double v) { return v == null ? 0.0 : v; }
    private static long nz(Long v) { return v == null ? 0L : v; }
    private static boolean vacio(String v) { return v == null || v.trim().isEmpty(); }
}
