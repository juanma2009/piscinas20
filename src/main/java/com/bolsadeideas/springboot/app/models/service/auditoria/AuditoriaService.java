package com.bolsadeideas.springboot.app.models.service.auditoria;

import com.bolsadeideas.springboot.app.models.dao.AuditoriaEventoRepository;
import com.bolsadeideas.springboot.app.models.dao.AuditoriaSpecs;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.AuditoriaEvento;
import com.bolsadeideas.springboot.app.models.entity.CategoriaAuditoria;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.EntidadAuditoria;
import com.bolsadeideas.springboot.app.models.entity.TipoEventoAuditoria;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.service.CustomUserDetails;
import com.bolsadeideas.springboot.app.util.TenantContext;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

/**
 * Log de auditoría (P-120, spec D3). Captura síncrona (en el hilo que llama solo se construyen textos ya
 * saneados) y escritura asíncrona en {@link AuditoriaEjecutor}. Los métodos {@code registrar*} nunca
 * propagan errores: si falla el guardado o la cola está llena, la acción del usuario sigue.
 * <p>
 * Excepción: {@link #registrarEnTransaccion} (para la contabilidad, #119) es síncrono y exige una
 * transacción activa: si no se puede auditar, la excepción deshace el movimiento.
 */
@Service
public class AuditoriaService {

    private static final Logger log = LoggerFactory.getLogger(AuditoriaService.class);

    public static final int TAMANO_PAGINA = 50;
    public static final int DIAS_POR_DEFECTO = 7;
    public static final int MAX_DIAS_CONSULTA = 366;
    public static final int MAX_FALLOS_POR_IP_MINUTO = 20;
    static final String USUARIO_SISTEMA = "sistema";
    private static final String SIN_IP = "-";

    private final AuditoriaEventoRepository repo;
    private final UserRepository usuarios;
    private final EmpresaRepository empresas;
    private final AuditoriaEjecutor ejecutor;
    private final String instancia;
    private final Cache<String, AtomicInteger> fallosPorIp = Caffeine.newBuilder()
            .expireAfterWrite(1, TimeUnit.MINUTES)
            .maximumSize(10_000)
            .build();

    public AuditoriaService(AuditoriaEventoRepository repo, UserRepository usuarios, EmpresaRepository empresas,
                            AuditoriaEjecutor ejecutor, @Value("${app.access-mode:combined}") String instancia) {
        this.repo = repo;
        this.usuarios = usuarios;
        this.empresas = empresas;
        this.ejecutor = ejecutor;
        this.instancia = AuditoriaSaneador.texto(instancia, AuditoriaEvento.LARGO_INSTANCIA);
    }

    // ------------------------------------------------------------------ registro de accesos

    /**
     * Acceso (login, logout, 2FA...). El usuario se identifica en el hilo de escritura buscando
     * {@code usernameIntentado}: si no existe, el evento queda sin usuario ni empresa.
     * En {@code LOGIN_FALLIDO} se aplica el límite de {@value #MAX_FALLOS_POR_IP_MINUTO} por IP y minuto.
     */
    public void registrarAcceso(TipoEventoAuditoria tipo, DatosSolicitud solicitud, String usernameIntentado,
                                String motivo) {
        registrarAcceso(tipo, solicitud, new Actor(usernameIntentado, null, null, false), motivo);
    }

    /**
     * Acceso de un usuario ya autenticado: nombre y empresa salen del principal
     * ({@link CustomUserDetails}); el id de usuario se busca en el hilo de escritura.
     */
    public void registrarAcceso(TipoEventoAuditoria tipo, DatosSolicitud solicitud, Authentication autenticado,
                                String motivo) {
        Actor actor;
        try {
            actor = Actor.de(autenticado);
        } catch (RuntimeException e) {
            log.error("Auditoría: no se pudo registrar el evento {} de la empresa {}", tipo, null, e);
            return;
        }
        if (actor == null) {
            return;
        }
        registrarAcceso(tipo, solicitud, actor, motivo);
    }

