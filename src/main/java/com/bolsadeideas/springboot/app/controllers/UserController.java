package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.service.IRoleService;
import com.bolsadeideas.springboot.app.models.service.PermisosUsuario;
import com.bolsadeideas.springboot.app.models.service.ReglasGestionUsuarios;
import com.bolsadeideas.springboot.app.models.service.RoleValidacionException;
import com.bolsadeideas.springboot.app.models.service.UserService;
import com.bolsadeideas.springboot.app.util.paginator.PageRender;
import org.apache.commons.compress.archivers.ar.ArArchiveInputStream;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;

import java.security.Principal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Controller
public class UserController {

    Logger log = LoggerFactory.getLogger(UserController.class);

    private static final String ROLES_LIST = "rolesList";
    private static final String TITULO_PERFIL = "Perfil del Usuario";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserService userService;

    /** P-134: roles asignables (activos, sin ROLE_SUPER_ADMIN) y validación de la asignación. */
    @Autowired
    private IRoleService roleService;

    @Autowired
    private PasswordEncoder passwordEncoder; // Define un bean en tu config de seguridad

    /** P-134 fase 2c: qué usuarios puede gestionar y qué roles asignar quien no es Administrador. */
    @Autowired
    private ReglasGestionUsuarios reglas;


    /**
     * @param model
     * @return
     */
    @GetMapping("/users/new")
    public String createUserForm(Model model, Principal principal) {
        User user = new User();
        model.addAttribute("titulo", "Crear Usuarios");
        model.addAttribute("user", user);
        model.addAttribute(ROLES_LIST, rolesOfrecidos(principal));
        return "user/create_user_with_role";
    }

    /**
     * Método para registrar un usuario con roles
     *
     * @param user
     * @param model
     * @param roles
     * @return
     */
    @PostMapping("/register")
    public String registerUser(@ModelAttribute("user") User user, Model model, @RequestParam List<Long> roles, Principal principal) {
        // Obtener el administrador logueado para saber su empresa
        User admin = userRepository.findByUsername(principal.getName());

        // Verificar si el nombre de usuario ya existe
        if (userService.userExists(user.getUsername())) {
            log.info("El usuario ya existe.");
            model.addAttribute("errorMessage", "El usuario ya existe.");
            model.addAttribute(ROLES_LIST, rolesOfrecidos(principal));
            return "user/create_user_with_role";
        }

        // Asignar la misma empresa que el administrador
        if (admin != null) {
            user.setEmpresa(admin.getEmpresa());
        }

        Set<Role> userRoles;
        try {
            userRoles = roleService.validarAsignables(roles);
            roleService.comprobarCambioAdministrador(Set.of(), userRoles, esAdministrador(admin));
            if (!esAdministrador(admin)) {
                // P-134 fase 2c: un no administrador no da roles con permisos que él no tiene.
                reglas.comprobarRolesAsignables(userRoles, false);
            }
        } catch (RoleValidacionException e) {
            model.addAttribute("errorMessage", e.getMessage());
            model.addAttribute(ROLES_LIST, rolesOfrecidos(principal));
            return "user/create_user_with_role";
        }
        user.setRoles(userRoles); 

        // Registrar el usuario
        userService.registerUser(user); 

        return "redirect:/users";
    }

