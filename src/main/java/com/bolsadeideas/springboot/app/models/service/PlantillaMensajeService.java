package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.PlantillaMensajeRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.PlantillaMensaje;
import com.bolsadeideas.springboot.app.models.entity.TipoMensaje;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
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

    /** Los cuatro marcadores, en el orden en que se muestran en Configuración. */
    public static final List<String> MARCADORES = Collections.unmodifiableList(Arrays.asList(
            MARCADOR_CLIENTE, MARCADOR_PEDIDO, MARCADOR_TALLER, MARCADOR_TELEFONO_TALLER));

    /** Valores de ejemplo para la vista previa de Configuración (el taller sale de la empresa real). */
    public static final String MARCADOR_EJEMPLO_CLIENTE = "María García";
    public static final String MARCADOR_EJEMPLO_PEDIDO = "125";

    public static final String ERROR_TEXTO_VACIO = "El texto del SMS no puede estar vacío";
    public static final String ERROR_TEXTO_LARGO =
            "El texto del SMS no puede superar los " + PlantillaMensaje.TEXTO_MAX + " caracteres";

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

    /** Cambia el texto de la empresa (valida, recorta y guarda null si es el de por defecto); crea la fila si no existe. */
    @Transactional
    public PlantillaMensaje cambiarTexto(Long empresaId, TipoMensaje tipo, String texto) {
        return guardar(empresaId, tipo, null, texto, true);
    }

    /**
     * Aplica {@code activa} y/o {@code texto} (los nulos no se tocan) en una sola escritura.
     * Lanza {@link IllegalArgumentException} si no llega ninguno o el texto no es válido, sin modificar nada.
     */
    @Transactional
    public PlantillaMensaje guardar(Long empresaId, TipoMensaje tipo, Boolean activa, String texto) {
        return guardar(empresaId, tipo, activa, texto, texto != null);
    }

    private PlantillaMensaje guardar(Long empresaId, TipoMensaje tipo, Boolean activa, String texto, boolean cambiaTexto) {
        Objects.requireNonNull(empresaId, "empresaId");
        Objects.requireNonNull(tipo, "tipo");
        if (activa == null && !cambiaTexto) {
            throw new IllegalArgumentException("Hay que indicar 'activa' y/o 'texto'");
        }
        String textoGuardado = cambiaTexto ? normalizarTexto(tipo, texto) : null;

        PlantillaMensaje plantilla = plantillas.findByEmpresaIdAndTipo(empresaId, tipo).orElse(null);
        if (plantilla == null) {
            Empresa empresa = empresas.findById(empresaId)
                    .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada: " + empresaId));
            plantilla = new PlantillaMensaje(empresa, tipo, tipo.isActivoPorDefecto());
        }
        if (activa != null) {
            plantilla.setActiva(activa);
        }
        if (cambiaTexto) {
            plantilla.setTexto(textoGuardado);
        }
        PlantillaMensaje guardada = plantillas.save(plantilla);
        log.info("Plantilla {} de la empresa {} guardada: activa={}, texto {} ({} caracteres)", tipo, empresaId,
                plantilla.isActiva(), cambiaTexto ? (textoGuardado == null ? "por defecto" : "personalizado") : "sin cambios",
                cambiaTexto && textoGuardado != null ? textoGuardado.length() : 0);
        return guardada;
    }

    /** Valida el texto y devuelve lo que se guarda: recortado, o null si coincide con el de por defecto. */
    private static String normalizarTexto(TipoMensaje tipo, String texto) {
        String limpio = texto != null ? texto.trim() : "";
        if (limpio.isEmpty()) {
            throw new IllegalArgumentException(ERROR_TEXTO_VACIO);
        }
        if (limpio.length() > PlantillaMensaje.TEXTO_MAX) {
            throw new IllegalArgumentException(ERROR_TEXTO_LARGO);
        }
        return limpio.equals(tipo.getTextoPorDefecto()) ? null : limpio;
    }

    /** Vuelve al texto por defecto sin tocar {@code activa}. Si no hay fila, no crea ninguna. */
    @Transactional
    public PlantillaMensaje restaurarTexto(Long empresaId, TipoMensaje tipo) {
        Objects.requireNonNull(empresaId, "empresaId");
        Objects.requireNonNull(tipo, "tipo");
        PlantillaMensaje plantilla = plantillas.findByEmpresaIdAndTipo(empresaId, tipo).orElse(null);
        if (plantilla == null) {
            return PlantillaMensaje.porDefecto(tipo);
        }
        plantilla.setTexto(null);
        PlantillaMensaje guardada = plantillas.save(plantilla);
        log.info("Plantilla {} de la empresa {}: texto restaurado al de por defecto", tipo, empresaId);
        return guardada;
    }

    /** Valores de {taller} (nombre fiscal o, si está vacío, nombre) y {telefonoTaller} (vacío si es nulo). */
    public static Map<String, String> valoresTaller(Empresa empresa) {
        Map<String, String> v = new HashMap<>();
        String taller = "";
        String telefonoTaller = "";
        if (empresa != null) {
            taller = empresa.getNombreFiscal() != null && !empresa.getNombreFiscal().trim().isEmpty()
                    ? empresa.getNombreFiscal() : (empresa.getNombre() != null ? empresa.getNombre() : "");
            telefonoTaller = empresa.getTelefono() != null ? empresa.getTelefono() : "";
        }
        v.put(MARCADOR_TALLER, taller);
        v.put(MARCADOR_TELEFONO_TALLER, telefonoTaller);
        return v;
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
