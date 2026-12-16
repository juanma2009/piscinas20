package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.*;
import com.bolsadeideas.springboot.app.models.dto.LineaTotalFactura;
import com.bolsadeideas.springboot.app.models.entity.Cita;
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Factura;
import com.bolsadeideas.springboot.app.models.entity.ItemFactura;
import com.bolsadeideas.springboot.app.models.entity.OrdenProduccion;
import com.bolsadeideas.springboot.app.models.entity.Pedido;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class DashboardServiceImpl implements IDashboardService {

    @Autowired private IClienteDao clienteDao;
    @Autowired private PedidoDao pedidoDao;
    @Autowired private CompraInventarioRepository compraRepo;
    @Autowired private IFacturaDao facturaDao;
    @Autowired private OrdenProduccionRepository ordenRepo;
    @Autowired private CitaRepository citaRepo;

    @Override
    @Transactional(readOnly = true)
    public Double getFacturacionTotal() {
        return sumarTotalesAPagar(facturaDao.lineasParaTotalesDeEmpresa(empresaActual()));
    }

    @Override
    @Transactional(readOnly = true)
    public long getPedidosActivosCount() {
        return pedidoDao.countActivosDeEmpresa(empresaActual());
    }

    @Override
    @Transactional(readOnly = true)
    public long getClientesNuevosMesCount(Date inicio, Date fin) {
        return clienteDao.nuevosDeEmpresaEnPeriodo(empresaActual(), inicio, fin);
    }

    @Override
    @Transactional(readOnly = true)
    public Double getComprasMesTotal(LocalDateTime inicio, LocalDateTime fin) {
        Double total = compraRepo.totalGastadoDeEmpresa(empresaActual(), inicio, fin);
        return total != null ? total : 0.0;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrdenProduccion> getOrdenesRecientes() {
        return ordenRepo.findTop20ByEmpresaIdOrderByFechaInicioDesc(empresaActual())
                .stream().limit(5).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<Pedido> getPedidosRecientes() {
        return pedidoDao.recientesDeEmpresa(empresaActual(), PageRequest.of(0, 5));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Cliente> getClientesRecientes() {
        return clienteDao.recientesDeEmpresa(empresaActual(), PageRequest.of(0, 5));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Cita> getCitasProximas() {
        return citaRepo.proximasDeEmpresa(empresaActual(), LocalDateTime.now(), PageRequest.of(0, 5));
    }

    @Override
    @Transactional(readOnly = true)
    public Double getIngresosDia(LocalDateTime inicio, LocalDateTime fin) {
        Double total = compraRepo.totalGastadoDeEmpresa(empresaActual(), inicio, fin);
        return total != null ? total : 0.0;
    }

    @Override
    @Transactional(readOnly = true)
    public Double getFacturacionDia(Date inicio, Date fin) {
        return sumarTotalesAPagar(facturaDao.lineasParaTotalesDeEmpresaEnPeriodo(empresaActual(), inicio, fin));
    }

    @Override
    @Transactional(readOnly = true)
    public  Map<String, Long> getPedidosPorStatus() {
        return pedidoDao.estadosDeEmpresa(empresaActual()).stream()
                .collect(java.util.stream.Collectors.toMap(
                        row -> (String) row[0],
                        row -> (Long) row[1],
                        (existing, replacement) -> existing
                ));
    }

    @Override
    @Transactional(readOnly = true)
    public Double getFacturacionMesTotal(Date inicio, Date fin) {
        return sumarTotalesAPagar(facturaDao.lineasParaTotalesDeEmpresaEnPeriodo(empresaActual(), inicio, fin));
    }

    @Override
    public String getExternalMetalsData(String currency, String symbol) {
        if (currency == null || currency.isBlank()) currency = "EUR";
        if (symbol == null || symbol.isBlank()) symbol = "XAU";
        try {
            java.net.URL url = new java.net.URL("https://www.gem-logic.com/es/api/live-gold-price/" + currency + "/" + symbol);
            java.net.HttpURLConnection conn = (java.net.HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            
            java.io.BufferedReader in = new java.io.BufferedReader(new java.io.InputStreamReader(conn.getInputStream()));
            StringBuilder content = new StringBuilder();
            String inputLine;
            while ((inputLine = in.readLine()) != null) {
                content.append(inputLine);
            }
            in.close();
            conn.disconnect();
            String res = content.toString();
            System.out.println("API Gem Logic Response: " + res);
            return res;
        } catch (Exception e) {
            System.err.println("API Gem Logic ERROR: " + e.getMessage());
            return "{\"success\": false, \"error\": \"" + e.getMessage() + "\"}";
        }
    }

    /**
     * P-140: suma el total a pagar de cada factura (misma regla que Factura.getTotalAPagar, listado y PDF)
     * a partir de la proyección por línea. Las filas llegan ordenadas por factura y línea.
     */
    static Double sumarTotalesAPagar(List<LineaTotalFactura> filas) {
        BigDecimal suma = BigDecimal.ZERO;
        int i = 0;
        while (i < filas.size()) {
            LineaTotalFactura cabecera = filas.get(i);
            Long facturaId = cabecera.getFacturaId();
            double base = 0.0;
            while (i < filas.size() && Objects.equals(filas.get(i).getFacturaId(), facturaId)) {
                LineaTotalFactura l = filas.get(i);
                base += ItemFactura.importe(l.getCantidad(), l.getPrecioEmitido(), l.getDescuentoEmitido(),
                        l.getPrecioProducto(), l.getDescuentoProducto());
                i++;
            }
            suma = suma.add(BigDecimal.valueOf(Factura.calcularTotalAPagar(base, cabecera.getTotal(),
                    cabecera.getIva(), cabecera.getIvaTotal(), cabecera.getRetencionIrpf())));
        }
        return suma.setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private Long empresaActual() {
        Long id = TenantContext.getCurrentTenant();
        if (id == null) throw new org.springframework.security.access.AccessDeniedException("Empresa no identificada");
        return id;
    }
}