    @GetMapping("/users")
    public String listUsers(@RequestParam(name = "page", defaultValue = "0") int page, Principal principal, Model model) {
        Pageable pageRequest = PageRequest.of(page, 6);

        String currentUsername = principal.getName();
        User currentUser = userRepository.findByUsername(currentUsername);

        if (currentUser == null) {
            return "redirect:/login";
        }

        boolean isSuperAdmin = currentUser.getRoles().stream()
                .anyMatch(role -> "ROLE_SUPER_ADMIN".equals(role.getNombre()));

        Page<User> users;
        if (isSuperAdmin) {
            // Super Admin ve a todos los usuarios activos de todas las empresas
            users = userRepository.findActiveUsers(pageRequest);
        } else if (currentUser.getEmpresa() != null) {
            // Usuarios normales (Admins) solo ven usuarios de su propia empresa
            // P-145: activos y PENDIENTE_ACTIVACION (para reenviar o copiar el enlace); los dados de baja no
            users = userRepository.findListadoByEmpresa(currentUser.getEmpresa().getId(), pageRequest);
        } else {
            // Si por alguna razón no tiene empresa y no es superadmin, no ve a nadie (o solo a sí mismo)
            users = Page.empty(pageRequest);
        }

        PageRender<User> pageRender = new PageRender<>("/users", users);

        boolean isAdmin = esAdministrador(currentUser);

        // P-134 fase 2c: filas con «Editar usuario» (y acciones de activación): el propio usuario siempre; los demás
        // según ReglasGestionUsuarios (Administrador, o Usuarios·Modificar sobre usuarios que no están por encima).
        Set<Long> editables = new HashSet<>();
        if (!isSuperAdmin) {
            for (User u : users.getContent()) {
                if (u.getId() != null && (u.getId().equals(currentUser.getId()) || reglas.puedeGestionar(u, isAdmin))) {
                    editables.add(u.getId());
                }
            }
        }

        model.addAttribute("users", users.getContent());
        model.addAttribute("page", pageRender);
        model.addAttribute("titulo", "Lista de Usuarios");
        model.addAttribute("isAdmin", isAdmin);
        model.addAttribute("isSuperAdmin", isSuperAdmin);
        model.addAttribute("editables", editables);

        return "user/list_users";
    }

