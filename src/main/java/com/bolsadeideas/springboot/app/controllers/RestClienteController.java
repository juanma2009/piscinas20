package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Factura;
import com.bolsadeideas.springboot.app.models.service.IClienteService;
import com.bolsadeideas.springboot.app.models.service.PedidoService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/cliente")
public class RestClienteController {

    private final IClienteService clienteService;
    private final PedidoService pedidoService;

    public RestClienteController(IClienteService clienteService, PedidoService pedidoService) {
        this.clienteService = clienteService;
        this.pedidoService = pedidoService;
    }

    @GetMapping("/listar")
    public Map<String, Object> listar(@RequestParam(name = "page", defaultValue = "0") int page) {
        Pageable pageRequest = PageRequest.of(page, Integer.MAX_VALUE);
        Page<Cliente> clientes = clienteService.findAll(pageRequest);

        List<Map<String, Object>> clientesData = clientes.getContent().stream().map(c -> {
            Map<String, Object> clienteData = new HashMap<>();
            clienteData.put("id", c.getId());
            clienteData.put("nombre", c.getNombre());
            clienteData.put("apellido", c.getApellido());
            clienteData.put("email", c.getEmail());
            clienteData.put("telefono", c.getTelefono());
            return clienteData;
        }).collect(Collectors.toList());

        Map<String, Object> response = new HashMap<>();
        response.put("recordsTotal", clientes.getTotalElements());
        response.put("recordsFiltered", clientes.getTotalElements());
        response.put("data", clientesData);

        return response;
    }

    /**
     * P-140 (F13): ficha del cliente con sus pedidos y facturas de la empresa actual. No recorre las colecciones
     * perezosas del cliente (open-in-view=false): pedidos y facturas salen de servicios transaccionales que filtran
     * por empresa. {@code total} = total a pagar (base + IVA − retención). 404 si el cliente no es de la empresa.
     */
    @GetMapping("/ver/{id}")
    public ResponseEntity<Map<String, Object>> ver(@PathVariable Long id) {
        Cliente c = clienteService.findOne(id);
        if (c == null) {
            return ResponseEntity.notFound().build();
        }

        Map<String, Object> response = new HashMap<>();
        response.put("id", c.getId());
        response.put("nombre", c.getNombre());
        response.put("apellido", c.getApellido());
        response.put("email", c.getEmail());
        response.put("telefono", c.getTelefono());
        response.put("direccion", c.getDireccion());
        response.put("foto", c.getFoto());

        List<Map<String, Object>> pedidos = pedidoService.findAllByClienteIds(id).stream().map(p -> {
            Map<String, Object> pMap = new HashMap<>();
            pMap.put("npedido", p.getNpedido());
            pMap.put("ref", p.getRef());
            pMap.put("estado", p.getEstado());
            return pMap;
        }).collect(Collectors.toList());
        response.put("pedidos", pedidos);

        Page<Factura> paginaFacturas = clienteService.findFacturaByIdPage(id,
                PageRequest.of(0, Integer.MAX_VALUE, Sort.by(Sort.Direction.DESC, "id")));
        List<Map<String, Object>> facturas = paginaFacturas.getContent().stream().map(f -> {
            Map<String, Object> fMap = new HashMap<>();
            Double totalAPagar = f.getTotalAPagar();
            fMap.put("id", f.getId());
            fMap.put("nfactura", f.getNfactura());
            fMap.put("total", totalAPagar);
            fMap.put("totalAPagar", totalAPagar);
            return fMap;
        }).collect(Collectors.toList());
        response.put("facturas", facturas);

        return ResponseEntity.ok(response);
    }
}
