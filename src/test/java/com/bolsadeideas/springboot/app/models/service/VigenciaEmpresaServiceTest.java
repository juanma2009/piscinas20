package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.entity.Empresa;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

class VigenciaEmpresaServiceTest {
    private final VigenciaEmpresaService servicio = new VigenciaEmpresaService();
    private final LocalDate hoy = LocalDate.of(2026, 11, 6);

    @Test void fechaDeVencimientoIncluidaYRenovacionRestableceAcceso() {
        Empresa empresa = new Empresa(); empresa.setActivo(true);
        empresa.setInicioContrato(hoy.minusMonths(1)); empresa.setVencimientoContrato(hoy);
        assertTrue(servicio.accesoPermitido(empresa, hoy));
        assertFalse(servicio.accesoPermitido(empresa, hoy.plusDays(1)));
        empresa.setVencimientoContrato(hoy.plusMonths(12));
        assertTrue(servicio.accesoPermitido(empresa, hoy.plusDays(1)));
        empresa.setActivo(false);
        assertFalse(servicio.accesoPermitido(empresa, hoy.plusDays(1)));
    }

    @Test void coberturaDePagoVencidaBloqueaHastaRegistrarRenovacion() {
        Empresa empresa = new Empresa(); empresa.setActivo(true);
        empresa.setVencimientoContrato(hoy.plusMonths(1));
        assertTrue(servicio.accesoPermitido(empresa, hoy));
        assertFalse(servicio.pagoAlDia(empresa, hoy));
        empresa.setPagoCubiertoHasta(hoy);
        assertTrue(servicio.pagoAlDia(empresa, hoy));
        assertTrue(servicio.accesoPermitido(empresa, hoy));
        assertFalse(servicio.accesoPermitido(empresa, hoy.plusDays(1)));
        assertEquals("PAGO_VENCIDO", servicio.estado(empresa, hoy.plusDays(1)));
        empresa.setPagoCubiertoHasta(hoy.plusMonths(1));
        assertTrue(servicio.accesoPermitido(empresa, hoy.plusDays(1)));
    }
}
