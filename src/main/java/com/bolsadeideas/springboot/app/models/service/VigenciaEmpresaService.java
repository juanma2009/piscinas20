package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.entity.Empresa;
import org.springframework.stereotype.Service;
import java.time.LocalDate;

@Service
public class VigenciaEmpresaService {
    public boolean accesoPermitido(Empresa empresa, LocalDate hoy) {
        return empresa != null && empresa.isActivo()
                && (empresa.getInicioContrato() == null || !hoy.isBefore(empresa.getInicioContrato()))
                && (empresa.getVencimientoContrato() == null || !hoy.isAfter(empresa.getVencimientoContrato()))
                && (empresa.getPagoCubiertoHasta() == null || !hoy.isAfter(empresa.getPagoCubiertoHasta()));
    }

    public String estado(Empresa empresa, LocalDate hoy) {
        if (empresa == null) return "EMPRESA_NO_ENCONTRADA";
        if (!empresa.isActivo()) return "DESACTIVADA";
        if (empresa.getInicioContrato() != null && hoy.isBefore(empresa.getInicioContrato())) return "PENDIENTE_INICIO";
        if (empresa.getVencimientoContrato() != null && hoy.isAfter(empresa.getVencimientoContrato())) return "VENCIDA";
        if (empresa.getPagoCubiertoHasta() != null && hoy.isAfter(empresa.getPagoCubiertoHasta())) return "PAGO_VENCIDO";
        return empresa.getVencimientoContrato() == null ? "SIN_PLAZO_CONFIGURADO" : "VIGENTE";
    }

    public boolean pagoAlDia(Empresa empresa, LocalDate hoy) {
        return empresa != null && empresa.getPagoCubiertoHasta() != null
                && !hoy.isAfter(empresa.getPagoCubiertoHasta());
    }
}
