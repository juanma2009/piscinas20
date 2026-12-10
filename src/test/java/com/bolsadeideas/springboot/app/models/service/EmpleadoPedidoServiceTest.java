package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.dto.OpcionEmpleado;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Pedido;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.entity.UserStatus;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** P-115: reglas R1-R6 de asignacion de joyero a un pedido. */
class EmpleadoPedidoServiceTest {

    private UserRepository repo;
    private EmpleadoPedidoService servicio;
    private Empresa empresa1;
    private User ana, bea, carlos, superadmin;

    @BeforeEach
    void preparar() {
        repo = mock(UserRepository.class);
        servicio = new EmpleadoPedidoService();
        ReflectionTestUtils.setField(servicio, "userRepository", repo);
        empresa1 = new Empresa();
        empresa1.setId(1L);
        ana = usuario(10L, "ana", "Ana", "López", "ROLE_USER");
        bea = usuario(11L, "bea", "beatriz", null, "ROLE_ADMIN");
        carlos = usuario(12L, "carlos", null, null, "ROLE_USER");
        superadmin = usuario(99L, "root", "Root", null, "ROLE_SUPER_ADMIN");
        TenantContext.setCurrentTenant(1L);
        when(repo.findAsignablesByEmpresaId(1L)).thenReturn(new ArrayList<>(List.of(carlos, superadmin, ana, bea)));
    }