    private void registrarAcceso(TipoEventoAuditoria tipo, DatosSolicitud solicitud, Actor actor, String motivo) {
        try {
            DatosSolicitud datos = solicitud == null ? DatosSolicitud.vacia() : solicitud;
            if (tipo == TipoEventoAuditoria.LOGIN_FALLIDO) {
                AtomicInteger contador = fallosPorIp.get(datos.getIp() == null ? SIN_IP : datos.getIp(),
                        k -> new AtomicInteger());
                // Cache.get puede devolver null según su contrato (SonarCloud javabugs:S2259)
                int n = contador == null ? 1 : contador.incrementAndGet();
                if (n == MAX_FALLOS_POR_IP_MINUTO + 1) {
                    encolar(TipoEventoAuditoria.LOGIN_FALLIDO_LIMITADO, datos, Actor.NADIE, null,
                            null, null, null, null);
                    return;
                }
                if (n > MAX_FALLOS_POR_IP_MINUTO) {
                    return;
                }
            }
            encolar(tipo, datos, actor, motivo, null, null, null, null);
        } catch (RuntimeException e) {
            log.error("Auditoría: no se pudo registrar el evento {} de la empresa {}", tipo, actor.empresaId, e);
        }
    }

    // ------------------------------------------------------------------ registro de acciones

    /**
     * Acción sobre un registro (alta, modificación, anulación, descarga, envío...). Usuario, empresa
     * ({@code TenantContext}) y petición se capturan en el hilo que llama.
     */
    public void registrarAccion(TipoEventoAuditoria tipo, EntidadAuditoria entidad, Object entidadId,
                                String entidadRef, Map<String, CambioCampo> cambios) {
        registrarAccion(tipo, entidad, entidadId, entidadRef, cambios, null);
    }

    /**
     * Variante con empresa explícita (superadministrador y procesos programados). Si {@code empresaId} es
     * nulo, se usa la de {@code TenantContext} o, en su defecto, la del usuario autenticado.
     */
    public void registrarAccion(TipoEventoAuditoria tipo, EntidadAuditoria entidad, Object entidadId,
                                String entidadRef, Map<String, CambioCampo> cambios, Long empresaId) {
        Long empresa = empresaId;
        try {
            validarAccion(tipo);
            Actor actor = Actor.actual();
            empresa = empresaDeAccion(empresaId, actor);
            String detalle = AuditoriaSaneador.detalleCambios(cambios);
            encolar(tipo, DatosSolicitud.actual(), actor, null, entidad, idTexto(entidadId),
                    AuditoriaSaneador.texto(entidadRef, AuditoriaEvento.LARGO_ENTIDAD_REF), detalle, empresa);
        } catch (RuntimeException e) {
            log.error("Auditoría: no se pudo registrar el evento {} de la empresa {}", tipo, empresa, e);
        }
    }

    /**
     * Registro síncrono dentro de la transacción del llamador (trazabilidad contable, #119). Empresa de
     * {@code TenantContext}. Si no se puede guardar, lanza y la transacción del llamador se deshace.
     *
     * @throws org.springframework.transaction.IllegalTransactionStateException si no hay transacción activa
     * @throws AccessDeniedException si no hay empresa en el contexto
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public AuditoriaEvento registrarEnTransaccion(TipoEventoAuditoria tipo, EntidadAuditoria entidad,
                                                  Object entidadId, String entidadRef,
                                                  Map<String, CambioCampo> cambios) {
        return guardarEnTransaccion(tipo, entidad, entidadId, entidadRef, cambios, TenantContext.requireTenant());
    }

    /** Igual que {@link #registrarEnTransaccion(TipoEventoAuditoria, EntidadAuditoria, Object, String, Map)} con empresa explícita (obligatoria). */
    @Transactional(propagation = Propagation.MANDATORY)
    public AuditoriaEvento registrarEnTransaccion(TipoEventoAuditoria tipo, EntidadAuditoria entidad,
                                                  Object entidadId, String entidadRef,
                                                  Map<String, CambioCampo> cambios, Long empresaId) {
        if (empresaId == null) {
            throw new IllegalArgumentException("empresaId es obligatorio");
        }
        return guardarEnTransaccion(tipo, entidad, entidadId, entidadRef, cambios, empresaId);
    }

