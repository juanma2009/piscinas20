package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.IFacturaDao;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Factura;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.mock.mockito.MockBean;

import javax.persistence.EntityManager;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DataJpaTest
@Import(NumeracionFacturaService.class)
class NumeracionFacturaJpaTest {
    @Autowired EmpresaRepository empresas;
    @Autowired IFacturaDao facturas;
    @Autowired NumeracionFacturaService numeracion;
    @Autowired EntityManager entityManager;
    @MockBean IUploadFileService uploadFileService;

    @Test
    void incrementaPorEmpresaEjercicioYSerieEnBaseDeDatos() {
        Empresa empresa = new Empresa();
        empresa.setNombre("Taller");
        empresa = empresas.save(empresa);
        Long empresaId = empresa.getId();
        Factura primera = nueva(empresa, "COMPLETA");
        numeracion.asignar(primera, empresaId);
        facturas.save(primera);
        entityManager.flush();
        Factura segunda = nueva(empresa, "COMPLETA");
        numeracion.asignar(segunda, empresaId);
        facturas.save(segunda);
        Factura simplificada = nueva(empresa, "SIMPLIFICADA");
        numeracion.asignar(simplificada, empresaId);
        facturas.save(simplificada);
        entityManager.flush();
        assertEquals("P-2026-000001", primera.getNfactura());
        assertEquals("P-2026-000002", segunda.getNfactura());
        assertEquals("S-2026-000001", simplificada.getNfactura());
    }

    private Factura nueva(Empresa empresa, String tipo) {
        Factura factura = new Factura();
        factura.setEmpresa(empresa);
        factura.setTipoFactura(tipo);
        factura.setDfechaFactura("2026-11-05");
        factura.setDescripcion("Servicio de prueba");
        factura.setFormapago("Tarjeta");
        return factura;
    }
}
