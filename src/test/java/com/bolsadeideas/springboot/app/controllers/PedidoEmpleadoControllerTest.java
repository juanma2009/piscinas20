package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.dto.OpcionEmpleado;
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Pedido;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.service.ArchivoAdjuntoService;
import com.bolsadeideas.springboot.app.models.service.AvisoPedidoTerminadoService;
import com.bolsadeideas.springboot.app.models.service.EmpleadoNoValidoException;
import com.bolsadeideas.springboot.app.models.service.EmpleadoPedidoService;
import com.bolsadeideas.springboot.app.models.service.PedidoServiceImpl;
import com.bolsadeideas.springboot.app.models.service.PermisosUsuario;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.bind.support.SimpleSessionStatus;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** P-115: el controlador de pedidos delega la asignacion de joyero en EmpleadoPedidoService. */
class PedidoEmpleadoControllerTest {

    private PedidoController controller;
    private PedidoServiceImpl pedidoService;
    private AvisoPedidoTerminadoService avisoService;
    private EmpleadoPedidoService empleadoService;

    @BeforeEach
    void preparar() {
        controller = new PedidoController();
        pedidoService = mock(PedidoServiceImpl.class);
        avisoService = mock(AvisoPedidoTerminadoService.class);
        empleadoService = mock(EmpleadoPedidoService.class);
        ReflectionTestUtils.setField(controller, "pedidoService", pedidoService);
        ReflectionTestUtils.setField(controller, "avisoPedidoTerminadoService", avisoService);
        ReflectionTestUtils.setField(controller, "empleadoPedidoService", empleadoService);
        ReflectionTestUtils.setField(controller, "archivoAdjuntoService", mock(ArchivoAdjuntoService.class));
        // P-134 fase 2a: el permiso de alta/edición se prueba en PedidoGuardarPermisoTest.
        ReflectionTestUtils.setField(controller, "permisosUsuario", mock(PermisosUsuario.class));
    }

    @AfterEach
    void limpiar() {
        TenantContext.clear();
    }

    private ResponseEntity<?> guardar(Pedido pedido, String observacion, String empleadoUsuarioId, Long npedido) {
        return controller.guardar(pedido, new BeanPropertyBindingResult(pedido, "pedido"), new ExtendedModelMap(),
                observacion, null, null, null, null, null, null, null, null, null, null,
                empleadoUsuarioId, null, new RedirectAttributesModelMap(), new SimpleSessionStatus(),
                null, null, null, null, npedido, null, null);
    }

    private static Pedido pedidoConCliente() {
        Pedido p = new Pedido();
        Cliente c = new Cliente();
        c.setId(3L);
        c.setNombre("Cliente");
        p.setCliente(c);
        return p;
    }

    @Test
    void editarPoneLasOpcionesDelServicioYYaNoElEmpleadoFijo() {
        Pedido pedido = pedidoConCliente();
        pedido.setNpedido(5L);
        pedido.setEmpleado("Anselmo");
        List<OpcionEmpleado> opciones = List.of(new OpcionEmpleado(10L, "Ana", false, true));
        when(pedidoService.findPedidoById(5L)).thenReturn(pedido);
        when(empleadoService.usernameLogueado()).thenReturn("ana");
        when(empleadoService.opcionesParaEdicion(pedido, "ana")).thenReturn(opciones);

        Map<String, Object> model = new HashMap<>();
        String vista = controller.editar(5L, model, new RedirectAttributesModelMap());

        assertEquals("pedido/pedidoform", vista);
        assertSame(opciones, model.get("empleados"));
        assertFalse(model.containsKey("empleado"));
        assertFalse(model.containsValue(List.of("Anselmo")));
        verify(empleadoService).opcionesParaEdicion(pedido, "ana");
    }

    @Test
    void edicionConEmpleadoNoValidoResponde400SinGuardarNiSms() {
        Pedido existente = pedidoConCliente();
        existente.setNpedido(5L);
        existente.setObservacion("original");
        existente.setEmpleado("Ana");
        existente.setEmpleadoUsuarioId(10L);
        when(pedidoService.findOne(5L)).thenReturn(existente);
        doThrow(new EmpleadoNoValidoException("Empleado no válido para esta empresa"))
                .when(empleadoService).validarYAsignarEnEdicion(existente, "500");

        ResponseEntity<?> respuesta = guardar(new Pedido(), "cambiada", "500", 5L);

        assertEquals(400, respuesta.getStatusCodeValue());
        assertEquals(Map.of("error", "Empleado no válido para esta empresa"), respuesta.getBody());
        verify(pedidoService, never()).save(any());
        verifyNoInteractions(avisoService);
        assertEquals("original", existente.getObservacion(), "el pedido no se modifica");
        assertEquals(10L, existente.getEmpleadoUsuarioId());
        assertEquals("Ana", existente.getEmpleado());
    }

    @Test
    void altaConIdDeOtraEmpresaResponde400SinGuardar() {
        // Servicio real con repositorio simulado: la empresa 1 solo tiene a "ana" (id 10).
        UserRepository repo = mock(UserRepository.class);
        EmpleadoPedidoService real = new EmpleadoPedidoService();
        ReflectionTestUtils.setField(real, "userRepository", repo);
        ReflectionTestUtils.setField(controller, "empleadoPedidoService", real);
        Empresa empresa = new Empresa();
        empresa.setId(1L);
        User ana = new User();
        ana.setId(10L);
        ana.setUsername("ana");
        ana.setNombre("Ana");
        ana.setEmpresa(empresa);
        when(repo.findAsignablesByEmpresaId(1L)).thenReturn(List.of(ana));
        TenantContext.setCurrentTenant(1L);

        ResponseEntity<?> respuesta = guardar(pedidoConCliente(), null, "500", null);

        assertEquals(400, respuesta.getStatusCodeValue());
        assertEquals(Map.of("error", "Empleado no válido para esta empresa"), respuesta.getBody());
        verify(pedidoService, never()).save(any());
        verify(repo).findAsignablesByEmpresaId(1L);
    }

    @Test
    void altaValidaAsignaAntesDeGuardar() {
        Pedido pedido = pedidoConCliente();
        Pedido guardado = pedidoConCliente();
        guardado.setNpedido(7L);
        when(pedidoService.save(pedido)).thenReturn(guardado);
        when(empleadoService.usernameLogueado()).thenReturn("ana");

        ResponseEntity<?> respuesta = guardar(pedido, null, "", null);

        assertEquals(200, respuesta.getStatusCodeValue());
        var orden = inOrder(empleadoService, pedidoService);
        orden.verify(empleadoService).asignarEnAlta(pedido, "", "ana");
        orden.verify(pedidoService).save(pedido);
    }
}