    @AfterEach
    void limpiar() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    private User usuario(Long id, String username, String nombre, String apellido, String rol) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setNombre(nombre);
        u.setApellido(apellido);
        u.setEmpresa(empresa1);
        u.setActive(true);
        u.setStatus(UserStatus.ACTIVO);
        Role r = new Role();
        r.setNombre(rol);
        u.addRole(r);
        return u;
    }

    private static List<String> etiquetas(List<OpcionEmpleado> opciones) {
        return opciones.stream().map(OpcionEmpleado::getEtiqueta).collect(Collectors.toList());
    }

    private static List<OpcionEmpleado> seleccionadas(List<OpcionEmpleado> opciones) {
        return opciones.stream().filter(OpcionEmpleado::isSeleccionada).collect(Collectors.toList());
    }

    // --- Aislamiento y lista ---------------------------------------------------------------------

    @Test
    void consultaSoloLaEmpresaDelTenant() {
        servicio.asignablesEmpresaActual();
        verify(repo).findAsignablesByEmpresaId(1L);
        verifyNoMoreInteractions(repo);
    }

    @Test
    void sinTenantLanzaAccessDenied() {
        TenantContext.clear();
        assertThrows(AccessDeniedException.class, () -> servicio.asignablesEmpresaActual());
        verifyNoInteractions(repo);
    }

    @Test
    void excluyeSuperadminYOrdenaPorNombreVisibleSinMayusculas() {
        List<User> lista = servicio.asignablesEmpresaActual();
        assertEquals(List.of("Ana López", "beatriz", "carlos"),
                lista.stream().map(User::getNombreVisible).collect(Collectors.toList()));
        assertFalse(lista.contains(superadmin));
    }

    @Test
    void descartaUsuariosDeOtraEmpresaAunqueLosDevuelvaElRepositorio() {
        Empresa otra = new Empresa();
        otra.setId(2L);
        User ajeno = usuario(50L, "ajeno", "Ajeno", null, "ROLE_USER");
        ajeno.setEmpresa(otra);
        when(repo.findAsignablesByEmpresaId(1L)).thenReturn(List.of(ana, ajeno));
        assertEquals(List.of(ana), servicio.asignablesEmpresaActual());
    }

    @Test
    void nombreVisibleConApellidoSinApellidoYSinNombre() {
        assertEquals("Ana López", ana.getNombreVisible());
        assertEquals("beatriz", bea.getNombreVisible());
        assertEquals("carlos", carlos.getNombreVisible());
        User blanco = usuario(13L, "blanco", "  ", "Pérez", "ROLE_USER");
        assertEquals("blanco", blanco.getNombreVisible());
    }

    @Test
    void nombresRepetidosLlevanElUsernameEnLaEtiqueta() {
        User ana2 = usuario(20L, "ana2", "Ana", "López", "ROLE_USER");
        when(repo.findAsignablesByEmpresaId(1L)).thenReturn(List.of(ana, ana2, carlos));
        List<OpcionEmpleado> opciones = servicio.opcionesParaAlta("carlos");
        assertTrue(etiquetas(opciones).containsAll(List.of("Ana López (ana)", "Ana López (ana2)", "carlos")));
    }

    // --- Opciones de alta ------------------------------------------------------------------------

    @Test
    void altaPreseleccionaAlUsuarioLogueado() {
        List<OpcionEmpleado> opciones = servicio.opcionesParaAlta("bea");
        assertEquals(3, opciones.size());
        assertEquals(List.of(new OpcionEmpleado(11L, "beatriz", false, true)), seleccionadas(opciones));
        assertTrue(opciones.stream().noneMatch(OpcionEmpleado::isHistorico));
    }

    @Test
    void altaConLogueadoNoAsignableSeleccionaLaOpcionVacia() {
        List<OpcionEmpleado> opciones = servicio.opcionesParaAlta("root");
        assertEquals(new OpcionEmpleado(null, EmpleadoPedidoService.ETIQUETA_VACIA, false, true), opciones.get(0));
        assertEquals(1, seleccionadas(opciones).size());
        assertFalse(etiquetas(opciones).contains("Root"));
    }

    // --- Opciones de edicion ---------------------------------------------------------------------

    @Test
    void edicionDeHistoricoSinIdAnadeOpcionSinValorSeleccionada() {
        Pedido p = new Pedido();
        p.setEmpleado("Anselmo");
        List<OpcionEmpleado> opciones = servicio.opcionesParaEdicion(p, "ana");
        assertEquals(new OpcionEmpleado(null, "Anselmo", true, true), opciones.get(0));
        assertEquals(1, seleccionadas(opciones).size());
    }

    @Test
    void edicionConUsuarioBloqueadoAnadeHistoricoConSuId() {
        // El repositorio no devuelve bloqueados: el 30 no es asignable.
        Pedido p = new Pedido();
        p.setEmpleado("Bloqueado Pérez");
        p.setEmpleadoUsuarioId(30L);
        List<OpcionEmpleado> opciones = servicio.opcionesParaEdicion(p, "ana");
        assertEquals(new OpcionEmpleado(30L, "Bloqueado Pérez", true, true), opciones.get(0));
        assertEquals(1, seleccionadas(opciones).size());
    }

    @Test
    void edicionConUsuarioAsignableLoPreselecciona() {
        Pedido p = new Pedido();
        p.setEmpleado("carlos");
        p.setEmpleadoUsuarioId(12L);
        List<OpcionEmpleado> opciones = servicio.opcionesParaEdicion(p, "ana");
        assertEquals(List.of(new OpcionEmpleado(12L, "carlos", false, true)), seleccionadas(opciones));
        assertTrue(opciones.stream().noneMatch(OpcionEmpleado::isHistorico));
    }

    @Test
    void edicionSinEmpleadoPreseleccionaAlLogueado() {
        List<OpcionEmpleado> opciones = servicio.opcionesParaEdicion(new Pedido(), "ana");
        assertEquals(List.of(new OpcionEmpleado(10L, "Ana López", false, true)), seleccionadas(opciones));
    }

    // --- asignarEnAlta ---------------------------------------------------------------------------

    @Test
    void altaSinValorAsignaAlLogueadoEIgnoraElBinding() {
        Pedido p = new Pedido();
        p.setEmpleado("Inyectado por el cliente");
        p.setEmpleadoUsuarioId(777L);
        servicio.asignarEnAlta(p, "", "ana");
        assertEquals(10L, p.getEmpleadoUsuarioId());
        assertEquals("Ana López", p.getEmpleado());
    }

    @Test
    void altaSinValorYLogueadoNoAsignablePideSeleccionar() {
        Pedido p = new Pedido();
        EmpleadoNoValidoException e = assertThrows(EmpleadoNoValidoException.class,
                () -> servicio.asignarEnAlta(p, null, "root"));
        assertEquals(EmpleadoPedidoService.MSG_SELECCIONA, e.getMessage());
        assertNull(p.getEmpleadoUsuarioId());
    }

    @Test
    void altaConIdValidoGuardaIdYNombre() {
        Pedido p = new Pedido();
        p.setEmpleado("Otro texto");
        servicio.asignarEnAlta(p, " 11 ", "ana");
        assertEquals(11L, p.getEmpleadoUsuarioId());
        assertEquals("beatriz", p.getEmpleado());
    }

    @Test
    void altaConIdDeOtraEmpresaLanza() {
        Pedido p = new Pedido();
        EmpleadoNoValidoException e = assertThrows(EmpleadoNoValidoException.class,
                () -> servicio.asignarEnAlta(p, "500", "ana"));
        assertEquals("Empleado no válido para esta empresa", e.getMessage());
        assertNull(p.getEmpleadoUsuarioId());
        assertNull(p.getEmpleado());
    }

    @Test
    void altaConSuperadminLanza() {
        assertThrows(EmpleadoNoValidoException.class, () -> servicio.asignarEnAlta(new Pedido(), "99", "ana"));
    }

    @Test
    void altaConValorNoNumericoLanza() {
        EmpleadoNoValidoException e = assertThrows(EmpleadoNoValidoException.class,
                () -> servicio.asignarEnAlta(new Pedido(), "abc", "ana"));
        assertEquals(EmpleadoPedidoService.MSG_NO_VALIDO, e.getMessage());
    }

    @Test
    void usernameLogueadoSaleDelSecurityContext() {
        assertNull(servicio.usernameLogueado());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("ana", "x", List.of()));
        assertEquals("ana", servicio.usernameLogueado());
    }

    // --- validarYAsignarEnEdicion ----------------------------------------------------------------

    @Test
    void edicionSinValorConservaElHistorico() {
        Pedido p = new Pedido();
        p.setEmpleado("Anselmo");
        servicio.validarYAsignarEnEdicion(p, "");
        assertEquals("Anselmo", p.getEmpleado());
        assertNull(p.getEmpleadoUsuarioId());
    }

    @Test
    void edicionConElMismoIdDeUnBloqueadoLoConserva() {
        Pedido p = new Pedido();
        p.setEmpleado("Bloqueado Pérez");
        p.setEmpleadoUsuarioId(30L);
        servicio.validarYAsignarEnEdicion(p, "30");
        assertEquals(30L, p.getEmpleadoUsuarioId());
        assertEquals("Bloqueado Pérez", p.getEmpleado());
    }

    @Test
    void edicionConIdAsignableReasigna() {
        Pedido p = new Pedido();
        p.setEmpleado("Anselmo");
        servicio.validarYAsignarEnEdicion(p, "12");
        assertEquals(12L, p.getEmpleadoUsuarioId());
        assertEquals("carlos", p.getEmpleado());
    }

    @Test
    void edicionConIdDeOtraEmpresaLanzaSinTocarElPedido() {
        Pedido p = new Pedido();
        p.setEmpleado("Ana López");
        p.setEmpleadoUsuarioId(10L);
        assertThrows(EmpleadoNoValidoException.class, () -> servicio.validarYAsignarEnEdicion(p, "500"));
        assertEquals(10L, p.getEmpleadoUsuarioId());
        assertEquals("Ana López", p.getEmpleado());
        assertThrows(EmpleadoNoValidoException.class, () -> servicio.validarYAsignarEnEdicion(p, "x1"));
        assertEquals(10L, p.getEmpleadoUsuarioId());
        assertEquals("Ana López", p.getEmpleado());
    }
}
