package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.PermisoRolRepository;
import com.bolsadeideas.springboot.app.models.dao.RoleRepository;
import com.bolsadeideas.springboot.app.models.dto.FilaPermiso;
import com.bolsadeideas.springboot.app.models.entity.PermisoRol;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * P-134 fase 2a: cálculo de las autoridades {@code SECCION_*} al iniciar sesión. Fase 2b: lectura y
 * guardado de las casillas de un rol (pantalla del superadministrador). Los permisos son configuración
 * global (D3b): no se filtra por empresa porque valen igual en todos los talleres; el aislamiento de los
 * datos de negocio sigue en el {@code tenantFilter}. Solo escribe el superadministrador
 * ({@code /superadmin/**}).
 */
@Service
public class PermisoRolService implements IPermisoRolService {

    private static final Logger log = LoggerFactory.getLogger(PermisoRolService.class);

    static final String ROL_NO_EXISTE = "El rol no existe.";
    static final String ADMIN_TODOS = "El Administrador tiene siempre todos los permisos.";
    static final String SUPER_ADMIN_SIN_PERMISOS = "El superadministrador no tiene permisos de sección.";

    private final PermisoRolRepository permisoRolRepository;
    private final RoleRepository roleRepository;

    public PermisoRolService(PermisoRolRepository permisoRolRepository, RoleRepository roleRepository) {
        this.permisoRolRepository = permisoRolRepository;
        this.roleRepository = roleRepository;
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
            SeccionApp.todasLasAutoridades().forEach(a -> autoridades.add(new SimpleGrantedAuthority(a)));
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

    @Override
    @Transactional(readOnly = true)
    public List<FilaPermiso> permisosDe(Long roleId) {
        Role role = cargar(roleId);
        List<FilaPermiso> filas = new ArrayList<>();
        if (Role.ADMIN.equals(role.getNombre())) {
            for (SeccionApp s : SeccionApp.values()) {
                boolean[] n = normalizar(s, true, true, true);
                filas.add(new FilaPermiso(s, n[0], n[1], n[2]));
            }
            return filas;
        }
        Map<SeccionApp, PermisoRol> guardadas = porSeccion(permisoRolRepository.findByRole_Id(role.getId()));
        for (SeccionApp s : SeccionApp.values()) {
            PermisoRol fila = guardadas.get(s);
            boolean[] n = fila == null ? new boolean[3]
                    : normalizar(s, fila.isVer(), fila.isCrear(), fila.isModificar());
            filas.add(new FilaPermiso(s, n[0], n[1], n[2]));
        }
        return filas;
    }

    @Override
    @Transactional
    public void guardar(Long roleId, Map<SeccionApp, boolean[]> casillas) {
        Role role = cargar(roleId);
        if (Role.ADMIN.equals(role.getNombre())) {
            throw new RoleValidacionException(ADMIN_TODOS);
        }
        if (Role.SUPER_ADMIN.equals(role.getNombre())) {
            throw new RoleValidacionException(SUPER_ADMIN_SIN_PERMISOS);
        }
        Map<SeccionApp, PermisoRol> existentes = porSeccion(permisoRolRepository.findByRole_Id(role.getId()));
        List<PermisoRol> aGuardar = new ArrayList<>();
        for (SeccionApp s : SeccionApp.values()) {
            boolean[] enviadas = casillas == null ? null : casillas.get(s);
            boolean[] n = normalizar(s, valor(enviadas, 0), valor(enviadas, 1), valor(enviadas, 2));
            PermisoRol fila = existentes.get(s);
            if (fila == null) {
                fila = new PermisoRol(role, s, n[0], n[1], n[2]);
            } else {
                fila.setVer(n[0]);
                fila.setCrear(n[1]);
                fila.setModificar(n[2]);
            }
            aGuardar.add(fila);
        }
        // Nunca se borra ninguna fila (tampoco las de secciones desconocidas): el seeder solo siembra roles sin filas.
        permisoRolRepository.saveAll(aGuardar);
        log.info("Permisos del rol {} guardados por el superadministrador", role.getNombre());
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, List<SeccionApp>> seccionesConVer(Collection<Role> roles) {
        Map<Long, List<SeccionApp>> resultado = new LinkedHashMap<>();
        if (roles == null || roles.isEmpty()) {
            return resultado;
        }
        List<Long> aConsultar = new ArrayList<>();
        for (Role r : roles) {
            if (r == null || r.getId() == null) {
                continue;
            }
            if (Role.ADMIN.equals(r.getNombre())) {
                resultado.put(r.getId(), List.of(SeccionApp.values()));
            } else {
                resultado.put(r.getId(), List.of());
                if (!Role.SUPER_ADMIN.equals(r.getNombre())) {
                    aConsultar.add(r.getId());
                }
            }
        }
        if (aConsultar.isEmpty()) {
            // Sin consultar: en PostgreSQL "IN ()" es un error.
            return resultado;
        }
        Map<Long, Set<SeccionApp>> conVer = new LinkedHashMap<>();
        for (PermisoRol fila : permisoRolRepository.findByRole_IdIn(aConsultar)) {
            if (fila.getSeccion() == null || fila.getRole() == null || fila.getRole().getId() == null) {
                continue;
            }
            boolean ver = normalizar(fila.getSeccion(), fila.isVer(), fila.isCrear(), fila.isModificar())[0];
            if (ver) {
                conVer.computeIfAbsent(fila.getRole().getId(), k -> EnumSet.noneOf(SeccionApp.class))
                        .add(fila.getSeccion());
            }
        }
        // EnumSet itera en el orden del enum.
        conVer.forEach((id, secciones) -> {
            if (resultado.containsKey(id)) {
                resultado.put(id, List.copyOf(secciones));
            }
        });
        return resultado;
    }

    private Role cargar(Long roleId) {
        Role role = roleId == null ? null : roleRepository.findById(roleId).orElse(null);
        if (role == null) {
            throw new RoleValidacionException(ROL_NO_EXISTE);
        }
        return role;
    }

    /** Filas por sección; las de sección desconocida (null) se ignoran. */
    private static Map<SeccionApp, PermisoRol> porSeccion(List<PermisoRol> filas) {
        Map<SeccionApp, PermisoRol> mapa = new EnumMap<>(SeccionApp.class);
        for (PermisoRol fila : filas) {
            if (fila.getSeccion() != null) {
                mapa.putIfAbsent(fila.getSeccion(), fila);
            }
        }
        return mapa;
    }

    private static boolean valor(boolean[] casillas, int i) {
        return casillas != null && casillas.length > i && casillas[i];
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
