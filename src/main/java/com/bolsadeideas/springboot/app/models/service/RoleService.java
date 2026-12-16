package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.PermisoRolRepository;
import com.bolsadeideas.springboot.app.models.dao.RoleRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.*;

/**
 * P-134: gestión del catálogo de roles (fase 1). Reglas:
 * <ul>
 *   <li>El código técnico ({@code ROLE_X}) se genera desde el nombre visible al crear y no cambia nunca.</li>
 *   <li>Los roles del sistema ({@link #CODIGOS_SISTEMA}) no se eliminan ni se desactivan.</li>
 *   <li>Un rol con usuarios no se elimina (mensaje claro, nunca error de FK).</li>
 *   <li>ROLE_SUPER_ADMIN no se gestiona ni se asigna desde aquí.</li>
 * </ul>
 */
@Service
public class RoleService implements IRoleService {

    private static final Logger log = LoggerFactory.getLogger(RoleService.class);

    /** Los cinco roles del sistema (D7). */
    public static final Set<String> CODIGOS_SISTEMA = Collections.unmodifiableSet(Role.ROLES_SISTEMA.keySet());

    static final int MAX_CODIGO = 50;

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final PermisoRolRepository permisoRolRepository;

    public RoleService(RoleRepository roleRepository, UserRepository userRepository,
                       PermisoRolRepository permisoRolRepository) {
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.permisoRolRepository = permisoRolRepository;
    }

