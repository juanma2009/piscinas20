package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.IFacturaDao;
import com.bolsadeideas.springboot.app.models.entity.Factura;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Locale;

@Service
public class NumeracionFacturaService {
    private final EmpresaRepository empresas;
    private final IFacturaDao facturas;

    public NumeracionFacturaService(EmpresaRepository empresas, IFacturaDao facturas) {
        this.empresas = empresas;
        this.facturas = facturas;
    }

    @Transactional
    public void asignar(Factura factura, Long empresaId) {
        if (factura.getId() != null || factura.getNfactura() != null) {
            throw new IllegalArgumentException("La factura ya tiene número asignado.");
        }
        empresas.bloquearParaNumeracion(empresaId)
                .orElseThrow(() -> new IllegalArgumentException("Empresa emisora no encontrada."));
        int ejercicio = LocalDate.parse(factura.getDfechaFactura()).getYear();
        String serie = "SIMPLIFICADA".equals(factura.getTipoFactura()) ? "S" :
                (new FacturaFiscalService().esEmpresa(factura.getCliente()) ? "F" : "P");
        int siguiente = facturas.ultimoNumeroDeSerie(empresaId, serie, ejercicio) + 1;
        factura.setSerieFactura(serie);
        factura.setEjercicioSerie(ejercicio);
        factura.setNumeroSerie(siguiente);
        factura.setNfactura(String.format(Locale.ROOT, "%s-%d-%06d", serie, ejercicio, siguiente));
    }
}
