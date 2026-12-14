package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.RoleRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.PostConstruct;
import java.util.Collections;
import java.util.HashSet;

@Service
public class UserService {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmpresaRepository empresaRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Transactional
    public void registerUserWithEmpresa(User user, String nombreEmpresa, String licencia,
                                         String nombreFiscal, String nif, String direccion,
                                         String codigoPostal, String ciudad, String provincia, String telefono) {
        if (empresaRepository.findByNombre(nombreEmpresa).isPresent()) {
            throw new IllegalArgumentException("Ya existe una empresa con ese nombre.");
        }
        Empresa empresa = new Empresa();
        empresa.setNombre(nombreEmpresa);
        empresa.setLicencia(licencia);
        empresa.setActivo(false); // El superadministrador asigna contrato y habilita el acceso.
        empresa.setNombreFiscal(nombreFiscal);
        empresa.setCif(nif);
        empresa.setDireccion(direccion);
        empresa.setCodigoPostal(codigoPostal);
        empresa.setCiudad(ciudad);
        empresa.setProvincia(provincia);
        empresa.setTelefono(telefono);
        empresa.setEmail(user.getEmail());
        empresa = empresaRepository.save(empresa);

        // 2. Configurar Usuario
        user.setEmpresa(empresa);
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        user.setActive(true);

        // 3. Asignar rol por defecto (ej. ROLE_ADMIN si es el creador)
        Role role = roleRepository.findByNombre(Role.ADMIN);
        if (role == null) {
            // P-134: rol del sistema, activo (un rol inactivo no concede autoridad). Normalmente ya lo crea RoleSeeder.
            role = new Role();
            role.setNombre(Role.ADMIN);
            role.setEtiqueta(Role.ROLES_SISTEMA.get(Role.ADMIN));
            role.setSistema(true);
            role.setEstado(true);
            role = roleRepository.save(role);
        }
        user.setRoles(new HashSet<>(Collections.singletonList(role)));

        userRepository.save(user);
    }

    public boolean authenticate(String username, String rawPassword) {
        User user = userRepository.findByUsername(username);
        // Compara la contraseña encriptada usando BCrypt
        return user != null && passwordEncoder.matches(rawPassword, user.getPassword());
    }

    public void registerUser(User user) {
        String encodedPassword = passwordEncoder.encode(user.getPassword());
        user.setPassword(encodedPassword);
        user.setActive(true);
        userRepository.save(user);
    }

    public void updateUser(User user) {
        // Solo encripta si la contraseña fue proporcionada
        if (user.getPassword() != null && !user.getPassword().isEmpty()) {
            String encodedPassword = passwordEncoder.encode(user.getPassword());
            user.setPassword(encodedPassword);
        }
        userRepository.save(user);
    }

    // Método para verificar si el usuario ya existe
    public boolean userExists(String username) {
        return userRepository.findByUsername(username) != null;
    }

    // Retiramos la validación de negocio global, la manejaremos en el controller si hace falta
    // public boolean existsByEmail(String email) {
    //    return userRepository.existsByEmail(email);
    // }


    public void deleteUserById(Long id) {
        User user = userRepository.findByIdAndEmpresaId(id, TenantContext.requireTenant())
                .orElseThrow(() -> new org.springframework.security.access.AccessDeniedException("Usuario ajeno a esta empresa"));
        userRepository.delete(user);
    }

    public void deactivateUser(Long userId) {
        User user = userRepository.findByIdAndEmpresaId(userId, TenantContext.requireTenant())
                .orElseThrow(() -> new org.springframework.security.access.AccessDeniedException("Usuario ajeno a esta empresa"));
        user.setActive(false); // Cambia el estado a inactivo
        userRepository.save(user); // Guarda los cambios
    }

    public boolean isUserInactive(String username) {
        User user = userRepository.findByUsername(username);
        return user != null && !user.isActive();
    }

    public boolean findByUsernameisActive(String username) {
        User user = userRepository.findByUsernameisActive(username);
        return user != null && !user.isActive();
    }

    //comprobar si esta enable authenticator
    public boolean isTwoFactorEnabled(String username) {
        User user = userRepository.findByUsername(username);
        return user != null && user.isTwoFactorEnabled();
    }

    //obtner el email del usuario autenticado
    public String getUserEmail(String username) {
        User user = userRepository.findByUsername(username);
        return user != null ? user.getEmail() : null;
    }

    public User findByUsername(String username) {
        return userRepository.findByUsername(username);
    }

    public User save(User user) {
        return userRepository.save(user);
    }}