    private AuditoriaEvento guardarEnTransaccion(TipoEventoAuditoria tipo, EntidadAuditoria entidad,
                                                 Object entidadId, String entidadRef,
                                                 Map<String, CambioCampo> cambios, Long empresaId) {
        validarAccion(tipo);
        Actor actor = Actor.actual();
        AuditoriaEvento evento = construir(tipo, DatosSolicitud.actual(), actor, null, entidad,
                idTexto(entidadId), AuditoriaSaneador.texto(entidadRef, AuditoriaEvento.LARGO_ENTIDAD_REF),
                AuditoriaSaneador.detalleCambios(cambios), empresaId, Instant.now());
        return repo.save(evento);
    }

    private static void validarAccion(TipoEventoAuditoria tipo) {
        if (tipo == null || tipo.getCategoria() != CategoriaAuditoria.ACCION) {
            throw new IllegalArgumentException("Tipo de acción no válido: " + tipo);
        }
    }

    private static Long empresaDeAccion(Long explicita, Actor actor) {
        if (explicita != null) {
            return explicita;
        }
        Long tenant = TenantContext.getCurrentTenant();
        return tenant != null ? tenant : actor.empresaId;
    }

    private static String idTexto(Object entidadId) {
        return entidadId == null ? null
                : AuditoriaSaneador.texto(String.valueOf(entidadId), AuditoriaEvento.LARGO_ENTIDAD_ID);
    }

    // ------------------------------------------------------------------ escritura

    private void encolar(TipoEventoAuditoria tipo, DatosSolicitud datos, Actor actor, String motivo,
                         EntidadAuditoria entidad, String entidadId, String entidadRef, String detalle) {
        encolar(tipo, datos, actor, motivo, entidad, entidadId, entidadRef, detalle, actor.empresaId);
    }

    private void encolar(TipoEventoAuditoria tipo, DatosSolicitud datos, Actor actor, String motivo,
                         EntidadAuditoria entidad, String entidadId, String entidadRef, String detalle,
                         Long empresaId) {
        Instant fecha = Instant.now();
        ejecutor.ejecutar(() -> {
            try {
                repo.save(construir(tipo, datos, actor, motivo, entidad, entidadId, entidadRef, detalle,
                        empresaId, fecha));
            } catch (RuntimeException e) {
                log.error("Auditoría: no se pudo registrar el evento {} de la empresa {}", tipo, empresaId, e);
            }
        });
    }

    /** Construye el evento. Si el actor solo trae el username, lo resuelve aquí (hilo de escritura). */
    private AuditoriaEvento construir(TipoEventoAuditoria tipo, DatosSolicitud datos, Actor actor, String motivo,
                                      EntidadAuditoria entidad, String entidadId, String entidadRef,
                                      String detalle, Long empresaId, Instant fecha) {
        String username = actor.username;
        String nombre = actor.nombre;
        Long empresa = empresaId;
        Long usuarioId = null;
        String motivoFinal = motivo;
        if (username != null && !USUARIO_SISTEMA.equals(username)) {
            User u = usuarios.findByUsernameWithEmpresa(username);
            if (u == null) {
                if (!actor.autenticado) {
                    // Lo tecleado en un login fallido no corresponde a ningún usuario: no se guarda (D5).
                    username = null;
                    nombre = null;
                }
            } else {
                usuarioId = u.getId();
                if (actor.autenticado && nombre == null) {
                    nombre = u.getNombreVisible();
                }
                if (!actor.autenticado) {
                    nombre = u.getNombreVisible();
                    empresa = u.getEmpresa() == null ? null : u.getEmpresa().getId();
                    if (MotivoAuditoria.CREDENCIALES.name().equals(motivo) && !u.isActive()) {
                        motivoFinal = MotivoAuditoria.USUARIO_DESACTIVADO.name();
                    }
                }
            }
        }
        return AuditoriaEvento.builder()
                .fecha(fecha)
                .tipo(tipo)
                .empresaId(empresa)
                .usuarioId(usuarioId)
                .username(AuditoriaSaneador.texto(username, AuditoriaEvento.LARGO_USERNAME))
                .usuarioNombre(AuditoriaSaneador.texto(nombre, AuditoriaEvento.LARGO_USUARIO_NOMBRE))
                .motivo(AuditoriaSaneador.texto(motivoFinal, AuditoriaEvento.LARGO_MOTIVO))
                .entidad(entidad)
                .entidadId(entidadId)
                .entidadRef(entidadRef)
                .detalle(detalle)
                .ruta(datos.getRuta())
                .metodoHttp(datos.getMetodoHttp())
                .ip(datos.getIp())
                .userAgent(datos.getUserAgent())
                .sesionRef(datos.getSesionRef())
                .instancia(instancia)
                .build();
    }

