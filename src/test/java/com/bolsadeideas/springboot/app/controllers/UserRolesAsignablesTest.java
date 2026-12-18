package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.PermisoRolRepository;
import com.bolsadeideas.springboot.app.models.dao.RoleRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.service.RoleService;
import com.bolsadeideas.springboot.app.models.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;

import java.security.Principal;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** P-134 criterio 11: alta y ficha de usuario ofrecen y validan solo roles asignables (activos, sin superadmin). */
class UserRolesAsignablesTest {

    RoleRepository roles;
    UserRepository usuarios;
    UserService userService;
    UserController controller;
    Role admin;
    Role tienda;
    Role superAdmin;
    Role inactivo;
    User actual;
    final Principal principal = () -> "ana";

    private static Role rol(Long id, String nombre, boolean estado) {
        Role r = new Role();
        r.setId(id);
        r.setNombre(nombre);
        r.setEstado(estado);
        return r;
    }

    @BeforeEach
    void preparar() {
        roles = mock(RoleRepository.class);
        usuarios = mock(UserRepository.class);
        userService = mock(UserService.class);
        controller = new UserController();
        ReflectionTestUtils.setField(controller, "userRepository", usuarios);
        ReflectionTestUtils.setField(controller, "userService", userService);
        ReflectionTestUtils.setField(controller, "roleService", new RoleService(roles, usuarios, mock(PermisoRolRepository.class)));

        admin = rol(1L, Role.ADMIN, true);
        tienda = rol(3L, Role.TIENDA, true);
        superAdmin = rol(7L, Role.SUPER_ADMIN, true);
        inactivo = rol(10L, "ROLE_VIEJO", false);
        when(roles.findByEstadoTrueAndNombreNotOrderByEtiquetaAsc(Role.SUPER_ADMIN)).thenReturn(List.of(admin, tienda));

        actual = new User();
        actual.setId(5L);
        actual.setUsername("ana");
        actual.setEmail("ana@example.test");
        actual.addRole(admin);
        when(usuarios.findByUsername("ana")).thenReturn(actual);
    }

    @Test
    void altaOfreceLosAsignables() {
        ExtendedModelMap model = new ExtendedModelMap();
        assertEquals("user/create_user_with_role", controller.createUserForm(model, principal));
        assertEquals(List.of(admin, tienda), model.get("rolesList"));
    }

    @Test
    void fichaOfreceLosAsignables() {
        ExtendedModelMap model = new ExtendedModelMap();
        assertEquals("user/profile", controller.showProfile(null, principal, model));
        assertEquals(List.of(admin, tienda), model.get("rolesList"));
    }

    private User peticion(Role... elegidos) {
        User u = new User();
        u.setUsername("ana");
        u.setEmail("ana@example.test");
        u.setRoles(Set.of(elegidos));
        return u;
    }

    @Test
    void fichaRechazaSuperAdminSinGuardar() {
        when(roles.findAllById(any())).thenReturn(List.of(admin, superAdmin));
        ExtendedModelMap model = new ExtendedModelMap();

        assertEquals("user/profile", controller.updateProfile(peticion(admin, superAdmin), null, principal, model));

        assertEquals("Rol no permitido para un usuario de empresa.", model.get("errorMessage"));
        assertEquals(Set.of(admin), actual.getRoles());
        verify(usuarios, never()).save(any());
        verify(userService, never()).updateUser(any());
    }

    @Test
    void fichaRechazaRolInactivoNuevo() {
        when(roles.findAllById(any())).thenReturn(List.of(admin, inactivo));
        ExtendedModelMap model = new ExtendedModelMap();

        controller.updateProfile(peticion(admin, inactivo), null, principal, model);

        assertEquals("El rol VIEJO está desactivado.", model.get("errorMessage"));
        verify(usuarios, never()).save(any());
    }

    @Test
    void fichaGuardaRolesActivos() {
        when(roles.findAllById(any())).thenReturn(List.of(admin, tienda));
        ExtendedModelMap model = new ExtendedModelMap();

        controller.updateProfile(peticion(admin, tienda), null, principal, model);

        assertEquals(Set.of(admin, tienda), actual.getRoles());
        assertEquals("Perfil actualizado correctamente", model.get("successMessage"));
        verify(usuarios).save(actual);
    }
}
