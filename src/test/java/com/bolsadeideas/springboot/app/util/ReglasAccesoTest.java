package com.bolsadeideas.springboot.app.util;

import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.authority.AuthorityUtils;

import java.util.stream.Stream;

import static com.bolsadeideas.springboot.app.models.entity.SeccionApp.*;
import static com.bolsadeideas.springboot.app.util.ReglasAcceso.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.http.HttpMethod.*;

/**
 * P-134 fase 2a (F2.9.3): la lista ordenada de reglas, evaluada con AntPathMatcher sin Spring.
 * Cada fila: método + ruta → expresión que se aplica (gana la primera regla que casa).
 */
class ReglasAccesoTest {

    static Stream<Arguments> casos() {
        return Stream.of(
                // Públicas, superadministrador y suscripción (sin cambios)
                Arguments.of(GET, "/login", PUBLICO),
                Arguments.of(GET, "/css/app.css", PUBLICO),
                Arguments.of(GET, "/error", PUBLICO),
                Arguments.of(GET, "/version", PUBLICO),
                Arguments.of(POST, "/api/auth/activar-perfil", PUBLICO),
                Arguments.of(POST, "/verify_2fa", PUBLICO),
                Arguments.of(GET, "/superadmin/roles", SOLO_SUPER_ADMIN),
                Arguments.of(GET, "/superadmin/roles/1/permisos", SOLO_SUPER_ADMIN),
                Arguments.of(POST, "/superadmin/roles/1/permisos", SOLO_SUPER_ADMIN),
                Arguments.of(GET, "/suscripcion/vencida", AUTENTICADO),
                // Solo Administrador (criterio 9)
                Arguments.of(GET, "/empresa/perfil", SOLO_ADMIN),
                Arguments.of(GET, "/api/configuracion/mensajes/SMS", SOLO_ADMIN),
                Arguments.of(PUT, "/api/configuracion/mensajes/SMS", SOLO_ADMIN),
                Arguments.of(GET, "/auditoria", SOLO_ADMIN),
                Arguments.of(GET, "/correo/envios", SOLO_ADMIN),
                Arguments.of(GET, "/api/correo/envios", SOLO_ADMIN),
                Arguments.of(POST, "/api/checklist-admin/cleanup-duplicates", SOLO_ADMIN),
                Arguments.of(GET, "/api/workshop/debug/orders/1/checklists-info", SOLO_ADMIN),
                Arguments.of(GET, "/tienda-online/joyas", SOLO_ADMIN),
                // Siempre permitidas
                Arguments.of(GET, "/user/profile", USUARIO_EMPRESA),
                Arguments.of(POST, "/user/changePassword", USUARIO_EMPRESA),
                Arguments.of(GET, "/soporte", USUARIO_EMPRESA),
                Arguments.of(GET, "/notifications/count", USUARIO_EMPRESA),
                Arguments.of(GET, "/api/session-ping", USUARIO_EMPRESA),
                Arguments.of(GET, "/api/google/drive/preview/abc", USUARIO_EMPRESA),
                Arguments.of(POST, "/verify_2fa/reenviar", AUTENTICADO),
                // Apoyo
                Arguments.of(GET, "/api/cliente/listar", verAlguna(CLIENTES, TRABAJOS, PRESUPUESTOS, FACTURAS, CITAS)),
                Arguments.of(POST, "/api/cliente/listar", modificar(CLIENTES)),
                Arguments.of(GET, "/api/pedido/estadisticas/anios", ver(CLIENTES)),
                Arguments.of(GET, "/api/pedido/listarPedidosClientes", verAlguna(CLIENTES, TRABAJOS)),
                Arguments.of(GET, "/api/pedido/listarPedidos", verAlguna(CLIENTES, TRABAJOS)),
                Arguments.of(GET, "/api/factura/listarPorCliente", verAlguna(CLIENTES, FACTURAS)),
                Arguments.of(GET, "/api/presupuesto/listarPorCliente", verAlguna(CLIENTES, PRESUPUESTOS)),
                Arguments.of(GET, "/api/citas/listarPorCliente", verAlguna(CLIENTES, CITAS)),
                // Panel
                Arguments.of(GET, "/admin/dashboard-gestion", ver(PANEL)),
                // Clientes
                Arguments.of(GET, "/", ver(CLIENTES)),
                Arguments.of(GET, "/listar", ver(CLIENTES)),
                Arguments.of(GET, "/listar/", ver(CLIENTES)),
                Arguments.of(GET, "/ver/1", ver(CLIENTES)),
                Arguments.of(POST, "/buscar", ver(CLIENTES)),
                Arguments.of(GET, "/form", crear(CLIENTES)),
                Arguments.of(GET, "/form/1", modificar(CLIENTES)),
                Arguments.of(GET, "/eliminar/1", modificar(CLIENTES)),
                Arguments.of(POST, "/form", modificar(CLIENTES)),
                Arguments.of(GET, "/uploads/foto.jpg", ver(CLIENTES)),
                // Trabajos (criterio 7)
                Arguments.of(GET, "/pedidos/listarPedidos", ver(TRABAJOS)),
                Arguments.of(GET, "/pedidos/ver/1", ver(TRABAJOS)),
                Arguments.of(GET, "/workshop/checklist/1", ver(TRABAJOS)),
                Arguments.of(GET, "/pedidos/formEditar/1", modificar(TRABAJOS)),
                Arguments.of(GET, "/pedidos/pedidos/form/1/2", modificar(TRABAJOS)),
                Arguments.of(GET, "/pedidos/reactivar/1", modificar(TRABAJOS)),
                Arguments.of(DELETE, "/pedidos/eliminarFoto/1", modificar(TRABAJOS)),
                Arguments.of(GET, "/pedidos/cloudinary-signature/1", modificar(TRABAJOS)),
                Arguments.of(PATCH, "/api/workshop/checklist-items/1", modificar(TRABAJOS)),
                Arguments.of(POST, "/api/comentarios", modificar(TRABAJOS)),
                Arguments.of(GET, "/api/comentarios/pedido/1", ver(TRABAJOS)),
                Arguments.of(GET, "/pedidos/form", crear(TRABAJOS)),
                Arguments.of(GET, "/pedidos/form/1", crear(TRABAJOS)),
                Arguments.of(GET, "/pedidos/copiar/1", crear(TRABAJOS)),
                Arguments.of(GET, "/pedidos/eliminar/1", crear(TRABAJOS)),
                Arguments.of(POST, "/pedidos/api/cliente-rapido", crear(TRABAJOS)),
                Arguments.of(POST, "/pedidos/form", crearOModificar(TRABAJOS)),
                Arguments.of(POST, "/pedidos/buscar", ver(TRABAJOS)),
                Arguments.of(POST, "/pedidos/report", ver(TRABAJOS)),
                Arguments.of(POST, "/api/pedido/buscar", ver(TRABAJOS)),
                Arguments.of(POST, "/pedidos/subir-archivos/1", modificar(TRABAJOS)),
                Arguments.of(GET, "/api/pedido/tipoPorPieza", ver(TRABAJOS)),
                // Presupuestos
                Arguments.of(GET, "/presupuestos/listar", ver(PRESUPUESTOS)),
                Arguments.of(GET, "/presupuestos/form", crear(PRESUPUESTOS)),
                Arguments.of(GET, "/presupuestos/form/", crear(PRESUPUESTOS)),
                Arguments.of(GET, "/presupuestos/editar/1", modificar(PRESUPUESTOS)),
                Arguments.of(POST, "/presupuestos/1/duplicar", modificar(PRESUPUESTOS)),
                // Facturas (criterio 8)
                Arguments.of(GET, "/facturas/listarFacturasSinContabilizar", ver(FACTURAS)),
                Arguments.of(GET, "/albaranes/listarAlbaranes", ver(FACTURAS)),
                Arguments.of(GET, "/balance/listarBalance", ver(FACTURAS)),
                Arguments.of(POST, "/facturas/buscar", ver(FACTURAS)),
                Arguments.of(POST, "/albaranes/report", ver(FACTURAS)),
                Arguments.of(GET, "/facturas/form/1", crear(FACTURAS)),
                Arguments.of(GET, "/facturas/eliminar/1", modificar(FACTURAS)),
                Arguments.of(POST, "/facturas/form", modificar(FACTURAS)),
                Arguments.of(POST, "/facturas/contabilizar/1", modificar(FACTURAS)),
                Arguments.of(GET, "/api/albaran/VerAlbaranFinalizado/1", ver(FACTURAS)),
                // Citas
                Arguments.of(GET, "/citas/listar", ver(CITAS)),
                Arguments.of(POST, "/citas/buscar", ver(CITAS)),
                Arguments.of(GET, "/citas/form/editar/1", modificar(CITAS)),
                Arguments.of(GET, "/citas/form", crear(CITAS)),
                Arguments.of(GET, "/citas/form/1", crear(CITAS)),
                Arguments.of(GET, "/citas/eliminar/1", modificar(CITAS)),
                // Inventario
                Arguments.of(GET, "/inventario", ver(INVENTARIO)),
                Arguments.of(GET, "/inventario/compras/nueva", crear(INVENTARIO)),
                Arguments.of(GET, "/inventario/compras/nueva/", crear(INVENTARIO)),
                Arguments.of(GET, "/produccion/nueva", crear(INVENTARIO)),
                Arguments.of(GET, "/produccion/nueva/", crear(INVENTARIO)),
                Arguments.of(GET, "/produccion/1/cerrar", modificar(INVENTARIO)),
                Arguments.of(GET, "/materiales/form", crear(INVENTARIO)),
                Arguments.of(GET, "/materiales/form/1", modificar(INVENTARIO)),
                Arguments.of(POST, "/proveedor/buscar", ver(INVENTARIO)),
                // Configuración
                Arguments.of(GET, "/configuracion", ver(CONFIGURACION)),
                Arguments.of(GET, "/api/configuracion/servicios", ver(CONFIGURACION)),
                Arguments.of(DELETE, "/api/configuracion/servicios/1", modificar(CONFIGURACION)),
                Arguments.of(GET, "/gestor", ver(CONFIGURACION)),
                Arguments.of(GET, "/metodo/form", crear(CONFIGURACION)),
                Arguments.of(GET, "/metodo/eliminar/1", modificar(CONFIGURACION)),
                // Usuarios
                Arguments.of(GET, "/users", ver(USUARIOS)),
                Arguments.of(GET, "/users/new", crear(USUARIOS)),
                Arguments.of(GET, "/users/new/", crear(USUARIOS)),
                Arguments.of(POST, "/register", crear(USUARIOS)),
                Arguments.of(POST, "/api/users/crear-pendiente", crear(USUARIOS)),
                Arguments.of(POST, "/users/deactivate/1", modificar(USUARIOS)),
                Arguments.of(POST, "/api/users/1/enlace-activacion", modificar(USUARIOS)));
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("casos")
    void cadaRutaTieneSuExpresion(HttpMethod metodo, String ruta, String esperada) {
        assertEquals(esperada, expresionPara(metodo, ruta), metodo + " " + ruta + " -> " + reglaPara(metodo, ruta));
    }

    @Test
    void expresionesDeSeccionAdmitenSiempreAlAdministrador() {
        assertEquals("!hasRole('SUPER_ADMIN') and (hasRole('ADMIN') or hasAuthority('SECCION_FACTURAS_VER'))",
                ver(FACTURAS));
        assertEquals("!hasRole('SUPER_ADMIN') and (hasRole('ADMIN') or "
                        + "hasAnyAuthority('SECCION_TRABAJOS_CREAR','SECCION_TRABAJOS_MODIFICAR'))",
                crearOModificar(TRABAJOS));
    }

    @Test
    void criterio12SoloQuedanLasExpresionesPermitidas() {
        String seccion = "!hasRole('SUPER_ADMIN') and (hasRole('ADMIN') or hasA";
        for (ReglasAcceso.Regla r : reglas()) {
            String e = r.getExpresion();
            boolean valida = e.equals(PUBLICO) || e.equals(AUTENTICADO) || e.equals(USUARIO_EMPRESA)
                    || e.equals(SOLO_ADMIN) || e.startsWith(seccion)
                    || (e.equals(SOLO_SUPER_ADMIN) && r.casa(GET, "/superadmin/x"));
            assertTrue(valida, "expresión no prevista: " + r);
        }
    }

    @Test
    void rutaSinReglaCaeEnAnyRequest() {
        assertNull(reglaPara(GET, "/no-existe"));
        assertEquals(ANY_REQUEST, expresionPara(GET, "/no-existe"));
    }

    @Test
    void destinoTrasLogin() {
        assertEquals("/superadmin/dashboard", ReglasAcceso.destinoTrasLogin(AuthorityUtils.createAuthorityList("ROLE_SUPER_ADMIN")));
        // Administrador: a Clientes aunque su sesión no tuviera SECCION_* (doble salvaguarda).
        assertEquals("/listar", ReglasAcceso.destinoTrasLogin(AuthorityUtils.createAuthorityList("ROLE_ADMIN")));
        assertEquals("/listar", ReglasAcceso.destinoTrasLogin(AuthorityUtils.createAuthorityList("ROLE_USER",
                "SECCION_PANEL_VER", "SECCION_CLIENTES_VER")));
        assertEquals("/listar", ReglasAcceso.destinoTrasLogin(AuthorityUtils.createAuthorityList("ROLE_TIENDA",
                "SECCION_CLIENTES_VER", "SECCION_CITAS_VER")));
        assertEquals("/pedidos/listarPedidos", ReglasAcceso.destinoTrasLogin(AuthorityUtils.createAuthorityList(
                "ROLE_TALLER", "SECCION_TRABAJOS_VER", "SECCION_TRABAJOS_MODIFICAR")));
        assertEquals("/user/profile", ReglasAcceso.destinoTrasLogin(AuthorityUtils.createAuthorityList("ROLE_CONTABLE")));
        assertEquals(SeccionApp.URL_SIN_SECCIONES, ReglasAcceso.destinoTrasLogin(null));
    }
}
