package com.bolsadeideas.springboot.app.models.service.tiendaonline;

import com.bolsadeideas.springboot.app.models.dao.tiendaonline.TiendaJoyaRepository;
import com.bolsadeideas.springboot.app.models.dto.tiendaonline.FiltroTiendaJoya;
import com.bolsadeideas.springboot.app.models.dto.tiendaonline.MetalAdmitidoForm;
import com.bolsadeideas.springboot.app.models.dto.tiendaonline.TiendaJoyaForm;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.configuracion.Metal;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.CategoriaJoya;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoya;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoyaMedida;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoyaMetal;
import com.bolsadeideas.springboot.app.models.service.configuracion.MetalService;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Gestion de joyas de la Tienda online. Todo filtrado por la empresa del TenantContext. */
@Service
public class TiendaJoyaService {

    public static final int TAMANO_PAGINA = 20;
    public static final int MAX_MEDIDAS = 40;
    public static final int MAX_LONGITUD_MEDIDA = 20;

    /** Resultado de guardar: la joya y las faltas que impidieron publicarla (vacia si no hay). */
    public record Guardado(TiendaJoya joya, boolean nueva, List<String> faltas) { }

    /** Ejemplo de precio para la ficha. */
    public record EjemploPrecio(String descripcion, BigDecimal precio) { }

    private final TiendaJoyaRepository joyaRepository;
    private final MetalService metalService;
    private final PrecioJoyaService precioService;
    private final TiendaJoyaFotoService fotoService;

    public TiendaJoyaService(TiendaJoyaRepository joyaRepository, MetalService metalService,
                             PrecioJoyaService precioService, TiendaJoyaFotoService fotoService) {
        this.joyaRepository = joyaRepository;
        this.metalService = metalService;
        this.precioService = precioService;
        this.fotoService = fotoService;
    }

    @Transactional(readOnly = true)
    public Page<TiendaJoya> listar(FiltroTiendaJoya filtro, Pageable ignorado) {
        FiltroTiendaJoya f = filtro != null ? filtro : new FiltroTiendaJoya();
        Boolean publicada = null;
        if ("PUBLICADA".equalsIgnoreCase(f.getEstado())) publicada = Boolean.TRUE;
        else if ("BORRADOR".equalsIgnoreCase(f.getEstado())) publicada = Boolean.FALSE;
        String q = f.getQ() == null || f.getQ().trim().isEmpty() ? null : f.getQ().trim().toLowerCase(Locale.ROOT);
        Pageable p = PageRequest.of(Math.max(0, f.getPage()), TAMANO_PAGINA,
                Sort.by(Sort.Order.asc("orden"), Sort.Order.asc("nombre")));
        Page<TiendaJoya> page = joyaRepository.buscar(TenantContext.requireTenant(), f.getCategoria(), publicada, q, p);
        page.getContent().forEach(j -> { j.getMetales().size(); j.getFotos().size(); });
        return page;
    }

    @Transactional(readOnly = true)
    public TiendaJoya obtener(Long id) {
        TiendaJoya j = joyaRepository.findByIdAndEmpresaId(id, TenantContext.requireTenant())
                .orElseThrow(() -> new TiendaJoyaNoEncontradaException(id));
        j.getMetales().size();
        j.getMedidas().size();
        j.getFotos().size();
        return j;
    }

    /** Formulario vacio con todos los metales de la empresa (ninguno admitido). */
    @Transactional(readOnly = true)
    public TiendaJoyaForm formularioNuevo() {
        TiendaJoyaForm form = new TiendaJoyaForm();
        form.setCategoria(CategoriaJoya.ANILLO);
        form.setPrecioBase(BigDecimal.ZERO);
        completarMetales(form);
        return form;
    }

