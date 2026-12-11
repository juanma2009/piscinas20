package com.bolsadeideas.springboot.app.models.entity;

/**
 * Tipo de evento de auditoría (P-120, spec D4). Cada tipo pertenece a una sola categoría.
 * Se guarda como texto ({@code auditoria_eventos.tipo}, máx. 40): no renombrar valores existentes.
 */
public enum TipoEventoAuditoria {
    LOGIN_OK(CategoriaAuditoria.ACCESO, "Entrada correcta"),
    LOGIN_FALLIDO(CategoriaAuditoria.ACCESO, "Entrada fallida"),
    LOGIN_FALLIDO_LIMITADO(CategoriaAuditoria.ACCESO, "Demasiadas entradas fallidas"),
    LOGOUT(CategoriaAuditoria.ACCESO, "Salida"),
    SESION_CADUCADA(CategoriaAuditoria.ACCESO, "Sesión caducada"),
    DOSFA_CODIGO_ENVIADO(CategoriaAuditoria.ACCESO, "Código de verificación enviado"),
    DOSFA_ENVIO_FALLIDO(CategoriaAuditoria.ACCESO, "Error al enviar el código de verificación"),
    DOSFA_OK(CategoriaAuditoria.ACCESO, "Verificación en dos pasos correcta"),
    DOSFA_FALLIDO(CategoriaAuditoria.ACCESO, "Verificación en dos pasos fallida"),

    ALTA(CategoriaAuditoria.ACCION, "Alta"),
    MODIFICACION(CategoriaAuditoria.ACCION, "Modificación"),
    ANULACION(CategoriaAuditoria.ACCION, "Anulación"),
    BORRADO(CategoriaAuditoria.ACCION, "Borrado"),
    DESCARGA(CategoriaAuditoria.ACCION, "Descarga"),
    ENVIO(CategoriaAuditoria.ACCION, "Envío"),
    EXPORTACION(CategoriaAuditoria.ACCION, "Exportación"),

    VISITA_SECCION(CategoriaAuditoria.NAVEGACION, "Visita a sección");

    private final CategoriaAuditoria categoria;
    private final String texto;

    TipoEventoAuditoria(CategoriaAuditoria categoria, String texto) {
        this.categoria = categoria;
        this.texto = texto;
    }

    public CategoriaAuditoria getCategoria() {
        return categoria;
    }

    public String getTexto() {
        return texto;
    }
}
