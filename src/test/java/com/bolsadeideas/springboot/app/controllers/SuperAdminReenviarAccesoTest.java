package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.entity.UserStatus;
import com.bolsadeideas.springboot.app.models.service.InvitacionUsuarioService;
import com.bolsadeideas.springboot.app.models.service.InvitacionUsuarioService.AccesoAdministrador;
import com.bolsadeideas.springboot.app.models.service.InvitacionUsuarioService.Invitacion;
import com.bolsadeideas.springboot.app.models.service.ResultadoEnvio;
import com.bolsadeideas.springboot.app.models.service.UsuarioNoEncontradoException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/** Botón «Reenviar contraseña» del superadministrador: en la fila de un administrador (ficha) y en la lista de empresas. */
class SuperAdminReenviarAccesoTest {

    private EmpresaRepository empresas;
    private UserRepository usuarios;
    private InvitacionUsuarioService invitaciones;
    private MockMvc mvc;

    @BeforeEach
    void preparar() {
        empresas = mock(EmpresaRepository.class);
        usuarios = mock(UserRepository.class);
        invitaciones = mock(InvitacionUsuarioService.class);
        SuperAdminController controlador = new SuperAdminController();
        ReflectionTestUtils.setField(controlador, "empresaRepository", empresas);
        ReflectionTestUtils.setField(controlador, "userRepository", usuarios);
        ReflectionTestUtils.setField(controlador, "invitacionUsuarioService", invitaciones);
        mvc = MockMvcBuilders.standaloneSetup(controlador).build();
    }

    private static AccesoAdministrador acceso(long userId, boolean restablecer) {
        return new AccesoAdministrador(new Invitacion(userId, 7L, "ana@example.test", "Ana", "tok", LocalDateTime.now()),
                restablecer);
    }

    private static User usuario(long id, UserStatus status, boolean activo, boolean administrador) {
        Empresa empresa = new Empresa();
        empresa.setId(7L);
        User u = new User();
        u.setId(id);
        u.setEmpresa(empresa);
        u.setStatus(status);
        u.setActive(activo);
        if (administrador) {
            Role rol = new Role();
            rol.setNombre(Role.ADMIN);
            u.addRole(rol);
        }
        return u;
    }

    // --- Ficha de la empresa: fila de cada administrador ---

    @Test
    void fichaEnviaContrasenaNuevaAUnAdministradorActivo() throws Exception {
        when(invitaciones.regenerarTokenAdministrador(7L, 5L)).thenReturn(acceso(5L, true));
        when(invitaciones.enviarAccesoAdministrador(any())).thenReturn(ResultadoEnvio.ok());

        mvc.perform(post("/superadmin/empresas/7/administradores/5/reenviar-acceso"))
                .andExpect(redirectedUrl("/superadmin/empresas/7"))
                .andExpect(flash().attribute("success", containsString("ana@example.test")))
                .andExpect(flash().attribute("success", containsString("contraseña nueva")));
    }

    @Test
    void fichaReenviaLaActivacionAUnAdministradorPendiente() throws Exception {
        when(invitaciones.regenerarTokenAdministrador(7L, 5L)).thenReturn(acceso(5L, false));
        when(invitaciones.enviarAccesoAdministrador(any())).thenReturn(ResultadoEnvio.ok());

        mvc.perform(post("/superadmin/empresas/7/administradores/5/reenviar-acceso"))
                .andExpect(redirectedUrl("/superadmin/empresas/7"))
                .andExpect(flash().attribute("success", containsString("enlace de activación")));
    }

    @Test
    void fichaMuestraElMotivoSiElCorreoNoSale() throws Exception {
        when(invitaciones.regenerarTokenAdministrador(7L, 5L)).thenReturn(acceso(5L, true));
        when(invitaciones.enviarAccesoAdministrador(any())).thenReturn(ResultadoEnvio.fallo("Gmail rechazó el acceso."));

        mvc.perform(post("/superadmin/empresas/7/administradores/5/reenviar-acceso"))
                .andExpect(redirectedUrl("/superadmin/empresas/7"))
                .andExpect(flash().attribute("error", containsString("no se pudo enviar")))
                .andExpect(flash().attribute("error", containsString("Gmail rechazó el acceso.")));
    }