    @Transactional(readOnly = true)
    public TiendaJoyaForm formularioDe(Long id) {
        TiendaJoya j = obtener(id);
        TiendaJoyaForm f = new TiendaJoyaForm();
        f.setId(j.getId());
        f.setReferencia(j.getReferencia());
        f.setNombre(j.getNombre());
        f.setCategoria(j.getCategoria());
        f.setDescripcion(j.getDescripcion());
        f.setPrecioBase(j.getPrecioBase());
        f.setAdmiteDosMetales(j.isAdmiteDosMetales());
        f.setSuplementoDosMetales(j.getSuplementoDosMetales());
        f.setMedidaEtiqueta(j.getMedidaEtiqueta());
        f.setMedidaObligatoria(j.isMedidaObligatoria());
        f.setOrden(j.getOrden());
        f.setPublicada(j.isPublicada());
        for (TiendaJoyaMedida m : j.getMedidas()) f.getMedidas().add(m.getValor());
        for (TiendaJoyaMetal m : j.getMetales()) {
            f.getMetales().add(new MetalAdmitidoForm(m.getMetal().getId(), null, true, m.getSuplemento()));
        }
        completarMetales(f);
        return f;
    }

    /** Deja en el formulario una fila por cada metal de la empresa, conservando lo marcado. */
    @Transactional(readOnly = true)
    public void completarMetales(TiendaJoyaForm form) {
        Map<Long, MetalAdmitidoForm> previos = new LinkedHashMap<>();
        for (MetalAdmitidoForm m : form.getMetales()) {
            if (m != null && m.getMetalId() != null) previos.putIfAbsent(m.getMetalId(), m);
        }
        List<MetalAdmitidoForm> filas = new ArrayList<>();
        for (Metal metal : metalService.findAll()) {
            MetalAdmitidoForm p = previos.get(metal.getId());
            boolean admite = p != null && p.isAdmite();
            BigDecimal sup = p != null && p.getSuplemento() != null ? p.getSuplemento() : BigDecimal.ZERO;
            filas.add(new MetalAdmitidoForm(metal.getId(), metal.getNombre(), admite, sup));
        }
        form.setMetales(filas);
    }

    public boolean hayMetales() {
        return !metalService.findAll().isEmpty();
    }

