package com.bolsadeideas.springboot.app.models.entity;

/**
 * Sección de la aplicación de un evento de auditoría (P-120, spec D9; columna
 * {@code auditoria_eventos.seccion}, máx. 40). La correspondencia con las rutas la hace
 * el interceptor de navegación (F3). No renombrar valores existentes: se guardan como texto.
 */
public enum SeccionAuditoria {
    CLIENTES("Clientes"),
    TRABAJOS("Trabajos"),
    PRESUPUESTOS("Presupuestos"),
    FACTURAS("Facturas"),
    ALBARANES("Albaranes"),
    CITAS("Citas"),
    INVENTARIO("Inventario"),
    CONFIGURACION("Configuración"),
    GESTION("Gestión"),
    ADMINISTRACION("Administración"),
    AUDITORIA("Auditoría"),
    OTRAS("Otras"),
    SUPERADMIN("Superadministración");

    private final String texto;

    SeccionAuditoria(String texto) {
        this.texto = texto;
    }

    public String getTexto() {
        return texto;
    }
}
