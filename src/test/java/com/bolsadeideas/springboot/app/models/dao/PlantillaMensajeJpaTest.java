package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.PlantillaMensaje;
import com.bolsadeideas.springboot.app.models.entity.TipoMensaje;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DataIntegrityViolationException;

import javax.persistence.EntityManager;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
class PlantillaMensajeJpaTest {
    @Autowired EmpresaRepository empresas;
    @Autowired PlantillaMensajeRepository plantillas;
    @Autowired EntityManager em;
    @MockBean IUploadFileService uploadFileService;

    private Empresa empresa(String nombre) {
        Empresa e = new Empresa(); e.setNombre(nombre);
        return empresas.save(e);
    }

    @Test
    void cadaEmpresaSoloVeSuPlantilla() {
        Empresa a = empresa("Taller A");
        Empresa b = empresa("Taller B");
        Empresa sinFila = empresa("Taller C");
        plantillas.save(new PlantillaMensaje(a, TipoMensaje.SMS_PEDIDO_TERMINADO, false));
        PlantillaMensaje deB = new PlantillaMensaje(b, TipoMensaje.SMS_PEDIDO_TERMINADO, true);
        deB.setTexto("Hola {cliente}, su pedido {pedido} está listo");
        plantillas.save(deB);
        em.flush(); em.clear();

        Optional<PlantillaMensaje> filaA = plantillas.findByEmpresaIdAndTipo(a.getId(), TipoMensaje.SMS_PEDIDO_TERMINADO);
        Optional<PlantillaMensaje> filaB = plantillas.findByEmpresaIdAndTipo(b.getId(), TipoMensaje.SMS_PEDIDO_TERMINADO);
        assertTrue(filaA.isPresent());
        assertFalse(filaA.get().isActiva());
        assertNull(filaA.get().getTexto());
        assertNotNull(filaA.get().getFechaModificacion());
        assertEquals(a.getId(), filaA.get().getEmpresa().getId());
        assertTrue(filaB.isPresent());
        assertTrue(filaB.get().isActiva());
        assertEquals("Hola {cliente}, su pedido {pedido} está listo", filaB.get().getTexto());
        assertEquals(b.getId(), filaB.get().getEmpresa().getId());

        assertTrue(plantillas.findByEmpresaIdAndTipo(sinFila.getId(), TipoMensaje.SMS_PEDIDO_TERMINADO).isEmpty());
        assertTrue(plantillas.findByEmpresaId(sinFila.getId()).isEmpty());
        assertEquals(1, plantillas.findByEmpresaId(a.getId()).size());
    }

    @Test
    void noPermiteDosFilasDelMismoTipoParaLaMismaEmpresa() {
        Empresa a = empresa("Taller único");
        plantillas.saveAndFlush(new PlantillaMensaje(a, TipoMensaje.SMS_PEDIDO_TERMINADO, true));
        assertThrows(DataIntegrityViolationException.class, () ->
                plantillas.saveAndFlush(new PlantillaMensaje(a, TipoMensaje.SMS_PEDIDO_TERMINADO, false)));
    }

    @Test
    void valoresPorDefectoDelSmsDePedidoTerminado() {
        PlantillaMensaje p = PlantillaMensaje.porDefecto(TipoMensaje.SMS_PEDIDO_TERMINADO);
        assertTrue(p.isActiva());
        assertNull(p.getTexto());
        assertNull(p.getId());
        assertEquals(TipoMensaje.Canal.SMS, TipoMensaje.SMS_PEDIDO_TERMINADO.getCanal());
        assertEquals("Su pedido: {pedido} ha sido finalizado. Gracias por su confianza, puede pasar a recoger cuando pueda!",
                TipoMensaje.SMS_PEDIDO_TERMINADO.getTextoPorDefecto());
    }

    @Test
    void elTextoPersonalizadoDeUnaEmpresaNoApareceEnOtra() {
        Empresa a = empresa("Taller con texto");
        Empresa b = empresa("Taller sin fila");
        PlantillaMensaje deA = new PlantillaMensaje(a, TipoMensaje.SMS_PEDIDO_TERMINADO, true);
        deA.setTexto("Solo para A {pedido}");
        plantillas.save(deA);
        em.flush(); em.clear();

        assertEquals("Solo para A {pedido}",
                plantillas.findByEmpresaIdAndTipo(a.getId(), TipoMensaje.SMS_PEDIDO_TERMINADO).get().getTexto());
        assertTrue(plantillas.findByEmpresaIdAndTipo(b.getId(), TipoMensaje.SMS_PEDIDO_TERMINADO).isEmpty());
        assertTrue(plantillas.findByEmpresaId(b.getId()).stream()
                .noneMatch(p -> "Solo para A {pedido}".equals(p.getTexto())));
    }
}
