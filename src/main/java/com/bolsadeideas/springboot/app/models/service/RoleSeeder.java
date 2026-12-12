package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.RoleRepository;
import com.bolsadeideas.springboot.app.models.entity.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * P-134: garantiza al arrancar los cinco roles del sistema (Role.ROLES_SISTEMA), activos y con
 * sistema = true. Idempotente; replica V1011__roles_catalogo.sql para entornos nuevos y H2.
 * No toca user_roles ni los roles personalizados, y no pisa una etiqueta ya editada.
 * El renombrado de códigos sin prefijo ROLE_ solo lo hace V1011 (se aplica a mano).
 */
@Component
public class RoleSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(RoleSeeder.class);

    private final RoleRepository roleRepository;

    public RoleSeeder(RoleRepository roleRepository) {
        this.roleRepository = roleRepository;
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

    /** Siembra los roles del sistema. Se ejecuta dentro de la transacción de {@link #run(String...)}. */
    public void sembrar() {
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
}
