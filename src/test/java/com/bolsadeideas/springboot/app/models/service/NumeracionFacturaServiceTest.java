package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.IFacturaDao;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Factura;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NumeracionFacturaServiceTest {
    @Test
    void asignaSeriesSeparadasYNumeroSiguiente() {
        EmpresaRepository empresas = mock(EmpresaRepository.class);
        IFacturaDao facturas = mock(IFacturaDao.class);
        when(empresas.bloquearParaNumeracion(1L)).thenReturn(Optional.of(new Empresa()));
        when(facturas.ultimoNumeroDeSerie(1L, "P", 2026)).thenReturn(7);
        when(facturas.ultimoNumeroDeSerie(1L, "S", 2026)).thenReturn(2);
        NumeracionFacturaService servicio = new NumeracionFacturaService(empresas, facturas);
        Factura completa = new Factura();
        completa.setDfechaFactura("2026-11-05");
        completa.setTipoFactura("COMPLETA");
        servicio.asignar(completa, 1L);
        assertEquals("P-2026-000008", completa.getNfactura());
        Factura simplificada = new Factura();
        simplificada.setDfechaFactura("2026-11-05");
        simplificada.setTipoFactura("SIMPLIFICADA");
        servicio.asignar(simplificada, 1L);
        assertEquals("S-2026-000003", simplificada.getNfactura());
        assertThrows(IllegalArgumentException.class, () -> servicio.asignar(simplificada, 1L));
        verify(empresas, times(2)).bloquearParaNumeracion(1L);
    }
}
