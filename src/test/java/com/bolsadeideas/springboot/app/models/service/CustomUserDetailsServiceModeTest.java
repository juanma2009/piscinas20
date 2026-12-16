package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CustomUserDetailsServiceModeTest {
    @Test
    void eachInstanceAcceptsOnlyItsUserType() {
        UserRepository users = mock(UserRepository.class);
        User companyUser = user("empresa", "ROLE_ADMIN");
        User superUser = user("super", "ROLE_SUPER_ADMIN");
        when(users.findByUsername("empresa")).thenReturn(companyUser);
        when(users.findByUsernameWithRoles("empresa")).thenReturn(Optional.of(companyUser));
        when(users.findByUsername("super")).thenReturn(superUser);
        when(users.findByUsernameWithRoles("super")).thenReturn(Optional.of(superUser));

        CustomUserDetailsService service = new CustomUserDetailsService();
        ReflectionTestUtils.setField(service, "userRepository", users);
        ReflectionTestUtils.setField(service, "permisoRolService", mock(IPermisoRolService.class));
        ReflectionTestUtils.setField(service, "accessMode", "company");
        assertEquals("empresa", service.loadUserByUsername("empresa").getUsername());
        assertThrows(UsernameNotFoundException.class, () -> service.loadUserByUsername("super"));

        ReflectionTestUtils.setField(service, "accessMode", "superadmin");
        assertEquals("super", service.loadUserByUsername("super").getUsername());
        assertThrows(UsernameNotFoundException.class, () -> service.loadUserByUsername("empresa"));
    }

    private User user(String username, String roleName) {
        User user = new User();
        user.setUsername(username);
        user.setPassword("encoded");
        user.setActive(true);
        Role role = new Role();
        role.setNombre(roleName);
        user.addRole(role);
        return user;
    }
}
