package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.PermisoRolRepository;
import com.bolsadeideas.springboot.app.models.dao.RoleRepository;
import com.bolsadeideas.springboot.app.models.entity.PermisoRol;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DataIntegrityViolationException;

import javax.persistence.EntityManager;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-134 fase 2: permisos iniciales de RoleSeeder (F2.4), repositorio de permisos_rol y coherencia
 * con V1012__permisos_rol.sql (el script es de PostgreSQL y no se ejecuta en H2; se compara su lista).
 * Fase 2b (F2b.8.2): {@code PermisoRolService.guardar} contra la base de datos real (H2).
 */
@DataJpaTest
class PermisoRolSeederJpaTest {
    @Autowired RoleRepository roles;
    @Autowired PermisoRolRepository permisos;
    @Autowired EntityManager em;
    @MockBean IUploadFileService uploadFileService;

    private RoleSeeder seeder() {
        return new RoleSeeder(roles, permisos);
    }

    private void sembrarYLimpiar() {
        seeder().sembrar();
        em.flush();
        em.clear();
    }

    /** "ROLE_X:SECCION:ver:crear:modificar" de todas las filas. */
    private Set<String> filas() {
        return permisos.findAll().stream()
                .map(p -> p.getRole().getNombre() + ":" + p.getSeccion() + ":" + p.isVer() + ":" + p.isCrear()
                        + ":" + p.isModificar())
                .collect(Collectors.toSet());
    }

    private static Set<String> esperadasF24() {
        Set<String> s = new HashSet<>();
        for (String sec : Arrays.asList("CLIENTES", "TRABAJOS", "PRESUPUESTOS", "FACTURAS", "CITAS")) {
            s.add("ROLE_TIENDA:" + sec + ":true:true:true");
        }
        s.add("ROLE_TALLER:TRABAJOS:true:false:true");
        s.add("ROLE_USER:PANEL:true:false:false");
        for (String sec : Arrays.asList("CLIENTES", "TRABAJOS", "PRESUPUESTOS", "FACTURAS")) {
            s.add("ROLE_USER:" + sec + ":true:true:true");
        }
        return s;
    }

    @Test
    void siembraLosPermisosInicialesSinFilasParaAdministradores() {
        sembrarYLimpiar();

        assertEquals(esperadasF24(), filas());
        assertEquals(11, permisos.count());
        assertFalse(permisos.existsByRole_Id(roles.findByNombre(Role.ADMIN).getId()));
        assertFalse(permisos.existsByRole_Id(roles.findByNombre(Role.SUPER_ADMIN).getId()));
    }

    @Test
    void dosEjecucionesNoDuplican() {
        sembrarYLimpiar();
        sembrarYLimpiar();

        assertEquals(11, permisos.count());
        assertEquals(esperadasF24(), filas());
    }

    @Test
    void noPisaCasillasCambiadasNiRellenaUnRolQueYaTieneFilas() {
        sembrarYLimpiar();
        Role taller = roles.findByNombre(Role.TALLER);
        PermisoRol trabajos = permisos.findByRole_Id(taller.getId()).get(0);
        trabajos.setModificar(false); // el superadministrador le quita Modificar
        permisos.save(trabajos);
        Role tienda = roles.findByNombre(Role.TIENDA);
        PermisoRol citas = permisos.findByRole_Id(tienda.getId()).stream()
                .filter(p -> p.getSeccion() == SeccionApp.CITAS).findFirst().orElseThrow(AssertionError::new);
        permisos.delete(citas); // y a Tienda le quita Citas
        em.flush();
        em.clear();

        sembrarYLimpiar();

        List<PermisoRol> deTaller = permisos.findByRole_Id(taller.getId());
        assertEquals(1, deTaller.size());
        assertFalse(deTaller.get(0).isModificar());
        assertEquals(4, permisos.findByRole_Id(tienda.getId()).size());
        assertTrue(permisos.findByRole_Id(tienda.getId()).stream().noneMatch(p -> p.getSeccion() == SeccionApp.CITAS));
    }

