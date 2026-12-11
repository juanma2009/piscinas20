package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import javax.persistence.EntityManager;
import javax.sql.DataSource;
import java.sql.Connection;

import static org.junit.jupiter.api.Assertions.*;

/** S-2FA: el script V1020 vacía users.secret, es repetible y no toca clientes. */
@DataJpaTest
class InvalidarCodigos2faScriptTest {
    @Autowired EmpresaRepository empresas;
    @Autowired UserRepository usuarios;
    @Autowired IClienteDao clientes;
    @Autowired EntityManager em;
    @Autowired DataSource dataSource;
    @MockBean IUploadFileService uploadFileService;

    private User usuario(String username, Empresa empresa, String secret) {
        User u = new User();
        u.setUsername(username);
        u.setPassword("x");
        u.setEmpresa(empresa);
        u.setSecret(secret);
        return usuarios.save(u);
    }

    private void ejecutarScript() throws Exception {
        // Misma conexión que la transacción del test (DataSourceUtils), para ver los datos sin commit.
        Connection c = org.springframework.jdbc.datasource.DataSourceUtils.getConnection(dataSource);
        ScriptUtils.executeSqlScript(c,
                new ClassPathResource("db/migration/V1020__invalidar_codigos_2fa.sql"));
    }

    @Test
    void dejaANullLosCodigosDeUsersYNoTocaClientes() throws Exception {
        Empresa a = new Empresa(); a.setNombre("A"); a = empresas.save(a);
        Empresa b = new Empresa(); b.setNombre("B"); b = empresas.save(b);
        User conCodigo = usuario("con_codigo", a, "123456");
        User otraEmpresa = usuario("otra_empresa", b, "654321");
        User sinCodigo = usuario("sin_codigo", a, null);
        Cliente cliente = new Cliente();
        cliente.setNombre("Cliente");
        cliente.setEmpresa(a);
        cliente.setSecret("EMPRESA");
        cliente = clientes.save(cliente);
        em.flush(); em.clear();

        ejecutarScript();
        ejecutarScript(); // idempotente
        em.clear();

        assertNull(usuarios.findById(conCodigo.getId()).orElseThrow().getSecret());
        assertNull(usuarios.findById(otraEmpresa.getId()).orElseThrow().getSecret());
        assertNull(usuarios.findById(sinCodigo.getId()).orElseThrow().getSecret());
        assertEquals("EMPRESA", clientes.findById(cliente.getId()).orElseThrow().getSecret());
    }
}
