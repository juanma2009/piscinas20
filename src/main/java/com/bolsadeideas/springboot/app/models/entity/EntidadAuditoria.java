package com.bolsadeideas.springboot.app.models.entity;

/**
 * Tipo de registro afectado por un evento de auditoría (P-120, spec D8; columna
 * {@code auditoria_eventos.entidad}, máx. 40). {@code MOVIMIENTO_CONTABLE} es para #119.
 * No renombrar valores existentes: se guardan como texto.
 */
public enum EntidadAuditoria {
    CLIENTE("Cliente"),
    PEDIDO("Trabajo"),
    FACTURA("Factura"),
    ALBARAN("Albarán"),
    CITA("Cita"),
    PRESUPUESTO("Presupuesto"),
    COMPRA_INVENTARIO("Compra de inventario"),
    ORDEN_PRODUCCION("Orden de producción"),
    MOVIMIENTO_STOCK("Movimiento de stock"),
    PRODUCTO("Producto"),
    PROVEEDOR("Proveedor"),
    METODO_PAGO("Método de pago"),
    GESTOR("Gestor"),
    PLANTILLA_MENSAJE("Plantilla de mensaje"),
    EMPRESA("Empresa"),
    USUARIO("Usuario"),
    ROL("Rol"),
    ESTADO("Estado"),
    GRUPO("Grupo"),
    METAL("Metal"),
    SERVICIO("Servicio"),
    SUBGRUPO("Subgrupo"),
    MOVIMIENTO_CONTABLE("Movimiento contable"),
    AUDITORIA("Auditoría");

    private final String texto;

    EntidadAuditoria(String texto) {
        this.texto = texto;
    }

    public String getTexto() {
        return texto;
    }
}