    @Test
    void fichaNoEnviaNadaAUnAdministradorDesactivado() throws Exception {
        when(invitaciones.regenerarTokenAdministrador(7L, 5L))
                .thenThrow(new IllegalStateException("El administrador tiene el acceso desactivado."));

        mvc.perform(post("/superadmin/empresas/7/administradores/5/reenviar-acceso"))
                .andExpect(redirectedUrl("/superadmin/empresas/7"))
                .andExpect(flash().attribute("error", "El administrador tiene el acceso desactivado."));
        verify(invitaciones, never()).enviarAccesoAdministrador(any());
    }

    @Test
    void fichaRechazaUnUsuarioQueNoEsAdministradorDeEsaEmpresa() throws Exception {
        when(invitaciones.regenerarTokenAdministrador(7L, 5L)).thenThrow(new UsuarioNoEncontradoException());

        mvc.perform(post("/superadmin/empresas/7/administradores/5/reenviar-acceso"))
                .andExpect(flash().attribute("error", "Administrador no encontrado en esta empresa."));
        verify(invitaciones, never()).enviarAccesoAdministrador(any());
    }

    // --- Lista de empresas: fila de la empresa ---

    @Test
    void listaConUnSoloAdministradorConAccesoSeLaEnviaAEl() throws Exception {
        when(empresas.existsById(7L)).thenReturn(true);
        when(usuarios.findByEmpresaId(7L)).thenReturn(List.of(
                usuario(5L, UserStatus.ACTIVO, true, true),
                usuario(6L, UserStatus.ACTIVO, false, true),       // administrador desactivado: no cuenta
                usuario(8L, UserStatus.ACTIVO, true, false)));     // empleado sin rol de administrador
        when(invitaciones.regenerarTokenAdministrador(7L, 5L)).thenReturn(acceso(5L, true));
        when(invitaciones.enviarAccesoAdministrador(any())).thenReturn(ResultadoEnvio.ok());

        mvc.perform(post("/superadmin/empresas/7/reenviar-acceso"))
                .andExpect(redirectedUrl("/superadmin/empresas"))
                .andExpect(flash().attribute("success", containsString("ana@example.test")));
        verify(invitaciones).regenerarTokenAdministrador(7L, 5L);
    }

    @Test
    void listaConVariosAdministradoresAbreLaFichaParaElegir() throws Exception {
        when(empresas.existsById(7L)).thenReturn(true);
        when(usuarios.findByEmpresaId(7L)).thenReturn(List.of(
                usuario(5L, UserStatus.ACTIVO, true, true),
                usuario(6L, UserStatus.PENDIENTE_ACTIVACION, false, true)));

        mvc.perform(post("/superadmin/empresas/7/reenviar-acceso"))
                .andExpect(redirectedUrl("/superadmin/empresas/7"))
                .andExpect(flash().attribute("info", containsString("varios administradores")));
        verifyNoInteractions(invitaciones);
    }

    @Test
    void listaSinAdministradorConAccesoAvisa() throws Exception {
        when(empresas.existsById(7L)).thenReturn(true);
        when(usuarios.findByEmpresaId(7L)).thenReturn(List.of(usuario(6L, UserStatus.BLOQUEADO, true, true)));

        mvc.perform(post("/superadmin/empresas/7/reenviar-acceso"))
                .andExpect(redirectedUrl("/superadmin/empresas"))
                .andExpect(flash().attribute("error", containsString("ningún administrador con acceso")));
        verifyNoInteractions(invitaciones);
    }

    @Test
    void listaConEmpresaInexistente() throws Exception {
        when(empresas.existsById(9L)).thenReturn(false);

        mvc.perform(post("/superadmin/empresas/9/reenviar-acceso"))
                .andExpect(redirectedUrl("/superadmin/empresas"))
                .andExpect(flash().attribute("error", "Empresa no encontrada."));
        verifyNoInteractions(invitaciones);
    }
}
