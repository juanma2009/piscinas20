package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.PermisoRolRepository;
import com.bolsadeideas.springboot.app.models.dao.RoleRepository;
import com.bolsadeideas.springboot.app.models.entity.PermisoRol;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * P-134: garantiza al arrancar los cinco roles del sistema (Role.ROLES_SISTEMA), activos y con
 * sistema = true, y sus permisos iniciales por sección (fase 2, {@link #PERMISOS_INICIALES}).
 * Idempotente; replica V1011__roles_catalogo.sql y V1012__permisos_rol.sql para entornos nuevos y H2.
 * No toca user_roles ni los roles personalizados, y no pisa una etiqueta ya editada ni las casillas
 * de un rol que ya tenga alguna fila en permisos_rol.
 * El renombrado de códigos sin prefijo ROLE_ solo lo hace V1011.
 */
@Component
public class RoleSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(RoleSeeder.class);

    /** Permiso inicial de una sección (los valores ya cumplen las reglas de normalización de F2.3). */
    public static final class PermisoInicial {
        private final SeccionApp seccion;
        private final boolean ver;
        private final boolean crear;
        private final boolean modificar;

        PermisoInicial(SeccionApp seccion, boolean ver, boolean crear, boolean modificar) {
            this.seccion = seccion;
            this.ver = ver;
            this.crear = crear;
            this.modificar = modificar;
        }

        public SeccionApp getSeccion() { return seccion; }
        public boolean isVer() { return ver; }
        public boolean isCrear() { return crear; }
        public boolean isModificar() { return modificar; }
    }

    /**
     * Permisos iniciales (spec P-134 F2.4), los mismos que siembra V1012. ROLE_ADMIN y
     * ROLE_SUPER_ADMIN no tienen filas: el administrador lo recibe todo por código.
     */
    public static final Map<String, List<PermisoInicial>> PERMISOS_INICIALES;

    static {
        Map<String, List<PermisoInicial>> m = new LinkedHashMap<>();
        m.put(Role.TIENDA, Collections.unmodifiableList(Arrays.asList(
                todo(SeccionApp.CLIENTES), todo(SeccionApp.TRABAJOS), todo(SeccionApp.PRESUPUESTOS),
                todo(SeccionApp.FACTURAS), todo(SeccionApp.CITAS))));
        m.put(Role.TALLER, Collections.singletonList(
                new PermisoInicial(SeccionApp.TRABAJOS, true, false, true)));
        m.put(Role.USER, Collections.unmodifiableList(Arrays.asList(
                new PermisoInicial(SeccionApp.PANEL, true, false, false),
                todo(SeccionApp.CLIENTES), todo(SeccionApp.TRABAJOS), todo(SeccionApp.PRESUPUESTOS),
                todo(SeccionApp.FACTURAS))));
        PERMISOS_INICIALES = Collections.unmodifiableMap(m);
    }

    private static PermisoInicial todo(SeccionApp seccion) {
        return new PermisoInicial(seccion, true, true, true);
    }

    private final RoleRepository roleRepository;
    private final PermisoRolRepository permisoRolRepository;

    public RoleSeeder(RoleRepository roleRepository, PermisoRolRepository permisoRolRepository) {
        this.roleRepository = roleRepository;
        this.permisoRolRepository = permisoRolRepository;
    }

    /**
     * La transacción se abre aquí (Spring llama a run() a través del proxy) y no en {@link #sembrar()}: una llamada
     * interna a un método @Transactional no pasa por el proxy y no abriría transacción (SonarCloud java:S2229).
     */
    @Override
    @Transactional
    public void run(String... args) {
        sembrar();
    }

    /** Siembra los roles del sistema y sus permisos iniciales. Se ejecuta dentro de la transacción de {@link #run(String...)}. */
    public void sembrar() {
        sembrarRoles();
        sembrarPermisos();
    }

    private void sembrarRoles() {
        for (Map.Entry<String, String> e : Role.ROLES_SISTEMA.entrySet()) {
            Role role = roleRepository.findByNombre(e.getKey());
            boolean nuevo = role == null;
            if (nuevo) {
                role = new Role();
                role.setNombre(e.getKey());
            }
            boolean cambia = nuevo || !role.isEstado() || !role.isSistema()
                    || role.getEtiqueta() == null || role.getEtiqueta().trim().isEmpty();
            if (!cambia) {
                continue;
            }
            if (role.getEtiqueta() == null || role.getEtiqueta().trim().isEmpty()) {
                role.setEtiqueta(e.getValue());
            }
            role.setEstado(true);
            role.setSistema(true);
            roleRepository.save(role);
            log.info("RoleSeeder: rol del sistema {} {}", e.getKey(), nuevo ? "creado" : "actualizado");
        }
    }

    /** Solo siembra los roles que no tienen ninguna fila: nunca pisa casillas ya cambiadas. */
    private void sembrarPermisos() {
        for (Map.Entry<String, List<PermisoInicial>> e : PERMISOS_INICIALES.entrySet()) {
            Role role = roleRepository.findByNombre(e.getKey());
            if (role == null || role.getId() == null || permisoRolRepository.existsByRole_Id(role.getId())) {
                continue;
            }
            List<PermisoRol> filas = new ArrayList<>();
            for (PermisoInicial p : e.getValue()) {
                filas.add(new PermisoRol(role, p.getSeccion(), p.isVer(), p.isCrear(), p.isModificar()));
            }
            permisoRolRepository.saveAll(filas);
            log.info("RoleSeeder: permisos iniciales de {} sembrados ({} secciones)", e.getKey(), filas.size());
        }
    }
}
