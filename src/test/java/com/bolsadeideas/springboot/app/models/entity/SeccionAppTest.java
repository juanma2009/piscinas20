package com.bolsadeideas.springboot.app.models.entity;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** P-134 fase 2a (F2.9.2): página de entrada tras el login según las secciones con "Ver". */
class SeccionAppTest {

    private static List<GrantedAuthority> autoridades(String... nombres) {
        return Arrays.stream(nombres).map(SimpleGrantedAuthority::new).collect(Collectors.toList());
    }

    private static String[] todasVer() {
        return Arrays.stream(SeccionApp.values()).map(SeccionApp::authorityVer).toArray(String[]::new);
    }

    @Test
    void administradorConTodasLasSeccionesEntraEnClientes() {
        assertEquals("/listar", SeccionApp.urlEntrada(autoridades(todasVer())));
    }

    @Test
    void tiendaEntraEnClientes() {
        assertEquals("/listar", SeccionApp.urlEntrada(autoridades("ROLE_TIENDA",
                "SECCION_CLIENTES_VER", "SECCION_TRABAJOS_VER", "SECCION_PRESUPUESTOS_VER",
                "SECCION_FACTURAS_VER", "SECCION_CITAS_VER")));
    }

    @Test
    void tallerEntraEnTrabajos() {
        assertEquals("/pedidos/listarPedidos", SeccionApp.urlEntrada(autoridades("ROLE_TALLER",
                "SECCION_TRABAJOS_VER", "SECCION_TRABAJOS_MODIFICAR")));
    }

    @Test
    void contableSoloConFacturasEntraEnFacturas() {
        assertEquals("/facturas/listarFacturasSinContabilizar",
                SeccionApp.urlEntrada(autoridades("ROLE_CONTABLE", "SECCION_FACTURAS_VER")));
    }

    @Test
    void elPanelVaDespuesDeInventario() {
        assertEquals("/inventario", SeccionApp.urlEntrada(autoridades("SECCION_PANEL_VER", "SECCION_INVENTARIO_VER")));
        assertEquals("/admin/dashboard-gestion", SeccionApp.urlEntrada(autoridades("SECCION_PANEL_VER",
                "SECCION_USUARIOS_VER")));
    }

    @Test
    void sinSeccionesOEscrituraSinVerVaAMiPerfil() {
        assertEquals("/user/profile", SeccionApp.urlEntrada(autoridades("ROLE_USER")));
        assertEquals("/user/profile", SeccionApp.urlEntrada(Collections.emptyList()));
        assertEquals("/user/profile", SeccionApp.urlEntrada(null));
        // Solo cuenta "Ver": una autoridad de escritura suelta no da página de entrada.
        assertEquals("/user/profile", SeccionApp.urlEntrada(autoridades("SECCION_CLIENTES_MODIFICAR")));
    }

    @Test
    void autoridadesConNombreFijo() {
        assertEquals("SECCION_TRABAJOS_VER", SeccionApp.TRABAJOS.authorityVer());
        assertEquals("SECCION_TRABAJOS_CREAR", SeccionApp.TRABAJOS.authorityCrear());
        assertEquals("SECCION_TRABAJOS_MODIFICAR", SeccionApp.TRABAJOS.authorityModificar());
        assertEquals(SeccionApp.Casillas.VER_CREAR_MODIFICAR, SeccionApp.TRABAJOS.getCasillas());
        assertEquals(SeccionApp.Casillas.SOLO_VER, SeccionApp.PANEL.getCasillas());
        assertTrue(SeccionApp.desdeCodigo("NO_EXISTE").isEmpty());
        assertEquals(SeccionApp.CITAS, SeccionApp.desdeCodigo(" CITAS ").orElseThrow());
    }
}
