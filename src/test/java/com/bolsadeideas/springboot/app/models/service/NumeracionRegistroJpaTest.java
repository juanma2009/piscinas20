package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.IClienteDao;
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;

import javax.persistence.EntityManager;
import static org.junit.jupiter.api.Assertions.assertEquals;

@DataJpaTest
@Import(NumeracionRegistroService.class)
class NumeracionRegistroJpaTest {
    @Autowired EmpresaRepository empresas;
    @Autowired IClienteDao clientes;
    @Autowired NumeracionRegistroService numeros;
    @Autowired EntityManager em;
    @MockBean IUploadFileService uploadFileService;

    @Test
    void cadaEmpresaEmpiezaEnUno() {
        Empresa a = new Empresa(); a.setNombre("A"); a = empresas.save(a);
        Empresa b = new Empresa(); b.setNombre("B"); b = empresas.save(b);
        Cliente a1 = nuevo(a); numeros.cliente(a1, a.getId()); clientes.save(a1); em.flush();
        Cliente a2 = nuevo(a); numeros.cliente(a2, a.getId()); clientes.save(a2); em.flush();
        Cliente b1 = nuevo(b); numeros.cliente(b1, b.getId()); clientes.save(b1); em.flush();
        assertEquals(1L, a1.getNumeroEmpresa());
        assertEquals(2L, a2.getNumeroEmpresa());
        assertEquals(1L, b1.getNumeroEmpresa());
    }

    private Cliente nuevo(Empresa empresa) {
        Cliente cliente = new Cliente(); cliente.setEmpresa(empresa); cliente.setNombre("Prueba"); return cliente;
    }
}