    /**
     * Código técnico a partir del nombre visible: mayúsculas, sin tildes ni diéresis, ñ → N, espacios y guiones
     * → "_", sin otros caracteres, sin "_" repetidos y con un único prefijo ROLE_.
     *
     * @throws RoleValidacionException si queda vacío o supera 50 caracteres
     */
    public static String generarCodigo(String etiqueta) {
        String base = etiqueta == null ? "" : etiqueta.trim();
        base = Normalizer.normalize(base, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        base = base.toUpperCase(Locale.ROOT)
                .replaceAll("[\\s\\-]+", "_")
                .replaceAll("[^A-Z0-9_]", "")
                .replaceAll("_+", "_");
        base = base.replaceAll("^_+", "");
        while (base.startsWith(Role.PREFIJO)) {
            base = base.substring(Role.PREFIJO.length()).replaceAll("^_+", "");
        }
        base = base.replaceAll("_+$", "");
        if (base.isEmpty()) {
            throw new RoleValidacionException("El nombre del rol debe contener letras o números.");
        }
        String codigo = Role.PREFIJO + base;
        if (codigo.length() > MAX_CODIGO) {
            throw new RoleValidacionException("El nombre del rol es demasiado largo para generar su código.");
        }
        return codigo;
    }

    static boolean esDelSistema(Role role) {
        return role.isSistema() || CODIGOS_SISTEMA.contains(role.getNombre());
    }

    @Override
    @Transactional(readOnly = true)
    public List<Role> listarGestionables() {
        return roleRepository.findByNombreNotOrderBySistemaDescEtiquetaAsc(Role.SUPER_ADMIN);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Long> usuariosPorRol(Collection<Role> roles) {
        Map<Long, Long> recuento = new HashMap<>();
        for (Role role : roles) {
            recuento.put(role.getId(), userRepository.countByRoles_Id(role.getId()));
        }
        return recuento;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Role> asignables() {
        return roleRepository.findByEstadoTrueAndNombreNotOrderByEtiquetaAsc(Role.SUPER_ADMIN);
    }

    @Override
    @Transactional
    public Role crear(String etiqueta, String descripcion, boolean estado) {
        String visible = validarEtiqueta(etiqueta);
        String codigo = generarCodigo(visible);
        if (roleRepository.findByNombreIgnoreCase(codigo).isPresent()) {
            throw new RoleValidacionException("Ya existe un rol con el código " + codigo + ".");
        }
        Role role = new Role();
        role.setNombre(codigo);
        role.setEtiqueta(visible);
        role.setDescripcion(limpiarDescripcion(descripcion));
        role.setEstado(estado);
        role.setSistema(false);
        try {
            Role guardado = roleRepository.saveAndFlush(role);
            log.info("Rol creado: {}", codigo);
            return guardado;
        } catch (DataIntegrityViolationException e) {
            throw new RoleValidacionException("Ya existe un rol con el código " + codigo + ".");
        }
    }

    @Override
    @Transactional
    public Role actualizar(Long id, String etiqueta, String descripcion, Boolean estado) {
        Role role = buscarGestionable(id);
        String visible = validarEtiqueta(etiqueta);
        if (estado != null && !estado && esDelSistema(role)) {
            throw new RoleValidacionException("Los roles del sistema no se pueden desactivar.");
        }
        role.setEtiqueta(visible);
        role.setDescripcion(limpiarDescripcion(descripcion));
        if (estado != null) {
            role.setEstado(estado);
        }
        Role guardado = roleRepository.save(role);
        log.info("Rol actualizado: {} (activo={})", role.getNombre(), role.isEstado());
        return guardado;
    }

    @Override
    @Transactional
    public Role cambiarEstado(Long id) {
        Role role = buscarGestionable(id);
        if (esDelSistema(role)) {
            throw new RoleValidacionException("Los roles del sistema no se pueden desactivar.");
        }
        role.setEstado(!role.isEstado());
        Role guardado = roleRepository.save(role);
        log.info("Rol {}: {}", role.isEstado() ? "activado" : "desactivado", role.getNombre());
        return guardado;
    }

    @Override
    @Transactional
    public void eliminar(Long id) {
        Role role = buscarGestionable(id);
        if (esDelSistema(role)) {
            throw new RoleValidacionException("Los roles del sistema no se pueden eliminar.");
        }
        long usuarios = userRepository.countByRoles_Id(role.getId());
        if (usuarios > 0) {
            throw new RoleValidacionException("No se puede eliminar: lo " + (usuarios == 1 ? "tiene 1 usuario"
                    : "tienen " + usuarios + " usuarios") + ".");
        }
        try {
            // P-134 fase 2a: sus permisos por sección primero (en H2 no hay ON DELETE CASCADE).
            permisoRolRepository.deleteByRole_Id(role.getId());
            roleRepository.delete(role);
            roleRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new RoleValidacionException("No se puede eliminar: el rol está en uso.");
        }
        log.info("Rol eliminado: {}", role.getNombre());
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Role> validarAsignables(Collection<Long> ids) {
        return validarAsignables(ids, Collections.emptySet());
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Role> validarAsignables(Collection<Long> ids, Collection<Role> actuales) {
        Set<Role> resultado = new HashSet<>();
        if (ids == null || ids.isEmpty()) {
            return resultado;
        }
        Set<Long> pedidos = new HashSet<>();
        for (Long id : ids) {
            if (id == null) {
                throw new RoleValidacionException("Rol no válido.");
            }
            pedidos.add(id);
        }
        Set<Long> yaTenia = new HashSet<>();
        if (actuales != null) {
            actuales.forEach(r -> yaTenia.add(r.getId()));
        }
        List<Role> encontrados = roleRepository.findAllById(pedidos);
        if (encontrados.size() != pedidos.size()) {
            throw new RoleValidacionException("Alguno de los roles elegidos no existe.");
        }
        for (Role role : encontrados) {
            if (Role.SUPER_ADMIN.equalsIgnoreCase(role.getNombre())) {
                throw new RoleValidacionException("Rol no permitido para un usuario de empresa.");
            }
            if (!role.isEstado() && !yaTenia.contains(role.getId())) {
                throw new RoleValidacionException("El rol " + role.getNombreVisible() + " está desactivado.");
            }
            resultado.add(role);
        }
        return resultado;
    }

    @Override
    public void comprobarCambioAdministrador(Collection<Role> antes, Collection<Role> despues, boolean actorEsAdmin) {
        if (actorEsAdmin) {
            return;
        }
        if (tieneAdmin(antes) != tieneAdmin(despues)) {
            throw new RoleValidacionException("Solo un Administrador puede dar o quitar el rol Administrador.");
        }
    }

    private static boolean tieneAdmin(Collection<Role> roles) {
        return roles != null && roles.stream().anyMatch(r -> Role.ADMIN.equals(r.getNombre()));
    }

    /** Carga un rol de la página de gestión (ROLE_SUPER_ADMIN no se gestiona desde aquí). */
    @Override
    @Transactional(readOnly = true)
    public Role buscarGestionable(Long id) {
        Role role = id == null ? null : roleRepository.findById(id).orElse(null);
        if (role == null || Role.SUPER_ADMIN.equals(role.getNombre())) {
            throw new RoleValidacionException("El rol no existe.");
        }
        return role;
    }

    private static String validarEtiqueta(String etiqueta) {
        String visible = etiqueta == null ? "" : etiqueta.trim();
        if (visible.isEmpty()) {
            throw new RoleValidacionException("Indica el nombre del rol.");
        }
        if (visible.length() > 60) {
            throw new RoleValidacionException("El nombre del rol no puede tener más de 60 caracteres.");
        }
        return visible;
    }

    private static String limpiarDescripcion(String descripcion) {
        if (descripcion == null || descripcion.trim().isEmpty()) {
            return null;
        }
        String d = descripcion.trim();
        if (d.length() > 255) {
            throw new RoleValidacionException("La descripción no puede tener más de 255 caracteres.");
        }
        return d;
    }
}
