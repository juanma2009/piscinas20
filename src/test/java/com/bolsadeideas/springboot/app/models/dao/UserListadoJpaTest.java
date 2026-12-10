package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.ActivationToken;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.entity.UserStatus;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import javax.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** P-145: listado de usuarios (activos + pendientes) por empresa y token de activacion por usuario. */
@DataJpaTest
class UserListadoJpaTest {
    @Autowired EmpresaRepository empresas;
    @Autowired UserRepository usuarios;
    @Autowired RoleRepository roles;
    @Autowired ActivationTokenRepository tokens;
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

    private static Set<String> usernames(Page<User> pagina) {
        return pagina.getContent().stream().map(User::getUsername).collect(Collectors.toSet());
    }

    @Test
    void listadoDevuelveActivosYPendientesSoloDeLaEmpresaIndicada() {
        Empresa a = new Empresa(); a.setNombre("A"); a = empresas.save(a);
        Empresa b = new Empresa(); b.setNombre("B"); b = empresas.save(b);
        Role user = rol("ROLE_USER");

        usuario("a_activo", a, user, true, UserStatus.ACTIVO);
        usuario("a_sinestado", a, user, true, null);
        usuario("a_pendiente", a, user, false, UserStatus.PENDIENTE_ACTIVACION);
        usuario("a_baja", a, user, false, UserStatus.ACTIVO);
        usuario("a_bloqueado_baja", a, user, false, UserStatus.BLOQUEADO);
        usuario("b_activo", b, user, true, UserStatus.ACTIVO);
        usuario("b_pendiente", b, user, false, UserStatus.PENDIENTE_ACTIVACION);
        em.flush(); em.clear();

        Page<User> deA = usuarios.findListadoByEmpresa(a.getId(), PageRequest.of(0, 20));
        assertEquals(Set.of("a_activo", "a_sinestado", "a_pendiente"), usernames(deA));
        assertEquals(3, deA.getTotalElements());

        Page<User> deB = usuarios.findListadoByEmpresa(b.getId(), PageRequest.of(0, 20));
        assertEquals(Set.of("b_activo", "b_pendiente"), usernames(deB));

        // La consulta existente no cambia: sigue sin incluir pendientes.
        Page<User> activosA = usuarios.findActiveUsersByEmpresa(a.getId(), PageRequest.of(0, 20));
        assertEquals(Set.of("a_activo", "a_sinestado"), usernames(activosA));
    }

    @Test
    void findByUserIdDevuelveElTokenDelUsuario() {
        Empresa a = new Empresa(); a.setNombre("A"); a = empresas.save(a);
        Role user = rol("ROLE_USER");
        User pendiente = usuario("pendiente", a, user, false, UserStatus.PENDIENTE_ACTIVACION);
        User otro = usuario("otro", a, user, false, UserStatus.PENDIENTE_ACTIVACION);
        User sinToken = usuario("sintoken", a, user, false, UserStatus.PENDIENTE_ACTIVACION);
        tokens.save(new ActivationToken("a".repeat(64), pendiente, LocalDateTime.now().plusHours(24)));
        tokens.save(new ActivationToken("b".repeat(64), otro, LocalDateTime.now().plusHours(24)));
        em.flush(); em.clear();

        Optional<ActivationToken> t = tokens.findByUserId(pendiente.getId());
        assertTrue(t.isPresent());
        assertEquals("a".repeat(64), t.get().getTokenHash());
        assertEquals(pendiente.getId(), t.get().getUser().getId());

        assertTrue(tokens.findByUserId(sinToken.getId()).isEmpty());
    }
}