    @Test
    void rolSinFilasSeSiembraAunqueOtrosYaTengan() {
        sembrarYLimpiar();
        Long tallerId = roles.findByNombre(Role.TALLER).getId();
        permisos.deleteByRole_Id(tallerId);
        assertFalse(permisos.existsByRole_Id(tallerId));

        sembrarYLimpiar();

        assertEquals(esperadasF24(), filas());
    }

    @Test
    void rolPersonalizadoNoRecibeFilas() {
        Role contable = new Role();
        contable.setNombre("ROLE_CONTABLE");
        contable.setEtiqueta("Contable");
        contable = roles.save(contable);

        sembrarYLimpiar();

        assertFalse(permisos.existsByRole_Id(contable.getId()));
    }

    @Test
    void findByRoleIdInDevuelveLaUnionDeLosRolesIndicados() {
        sembrarYLimpiar();
        Long tienda = roles.findByNombre(Role.TIENDA).getId();
        Long taller = roles.findByNombre(Role.TALLER).getId();
        Long admin = roles.findByNombre(Role.ADMIN).getId();

        List<PermisoRol> filas = permisos.findByRole_IdIn(Arrays.asList(tienda, taller, admin));
        assertEquals(6, filas.size());
        assertTrue(filas.stream().allMatch(p -> p.getRole().getId().equals(tienda) || p.getRole().getId().equals(taller)));
        assertTrue(permisos.findByRole_IdIn(Collections.singletonList(admin)).isEmpty());
    }

    @Test
    void deleteByRoleIdSoloBorraLasFilasDeEseRol() {
        sembrarYLimpiar();
        Long tienda = roles.findByNombre(Role.TIENDA).getId();

        permisos.deleteByRole_Id(tienda);
        em.flush();
        em.clear();

        assertFalse(permisos.existsByRole_Id(tienda));
        assertEquals(6, permisos.count());
    }

    @Test
    void unaSeccionRepetidaParaElMismoRolFallaPorUnique() {
        sembrarYLimpiar();
        Role taller = roles.findByNombre(Role.TALLER);
        PermisoRol duplicada = new PermisoRol(taller, SeccionApp.TRABAJOS, true, true, true);
        assertThrows(DataIntegrityViolationException.class, () -> permisos.saveAndFlush(duplicada));
    }

    @Test
    void unaSeccionDesconocidaEnBdSeLeeComoNullSinRomper() {
        sembrarYLimpiar();
        Long taller = roles.findByNombre(Role.TALLER).getId();
        em.createNativeQuery("UPDATE permisos_rol SET seccion = 'SECCION_BORRADA' WHERE role_id = :id")
                .setParameter("id", taller).executeUpdate();
        em.clear();

        List<PermisoRol> filas = permisos.findByRole_IdIn(Collections.singletonList(taller));
        assertEquals(1, filas.size());
        assertNull(filas.get(0).getSeccion());
        assertTrue(filas.get(0).isVer());
        // Sigue contando como "tiene filas": el seeder no lo vuelve a sembrar.
        sembrarYLimpiar();
        assertEquals(1, permisos.findByRole_Id(taller).size());
    }

