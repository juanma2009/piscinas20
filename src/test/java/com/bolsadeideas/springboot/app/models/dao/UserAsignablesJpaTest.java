package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Pedido;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.entity.UserStatus;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import javax.persistence.EntityManager;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** P-115: consulta de usuarios asignables por empresa y persistencia de Pedido.empleadoUsuarioId. */
@DataJpaTest
class UserAsignablesJpaTest {
    @Autowired EmpresaRepository empresas;
    @Autowired UserRepository usuarios;
    @Autowired RoleRepository roles;
    @Autowired IClienteDao clientes;
    @Autowired PedidoDao pedidos;
    @Autowired EntityManager em;
    @MockBean IUploadFileService uploadFileService;

    private Role rol(String nombre) {
        Role r = new Role();
        r.setNombre(nombre);
        r.setEstado(true);
        return roles.save(r);
    }

    private User usuario(String username, Empresa empresa, Role rol, boolean activo, UserStatus status) {
        User u = new User();
        u.setUsername(username);
        u.setPassword("x");
        u.setNombre(username);
        u.setEmpresa(empresa);
        u.setActive(activo);
        u.setStatus(status);
        u.addRole(rol);
        return usuarios.save(u);
    }

    private static Set<String> usernames(List<User> lista) {
        return lista.stream().map(User::getUsername).collect(Collectors.toSet());
    }

    @Test
    void soloDevuelveUsuariosActivosDeLaEmpresaIndicada() {
        Empresa a = new Empresa(); a.setNombre("A"); a = empresas.save(a);
        Empresa b = new Empresa(); b.setNombre("B"); b = empresas.save(b);
        Role user = rol("ROLE_USER");
        Role admin = rol("ROLE_ADMIN");

        usuario("a_activo", a, user, true, UserStatus.ACTIVO);
        usuario("a_admin", a, admin, true, UserStatus.ACTIVO);
        usuario("a_inactivo", a, user, false, UserStatus.ACTIVO);
        usuario("a_bloqueado", a, user, true, UserStatus.BLOQUEADO);
        usuario("a_pendiente", a, user, true, UserStatus.PENDIENTE_ACTIVACION);
        usuario("a_sinestado", a, user, true, null);
        usuario("b_activo", b, user, true, UserStatus.ACTIVO);
        em.flush(); em.clear();

        List<User> deA = usuarios.findAsignablesByEmpresaId(a.getId());
        assertEquals(Set.of("a_activo", "a_admin", "a_sinestado"), usernames(deA));
        assertEquals(3, deA.size(), "sin duplicados por el JOIN FETCH de roles");
        assertTrue(deA.stream().allMatch(u -> !u.getRoles().isEmpty()), "roles cargados");

        List<User> deB = usuarios.findAsignablesByEmpresaId(b.getId());
        assertEquals(Set.of("b_activo"), usernames(deB));
        assertTrue(deB.stream().noneMatch(u -> u.getUsername().startsWith("a_")));
        assertTrue(deA.stream().noneMatch(u -> u.getUsername().startsWith("b_")));
    }

    @Test
    void pedidoGuardaElIdDelEmpleadoYConservaElHistorico() {
        Empresa a = new Empresa(); a.setNombre("A"); a = empresas.save(a);
        Cliente cliente = new Cliente(); cliente.setNombre("Cliente"); cliente.setEmpresa(a); clientes.save(cliente);
        User joyero = usuario("joyero", a, rol("ROLE_USER"), true, UserStatus.ACTIVO);

        Pedido asignado = new Pedido();
        asignado.setCliente(cliente); asignado.setEmpresa(a);
        asignado.setEmpleado("joyero"); asignado.setEmpleadoUsuarioId(joyero.getId());
        pedidos.save(asignado);

        Pedido antiguo = new Pedido();
        antiguo.setCliente(cliente); antiguo.setEmpresa(a);
        antiguo.setEmpleado("Anselmo");
        pedidos.save(antiguo);
        em.flush(); em.clear();

        Pedido releido = pedidos.findById(asignado.getNpedido()).orElseThrow();
        assertEquals(joyero.getId(), releido.getEmpleadoUsuarioId());
        assertEquals("joyero", releido.getEmpleado());

        Pedido historico = pedidos.findById(antiguo.getNpedido()).orElseThrow();
        assertNull(historico.getEmpleadoUsuarioId());
        assertEquals("Anselmo", historico.getEmpleado());
    }
}