    // ------------------------------------------------------------------ lectura

    /**
     * Eventos de la empresa del usuario ({@code TenantContext.requireTenant()}). Se ignoran
     * {@code empresaId} y {@code sinEmpresa} del filtro. El filtro debe venir normalizado
     * ({@link #normalizar(FiltroAuditoria, LocalDate)}); si no, se normaliza aquí.
     */
    @Transactional(readOnly = true)
    public Page<AuditoriaEventoVista> buscarEmpresa(FiltroAuditoria filtro, Pageable pageable) {
        Long empresaId = TenantContext.requireTenant();
        FiltroAuditoria f = filtro == null ? new FiltroAuditoria() : filtro;
        f.setEmpresaId(null);
        f.setSinEmpresa(false);
        normalizar(f, LocalDate.now(AuditoriaEventoVista.MADRID));
        return repo.findAll(AuditoriaSpecs.filtrarEmpresa(empresaId, f.getUsuarioId(), inicio(f.getDesde()),
                        finExclusivo(f.getHasta()), f.getCategoria(), f.getTipo(), f.getSeccion()),
                        ordenado(pageable))
                .map(AuditoriaEventoVista::de);
    }

    /** Eventos de todas las empresas (solo superadministrador). */
    @Transactional(readOnly = true)
    public Page<AuditoriaEventoVista> buscarGlobal(FiltroAuditoria filtro, Pageable pageable) {
        exigirSuperAdmin();
        FiltroAuditoria f = filtro == null ? new FiltroAuditoria() : filtro;
        normalizar(f, LocalDate.now(AuditoriaEventoVista.MADRID));
        return repo.findAll(AuditoriaSpecs.filtrarGlobal(f.getEmpresaId(), f.isSinEmpresa(), f.getUsuarioId(),
                        inicio(f.getDesde()), finExclusivo(f.getHasta()), f.getCategoria(), f.getTipo(),
                        f.getSeccion()),
                        ordenado(pageable))
                .map(AuditoriaEventoVista::de);
    }

    /** Historial de un registro de la empresa del usuario (para el "Historial" de #119). */
    @Transactional(readOnly = true)
    public List<AuditoriaEventoVista> historial(EntidadAuditoria entidad, Object entidadId) {
        Long empresaId = TenantContext.requireTenant();
        Objects.requireNonNull(entidad, "entidad");
        if (entidadId == null) {
            return List.of();
        }
        return repo.historial(empresaId, entidad, idTexto(entidadId)).stream()
                .map(AuditoriaEventoVista::de)
                .collect(Collectors.toList());
    }

    /** Usuarios de la empresa del usuario autenticado, para el desplegable del filtro. */
    @Transactional(readOnly = true)
    public List<OpcionUsuario> usuariosDeMiEmpresa() {
        return opciones(TenantContext.requireTenant());
    }

    /** Usuarios de una empresa cualquiera (solo superadministrador); lista vacía si {@code empresaId} es nulo. */
    @Transactional(readOnly = true)
    public List<OpcionUsuario> usuariosDeEmpresa(Long empresaId) {
        exigirSuperAdmin();
        return empresaId == null ? List.of() : opciones(empresaId);
    }

