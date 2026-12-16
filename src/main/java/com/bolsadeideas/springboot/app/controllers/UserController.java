package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.service.IRoleService;
import com.bolsadeideas.springboot.app.models.service.PermisosUsuario;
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

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserService userService;

    /** P-134: roles asignables (activos, sin ROLE_SUPER_ADMIN) y validación de la asignación. */
    @Autowired
    private IRoleService roleService;

    @Autowired
    private PasswordEncoder passwordEncoder; // Define un bean en tu config de seguridad


    /**
     * @param model
     * @return
     */
    @GetMapping("/users/new")
    public String createUserForm(Model model) {
        User user = new User();
        model.addAttribute("titulo", "Crear Usuarios");
        model.addAttribute("user", user);
        model.addAttribute("rolesList", roleService.asignables());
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
            model.addAttribute("rolesList", roleService.asignables());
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
        } catch (RoleValidacionException e) {
            model.addAttribute("errorMessage", e.getMessage());
            model.addAttribute("rolesList", roleService.asignables());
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

        boolean isAdmin = currentUser.getRoles().stream()
                .anyMatch(role -> "ADMIN".equals(role.getNombre()) || "ROLE_ADMIN".equals(role.getNombre()));

        model.addAttribute("users", users.getContent());
        model.addAttribute("page", pageRender);
        model.addAttribute("titulo", "Lista de Usuarios");
        model.addAttribute("isAdmin", isAdmin);
        model.addAttribute("isSuperAdmin", isSuperAdmin);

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

    @GetMapping("/user/profile")
    public String showProfile(@RequestParam(required = false) Long userId, Principal principal, Model model) {
        String currentUsername = principal.getName();
        User currentUser = userRepository.findByUsername(currentUsername);
        if (currentUser == null) {
            return "redirect:/login";
        }

        User userToEdit;
        boolean isAdmin = currentUser.getRoles().stream()
                .anyMatch(role -> role.getNombre().toUpperCase().contains("ADMIN"));

        if (userId != null) {
            if (!isAdmin) throw new org.springframework.security.access.AccessDeniedException("Solo el administrador puede editar otros usuarios");
            userToEdit = usuarioDeEmpresa(userId);
            if (userToEdit == null) {
                model.addAttribute("errorMessage", "Usuario no encontrado.");
                return "redirect:/users";
            }
        } else {
            userToEdit = currentUser;
        }

        model.addAttribute("user", userToEdit);
        model.addAttribute("rolesList", roleService.asignables());
        model.addAttribute("titulo", userId != null ? "Editar Usuario" : "Perfil del Usuario");
        model.addAttribute("isAdmin", isAdmin);
        model.addAttribute("editingOwnProfile", userToEdit.getId().equals(currentUser.getId()));
        return "user/profile";
    }

    @PostMapping("/user/updateProfile")
    public String updateProfile(@ModelAttribute("user") User updatedUser, @RequestParam(required = false) Long userId, Principal principal, Model model) {
        String currentUsername = principal.getName();
        User currentUser = userRepository.findByUsername(currentUsername);
        if (currentUser == null) {
            return "redirect:/login";
        }

        boolean isAdmin = currentUser.getRoles().stream().anyMatch(role -> "ADMIN".equals(role.getNombre()) || "ROLE_ADMIN".equals(role.getNombre()));

        User userToEdit;
        if (userId != null) {
            if (!isAdmin) throw new org.springframework.security.access.AccessDeniedException("Solo el administrador puede editar otros usuarios");
            userToEdit = usuarioDeEmpresa(userId);
            if (userToEdit == null) {
                model.addAttribute("errorMessage", "Usuario no encontrado.");
                return "redirect:/users";
            }
        } else {
            userToEdit = currentUser;
        }

        // Check if username is being changed and if it already exists (only if different user)
        if (!userToEdit.getUsername().equals(updatedUser.getUsername()) && userService.userExists(updatedUser.getUsername())) {
            model.addAttribute("errorMessage", "El username ya existe.");
            model.addAttribute("user", userToEdit);
            model.addAttribute("rolesList", roleService.asignables());
            model.addAttribute("isAdmin", isAdmin);
            model.addAttribute("editingOwnProfile", userToEdit.getId().equals(currentUser.getId()));
            return "user/profile";
        }

        // Check if email is being changed and if it already exists
        if (!userToEdit.getEmail().equals(updatedUser.getEmail()) && userRepository.existsByEmail(updatedUser.getEmail())) {
            model.addAttribute("errorMessage", "El email ya existe.");
            model.addAttribute("user", userToEdit);
            model.addAttribute("rolesList", roleService.asignables());
            model.addAttribute("isAdmin", isAdmin);
            model.addAttribute("editingOwnProfile", userToEdit.getId().equals(currentUser.getId()));
            return "user/profile";
        }

        // P-134: validar los roles antes de tocar el usuario
        Set<Role> rolesSolicitados = null;
        if (isAdmin) {
            try {
                rolesSolicitados = roleService.validarAsignables(updatedUser.getRoles() == null ? Set.of()
                        : updatedUser.getRoles().stream().map(Role::getId)
                        .collect(java.util.stream.Collectors.toList()), userToEdit.getRoles());
                roleService.comprobarCambioAdministrador(userToEdit.getRoles(), rolesSolicitados,
                        esAdministrador(currentUser));
            } catch (RoleValidacionException e) {
                model.addAttribute("errorMessage", e.getMessage());
                model.addAttribute("user", userToEdit);
                model.addAttribute("rolesList", roleService.asignables());
                model.addAttribute("titulo", userId != null ? "Editar Usuario" : "Perfil del Usuario");
                model.addAttribute("isAdmin", isAdmin);
                model.addAttribute("editingOwnProfile", userToEdit.getId().equals(currentUser.getId()));
                return "user/profile";
            }
        }

        // Update fields
        userToEdit.setUsername(updatedUser.getUsername());
        userToEdit.setEmail(updatedUser.getEmail());
        userToEdit.setNombre(updatedUser.getNombre());
        userToEdit.setApellido(updatedUser.getApellido());
        if (isAdmin) {
            userToEdit.setRoles(rolesSolicitados);
            userToEdit.setTwoFactorEnabled(updatedUser.isTwoFactorEnabled());
        }

        // If password is provided, update it
        if (updatedUser.getPassword() != null && !updatedUser.getPassword().isEmpty()) {
            userService.updateUser(userToEdit);
        } else {
            userRepository.save(userToEdit);
        }

        model.addAttribute("user", userToEdit);
        model.addAttribute("rolesList", roleService.asignables());
        model.addAttribute("titulo", userId != null ? "Editar Usuario" : "Perfil del Usuario");
        model.addAttribute("isAdmin", isAdmin);
        model.addAttribute("editingOwnProfile", userToEdit.getId().equals(currentUser.getId()));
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

        boolean isAdmin = currentUser.getRoles().stream()
                .anyMatch(role -> "ADMIN".equals(role.getNombre()) || "ROLE_ADMIN".equals(role.getNombre()));

        User userToChange;
        if (userId != null && isAdmin) {
            userToChange = usuarioDeEmpresa(userId);
            if (userToChange == null) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body(Map.of("status", "error", "message", "Usuario no encontrado"));
            }
        } else {
            userToChange = currentUser;
        }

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

    private void prepareProfileModel(Model model, User user) {
        boolean isAdmin = user.getRoles().stream()
                .anyMatch(r -> "ADMIN".equals(r.getNombre()) || "ROLE_ADMIN".equals(r.getNombre()));

        model.addAttribute("user", user);
        model.addAttribute("rolesList", roleService.asignables());
        model.addAttribute("isAdmin", isAdmin);
        model.addAttribute("editingOwnProfile", true);
        model.addAttribute("titulo", "Perfil del Usuario");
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

        boolean isAdmin = currentUser.getRoles().stream()
                .anyMatch(role -> "ADMIN".equals(role.getNombre()) || "ROLE_ADMIN".equals(role.getNombre()));

        User userToChange = (userId != null && isAdmin) ?
                usuarioDeEmpresa(userId) :
                currentUser;

        // Validar contraseña actual solo si el propio usuario cambia
        if (userToChange.getId().equals(currentUser.getId()) && !userService.authenticate(currentUsername, currentPassword)) {
            model.addAttribute("errorMessage", "Contraseña actual incorrecta");
            prepareProfileModel(model, currentUser);
            return "user/profile";
        }

        // Validar nueva contraseña
        if (newPassword == null || newPassword.length() < 6) {
            model.addAttribute("errorMessage", "La nueva contraseña debe tener al menos 6 caracteres");
            prepareProfileModel(model, currentUser);
            return "user/profile";
        }

        if (!newPassword.equals(confirmPassword)) {
            model.addAttribute("errorMessage", "La nueva contraseña y la confirmación no coinciden");
            prepareProfileModel(model, currentUser);
            return "user/profile";
        }

        userToChange.setPassword(newPassword); // El service se encargará de codificar
        userService.updateUser(userToChange);

        return "redirect:/users"; // o redirigir al perfil según prefieras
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

