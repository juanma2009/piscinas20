package com.bolsadeideas.springboot.app.models.service.auditoria;

import com.bolsadeideas.springboot.app.models.entity.CategoriaAuditoria;
import com.bolsadeideas.springboot.app.models.entity.SeccionAuditoria;
import com.bolsadeideas.springboot.app.models.entity.TipoEventoAuditoria;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/**
 * Filtros de la pantalla de auditoría (spec D10). Se enlaza desde los parámetros de la petición.
 * {@code empresaId} y {@code sinEmpresa} solo se usan en la vista del superadministrador: en la del
 * taller la empresa sale siempre de {@code TenantContext} y estos campos se ignoran.
 * Fechas en días de {@code Europe/Madrid}, ambas inclusive.
 */
@Getter
@Setter
public class FiltroAuditoria {

    private Long usuarioId;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate desde;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate hasta;

    private CategoriaAuditoria categoria;

    private TipoEventoAuditoria tipo;

    private SeccionAuditoria seccion;

    /** Solo superadministrador. */
    private Long empresaId;

    /** Solo superadministrador: eventos sin empresa (superadministradores y fallos de usuarios inexistentes). */
    private boolean sinEmpresa;
}
