package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.PlantillaMensajeRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.PlantillaMensaje;
import com.bolsadeideas.springboot.app.models.entity.TipoMensaje;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Plantillas de mensaje al cliente por empresa (P-126). Genérico por {@link TipoMensaje}:
 * P-122 y P-117 lo reutilizarán para los WhatsApp.
 * <p>
 * El {@code empresaId} lo decide siempre quien llama a partir de TenantContext o de la empresa
 * del propio pedido, nunca de un parámetro de la petición.
 */
@Slf4j
@Service
public class PlantillaMensajeService {

    /** Marcadores admitidos en las plantillas. */
    public static final String MARCADOR_CLIENTE = "cliente";
    public static final String MARCADOR_PEDIDO = "pedido";
    public static final String MARCADOR_TALLER = "taller";
    public static final String MARCADOR_TELEFONO_TALLER = "telefonoTaller";

    private static final Pattern MARCADOR = Pattern.compile("\\{([A-Za-z]+)\\}");

    private final PlantillaMensajeRepository plantillas;
    private final EmpresaRepository empresas;

    public PlantillaMensajeService(PlantillaMensajeRepository plantillas, EmpresaRepository empresas) {
        this.plantillas = plantillas;
        this.empresas = empresas;
    }

    /**
     * Devuelve la plantilla guardada de la empresa o, si no hay fila, un objeto NO persistido con
     * los valores por defecto del tipo.
     */
    @Transactional(readOnly = true)
    public PlantillaMensaje obtener(Long empresaId, TipoMensaje tipo) {
        Objects.requireNonNull(empresaId, "empresaId");
        Objects.requireNonNull(tipo, "tipo");
        return plantillas.findByEmpresaIdAndTipo(empresaId, tipo)
                .orElseGet(() -> PlantillaMensaje.porDefecto(tipo));
    }

    /** Activa o desactiva el mensaje para la empresa; crea la fila si no existe. */
    @Transactional
    public PlantillaMensaje cambiarActiva(Long empresaId, TipoMensaje tipo, boolean activa) {
        Objects.requireNonNull(empresaId, "empresaId");
        Objects.requireNonNull(tipo, "tipo");
        PlantillaMensaje plantilla = plantillas.findByEmpresaIdAndTipo(empresaId, tipo).orElse(null);
        if (plantilla == null) {
            Empresa empresa = empresas.findById(empresaId)
                    .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada: " + empresaId));
            plantilla = new PlantillaMensaje(empresa, tipo, activa);
        } else {
            plantilla.setActiva(activa);
        }
        PlantillaMensaje guardada = plantillas.save(plantilla);
        log.info("Plantilla {} de la empresa {} -> activa={}", tipo, empresaId, activa);
        return guardada;
    }

    /**
     * Sustituye los marcadores {@code {nombre}} por su valor. Un valor nulo se sustituye por cadena
     * vacía y un marcador desconocido (sin clave en {@code valores}) se deja tal cual.
     */
    public String renderizar(String plantilla, Map<String, String> valores) {
        if (plantilla == null) {
            return "";
        }
        Matcher m = MARCADOR.matcher(plantilla);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String clave = m.group(1);
            String reemplazo;
            if (valores != null && valores.containsKey(clave)) {
                String valor = valores.get(clave);
                reemplazo = valor != null ? valor : "";
            } else {
                reemplazo = m.group(0);
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(reemplazo));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** Texto personalizado de la plantilla o, si no lo tiene (nulo o en blanco), el texto por defecto del tipo. */
    public String textoEfectivo(PlantillaMensaje p) {
        if (p.getTexto() != null && !p.getTexto().trim().isEmpty()) {
            return p.getTexto();
        }
        return p.getTipo().getTextoPorDefecto();
    }

    /** true si la plantilla tiene texto propio (no el de por defecto). */
    public boolean esPersonalizada(PlantillaMensaje p) {
        return p.getTexto() != null && !p.getTexto().trim().isEmpty();
    }
}