    @PostMapping("/users/deactivate/{id}")
    public String deactivateUser(@PathVariable Long id) {
        User usuario = usuarioDeEmpresa(id);
        // P-134 fase 2a (respuesta 3): con Usuarios configurable, solo un Administrador da de baja a otro.
        boolean esAdministrador = usuario.getRoles().stream().anyMatch(r -> Role.ADMIN.equals(r.getNombre()));
        if (esAdministrador && !PermisosUsuario.esAdministrador()) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Solo un Administrador puede dar de baja a otro Administrador");
        }
        userService.deactivateUser(id);
        return "redirect:/users";
    }

    /**
     * Ficha de usuario. Sin {@code userId} (o con el propio) es «Mi perfil»; con el de otro usuario exige que sea de
     * la empresa del usuario autenticado (403 si no) y que se pueda gestionar (P-134 fase 2c).
     */
    @GetMapping("/user/profile")
    public String showProfile(@RequestParam(required = false) Long userId, Principal principal, Model model) {
        String currentUsername = principal.getName();
        User currentUser = userRepository.findByUsername(currentUsername);
        if (currentUser == null) {
            return "redirect:/login";
        }

        boolean actorAdmin = esAdministrador(currentUser);
        User userToEdit = usuarioAEditar(userId, currentUser, actorAdmin);

        prepararFicha(model, userToEdit, currentUser, actorAdmin, userId != null ? "Editar Usuario" : TITULO_PERFIL);
        return "user/profile";
    }

    @PostMapping("/user/updateProfile")
    public String updateProfile(@ModelAttribute("user") User updatedUser, @RequestParam(required = false) Long userId, Principal principal, Model model) {
        String currentUsername = principal.getName();
        User currentUser = userRepository.findByUsername(currentUsername);
        if (currentUser == null) {
            return "redirect:/login";
        }

        boolean actorAdmin = esAdministrador(currentUser);
        User userToEdit = usuarioAEditar(userId, currentUser, actorAdmin);
        boolean propio = userToEdit.getId().equals(currentUser.getId());
        String titulo = userId != null ? "Editar Usuario" : TITULO_PERFIL;
        // P-134 fase 2c: los roles los cambia el Administrador, o quien gestiona a OTRO usuario (nunca los suyos).
        boolean rolesEditables = actorAdmin || !propio;

        // Check if username is being changed and if it already exists (only if different user)
        if (!userToEdit.getUsername().equals(updatedUser.getUsername()) && userService.userExists(updatedUser.getUsername())) {
            model.addAttribute("errorMessage", "El username ya existe.");
            prepararFicha(model, userToEdit, currentUser, actorAdmin, titulo);
            return "user/profile";
        }

        // Check if email is being changed and if it already exists
        if (!userToEdit.getEmail().equals(updatedUser.getEmail()) && userRepository.existsByEmail(updatedUser.getEmail())) {
            model.addAttribute("errorMessage", "El email ya existe.");
            prepararFicha(model, userToEdit, currentUser, actorAdmin, titulo);
            return "user/profile";
        }

        // P-134: validar los roles antes de tocar el usuario
        Set<Role> rolesSolicitados = null;
        if (rolesEditables) {
            try {
                rolesSolicitados = roleService.validarAsignables(updatedUser.getRoles() == null ? Set.of()
                        : updatedUser.getRoles().stream().map(Role::getId)
                        .collect(java.util.stream.Collectors.toList()), userToEdit.getRoles());
                roleService.comprobarCambioAdministrador(userToEdit.getRoles(), rolesSolicitados, actorAdmin);
                if (!actorAdmin) {
                    reglas.comprobarRolesAsignables(rolesSolicitados, false);
                }
            } catch (RoleValidacionException e) {
                model.addAttribute("errorMessage", e.getMessage());
                prepararFicha(model, userToEdit, currentUser, actorAdmin, titulo);
                return "user/profile";
            }
        }

        // Update fields
        userToEdit.setUsername(updatedUser.getUsername());
        userToEdit.setEmail(updatedUser.getEmail());
        userToEdit.setNombre(updatedUser.getNombre());
        userToEdit.setApellido(updatedUser.getApellido());
        if (rolesEditables) {
            userToEdit.setRoles(rolesSolicitados);
        }
        if (actorAdmin) {
            // La verificación en dos pasos de otros usuarios sigue siendo solo del Administrador (P-134 2c, C9).
            userToEdit.setTwoFactorEnabled(updatedUser.isTwoFactorEnabled());
        }

        // If password is provided, update it
        if (updatedUser.getPassword() != null && !updatedUser.getPassword().isEmpty()) {
            userService.updateUser(userToEdit);
        } else {
            userRepository.save(userToEdit);
        }

        prepararFicha(model, userToEdit, currentUser, actorAdmin, titulo);
        model.addAttribute("successMessage", "Perfil actualizado correctamente");
        return "user/profile";
    }

    // Cambiar contraseña vía AJAX
    @PostMapping("/user/changePasswordAjax")
    @ResponseBody
    public ResponseEntity<Map<String, String>> changePasswordAjax(
            @RequestParam(required = false) String currentPassword,
            @RequestParam String newPassword,
            @RequestParam String confirmPassword,
            @RequestParam(required = false) Long userId,
            Principal principal) {

        String username = principal.getName();
        User currentUser = userRepository.findByUsername(username);
        if (currentUser == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("status", "error", "message", "Usuario no autenticado"));
        }

        // P-134 fase 2c: la contraseña de otro usuario solo la cambia quien puede gestionarlo (403 si no).
        User userToChange = usuarioAEditar(userId, currentUser, esAdministrador(currentUser));

        if (userToChange.getId().equals(currentUser.getId()) &&
                (currentPassword == null || !passwordEncoder.matches(currentPassword, currentUser.getPassword()))) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("status", "error", "message", "Contraseña actual incorrecta"));
        }

        if (!newPassword.equals(confirmPassword)) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("status", "error", "message", "Las contraseñas no coinciden"));
        }

        if (newPassword.length() < 6) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("status", "error", "message", "La contraseña debe tener al menos 6 caracteres"));
        }

        if (userToChange.getId().equals(currentUser.getId()) && passwordEncoder.matches(newPassword, currentUser.getPassword())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("status", "error", "message", "La nueva contraseña no puede ser igual a la actual"));
        }

        userToChange.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(userToChange);

        return ResponseEntity.ok(Map.of("status", "success", "message", "Contraseña cambiada correctamente"));
    }

    @PostMapping("/user/verifyCurrentPassword")
    @ResponseBody
    public ResponseEntity<Map<String, Boolean>> verifyCurrentPassword(
            @RequestParam String currentPassword,
            Principal principal) {
        boolean isValid = userService.authenticate(principal.getName(), currentPassword);
        return ResponseEntity.ok(Map.of("valid", isValid));
    }

    @PostMapping("/user/changePassword")
    public String changePassword(@RequestParam(required = false) String currentPassword,
                                 @RequestParam String newPassword,
                                 @RequestParam String confirmPassword,
                                 @RequestParam(required = false) Long userId,
                                 Principal principal, Model model) {

        String currentUsername = principal.getName();
        User currentUser = userService.findByUsername(currentUsername);

        if (currentUser == null) {
            return "redirect:/login";
        }

        boolean actorAdmin = esAdministrador(currentUser);
        // P-134 fase 2c: la contraseña de otro usuario solo la cambia quien puede gestionarlo (403 si no).
        User userToChange = usuarioAEditar(userId, currentUser, actorAdmin);

        // Validar contraseña actual solo si el propio usuario cambia
        if (userToChange.getId().equals(currentUser.getId()) && !userService.authenticate(currentUsername, currentPassword)) {
            model.addAttribute("errorMessage", "Contraseña actual incorrecta");
            prepararFicha(model, currentUser, currentUser, actorAdmin, TITULO_PERFIL);
            return "user/profile";
        }

        // Validar nueva contraseña
        if (newPassword == null || newPassword.length() < 6) {
            model.addAttribute("errorMessage", "La nueva contraseña debe tener al menos 6 caracteres");
            prepararFicha(model, currentUser, currentUser, actorAdmin, TITULO_PERFIL);
            return "user/profile";
        }

        if (!newPassword.equals(confirmPassword)) {
            model.addAttribute("errorMessage", "La nueva contraseña y la confirmación no coinciden");
            prepararFicha(model, currentUser, currentUser, actorAdmin, TITULO_PERFIL);
            return "user/profile";
        }

        userToChange.setPassword(newPassword); // El service se encargará de codificar
        userService.updateUser(userToChange);

        return "redirect:/users"; // o redirigir al perfil según prefieras
    }

    /**
     * P-134 fase 2c: usuario sobre el que actúa la ficha. Sin {@code userId} o con el propio, el usuario autenticado;
     * si no, el de ese id dentro de la empresa del usuario autenticado (403 si es de otra) y solo si
     * {@link ReglasGestionUsuarios#puedeGestionar} lo permite (403 si no).
     */
    private User usuarioAEditar(Long userId, User currentUser, boolean actorAdmin) {
        if (userId == null || userId.equals(currentUser.getId())) {
            return currentUser;
        }
        User objetivo = usuarioDeEmpresa(userId);
        reglas.exigirGestionar(objetivo, actorAdmin);
        return objetivo;
    }

    /** Modelo común de la ficha de usuario (P-134 fase 2c). */
    private void prepararFicha(Model model, User userToEdit, User currentUser, boolean actorAdmin, String titulo) {
        boolean propio = userToEdit.getId().equals(currentUser.getId());
        // Quien llega aquí con otro usuario ya ha pasado usuarioAEditar: puede gestionarlo.
        boolean puedeEditarRoles = actorAdmin || !propio;
        model.addAttribute("user", userToEdit);
        List<Role> ofrecidos;
        if (actorAdmin) {
            ofrecidos = roleService.asignables();
        } else if (puedeEditarRoles) {
            ofrecidos = reglas.filtrarAsignables(roleService.asignables(), false);
        } else {
            ofrecidos = List.of();
        }
        model.addAttribute(ROLES_LIST, ofrecidos);
        model.addAttribute("titulo", titulo);
        model.addAttribute("isAdmin", actorAdmin);
        model.addAttribute("editingOwnProfile", propio);
        model.addAttribute("puedeEditarRoles", puedeEditarRoles);
        model.addAttribute("puedeGestionar", !propio);
    }

    /** P-134 fase 2c: roles que se ofrecen en el alta (todos los asignables al Administrador). */
    private List<Role> rolesOfrecidos(Principal principal) {
        User actor = principal == null ? null : userRepository.findByUsername(principal.getName());
        if (esAdministrador(actor)) {
            return roleService.asignables();
        }
        return reglas.filtrarAsignables(roleService.asignables(), false);
    }

    /** P-134: Administrador activo (solo un Administrador puede dar o quitar el rol Administrador). */
    private static boolean esAdministrador(User user) {
        return user != null && user.getRoles() != null
                && user.getRoles().stream().anyMatch(r -> Role.ADMIN.equals(r.getNombre()) && r.isEstado());
    }

    private User usuarioDeEmpresa(Long id) {
        Long empresaId = com.bolsadeideas.springboot.app.util.TenantContext.getCurrentTenant();
        if (empresaId == null) throw new org.springframework.security.access.AccessDeniedException("Empresa no identificada");
        return userRepository.findByIdAndEmpresaId(id, empresaId)
                .orElseThrow(() -> new org.springframework.security.access.AccessDeniedException("Usuario ajeno a esta empresa"));
    }
}

