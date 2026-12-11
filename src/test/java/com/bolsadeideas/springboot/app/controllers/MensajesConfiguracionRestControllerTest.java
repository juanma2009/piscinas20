package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.PlantillaMensajeRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.PlantillaMensaje;
import com.bolsadeideas.springboot.app.models.entity.TipoMensaje;
import com.bolsadeideas.springboot.app.models.service.PlantillaMensajeService;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Unitario: la empresa sale de TenantContext y nunca de la petición. */
class MensajesConfiguracionRestControllerTest {

    private PlantillaMensajeRepository plantillas;
    private EmpresaRepository empresas;
    private MensajesConfiguracionRestController controller;

    @BeforeEach
    void preparar() {
        plantillas = mock(PlantillaMensajeRepository.class);
        empresas = mock(EmpresaRepository.class);
        when(plantillas.findByEmpresaIdAndTipo(any(), any())).thenReturn(Optional.empty());
        when(plantillas.save(any(PlantillaMensaje.class))).thenAnswer(inv -> inv.getArgument(0));
        controller = new MensajesConfiguracionRestController(new PlantillaMensajeService(plantillas, empresas), empresas);
    }

    @AfterEach
    void limpiar() {
        TenantContext.clear();
    }

    private static Empresa empresa(Long id) {
        Empresa e = new Empresa();
        e.setId(id);
        return e;
    }

    @Test
    void getSinFilaDevuelveActivadaConTextoPorDefecto() {
        TenantContext.setCurrentTenant(7L);
        ResponseEntity<Map<String, Object>> r = controller.obtener("SMS_PEDIDO_TERMINADO");
        assertEquals(HttpStatus.OK, r.getStatusCode());
        Map<String, Object> json = r.getBody();
        assertEquals("SMS_PEDIDO_TERMINADO", json.get("tipo"));
        assertEquals(true, json.get("activa"));
        assertEquals(TipoMensaje.SMS_PEDIDO_TERMINADO.getTextoPorDefecto(), json.get("texto"));
        assertEquals(TipoMensaje.SMS_PEDIDO_TERMINADO.getTextoPorDefecto(), json.get("textoPorDefecto"));
        assertEquals(false, json.get("personalizado"));
        verify(plantillas).findByEmpresaIdAndTipo(7L, TipoMensaje.SMS_PEDIDO_TERMINADO);
    }

    @Test
    void putCambiaSoloLaPlantillaDeLaEmpresaDelContexto() {
        TenantContext.setCurrentTenant(7L);
        when(empresas.findById(7L)).thenReturn(Optional.of(empresa(7L)));
        ResponseEntity<Map<String, Object>> r =
                controller.guardar("SMS_PEDIDO_TERMINADO", Collections.singletonMap("activa", false));
        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertEquals(false, r.getBody().get("activa"));

        ArgumentCaptor<PlantillaMensaje> captor = ArgumentCaptor.forClass(PlantillaMensaje.class);
        verify(plantillas).save(captor.capture());
        assertEquals(7L, captor.getValue().getEmpresa().getId());
        assertFalse(captor.getValue().isActiva());
        verify(plantillas, never()).findByEmpresaIdAndTipo(eq(8L), any());
        verify(empresas, never()).findById(8L);
    }

    @Test
    void putIgnoraUnEmpresaIdEnElCuerpo() {
        TenantContext.setCurrentTenant(7L);
        when(empresas.findById(7L)).thenReturn(Optional.of(empresa(7L)));
        Map<String, Object> cuerpo = new java.util.HashMap<>();
        cuerpo.put("activa", false);
        cuerpo.put("empresaId", 8L);
        controller.guardar("SMS_PEDIDO_TERMINADO", cuerpo);
        ArgumentCaptor<PlantillaMensaje> captor = ArgumentCaptor.forClass(PlantillaMensaje.class);
        verify(plantillas).save(captor.capture());
        assertEquals(7L, captor.getValue().getEmpresa().getId());
    }

    @Test
    void tipoDesconocidoDevuelve400() {
        TenantContext.setCurrentTenant(7L);
        assertEquals(HttpStatus.BAD_REQUEST, controller.obtener("NO_EXISTE").getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST,
                controller.guardar("NO_EXISTE", Collections.singletonMap("activa", true)).getStatusCode());
        verifyNoInteractions(plantillas);
    }

