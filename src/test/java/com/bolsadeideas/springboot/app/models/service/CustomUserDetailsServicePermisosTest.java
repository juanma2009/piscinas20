package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.PermisoRolRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.PermisoRol;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
import com.bolsadeideas.springboot.app.models.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

/** P-134 fase 2a (F2.9.6): el login suma a los roles activos sus autoridades SECCION_*. */
class CustomUserDetailsServicePermisosTest {

    private UserRepository users;
    private PermisoRolRepository permisos;
    private CustomUserDetailsService service;
    private Role tienda;

    @BeforeEach
    void preparar() {
        users = mock(UserRepository.class);
        permisos = mock(PermisoRolRepository.class);
        service = new CustomUserDetailsService();
        ReflectionTestUtils.setField(service, "userRepository", users);
        ReflectionTestUtils.setField(service, "permisoRolService", new PermisoRolService(permisos,
                mock(com.bolsadeideas.springboot.app.models.dao.RoleRepository.class)));
        ReflectionTestUtils.setField(service, "accessMode", "company");

        tienda = new Role();
        tienda.setId(3L);
        tienda.setNombre(Role.TIENDA);
        tienda.setEstado(true);
        when(permisos.findByRole_IdIn(anyCollection())).thenReturn(List.of(
                new PermisoRol(tienda, SeccionApp.CLIENTES, true, true, true),
                new PermisoRol(tienda, SeccionApp.CITAS, true, true, true)));
    }

    private Set<String> autoridadesDe(String username, Role role) {
        User u = new User();
        u.setUsername(username);
        u.setPassword("encoded");
        u.setActive(true);
        u.addRole(role);
        when(users.findByUsername(username)).thenReturn(u);
        when(users.findByUsernameWithRoles(username)).thenReturn(Optional.of(u));
        return service.loadUserByUsername(username).getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
    }

    @Test
    void tiendaRecibeSuRolYSusSecciones() {
        assertEquals(Set.of("ROLE_TIENDA", "SECCION_CLIENTES_VER", "SECCION_CLIENTES_CREAR",
                "SECCION_CLIENTES_MODIFICAR", "SECCION_CITAS_VER", "SECCION_CITAS_CREAR", "SECCION_CITAS_MODIFICAR"),
                autoridadesDe("tienda", tienda));
    }

    @Test
    void conElRolDesactivadoNoRecibeNinguna() {
        tienda.setEstado(false);
        assertTrue(autoridadesDe("tienda", tienda).isEmpty());
        verify(permisos, never()).findByRole_IdIn(anyCollection());
    }

    @Test
    void administradorRecibeTodasAunqueLaTablaEsteVacia() {
        when(permisos.findByRole_IdIn(anyCollection())).thenReturn(List.of());
        Role admin = new Role();
        admin.setId(1L);
        admin.setNombre(Role.ADMIN);
        admin.setEstado(true);
        Set<String> r = autoridadesDe("admin", admin);
        assertTrue(r.contains("ROLE_ADMIN"));
        for (SeccionApp s : SeccionApp.values()) {
            assertTrue(r.contains(s.authorityVer()), s.name());
        }
        assertTrue(r.contains("SECCION_TRABAJOS_CREAR"));
        verifyNoInteractions(permisos);
    }
}
