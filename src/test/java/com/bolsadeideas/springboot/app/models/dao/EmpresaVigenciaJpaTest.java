package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
class EmpresaVigenciaJpaTest {
    @Autowired EmpresaRepository empresas;
    @MockBean IUploadFileService uploadFileService;

    @Test void compruebaInicioVencimientoYDesactivacionEnBaseDeDatos() {
        Empresa empresa = new Empresa(); empresa.setNombre("Taller vigencia");
        empresa.setInicioContrato(LocalDate.of(2026, 1, 1));
        empresa.setVencimientoContrato(LocalDate.of(2026, 12, 31));
        empresa = empresas.save(empresa);
        assertFalse(empresas.permiteAcceso(empresa.getId(), LocalDate.of(2025, 12, 31)));
        assertTrue(empresas.permiteAcceso(empresa.getId(), LocalDate.of(2026, 12, 31)));
        empresa.setPagoCubiertoHasta(LocalDate.of(2026, 6, 30)); empresas.save(empresa);
        assertTrue(empresas.permiteAcceso(empresa.getId(), LocalDate.of(2026, 6, 30)));
        assertFalse(empresas.permiteAcceso(empresa.getId(), LocalDate.of(2026, 7, 1)));
        empresa.setPagoCubiertoHasta(LocalDate.of(2026, 12, 31)); empresas.save(empresa);
        assertTrue(empresas.permiteAcceso(empresa.getId(), LocalDate.of(2026, 7, 1)));
        assertFalse(empresas.permiteAcceso(empresa.getId(), LocalDate.of(2027, 1, 1)));
        empresa.setActivo(false); empresas.save(empresa);
        assertFalse(empresas.permiteAcceso(empresa.getId(), LocalDate.of(2026, 6, 1)));
    }
}