    @Transactional
    public Guardado guardar(TiendaJoyaForm form) {
        Long empresaId = TenantContext.requireTenant();
        Map<String, String> errores = new LinkedHashMap<>();
        boolean nueva = form.getId() == null;
        TiendaJoya joya;
        if (nueva) {
            joya = new TiendaJoya();
            Empresa e = new Empresa();
            e.setId(empresaId);
            joya.setEmpresa(e);
        } else {
            joya = joyaRepository.findByIdAndEmpresaId(form.getId(), empresaId)
                    .orElseThrow(() -> new TiendaJoyaNoEncontradaException(form.getId()));
        }

        // referencia
        String ref = form.getReferencia() == null ? "" : form.getReferencia().trim();
        if (ref.isEmpty()) {
            ref = nueva || joya.getReferencia() == null ? generarReferencia(empresaId, form.getCategoria())
                    : joya.getReferencia();
        } else {
            boolean existe = nueva
                    ? joyaRepository.existsByEmpresaIdAndReferenciaIgnoreCase(empresaId, ref)
                    : joyaRepository.existsByEmpresaIdAndReferenciaIgnoreCaseAndIdNot(empresaId, ref, joya.getId());
            if (existe) errores.put("referencia", "Ya existe una joya con esa referencia");
        }

        // metales admitidos (solo de la empresa)
        Map<Long, BigDecimal> admitidos = new LinkedHashMap<>();
        for (MetalAdmitidoForm m : form.getMetales()) {
            if (m == null || !m.isAdmite()) continue;
            if (m.getMetalId() == null || metalService.findById(m.getMetalId()).isEmpty()) {
                errores.put("metales", "Metal no valido");
                continue;
            }
            BigDecimal sup = m.getSuplemento() == null ? BigDecimal.ZERO : m.getSuplemento();
            if (sup.signum() < 0) {
                errores.put("metales", "El suplemento no puede ser negativo");
                continue;
            }
            admitidos.putIfAbsent(m.getMetalId(), sup);
        }
        if (form.isAdmiteDosMetales() && admitidos.size() < 2) {
            errores.put("admiteDosMetales", "Para admitir dos metales hacen falta al menos 2 metales admitidos");
        }
        BigDecimal supDos = form.getSuplementoDosMetales() == null ? BigDecimal.ZERO : form.getSuplementoDosMetales();
        if (supDos.signum() < 0) errores.put("suplementoDosMetales", "El suplemento no puede ser negativo");
        if (form.getPrecioBase() != null && form.getPrecioBase().signum() < 0) {
            errores.put("precioBase", "El precio no puede ser negativo");
        }

        // medidas
        List<String> medidas = new ArrayList<>();
        Set<String> vistas = new HashSet<>();
        for (String raw : form.getMedidas()) {
            String v = raw == null ? "" : raw.trim();
            if (v.isEmpty()) continue;
            if (v.length() > MAX_LONGITUD_MEDIDA) {
                errores.put("medidas", "Cada medida admite como maximo " + MAX_LONGITUD_MEDIDA + " caracteres");
            } else if (!vistas.add(v)) {
                errores.put("medidas", "Hay medidas repetidas");
            } else {
                medidas.add(v);
            }
        }
        if (medidas.size() > MAX_MEDIDAS) errores.put("medidas", "Maximo " + MAX_MEDIDAS + " medidas");
        String etiqueta = form.getMedidaEtiqueta() == null ? "" : form.getMedidaEtiqueta().trim();
        if (!medidas.isEmpty() && etiqueta.isEmpty()) errores.put("medidaEtiqueta", "Indica la etiqueta de la medida");

        if (!errores.isEmpty()) throw new TiendaJoyaValidacionException(errores);

        joya.setReferencia(ref);
        joya.setNombre(form.getNombre() == null ? null : form.getNombre().trim());
        joya.setCategoria(form.getCategoria());
        String desc = form.getDescripcion() == null ? null : form.getDescripcion().trim();
        joya.setDescripcion(desc == null || desc.isEmpty() ? null : desc);
        joya.setPrecioBase(form.getPrecioBase());
        joya.setAdmiteDosMetales(form.isAdmiteDosMetales());
        joya.setSuplementoDosMetales(form.isAdmiteDosMetales() ? supDos : BigDecimal.ZERO);
        joya.setMedidaEtiqueta(medidas.isEmpty() && etiqueta.isEmpty() ? null : (etiqueta.isEmpty() ? null : etiqueta));
        joya.setMedidaObligatoria(form.isMedidaObligatoria() && !medidas.isEmpty());
        joya.setOrden(form.getOrden());

        sincronizarMetales(joya, admitidos);
        sincronizarMedidas(joya, medidas);

        List<String> faltas = new ArrayList<>();
        if (form.isPublicada()) {
            if (joya.getNombre() == null || joya.getNombre().isEmpty()) faltas.add("nombre");
            if (joya.getPrecioBase() == null) faltas.add("precio base");
            if (joya.getMetales().isEmpty()) faltas.add("al menos un metal admitido");
            if (joya.getFotos().isEmpty()) faltas.add("al menos una foto");
        }
        joya.setPublicada(form.isPublicada() && faltas.isEmpty());

        TiendaJoya guardada = joyaRepository.save(joya);
        return new Guardado(guardada, nueva, faltas);
    }

    @Transactional
    public void eliminar(Long id) {
        TiendaJoya joya = joyaRepository.findByIdAndEmpresaId(id, TenantContext.requireTenant())
                .orElseThrow(() -> new TiendaJoyaNoEncontradaException(id));
        fotoService.borrarTodas(joya);
        joyaRepository.delete(joya);
    }

