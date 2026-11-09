package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.IClienteDao;
import com.bolsadeideas.springboot.app.models.dao.PedidoDao;
import com.bolsadeideas.springboot.app.models.dao.ProveedorDao;
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Pedido;
import com.bolsadeideas.springboot.app.models.entity.Proveedor;
import org.springframework.stereotype.Service;

@Service
public class NumeracionRegistroService {
    private final EmpresaRepository empresas;
    private final IClienteDao clientes;
    private final PedidoDao pedidos;
    private final ProveedorDao proveedores;

    public NumeracionRegistroService(EmpresaRepository empresas, IClienteDao clientes,
                                    PedidoDao pedidos, ProveedorDao proveedores) {
        this.empresas = empresas;
        this.clientes = clientes;
        this.pedidos = pedidos;
        this.proveedores = proveedores;
    }

    public void cliente(Cliente cliente, Long empresaId) {
        if (cliente.getNumeroEmpresa() != null) return;
        bloquear(empresaId);
        cliente.setNumeroEmpresa(clientes.ultimoNumeroEmpresa(empresaId) + 1);
    }

    public void pedido(Pedido pedido, Long empresaId) {
        if (pedido.getNumeroEmpresa() != null) return;
        bloquear(empresaId);
        pedido.setNumeroEmpresa(pedidos.ultimoNumeroEmpresa(empresaId) + 1);
    }

    public void proveedor(Proveedor proveedor, Long empresaId) {
        if (proveedor.getNumeroEmpresa() != null) return;
        bloquear(empresaId);
        proveedor.setNumeroEmpresa(proveedores.ultimoNumeroEmpresa(empresaId) + 1);
    }

    private void bloquear(Long empresaId) {
        empresas.bloquearParaNumeracion(empresaId)
                .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada"));
    }
}
