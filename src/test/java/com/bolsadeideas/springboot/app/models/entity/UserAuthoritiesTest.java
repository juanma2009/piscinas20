package com.bolsadeideas.springboot.app.models.entity;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** P-134 criterio 10: un rol desactivado no concede su autoridad. */
class UserAuthoritiesTest {

    @Test
    void soloLosRolesActivosDanAutoridad() {
        Role admin = new Role();
        admin.setId(1L);
        admin.setNombre(Role.ADMIN);
        Role tienda = new Role();
        tienda.setId(2L);
        tienda.setNombre(Role.TIENDA);
        tienda.setEstado(false);
        User u = new User();
        u.addRole(admin);
        u.addRole(tienda);

        List<String> autoridades = u.getGrantedAuthorities().stream().map(GrantedAuthority::getAuthority)
                .collect(Collectors.toList());

        assertEquals(List.of(Role.ADMIN), autoridades);
    }
}
