package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Pedido;
import com.bolsadeideas.springboot.app.models.service.ArchivoAdjuntoService;
import com.bolsadeideas.springboot.app.models.service.AvisoPedidoTerminadoService;
import com.bolsadeideas.springboot.app.models.service.EmpleadoNoValidoException;
import com.bolsadeideas.springboot.app.models.service.EmpleadoPedidoService;
import com.bolsadeideas.springboot.app.models.service.IClienteService;
import com.bolsadeideas.springboot.app.models.service.PedidoServiceImpl;
import com.bolsadeideas.springboot.app.models.service.PermisosUsuario;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.bind.support.SimpleSessionStatus;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * P-134 fase 2a (criterio 7, F2.9.7): {@code POST /pedidos/form} sirve para alta y edición; la URL deja
 * pasar a quien tenga Crear o Modificar y el controlador exige la casilla concreta antes de escribir.
 * Se llama al método real del controlador (como {@link PedidoEmpleadoControllerTest}); la regla de URL
 * se prueba en {@code SeccionSecurityTest}.
 */
class PedidoGuardarPermisoTest {

    private static final String[] TALLER = {"ROLE_TALLER", "SECCION_TRABAJOS_VER", "SECCION_TRABAJOS_MODIFICAR"};
    private static final String[] TIENDA = {"ROLE_TIENDA", "SECCION_TRABAJOS_VER", "SECCION_TRABAJOS_CREAR",
            "SECCION_TRABAJOS_MODIFICAR"};

    private PedidoController controller;
    private PedidoServiceImpl pedidoService;
    private EmpleadoPedidoService empleadoService;
    private IClienteService clienteService;

    @BeforeEach
    void preparar() {
        controller = new PedidoController();
        pedidoService = mock(PedidoServiceImpl.class);
        empleadoService = mock(EmpleadoPedidoService.class);
        clienteService = mock(IClienteService.class);
        ReflectionTestUtils.setField(controller, "pedidoService", pedidoService);
        ReflectionTestUtils.setField(controller, "clienteService", clienteService);
        ReflectionTestUtils.setField(controller, "empleadoPedidoService", empleadoService);
        ReflectionTestUtils.setField(controller, "avisoPedidoTerminadoService", mock(AvisoPedidoTerminadoService.class));
        ReflectionTestUtils.setField(controller, "archivoAdjuntoService", mock(ArchivoAdjuntoService.class));
        ReflectionTestUtils.setField(controller, "permisosUsuario", new PermisosUsuario());
        // Para no recorrer el guardado completo: si el permiso pasa, la asignación del joyero corta con 400.
        doThrow(new EmpleadoNoValidoException("corte")).when(empleadoService).validarYAsignarEnEdicion(any(), any());
        doThrow(new EmpleadoNoValidoException("corte")).when(empleadoService).asignarEnAlta(any(), any(), any());
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private static void como(String... autoridades) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", "p", autoridades));
    }

    private ResponseEntity<?> guardar(Long npedido) {
        Pedido pedido = new Pedido();
        Cliente c = new Cliente();
        c.setId(3L);
        c.setNombre("Cliente");
        pedido.setCliente(c);
        return controller.guardar(pedido, new BeanPropertyBindingResult(pedido, "pedido"), new ExtendedModelMap(),
                null, null, null, null, null, null, null, null, null, null, null,
                null, null, new RedirectAttributesModelMap(), new SimpleSessionStatus(),
                null, null, null, null, npedido, null, null);
    }

    private Pedido existente(long npedido) {
        Pedido p = new Pedido();
        p.setNpedido(npedido);
        when(pedidoService.findOne(npedido)).thenReturn(p);
        return p;
    }

    @Test
    void tallerNoDaDeAltaUnPedido() {
        como(TALLER);
        assertThrows(AccessDeniedException.class, () -> guardar(null));
        verifyNoInteractions(empleadoService, clienteService);
        verify(pedidoService, never()).save(any());
    }

    @Test
    void tallerNoDaDeAltaConUnNumeroQueNoExiste() {
        // Un npedido inexistente acaba creando un pedido nuevo: también exige Crear.
        como(TALLER);
        assertThrows(AccessDeniedException.class, () -> guardar(999L));
        verify(pedidoService).findOne(999L);
        verifyNoInteractions(empleadoService);
        verify(pedidoService, never()).save(any());
    }

    @Test
    void tallerEditaUnPedidoExistente() {
        como(TALLER);
        Pedido p = existente(5L);
        ResponseEntity<?> r = guardar(5L);
        assertEquals(400, r.getStatusCodeValue(), "pasa el permiso y llega a la validación del joyero");
        verify(empleadoService).validarYAsignarEnEdicion(p, null);
        verify(pedidoService, times(1)).findOne(5L);
    }

    @Test
    void tiendaDaDeAltaYEdita() {
        como(TIENDA);
        assertEquals(400, guardar(null).getStatusCodeValue());
        verify(empleadoService).asignarEnAlta(any(), any(), any());
        existente(6L);
        assertEquals(400, guardar(6L).getStatusCodeValue());
    }

    @Test
    void soloCrearNoEdita() {
        como("ROLE_X", "SECCION_TRABAJOS_VER", "SECCION_TRABAJOS_CREAR");
        existente(5L);
        assertThrows(AccessDeniedException.class, () -> guardar(5L));
        assertEquals(400, guardar(null).getStatusCodeValue());
    }

    @Test
    void administradorSinSeccionesHaceAmbas() {
        como("ROLE_ADMIN");
        assertEquals(400, guardar(null).getStatusCodeValue());
        existente(5L);
        assertEquals(400, guardar(5L).getStatusCodeValue());
    }

    @Test
    void decisionDelPermiso() {
        assertEquals("SECCION_TRABAJOS_CREAR", PedidoController.permisoParaGuardar(null));
        assertEquals("SECCION_TRABAJOS_MODIFICAR", PedidoController.permisoParaGuardar(new Pedido()));
    }
}
