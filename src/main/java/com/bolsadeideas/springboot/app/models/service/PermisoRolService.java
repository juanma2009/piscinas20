package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.PermisoRolRepository;
import com.bolsadeideas.springboot.app.models.entity.PermisoRol;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * P-134 fase 2a: cálculo de las autoridades {@code SECCION_*} al iniciar sesión. Los permisos son
 * configuración global (D3b): no se filtra por empresa porque valen igual en todos los talleres; el
 * aislamiento de los datos de negocio sigue en el {@code tenantFilter}.
 */
@Service
public class PermisoRolService implements IPermisoRolService {

    private static final Logger log = LoggerFactory.getLogger(PermisoRolService.class);

    private final PermisoRolRepository permisoRolRepository;

    public PermisoRolService(PermisoRolRepository permisoRolRepository) {
        this.permisoRolRepository = permisoRolRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Set<GrantedAuthority> autoridadesDe(Collection<Role> roles) {
        Set<GrantedAuthority> autoridades = new LinkedHashSet<>();
        if (roles == null || roles.isEmpty()) {
            return autoridades;
        }
        List<Role> activos = roles.stream().filter(Objects::nonNull).filter(Role::isEstado)
                .collect(Collectors.toList());
        if (activos.stream().anyMatch(r -> Role.SUPER_ADMIN.equals(r.getNombre()))) {
            // El superadministrador no trabaja en ningún taller: ninguna SECCION_*.
            return autoridades;
        }
        if (activos.stream().anyMatch(r -> Role.ADMIN.equals(r.getNombre()))) {
            for (SeccionApp s : SeccionApp.values()) {
                anadir(autoridades, s, true, true, true);
            }
            return autoridades;
        }
        List<Long> ids = activos.stream()
                .map(Role::getId).filter(Objects::nonNull).distinct()
                .collect(Collectors.toList());
        if (ids.isEmpty()) {
            // Sin consultar: en PostgreSQL "IN ()" es un error.
            return autoridades;
        }
        for (PermisoRol fila : permisoRolRepository.findByRole_IdIn(ids)) {
            if (fila.getSeccion() == null) {
                // Valor de sección que ya no existe en el enum (SeccionAppConverter ya avisó): se ignora.
                log.warn("Permiso de rol {} con sección desconocida: se ignora", fila.getId());
                continue;
            }
            anadir(autoridades, fila.getSeccion(), fila.isVer(), fila.isCrear(), fila.isModificar());
        }
        return autoridades;
    }

    /** Casillas normalizadas (F2.3): {@code [ver, crear, modificar]}. */
    static boolean[] normalizar(SeccionApp seccion, boolean ver, boolean crear, boolean modificar) {
        // Primero "crear o modificar ⇒ ver" (también en SOLO_VER, donde luego se descartan las escrituras).
        boolean v = ver || crear || modificar;
        boolean c = crear;
        boolean m = modificar;
        switch (seccion.getCasillas()) {
            case SOLO_VER:
                c = false;
                m = false;
                break;
            case VER_Y_EDITAR:
                c = crear || modificar;
                m = c;
                break;
            default:
                break;
        }
        return new boolean[]{v, c, m};
    }

    private static void anadir(Set<GrantedAuthority> autoridades, SeccionApp s, boolean ver, boolean crear,
                               boolean modificar) {
        boolean[] n = normalizar(s, ver, crear, modificar);
        if (n[0]) {
            autoridades.add(new SimpleGrantedAuthority(s.authorityVer()));
        }
        if (n[1]) {
            autoridades.add(new SimpleGrantedAuthority(s.authorityCrear()));
        }
        if (n[2]) {
            autoridades.add(new SimpleGrantedAuthority(s.authorityModificar()));
        }
    }
}