    /** Ejemplos de precio para la ficha: con el primer metal y, si procede, bicolor con los dos primeros. */
    @Transactional(readOnly = true)
    public List<EjemploPrecio> ejemplosPrecio(Long id) {
        TiendaJoya j = obtener(id);
        List<EjemploPrecio> res = new ArrayList<>();
        List<TiendaJoyaMetal> ms = j.getMetales();
        if (ms.isEmpty()) return res;
        Metal a = ms.get(0).getMetal();
        res.add(new EjemploPrecio("Con " + a.getNombre(), precioService.calcular(j, a.getId(), null)));
        if (j.isAdmiteDosMetales() && ms.size() >= 2) {
            Metal b = ms.get(1).getMetal();
            res.add(new EjemploPrecio(a.getNombre() + " + " + b.getNombre(),
                    precioService.calcular(j, a.getId(), b.getId())));
        }
        return res;
    }

    @Transactional(readOnly = true)
    public Map<Long, BigDecimal> preciosDesde(List<TiendaJoya> joyas) {
        Map<Long, BigDecimal> res = new LinkedHashMap<>();
        for (TiendaJoya j : joyas) res.put(j.getId(), precioService.precioDesde(j));
        return res;
    }

    private void sincronizarMetales(TiendaJoya joya, Map<Long, BigDecimal> admitidos) {
        joya.getMetales().removeIf(m -> !admitidos.containsKey(m.getMetal().getId()));
        Set<Long> existentes = new LinkedHashSet<>();
        for (TiendaJoyaMetal m : joya.getMetales()) {
            existentes.add(m.getMetal().getId());
            m.setSuplemento(admitidos.get(m.getMetal().getId()));
        }
        for (Map.Entry<Long, BigDecimal> e : admitidos.entrySet()) {
            if (existentes.contains(e.getKey())) continue;
            TiendaJoyaMetal nuevo = new TiendaJoyaMetal();
            nuevo.setJoya(joya);
            nuevo.setMetal(metalService.findById(e.getKey()).orElseThrow());
            nuevo.setSuplemento(e.getValue());
            joya.getMetales().add(nuevo);
        }
    }

    private void sincronizarMedidas(TiendaJoya joya, List<String> valores) {
        joya.getMedidas().removeIf(m -> !valores.contains(m.getValor()));
        Map<String, TiendaJoyaMedida> actuales = new LinkedHashMap<>();
        for (TiendaJoyaMedida m : joya.getMedidas()) actuales.put(m.getValor(), m);
        for (int i = 0; i < valores.size(); i++) {
            TiendaJoyaMedida m = actuales.get(valores.get(i));
            if (m == null) {
                m = new TiendaJoyaMedida();
                m.setJoya(joya);
                m.setValor(valores.get(i));
                joya.getMedidas().add(m);
            }
            m.setOrden(i);
        }
    }

    /** Siguiente referencia libre de la empresa para la categoria: AN-001, AN-002... */
    String generarReferencia(Long empresaId, CategoriaJoya categoria) {
        CategoriaJoya cat = categoria != null ? categoria : CategoriaJoya.OTRO;
        String prefijo = cat.getPrefijo() + "-";
        Pattern p = Pattern.compile("^" + Pattern.quote(prefijo) + "(\\d+)$", Pattern.CASE_INSENSITIVE);
        int max = 0;
        for (String r : joyaRepository.findReferenciasByEmpresaIdAndPrefijo(empresaId, prefijo)) {
            Matcher m = p.matcher(r);
            if (m.matches()) {
                try {
                    max = Math.max(max, Integer.parseInt(m.group(1)));
                } catch (NumberFormatException ex) {
                    // numero desmesurado: se ignora
                }
            }
        }
        String candidata;
        do {
            max++;
            candidata = String.format("%s%03d", prefijo, max);
        } while (joyaRepository.existsByEmpresaIdAndReferenciaIgnoreCase(empresaId, candidata));
        return candidata;
    }
}
