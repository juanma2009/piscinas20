package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Factura;
import com.bolsadeideas.springboot.app.models.entity.ItemFactura;
import com.bolsadeideas.springboot.app.models.entity.Pedido;
import com.bolsadeideas.springboot.app.models.service.IClienteService;
import com.bolsadeideas.springboot.app.models.service.PedidoService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** P-140 (F13): GET /api/cliente/ver/{id} sin colecciones perezosas, con el total a pagar y 404 fuera de la empresa. */
class RestClienteControllerTest {

    private final IClienteService clientes = mock(IClienteService.class);
    private final PedidoService pedidos = mock(PedidoService.class);

    private RestClienteController controller() {
        RestClienteController controller = new RestClienteController();
        ReflectionTestUtils.setField(controller, "clienteService", clientes);
        ReflectionTestUtils.setField(controller, "pedidoService", pedidos);
        return controller;
    }

    @Test
    @SuppressWarnings("unchecked")
    void verDevuelvePedidosYFacturasConElTotalAPagar() {
        Cliente cliente = mock(Cliente.class);
        when(cliente.getId()).thenReturn(5L);
        when(cliente.getNombre()).thenReturn("Ana");
        // Fuera de transacción estas colecciones lanzarían LazyInitializationException: no deben usarse.
        when(cliente.getFacturas()).thenThrow(new IllegalStateException("colección perezosa"));
        when(cliente.getPedido()).thenThrow(new IllegalStateException("colección perezosa"));
        when(clientes.findOne(5L)).thenReturn(cliente);

        Pedido pedido = new Pedido();
        pedido.setNpedido(12L);
        pedido.setRef("REF-1");
        pedido.setEstado("PENDIENTE");
        when(pedidos.findAllByClienteIds(5L)).thenReturn(List.of(pedido));

        Factura f68 = new Factura();
        f68.setId(68L);
        f68.setNfactura("F-2026-000068");
        ItemFactura linea = new ItemFactura();
        linea.setCantidad(1);
        linea.setPrecioEmitido(56.0);
        linea.setDescuentoEmitido(0.0);
        f68.addItemFactura(linea);
        f68.setIva(21.0);
        f68.setIvaTotal(11.76);
        f68.setTotal(56.0);
        when(clientes.findFacturaByIdPage(eq(5L), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(f68)));

        ResponseEntity<Map<String, Object>> respuesta = controller().ver(5L);

        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        Map<String, Object> cuerpo = respuesta.getBody();
        assertNotNull(cuerpo);
        assertEquals("Ana", cuerpo.get("nombre"));
        List<Map<String, Object>> listaPedidos = (List<Map<String, Object>>) cuerpo.get("pedidos");
        assertEquals(1, listaPedidos.size());
        assertEquals(12L, listaPedidos.get(0).get("npedido"));
        assertEquals("REF-1", listaPedidos.get(0).get("ref"));
        assertEquals("PENDIENTE", listaPedidos.get(0).get("estado"));
        List<Map<String, Object>> listaFacturas = (List<Map<String, Object>>) cuerpo.get("facturas");
        assertEquals(1, listaFacturas.size());
        assertEquals(68L, listaFacturas.get(0).get("id"));
        assertEquals("F-2026-000068", listaFacturas.get(0).get("nfactura"));
        assertEquals(67.76, listaFacturas.get(0).get("total"));
        assertEquals(67.76, listaFacturas.get(0).get("totalAPagar"));
        verify(cliente, never()).getFacturas();
        verify(cliente, never()).getPedido();
        verify(clientes).findFacturaByIdPage(eq(5L), any(Pageable.class));
        verify(pedidos).findAllByClienteIds(5L);
    }

    @Test
    void clienteDeOtraEmpresaOInexistenteDevuelve404() {
        when(clientes.findOne(99L)).thenReturn(null);

        ResponseEntity<Map<String, Object>> respuesta = controller().ver(99L);

        assertEquals(HttpStatus.NOT_FOUND, respuesta.getStatusCode());
        assertNull(respuesta.getBody());
        verifyNoInteractions(pedidos);
        verify(clientes, never()).findFacturaByIdPage(any(), any());
    }
}
