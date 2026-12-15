package com.bolsadeideas.springboot.app.models.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.*;

/** P-134 fase 2a (F2.9.7): comprobación de autoridades dentro de los controladores. */
class PermisosUsuarioTest {

    private final PermisosUsuario permisos = new PermisosUsuario();

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private static void como(String... autoridades) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", "p", autoridades));
    }

    @Test
    void tieneLaAutoridadOEsAdministrador() {
        como("ROLE_TALLER", "SECCION_TRABAJOS_VER", "SECCION_TRABAJOS_MODIFICAR");
        assertTrue(permisos.tiene("SECCION_TRABAJOS_MODIFICAR"));
        assertFalse(permisos.tiene("SECCION_TRABAJOS_CREAR"));
        assertFalse(PermisosUsuario.esAdministrador());

        como("ROLE_ADMIN");
        assertTrue(permisos.tiene("SECCION_TRABAJOS_CREAR"));
        assertTrue(PermisosUsuario.esAdministrador());
    }

    @Test
    void exigirLanza403SiNoLaTiene() {
        como("ROLE_TALLER", "SECCION_TRABAJOS_MODIFICAR");
        assertDoesNotThrow(() -> permisos.exigir("SECCION_TRABAJOS_MODIFICAR"));
        assertThrows(AccessDeniedException.class, () -> permisos.exigir("SECCION_TRABAJOS_CREAR"));
    }

    @Test
    void superadministradorYAnonimoNoTienenNada() {
        como("ROLE_SUPER_ADMIN", "ROLE_ADMIN");
        assertFalse(permisos.tiene("SECCION_TRABAJOS_VER"));

        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("k", "anon",
                AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
        assertFalse(permisos.tiene("SECCION_TRABAJOS_VER"));
        assertFalse(PermisosUsuario.esAdministrador());

        SecurityContextHolder.clearContext();
        assertThrows(AccessDeniedException.class, () -> permisos.exigir("SECCION_TRABAJOS_VER"));
    }
}
