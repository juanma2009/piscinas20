package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.PresupuestoDao;
import com.bolsadeideas.springboot.app.models.entity.Presupuesto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Numeración de presupuestos (P-117, S6): {@code PR-AAAA-NNNNNN}, correlativo por empresa
 * y año de la fecha de emisión, independiente de la serie de facturas. Mismo patrón que
 * {@link NumeracionFacturaService}: bloqueo pesimista de la empresa y {@code max + 1}.
 */
@Service
public class NumeracionPresupuestoService {
    private final EmpresaRepository empresas;
    private final PresupuestoDao presupuestos;

    public NumeracionPresupuestoService(EmpresaRepository empresas, PresupuestoDao presupuestos) {
        this.empresas = empresas;
        this.presupuestos = presupuestos;
    }

    @Transactional
    public void asignar(Presupuesto presupuesto, Long empresaId) {
        if (presupuesto.getId() != null || presupuesto.getNumero() != null || presupuesto.getNumeroSerie() != null) {
            throw new IllegalArgumentException("El presupuesto ya tiene número asignado.");
        }
        if (presupuesto.getFechaEmision() == null) {
            throw new IllegalArgumentException("Falta la fecha de emisión del presupuesto.");
        }
        empresas.bloquearParaNumeracion(empresaId)
                .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada."));
        int ejercicio = presupuesto.getFechaEmision().getYear();
        Integer ultimo = presupuestos.ultimoNumero(empresaId, ejercicio);
        int siguiente = (ultimo == null ? 0 : ultimo) + 1;
        presupuesto.setEjercicio(ejercicio);
        presupuesto.setNumeroSerie(siguiente);
        presupuesto.setNumero(String.format(Locale.ROOT, "PR-%d-%06d", ejercicio, siguiente));
    }
}
