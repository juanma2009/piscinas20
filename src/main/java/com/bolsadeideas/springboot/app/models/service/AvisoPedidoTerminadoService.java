package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.apisms.AppSms;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Pedido;
import com.bolsadeideas.springboot.app.models.entity.PlantillaMensaje;
import com.bolsadeideas.springboot.app.models.entity.TipoMensaje;
import com.bolsadeideas.springboot.app.util.TenantContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * SMS al cliente cuando su pedido pasa a "Fin" (P-126).
 * <p>
 * Aplica la configuración de la empresa del propio pedido ({@link PlantillaMensajeService}),
 * rellena {@code enviadoSms}, {@code estadoEnvioSms} y {@code fechaEnvioSms} del pedido y
 * <b>no lo guarda</b>: lo guarda quien llama. En los logs solo se escriben el id del pedido,
 * el id de la empresa y el código HTTP; nunca el teléfono ni el texto (convención P-116).
 */
@Slf4j
@Service
public class AvisoPedidoTerminadoService {

    public static final String ESTADO_FIN = "Fin";

    public static final String ESTADO_ENVIADO = "ENVIADO";
    public static final String ESTADO_ERROR_PREFIJO = "ERROR: ";
    public static final String ESTADO_SIN_TELEFONO = "SIN_TELEFONO";
    public static final String ESTADO_DESACTIVADO = "DESACTIVADO";
    public static final String ESTADO_DESACTIVADO_CLIENTE = "DESACTIVADO_CLIENTE";

    public static final String AVISO_SIN_TELEFONO =
            "El pedido se ha guardado, pero no se ha enviado el SMS: el cliente no tiene teléfono.";
    public static final String AVISO_ERROR =
            "El pedido se ha guardado, pero el SMS no se pudo enviar.";

    /** Resultado del intento de aviso. {@link #getAviso()} es el texto a mostrar al usuario o nulo. */
    public enum ResultadoSms {
        /** No procede: no hay transición a "Fin", ya se envió o no se puede determinar la empresa. */
        NO_APLICA(null),
        ENVIADO(null),
        ERROR(AVISO_ERROR),
        SIN_TELEFONO(AVISO_SIN_TELEFONO),
        DESACTIVADO(null),
        /** El cliente tiene marcada la casilla "No enviar SMS": decisión suya, sin aviso. */
        DESACTIVADO_CLIENTE(null);

        private final String aviso;

        ResultadoSms(String aviso) {
            this.aviso = aviso;
        }

        public String getAviso() {
            return aviso;
        }
    }

    private final AppSms appSms;
    private final PlantillaMensajeService plantillaMensajeService;
    private final EmpresaRepository empresaRepository;

    public AvisoPedidoTerminadoService(AppSms appSms,
                                       PlantillaMensajeService plantillaMensajeService,
                                       EmpresaRepository empresaRepository) {
        this.appSms = appSms;
        this.plantillaMensajeService = plantillaMensajeService;
        this.empresaRepository = empresaRepository;
    }