    @Test
    void putSinActivaNiTextoDevuelve400() {
        TenantContext.setCurrentTenant(7L);
        assertEquals(HttpStatus.BAD_REQUEST, controller.guardar("SMS_PEDIDO_TERMINADO", null).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST,
                controller.guardar("SMS_PEDIDO_TERMINADO", new java.util.HashMap<>()).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST,
                controller.guardar("SMS_PEDIDO_TERMINADO", Collections.singletonMap("empresaId", 8L)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST,
                controller.guardar("SMS_PEDIDO_TERMINADO", Collections.singletonMap("activa", "si")).getStatusCode());
        verify(plantillas, never()).save(any());
    }

    @Test
    void sinEmpresaEnElContextoSeDeniega() {
        assertThrows(AccessDeniedException.class, () -> controller.obtener("SMS_PEDIDO_TERMINADO"));
        assertThrows(AccessDeniedException.class,
                () -> controller.guardar("SMS_PEDIDO_TERMINADO", Collections.singletonMap("activa", true)));
        verifyNoInteractions(plantillas);
    }

    // ---- Fase 2: texto editable ----

    private static final String SMS = "SMS_PEDIDO_TERMINADO";

    private static String repetir(char c, int n) {
        char[] a = new char[n];
        java.util.Arrays.fill(a, c);
        return new String(a);
    }

    @Test
    void putTextoCambiaSoloLaFilaDeLaEmpresaDelContexto() {
        TenantContext.setCurrentTenant(7L);
        when(empresas.findById(7L)).thenReturn(Optional.of(empresa(7L)));
        ResponseEntity<Map<String, Object>> r = controller.guardar(SMS, Collections.singletonMap("texto", "Hola {cliente}"));
        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertEquals("Hola {cliente}", r.getBody().get("texto"));
        assertEquals(true, r.getBody().get("personalizado"));
        assertEquals(true, r.getBody().get("activa"));

        ArgumentCaptor<PlantillaMensaje> captor = ArgumentCaptor.forClass(PlantillaMensaje.class);
        verify(plantillas).save(captor.capture());
        assertEquals(7L, captor.getValue().getEmpresa().getId());
        assertEquals("Hola {cliente}", captor.getValue().getTexto());
        verify(plantillas, never()).findByEmpresaIdAndTipo(eq(8L), any());
        verify(empresas, never()).findById(8L);
    }

    @Test
    void putTextoIgnoraUnEmpresaIdEnElCuerpo() {
        TenantContext.setCurrentTenant(7L);
        when(empresas.findById(7L)).thenReturn(Optional.of(empresa(7L)));
        Map<String, Object> cuerpo = new java.util.HashMap<>();
        cuerpo.put("texto", "Hola");
        cuerpo.put("empresaId", 8L);
        assertEquals(HttpStatus.OK, controller.guardar(SMS, cuerpo).getStatusCode());
        ArgumentCaptor<PlantillaMensaje> captor = ArgumentCaptor.forClass(PlantillaMensaje.class);
        verify(plantillas).save(captor.capture());
        assertEquals(7L, captor.getValue().getEmpresa().getId());
        verify(empresas, never()).findById(8L);
    }

    @Test
    void putTextoVacioOLargoDevuelve400ConMensajeYNoGuarda() {
        TenantContext.setCurrentTenant(7L);
        ResponseEntity<Map<String, Object>> vacio = controller.guardar(SMS, Collections.singletonMap("texto", ""));
        assertEquals(HttpStatus.BAD_REQUEST, vacio.getStatusCode());
        assertEquals("El texto del SMS no puede estar vacío", vacio.getBody().get("error"));

        ResponseEntity<Map<String, Object>> espacios = controller.guardar(SMS, Collections.singletonMap("texto", "   "));
        assertEquals(HttpStatus.BAD_REQUEST, espacios.getStatusCode());

        ResponseEntity<Map<String, Object>> nulo = controller.guardar(SMS, Collections.singletonMap("texto", null));
        assertEquals(HttpStatus.BAD_REQUEST, nulo.getStatusCode());

        ResponseEntity<Map<String, Object>> largo =
                controller.guardar(SMS, Collections.singletonMap("texto", repetir('a', 1001)));
        assertEquals(HttpStatus.BAD_REQUEST, largo.getStatusCode());
        assertEquals("El texto del SMS no puede superar los 1000 caracteres", largo.getBody().get("error"));
        verify(plantillas, never()).save(any());
    }

    @Test
    void putActivaYTextoAplicaLosDos() {
        TenantContext.setCurrentTenant(7L);
        when(empresas.findById(7L)).thenReturn(Optional.of(empresa(7L)));
        Map<String, Object> cuerpo = new java.util.HashMap<>();
        cuerpo.put("activa", false);
        cuerpo.put("texto", "x");
        ResponseEntity<Map<String, Object>> r = controller.guardar(SMS, cuerpo);
        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertEquals(false, r.getBody().get("activa"));
        assertEquals("x", r.getBody().get("texto"));
        ArgumentCaptor<PlantillaMensaje> captor = ArgumentCaptor.forClass(PlantillaMensaje.class);
        verify(plantillas, times(1)).save(captor.capture());
        assertFalse(captor.getValue().isActiva());
        assertEquals("x", captor.getValue().getTexto());
    }

    @Test
    void putSoloActivaNoTocaElTexto() {
        TenantContext.setCurrentTenant(7L);
        PlantillaMensaje fila = new PlantillaMensaje(empresa(7L), TipoMensaje.SMS_PEDIDO_TERMINADO, true);
        fila.setTexto("Personalizado");
        when(plantillas.findByEmpresaIdAndTipo(7L, TipoMensaje.SMS_PEDIDO_TERMINADO)).thenReturn(Optional.of(fila));
        controller.guardar(SMS, Collections.singletonMap("activa", false));
        assertFalse(fila.isActiva());
        assertEquals("Personalizado", fila.getTexto());
    }

    @Test
    void restaurarDejaElTextoPorDefectoSinTocarActiva() {
        TenantContext.setCurrentTenant(7L);
        PlantillaMensaje fila = new PlantillaMensaje(empresa(7L), TipoMensaje.SMS_PEDIDO_TERMINADO, false);
        fila.setTexto("Personalizado");
        when(plantillas.findByEmpresaIdAndTipo(7L, TipoMensaje.SMS_PEDIDO_TERMINADO)).thenReturn(Optional.of(fila));
        ResponseEntity<Map<String, Object>> r = controller.restaurar(SMS);
        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertEquals(false, r.getBody().get("personalizado"));
        assertEquals(false, r.getBody().get("activa"));
        assertEquals(TipoMensaje.SMS_PEDIDO_TERMINADO.getTextoPorDefecto(), r.getBody().get("texto"));
        assertNull(fila.getTexto());
        verify(plantillas, never()).findByEmpresaIdAndTipo(eq(8L), any());
    }

    @Test
    void restaurarTipoDesconocidoOSinEmpresa() {
        assertThrows(AccessDeniedException.class, () -> controller.restaurar(SMS));
        TenantContext.setCurrentTenant(7L);
        assertEquals(HttpStatus.BAD_REQUEST, controller.restaurar("NO_EXISTE").getStatusCode());
        verifyNoInteractions(plantillas);
    }

    @Test
    @SuppressWarnings("unchecked")
    void getIncluyeMarcadoresYEjemploConElTallerDelContexto() {
        Empresa siete = empresa(7L);
        siete.setNombre("Taller Siete");
        siete.setNombreFiscal("Joyería Siete SL");
        siete.setTelefono("957000007");
        Empresa ocho = empresa(8L);
        ocho.setNombreFiscal("Otra empresa SL");
        when(empresas.findById(7L)).thenReturn(Optional.of(siete));
        when(empresas.findById(8L)).thenReturn(Optional.of(ocho));
        TenantContext.setCurrentTenant(7L);

        Map<String, Object> json = controller.obtener(SMS).getBody();
        assertEquals(java.util.Arrays.asList("cliente", "pedido", "taller", "telefonoTaller"), json.get("marcadores"));
        Map<String, Object> ejemplo = (Map<String, Object>) json.get("ejemplo");
        assertEquals("María García", ejemplo.get("cliente"));
        assertEquals("125", ejemplo.get("pedido"));
        assertEquals("Joyería Siete SL", ejemplo.get("taller"));
        assertEquals("957000007", ejemplo.get("telefonoTaller"));
        verify(empresas, never()).findById(8L);
    }
}
