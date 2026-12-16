package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.User;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    Logger log = LoggerFactory.getLogger(CustomUserDetailsService.class);

    @Autowired
    private UserRepository userRepository; // Usa tu repositorio o servicio para obtener el usuario

    @Autowired
    private IPermisoRolService permisoRolService; // P-134 fase 2a: autoridades SECCION_*

    @Value("${app.access-mode:combined}")
    private String accessMode;


    /**
     * Método para cargar el usuario por su nombre de usuario
     *
     * @param username
     * @return
     * @throws UsernameNotFoundException
     */
    @Transactional
    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {

        User userExiste = userRepository.findByUsername(username); // Buscar usuario por username
        log.info("Usuario activo: " + userExiste + "username: " + username);

        // Verificar si el usuario está activo
        if (userExiste == null) {
            throw new UsernameNotFoundException("Usuario no encontrado: " + username); // Lanza excepción si no se encuentra el usuario
        }
        if (!userExiste.isActive()) { // Verifica si el usuario está dado de baja
            throw new UsernameNotFoundException("Usuario dado de baja: " + username); // Lanza excepción si el usuario está dado de baja
        }
        User user = userRepository.findByUsernameWithRoles(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));
        boolean superAdmin = user.getRoles().stream().anyMatch(role -> "ROLE_SUPER_ADMIN".equals(role.getNombre()));
        if (("superadmin".equals(accessMode) && !superAdmin)
                || ("company".equals(accessMode) && superAdmin)) {
            throw new UsernameNotFoundException("Usuario no autorizado en este acceso");
        }
        
        Long empresaId = (user.getEmpresa() != null) ? user.getEmpresa().getId() : null;
        String empresaNombre = (user.getEmpresa() != null) ? user.getEmpresa().getNombre() : "Sin Empresa";

        // P-134 fase 2a: roles activos + permisos por sección de esos roles (una vez por login, D6).
        List<GrantedAuthority> autoridades = new ArrayList<>(user.getGrantedAuthorities());
        autoridades.addAll(permisoRolService.autoridadesDe(user.getRoles()));
        
        return new CustomUserDetails(
                user.getUsername(),
                user.getPassword(),
                user.isActive(),
                true, true, true,
                autoridades,
                empresaId,
                empresaNombre,
                user.getNombre(),
                user.getApellido());
    }

}

