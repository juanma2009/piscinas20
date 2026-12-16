package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.PermisoRolRepository;
import com.bolsadeideas.springboot.app.models.dao.RoleRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DataIntegrityViolationException;

import javax.persistence.EntityManager;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** P-134: RoleSeeder idempotente, UNIQUE en roles.nombre y consultas nuevas de roles. */
@DataJpaTest
class RoleSeederJpaTest {
    @Autowired RoleRepository roles;
    @Autowired PermisoRolRepository permisos;
    @Autowired UserRepository usuarios;
    @Autowired EmpresaRepository empresas;
    @Autowired EntityManager em;
    @MockBean IUploadFileService uploadFileService;

    private User usuario(String username, Empresa empresa, Role rol) {
        User u = new User();
        u.setUsername(username);
        u.setPassword("x");
        u.setNombre(username);
        u.setEmpresa(empresa);
        u.addRole(rol);
        return usuarios.save(u);
    }

    @Test
    void seederDejaCincoRolesDelSistemaActivosSinDuplicarYNoTocaUserRoles() {
        Empresa empresa = new Empresa(); empresa.setNombre("Taller A"); empresa = empresas.save(empresa);
        Role admin = new Role();
        admin.setNombre(Role.ADMIN);
        admin.setEstado(false); // caso C10: creado inactivo por UserService
        admin = roles.save(admin);
        User u = usuario("admin_a", empresa, admin);
        em.flush(); em.clear();

        RoleSeeder seeder = new RoleSeeder(roles, permisos);
        seeder.sembrar();
        em.flush(); em.clear();
        seeder.sembrar();
        em.flush(); em.clear();

        List<Role> todos = roles.findAll();
        assertEquals(5, todos.size());
        assertEquals(Role.ROLES_SISTEMA.keySet(),
                todos.stream().map(Role::getNombre).collect(Collectors.toSet()));
        assertTrue(todos.stream().allMatch(r -> r.isEstado() && r.isSistema()));

        Role adminTras = roles.findByNombre(Role.ADMIN);
        assertEquals(admin.getId(), adminTras.getId());
        assertEquals("Administrador", adminTras.getEtiqueta());
        assertEquals("Usuario (antiguo)", roles.findByNombre(Role.USER).getEtiqueta());

        User recargado = usuarios.findByUsernameWithRoles("admin_a").orElseThrow(AssertionError::new);
        assertEquals(1, recargado.getRoles().size());
        assertEquals(admin.getId(), recargado.getRoles().iterator().next().getId());
        assertEquals(1L, usuarios.countByRoles_Id(admin.getId()));
        assertEquals(0L, usuarios.countByRoles_Id(roles.findByNombre(Role.TIENDA).getId()));
        assertNotNull(u.getId());
    }

    @Test
    void seederNoPisaUnaEtiquetaEditada() {
        Role tienda = new Role();
        tienda.setNombre(Role.TIENDA);
        tienda.setEtiqueta("Mostrador");
        roles.save(tienda);
        em.flush(); em.clear();

        new RoleSeeder(roles, permisos).sembrar();
        em.flush(); em.clear();

        Role tras = roles.findByNombre(Role.TIENDA);
        assertEquals("Mostrador", tras.getEtiqueta());
        assertTrue(tras.isSistema());
    }

    @Test
    void segundoRolConElMismoCodigoFallaPorUnique() {
        new RoleSeeder(roles, permisos).sembrar();
        em.flush(); em.clear();
        Role duplicado = new Role();
        duplicado.setNombre(Role.TIENDA);
        assertThrows(DataIntegrityViolationException.class, () -> roles.saveAndFlush(duplicado));
    }

    @Test
    void consultasDeAsignablesYPaginaExcluyenSuperAdminEInactivos() {
        new RoleSeeder(roles, permisos).sembrar();
        Role contable = new Role();
        contable.setNombre("ROLE_CONTABLE");
        contable.setEtiqueta("Contable");
        roles.save(contable);
        Role inactivo = new Role();
        inactivo.setNombre("ROLE_ANTIGUO");
        inactivo.setEtiqueta("Antiguo");
        inactivo.setEstado(false);
        roles.save(inactivo);
        em.flush(); em.clear();

        assertTrue(new Role().isEstado(), "estado debe valer true por defecto");
        assertEquals("CONTABLE", rolSinEtiqueta("ROLE_CONTABLE").getNombreVisible());

        List<String> asignables = roles.findByEstadoTrueAndNombreNotOrderByEtiquetaAsc(Role.SUPER_ADMIN)
                .stream().map(Role::getNombre).collect(Collectors.toList());
        assertFalse(asignables.contains(Role.SUPER_ADMIN));
        assertFalse(asignables.contains("ROLE_ANTIGUO"));
        assertTrue(asignables.containsAll(List.of(Role.ADMIN, Role.TIENDA, Role.TALLER, Role.USER, "ROLE_CONTABLE")));

        List<Role> pagina = roles.findByNombreNotOrderBySistemaDescEtiquetaAsc(Role.SUPER_ADMIN);
        assertEquals(6, pagina.size());
        assertTrue(pagina.get(0).isSistema());
        assertFalse(pagina.get(pagina.size() - 1).isSistema());

        assertTrue(roles.findByNombreIgnoreCase("role_contable").isPresent());
        assertTrue(roles.findByNombreIgnoreCase("ROLE_NADA").isEmpty());
    }

    private static Role rolSinEtiqueta(String nombre) {
        Role r = new Role();
        r.setNombre(nombre);
        return r;
    }
}
