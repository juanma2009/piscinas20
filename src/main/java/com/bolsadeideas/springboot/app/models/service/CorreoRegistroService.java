package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.CorreoEnvioRepository;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.entity.CorreoEnvio;
import com.bolsadeideas.springboot.app.models.entity.ResultadoCorreo;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * P-145 1b: guarda una fila de {@link CorreoEnvio} por intento de envío, en su propia transacción
 * ({@code REQUIRES_NEW}): si falla el registro no se deshace la acción que envió el correo, y si esa acción se
 * deshace el registro del intento se conserva. {@link CorreoService} captura cualquier excepción de aquí.
 */
@Service
public class CorreoRegistroService {

    private final CorreoEnvioRepository envios;
    private final EmpresaRepository empresas;

    public CorreoRegistroService(CorreoEnvioRepository envios, EmpresaRepository empresas) {
        this.envios = envios;
        this.empresas = empresas;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrar(Long empresaId, TipoCorreo tipo, String destinatarioPlano, ResultadoCorreo resultado, String error) {
        envios.save(CorreoEnvio.registrar(empresaId == null ? null : empresas.findById(empresaId).orElse(null),
                tipo, destinatarioPlano, resultado, error));
    }
}
