package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.service.UserService;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class UserTenantAccessTest {
    @AfterEach void limpiar() { TenantContext.clear(); }

    @Test
    void noDesactivaUnUsuarioDeOtraEmpresa() {
        TenantContext.setCurrentTenant(1L);
        UserRepository usuarios = mock(UserRepository.class);
        UserService servicio = mock(UserService.class);
        UserController controller = new UserController();
        ReflectionTestUtils.setField(controller, "userRepository", usuarios);
        ReflectionTestUtils.setField(controller, "userService", servicio);
        assertThrows(AccessDeniedException.class, () -> controller.deactivateUser(99L));
        verify(usuarios).findByIdAndEmpresaId(99L, 1L);
        verifyNoInteractions(servicio);
    }
}