    /**
     * Envía el SMS de pedido terminado si procede y deja el estado en el pedido (sin guardarlo).
     * Procede solo en la transición a "Fin" (el estado anterior no era "Fin", sin distinguir mayúsculas;
     * nulo cuenta como "no Fin") y si el pedido no tiene ya {@code enviadoSms=true}. Si no procede, no
     * toca el pedido.
     * <p>
     * Orden: transición → ya enviado → empresa → opción del taller → casilla del cliente → teléfono → envío.
     */
    public ResultadoSms notificarSiProcede(Pedido pedido, String estadoAnterior) {
        if (pedido == null || !ESTADO_FIN.equalsIgnoreCase(pedido.getEstado())) {
            return ResultadoSms.NO_APLICA;
        }
        if (estadoAnterior != null && ESTADO_FIN.equalsIgnoreCase(estadoAnterior.trim())) {
            return ResultadoSms.NO_APLICA;
        }
        if (Boolean.TRUE.equals(pedido.getEnviadoSms())) {
            return ResultadoSms.NO_APLICA;
        }

        Long empresaId = pedido.getEmpresa() != null ? pedido.getEmpresa().getId() : null;
        Long tenantId = TenantContext.getCurrentTenant();
        if (empresaId == null) {
            log.warn("Pedido {} sin empresa: no se envía el SMS de pedido terminado", pedido.getNpedido());
            return ResultadoSms.NO_APLICA;
        }
        if (tenantId != null && !tenantId.equals(empresaId)) {
            log.warn("Pedido {} de la empresa {} tratado desde la empresa {}: no se envía el SMS",
                    pedido.getNpedido(), empresaId, tenantId);
            return ResultadoSms.NO_APLICA;
        }

        PlantillaMensaje plantilla = plantillaMensajeService.obtener(empresaId, TipoMensaje.SMS_PEDIDO_TERMINADO);
        if (!plantilla.isActiva()) {
            pedido.setEnviadoSms(false);
            pedido.setEstadoEnvioSms(ESTADO_DESACTIVADO);
            log.info("SMS de pedido terminado desactivado en la empresa {} (pedido {})", empresaId, pedido.getNpedido());
            return ResultadoSms.DESACTIVADO;
        }

        Cliente cliente = pedido.getCliente();
        if (cliente != null && cliente.isNoRecibirSms()) {
            pedido.setEnviadoSms(false);
            pedido.setEstadoEnvioSms(ESTADO_DESACTIVADO_CLIENTE);
            log.info("Pedido {} (empresa {}): el cliente no quiere SMS, no se envía", pedido.getNpedido(), empresaId);
            return ResultadoSms.DESACTIVADO_CLIENTE;
        }
        String telefono = cliente != null ? cliente.getTelefono() : null;
        if (telefono == null || telefono.trim().isEmpty()) {
            pedido.setEnviadoSms(false);
            pedido.setEstadoEnvioSms(ESTADO_SIN_TELEFONO);
            log.info("Pedido {} (empresa {}): el cliente no tiene teléfono, no se envía el SMS",
                    pedido.getNpedido(), empresaId);
            return ResultadoSms.SIN_TELEFONO;
        }

        Empresa empresa = empresaRepository.findById(empresaId).orElse(null);
        String texto = plantillaMensajeService.renderizar(
                plantillaMensajeService.textoEfectivo(plantilla), valores(pedido, cliente, empresa));

        int codigo;
        try {
            ResponseEntity<String> respuesta = appSms.sendMessage(telefono.trim(), texto);
            codigo = respuesta != null ? respuesta.getStatusCodeValue() : 0;
        } catch (RuntimeException e) {
            log.error("Pedido {} (empresa {}): excepción al enviar el SMS ({})",
                    pedido.getNpedido(), empresaId, e.getClass().getSimpleName());
            codigo = 0;
        }

        if (codigo == 200) {
            pedido.setEnviadoSms(true);
            pedido.setEstadoEnvioSms(ESTADO_ENVIADO);
            pedido.setFechaEnvioSms(new Date());
            log.info("SMS de pedido terminado enviado: pedido {}, empresa {}, HTTP {}",
                    pedido.getNpedido(), empresaId, codigo);
            return ResultadoSms.ENVIADO;
        }
        pedido.setEnviadoSms(false);
        pedido.setEstadoEnvioSms(ESTADO_ERROR_PREFIJO + codigo);
        log.warn("Error al enviar el SMS de pedido terminado: pedido {}, empresa {}, HTTP {}",
                pedido.getNpedido(), empresaId, codigo);
        return ResultadoSms.ERROR;
    }

    /**
     * Valores de los marcadores {cliente}, {pedido}, {taller} y {telefonoTaller}.
     * {pedido} es el número por empresa ({@code numeroEmpresa}) o, si es nulo, {@code npedido}.
     */
    Map<String, String> valores(Pedido pedido, Cliente cliente, Empresa empresa) {
        Map<String, String> v = new HashMap<>(PlantillaMensajeService.valoresTaller(empresa));
        String nombre = cliente != null && cliente.getNombre() != null ? cliente.getNombre().trim() : "";
        String apellido = cliente != null && cliente.getApellido() != null ? cliente.getApellido().trim() : "";
        v.put(PlantillaMensajeService.MARCADOR_CLIENTE, (nombre + " " + apellido).trim());
        Long numero = pedido.getNumeroEmpresa() != null ? pedido.getNumeroEmpresa() : pedido.getNpedido();
        v.put(PlantillaMensajeService.MARCADOR_PEDIDO, numero != null ? String.valueOf(numero) : "");
        return v;
    }
}
