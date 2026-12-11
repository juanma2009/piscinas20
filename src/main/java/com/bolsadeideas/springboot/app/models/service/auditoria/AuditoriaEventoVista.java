package com.bolsadeideas.springboot.app.models.service.auditoria;

import com.bolsadeideas.springboot.app.models.entity.AuditoriaEvento;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Fila de la pantalla de auditoría (spec D10), con los textos ya preparados. Los valores se muestran con
 * {@code th:text} (escapados): nunca {@code th:utext}.
 */
public final class AuditoriaEventoVista {

    public static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final DateTimeFormatter FORMATO = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final ObjectMapper JSON = new ObjectMapper();

    private final Long id;
    private final ZonedDateTime fecha;
    private final String fechaTexto;
    private final Long empresaId;
    private final Long usuarioId;
    private final String username;
    private final String usuarioNombre;
    private final String usuarioTexto;
    private final String categoria;
    private final String categoriaTexto;
    private final String tipo;
    private final String tipoTexto;
    private final String motivo;
    private final String motivoTexto;
    private final String eventoTexto;
    private final String seccion;
    private final String seccionTexto;
    private final String entidad;
    private final String entidadTexto;
    private final String entidadId;
    private final String entidadRef;
    private final String registroTexto;
    private final String ruta;
    private final String ip;
    private final String userAgent;
    private final String dispositivo;
    private final String detalle;
    private final List<LineaCambio> cambios;

    private AuditoriaEventoVista(AuditoriaEvento e) {
        this.id = e.getId();
        this.fecha = e.getFecha() == null ? null : e.getFecha().atZone(MADRID);
        this.fechaTexto = fecha == null ? "" : FORMATO.format(fecha);
        this.empresaId = e.getEmpresaId();
        this.usuarioId = e.getUsuarioId();
        this.username = e.getUsername();
        this.usuarioNombre = e.getUsuarioNombre();
        this.usuarioTexto = textoUsuario(e.getUsuarioNombre(), e.getUsername());
        this.categoria = e.getCategoria() == null ? null : e.getCategoria().name();
        this.categoriaTexto = e.getCategoria() == null ? null : e.getCategoria().getTexto();
        this.tipo = e.getTipo() == null ? null : e.getTipo().name();
        this.tipoTexto = e.getTipo() == null ? null : e.getTipo().getTexto();
        this.motivo = e.getMotivo();
        this.motivoTexto = MotivoAuditoria.textoDe(e.getMotivo());
        this.eventoTexto = motivoTexto == null ? tipoTexto : tipoTexto + " (" + motivoTexto + ")";
        this.seccion = e.getSeccion() == null ? null : e.getSeccion().name();
        this.seccionTexto = e.getSeccion() == null ? null : e.getSeccion().getTexto();
        this.entidad = e.getEntidad() == null ? null : e.getEntidad().name();
        this.entidadTexto = e.getEntidad() == null ? null : e.getEntidad().getTexto();
        this.entidadId = e.getEntidadId();
        this.entidadRef = e.getEntidadRef();
        this.registroTexto = textoRegistro(entidadTexto, e.getEntidadRef(), e.getEntidadId());
        this.ruta = e.getRuta();
        this.ip = e.getIp();
        this.userAgent = e.getUserAgent();
        this.dispositivo = DescripcionNavegador.de(e.getUserAgent());
        this.detalle = e.getDetalle();
        this.cambios = lineas(e.getDetalle());
    }

    public static AuditoriaEventoVista de(AuditoriaEvento evento) {
        return new AuditoriaEventoVista(evento);
    }

    static String textoUsuario(String nombre, String username) {
        if (username == null && nombre == null) {
            return "Desconocido";
        }
        if (nombre == null || nombre.equals(username)) {
            return username;
        }
        return username == null ? nombre : nombre + " (" + username + ")";
    }

    private static String textoRegistro(String entidadTexto, String ref, String id) {
        if (entidadTexto == null) {
            return null;
        }
        String valor = ref != null ? ref : id;
        return valor == null ? entidadTexto : entidadTexto + " " + valor;
    }

    /** Convierte el JSON de {@code detalle} en líneas "campo: antes → después". Si no es JSON, una línea con el texto. */
    static List<LineaCambio> lineas(String detalle) {
        if (detalle == null || detalle.isBlank()) {
            return Collections.emptyList();
        }
        List<LineaCambio> lineas = new ArrayList<>();
        try {
            JsonNode raiz = JSON.readTree(detalle);
            if (raiz == null || !raiz.isObject()) {
                return List.of(new LineaCambio("detalle", null, detalle));
            }
            Iterator<Map.Entry<String, JsonNode>> it = raiz.fields();
            while (it.hasNext()) {
                Map.Entry<String, JsonNode> campo = it.next();
                JsonNode v = campo.getValue();
                if (v.isObject() && (v.has("antes") || v.has("despues"))) {
                    lineas.add(new LineaCambio(campo.getKey(), texto(v.get("antes")), texto(v.get("despues"))));
                } else if (v.isObject() && v.has("cambio")) {
                    lineas.add(new LineaCambio(campo.getKey(), null, texto(v.get("cambio"))));
                } else {
                    lineas.add(new LineaCambio(campo.getKey(), null, v.isValueNode() ? texto(v) : v.toString()));
                }
            }
        } catch (JsonProcessingException e) {
            // Detalle truncado o no JSON: se muestra tal cual (escapado en la plantilla).
            return List.of(new LineaCambio("detalle", null, detalle));
        }
        return lineas;
    }

    private static String texto(JsonNode n) {
        return n == null || n.isNull() ? null : n.asText();
    }

    /** Una línea de "Ver cambios". {@code antes} es nulo cuando no hay valor anterior que mostrar. */
    public static final class LineaCambio {
        private final String campo;
        private final String antes;
        private final String despues;

        public LineaCambio(String campo, String antes, String despues) {
            this.campo = campo;
            this.antes = antes;
            this.despues = despues;
        }

        public String getCampo() {
            return campo;
        }

        public String getAntes() {
            return antes;
        }

        public String getDespues() {
            return despues;
        }
    }

    public Long getId() { return id; }
    public ZonedDateTime getFecha() { return fecha; }
    public String getFechaTexto() { return fechaTexto; }
    public Long getEmpresaId() { return empresaId; }
    public Long getUsuarioId() { return usuarioId; }
    public String getUsername() { return username; }
    public String getUsuarioNombre() { return usuarioNombre; }
    public String getUsuarioTexto() { return usuarioTexto; }
    public String getCategoria() { return categoria; }
    public String getCategoriaTexto() { return categoriaTexto; }
    public String getTipo() { return tipo; }
    public String getTipoTexto() { return tipoTexto; }
    public String getMotivo() { return motivo; }
    public String getMotivoTexto() { return motivoTexto; }
    public String getEventoTexto() { return eventoTexto; }
    public String getSeccion() { return seccion; }
    public String getSeccionTexto() { return seccionTexto; }
    public String getEntidad() { return entidad; }
    public String getEntidadTexto() { return entidadTexto; }
    public String getEntidadId() { return entidadId; }
    public String getEntidadRef() { return entidadRef; }
    public String getRegistroTexto() { return registroTexto; }
    public String getRuta() { return ruta; }
    public String getIp() { return ip; }
    public String getUserAgent() { return userAgent; }
    public String getDispositivo() { return dispositivo; }
    public String getDetalle() { return detalle; }
    public List<LineaCambio> getCambios() { return cambios; }
    public boolean isTieneCambios() { return !cambios.isEmpty(); }
}