    /** Empresas para el filtro del superadministrador, por nombre. */
    @Transactional(readOnly = true)
    public List<Empresa> empresasParaFiltro() {
        exigirSuperAdmin();
        return StreamSupport.stream(empresas.findAll().spliterator(), false)
                .sorted(Comparator.comparing(Empresa::getNombre,
                        Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .collect(Collectors.toList());
    }

    private List<OpcionUsuario> opciones(Long empresaId) {
        return usuarios.findByEmpresaId(empresaId).stream()
                .filter(u -> u.getEmpresa() != null && empresaId.equals(u.getEmpresa().getId()))
                .map(u -> new OpcionUsuario(u.getId(),
                        AuditoriaEventoVista.textoUsuario(u.getNombreVisible(), u.getUsername())))
                .sorted(Comparator.comparing(OpcionUsuario::getTexto, String.CASE_INSENSITIVE_ORDER))
                .collect(Collectors.toList());
    }

    /**
     * Rellena el rango por defecto (últimos {@value #DIAS_POR_DEFECTO} días hasta hoy), ordena las fechas y
     * recorta a {@value #MAX_DIAS_CONSULTA} días.
     *
     * @return {@code true} si se ha recortado el rango pedido
     */
    public boolean normalizar(FiltroAuditoria filtro, LocalDate hoy) {
        if (filtro.getHasta() == null) {
            filtro.setHasta(filtro.getDesde() != null && filtro.getDesde().isAfter(hoy) ? filtro.getDesde() : hoy);
        }
        if (filtro.getDesde() == null) {
            filtro.setDesde(filtro.getHasta().minusDays(DIAS_POR_DEFECTO - 1L));
        }
        if (filtro.getDesde().isAfter(filtro.getHasta())) {
            LocalDate d = filtro.getDesde();
            filtro.setDesde(filtro.getHasta());
            filtro.setHasta(d);
        }
        if (ChronoUnit.DAYS.between(filtro.getDesde(), filtro.getHasta()) + 1 > MAX_DIAS_CONSULTA) {
            filtro.setDesde(filtro.getHasta().minusDays(MAX_DIAS_CONSULTA - 1L));
            return true;
        }
        return false;
    }

    private static Instant inicio(LocalDate dia) {
        return dia.atStartOfDay(AuditoriaEventoVista.MADRID).toInstant();
    }

    private static Instant finExclusivo(LocalDate dia) {
        return dia.plusDays(1).atStartOfDay(AuditoriaEventoVista.MADRID).toInstant();
    }

    private static Pageable ordenado(Pageable p) {
        int pagina = p == null ? 0 : Math.max(0, p.getPageNumber());
        return PageRequest.of(pagina, TAMANO_PAGINA, AuditoriaSpecs.ORDEN);
    }

    private static void exigirSuperAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!tieneRol(auth, "ROLE_SUPER_ADMIN")) {
            throw new AccessDeniedException("Solo el superadministrador");
        }
    }

    /** {@code true} si la autenticación tiene la autoridad indicada. */
    public static boolean tieneRol(Authentication auth, String rol) {
        return auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)
                && auth.getAuthorities().stream().anyMatch(a -> rol.equals(a.getAuthority()));
    }

    // ------------------------------------------------------------------ actor

    /** Quién hace la acción, capturado en el hilo que llama. */
    private static final class Actor {
        static final Actor NADIE = new Actor(null, null, null, false);

        final String username;
        final String nombre;
        final Long empresaId;
        /** {@code true}: datos de un principal autenticado; {@code false}: solo texto tecleado. */
        final boolean autenticado;

        Actor(String username, String nombre, Long empresaId, boolean autenticado) {
            this.username = username;
            this.nombre = nombre;
            this.empresaId = empresaId;
            this.autenticado = autenticado;
        }

        static Actor de(Authentication auth) {
            if (auth == null || auth instanceof AnonymousAuthenticationToken) {
                return null;
            }
            Object principal = auth.getPrincipal();
            if (principal instanceof CustomUserDetails) {
                CustomUserDetails cud = (CustomUserDetails) principal;
                return new Actor(cud.getUsername(), cud.getNombreCompleto(), cud.getEmpresaId(), true);
            }
            return new Actor(auth.getName(), null, null, true);
        }

        static Actor actual() {
            Actor a = de(SecurityContextHolder.getContext().getAuthentication());
            return a != null ? a : new Actor(USUARIO_SISTEMA, null, null, true);
        }
    }
}