    @Test
    void elScriptV1012SiembraLoMismoQueElSeeder() throws IOException {
        String sql = new String(Files.readAllBytes(
                Paths.get("src/main/resources/db/migration/V1012__permisos_rol.sql")), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("\\('(ROLE_\\w+)',\\s*'(\\w+)',\\s*(true|false),\\s*(true|false),\\s*(true|false)\\)")
                .matcher(sql);
        Set<String> enScript = new HashSet<>();
        while (m.find()) {
            assertTrue(enScript.add(m.group(1) + ":" + m.group(2) + ":" + m.group(3) + ":" + m.group(4) + ":" + m.group(5)),
                    "Fila repetida en V1012: " + m.group());
        }
        Set<String> enSeeder = new HashSet<>();
        for (Map.Entry<String, List<RoleSeeder.PermisoInicial>> e : RoleSeeder.PERMISOS_INICIALES.entrySet()) {
            for (RoleSeeder.PermisoInicial p : e.getValue()) {
                enSeeder.add(e.getKey() + ":" + p.getSeccion().name() + ":" + p.isVer() + ":" + p.isCrear() + ":"
                        + p.isModificar());
            }
        }
        assertEquals(esperadasF24(), enSeeder);
        assertEquals(enSeeder, enScript);
    }

    // ------------------------------------------------------------------ fase 2b

    private PermisoRolService servicio() {
        return new PermisoRolService(permisos, roles);
    }

    @Test
    void criterio7TallerTodoDesmarcadoNoSeVuelveASembrar() {
        sembrarYLimpiar();
        Long taller = roles.findByNombre(Role.TALLER).getId();

        servicio().guardar(taller, Map.of());
        em.flush();
        em.clear();

        List<PermisoRol> filas = permisos.findByRole_Id(taller);
        assertEquals(SeccionApp.values().length, filas.size());
        assertTrue(filas.stream().noneMatch(p -> p.isVer() || p.isCrear() || p.isModificar()));

        sembrarYLimpiar(); // como al reiniciar la aplicación

        filas = permisos.findByRole_Id(taller);
        assertEquals(SeccionApp.values().length, filas.size());
        assertTrue(filas.stream().noneMatch(p -> p.isVer() || p.isCrear() || p.isModificar()));
        assertTrue(servicio().permisosDe(taller).stream().noneMatch(f -> f.isVer()));
    }

    @Test
    void guardarDosVecesLoMismoNoDuplicaNiCambia() {
        sembrarYLimpiar();
        Long tienda = roles.findByNombre(Role.TIENDA).getId();
        Map<SeccionApp, boolean[]> casillas = new EnumMap<>(SeccionApp.class);
        casillas.put(SeccionApp.CLIENTES, new boolean[]{false, true, false}); // se normaliza a ver+crear+modificar
        casillas.put(SeccionApp.PANEL, new boolean[]{true, true, true});      // Panel: solo ver

        servicio().guardar(tienda, casillas);
        em.flush();
        em.clear();
        Set<String> primera = filas();
        long total = permisos.count();

        servicio().guardar(tienda, casillas);
        em.flush();
        em.clear();

        assertEquals(primera, filas());
        assertEquals(total, permisos.count());
        assertEquals(SeccionApp.values().length, permisos.findByRole_Id(tienda).size());
        assertTrue(primera.contains("ROLE_TIENDA:CLIENTES:true:true:true"));
        assertTrue(primera.contains("ROLE_TIENDA:PANEL:true:false:false"));
        assertTrue(primera.contains("ROLE_TIENDA:CITAS:false:false:false"));
        // Los demás roles no se tocan.
        assertTrue(primera.contains("ROLE_TALLER:TRABAJOS:true:false:true"));
    }

    @Test
    void guardarConservaLaFilaDeSeccionDesconocida() {
        sembrarYLimpiar();
        Long taller = roles.findByNombre(Role.TALLER).getId();
        em.createNativeQuery("UPDATE permisos_rol SET seccion = 'SECCION_BORRADA' WHERE role_id = :id")
                .setParameter("id", taller).executeUpdate();
        em.clear();

        servicio().guardar(taller, Map.of(SeccionApp.TRABAJOS, new boolean[]{true, false, true}));
        em.flush();
        em.clear();

        // 9 secciones + la desconocida, que no se borra.
        assertEquals(SeccionApp.values().length + 1, permisos.findByRole_Id(taller).size());
    }

    @Test
    void seccionesConVerConDatosSembrados() {
        sembrarYLimpiar();
        List<Role> todos = roles.findByNombreNotOrderBySistemaDescEtiquetaAsc(Role.SUPER_ADMIN);

        Map<Long, List<SeccionApp>> r = servicio().seccionesConVer(todos);

        assertEquals(List.of(SeccionApp.TRABAJOS), r.get(roles.findByNombre(Role.TALLER).getId()));
        assertEquals(List.of(SeccionApp.CLIENTES, SeccionApp.TRABAJOS, SeccionApp.PRESUPUESTOS, SeccionApp.FACTURAS,
                SeccionApp.CITAS), r.get(roles.findByNombre(Role.TIENDA).getId()));
        assertEquals(List.of(SeccionApp.values()), r.get(roles.findByNombre(Role.ADMIN).getId()));
    }
}
