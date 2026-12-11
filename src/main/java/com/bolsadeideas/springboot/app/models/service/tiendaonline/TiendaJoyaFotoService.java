package com.bolsadeideas.springboot.app.models.service.tiendaonline;

import com.bolsadeideas.springboot.app.models.dao.tiendaonline.TiendaJoyaFotoRepository;
import com.bolsadeideas.springboot.app.models.dao.tiendaonline.TiendaJoyaRepository;
import com.bolsadeideas.springboot.app.models.dto.tiendaonline.FotoJoyaDto;
import com.bolsadeideas.springboot.app.models.dto.tiendaonline.ImagenSubida;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoya;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoyaFoto;
import com.bolsadeideas.springboot.app.models.service.CloudinaryService;
import com.bolsadeideas.springboot.app.util.ImagenValidacion;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

/** Fotos de joyas de la tienda online (P-118). Todo por empresa del TenantContext. */
@Service
public class TiendaJoyaFotoService {

    public static final int MAX_FOTOS = 6;
    public static final String MINIATURA = "c_fill,w_400,h_400,f_auto,q_auto";
    private static final Logger log = LoggerFactory.getLogger(TiendaJoyaFotoService.class);

    /** Fallo del servicio externo (se traduce a 502). */
    public static class SubidaFallidaException extends RuntimeException {
        public SubidaFallidaException(String m, Throwable c) { super(m, c); }
    }

    /** Resultado de una operacion: fotos actuales y si la joya paso a borrador. */
    public record Resultado(List<FotoJoyaDto> fotos, boolean pasadaABorrador) { }

    private final TiendaJoyaRepository joyaRepo;
    private final TiendaJoyaFotoRepository fotoRepo;
    private final CloudinaryService cloudinary;

    public TiendaJoyaFotoService(TiendaJoyaRepository joyaRepo, TiendaJoyaFotoRepository fotoRepo,
                                 CloudinaryService cloudinary) {
        this.joyaRepo = joyaRepo;
        this.fotoRepo = fotoRepo;
        this.cloudinary = cloudinary;
    }

    private TiendaJoya joya(Long joyaId) {
        return joyaRepo.findByIdAndEmpresaId(joyaId, TenantContext.requireTenant())
                .orElseThrow(() -> new NoSuchElementException("Joya no encontrada"));
    }

    @Transactional(readOnly = true)
    public List<FotoJoyaDto> listar(Long joyaId) {
        joya(joyaId);
        return dtos(joyaId);
    }

    @Transactional
    public Resultado subir(Long joyaId, MultipartFile[] archivos) {
        Long empresaId = TenantContext.requireTenant();
        TiendaJoya joya = joya(joyaId);
        List<MultipartFile> validos = new ArrayList<>();
        if (archivos != null) {
            for (MultipartFile f : archivos) if (f != null && !f.isEmpty()) validos.add(f);
        }
        if (validos.isEmpty()) throw new IllegalArgumentException("No se ha recibido ninguna foto");
        if (fotoRepo.countByJoyaId(joyaId) + validos.size() > MAX_FOTOS) {
            throw new IllegalArgumentException("Máximo " + MAX_FOTOS + " fotos por joya");
        }
        // Validar todo antes de llamar a Cloudinary
        List<byte[]> contenidos = new ArrayList<>();
        for (MultipartFile f : validos) {
            String nombre = f.getOriginalFilename() == null ? "foto" : f.getOriginalFilename();
            if (f.getSize() > ImagenValidacion.MAX_BYTES) {
                throw new IllegalArgumentException("La foto \"" + nombre + "\" supera los 10 MB");
            }
            if (!ImagenValidacion.esImagenPermitida(f.getContentType(), f.getOriginalFilename(),
                    ImagenValidacion.TIPOS_TIENDA)) {
                throw new IllegalArgumentException("La foto \"" + nombre + "\" no es válida: solo JPEG, PNG o WebP");
            }
            byte[] bytes;
            try {
                bytes = f.getBytes();
            } catch (IOException e) {
                throw new IllegalArgumentException("No se ha podido leer la foto \"" + nombre + "\"");
            }
            if (bytes.length > ImagenValidacion.MAX_BYTES
                    || !ImagenValidacion.contenidoCoincide(bytes, f.getContentType())) {
                throw new IllegalArgumentException("La foto \"" + nombre + "\" no es una imagen JPEG, PNG o WebP válida");
            }
            contenidos.add(bytes);
        }
        String carpeta = "tienda/" + empresaId + "/" + joyaId;
        List<ImagenSubida> subidas = new ArrayList<>();
        try {
            for (byte[] b : contenidos) {
                subidas.add(cloudinary.subirImagen(new ByteArrayInputStream(b), carpeta, UUID.randomUUID().toString()));
            }
        } catch (IOException | RuntimeException e) {
            for (ImagenSubida s : subidas) borrarEnCloudinary(s.publicId());
            log.warn("Fallo al subir fotos de la joya {} a Cloudinary: {}", joyaId, e.getClass().getSimpleName());
            throw new SubidaFallidaException("No se ha podido subir la foto. Inténtalo más tarde.", e);
        }
        List<TiendaJoyaFoto> existentes = fotoRepo.findByJoyaIdAndEmpresaIdOrderByOrdenAsc(joyaId, empresaId);
        int orden = existentes.stream().mapToInt(TiendaJoyaFoto::getOrden).max().orElse(-1) + 1;
        boolean hayPrincipal = existentes.stream().anyMatch(TiendaJoyaFoto::isPrincipal);
        try {
            for (ImagenSubida s : subidas) {
                TiendaJoyaFoto foto = new TiendaJoyaFoto();
                foto.setJoya(joya);
                foto.setEmpresa(joya.getEmpresa());
                foto.setUrl(s.url());
                foto.setPublicId(s.publicId());
                foto.setOrden(orden++);
                foto.setPrincipal(!hayPrincipal);
                hayPrincipal = true;
                fotoRepo.save(foto);
            }
        } catch (RuntimeException e) {
            for (ImagenSubida s : subidas) borrarEnCloudinary(s.publicId());
            throw e;
        }
        return new Resultado(dtos(joyaId), false);
    }

    @Transactional
    public List<FotoJoyaDto> marcarPrincipal(Long joyaId, Long fotoId) {
        Long empresaId = TenantContext.requireTenant();
        joya(joyaId);
        TiendaJoyaFoto objetivo = fotoRepo.findByIdAndJoyaIdAndEmpresaId(fotoId, joyaId, empresaId)
                .orElseThrow(() -> new NoSuchElementException("Foto no encontrada"));
        for (TiendaJoyaFoto f : fotoRepo.findByJoyaIdAndEmpresaIdOrderByOrdenAsc(joyaId, empresaId)) {
            if (f.isPrincipal() && !f.getId().equals(objetivo.getId())) {
                f.setPrincipal(false);
                fotoRepo.save(f);
            }
        }
        fotoRepo.flush();
        objetivo.setPrincipal(true);
        fotoRepo.saveAndFlush(objetivo);
        return dtos(joyaId);
    }

    @Transactional
    public List<FotoJoyaDto> reordenar(Long joyaId, List<Long> ids) {
        Long empresaId = TenantContext.requireTenant();
        joya(joyaId);
        List<TiendaJoyaFoto> fotos = fotoRepo.findByJoyaIdAndEmpresaIdOrderByOrdenAsc(joyaId, empresaId);
        if (ids == null || ids.size() != fotos.size()
                || ids.stream().distinct().count() != ids.size()
                || !fotos.stream().map(TiendaJoyaFoto::getId).allMatch(ids::contains)) {
            throw new IllegalArgumentException("El orden debe incluir todas las fotos de la joya, una vez cada una");
        }
        for (TiendaJoyaFoto f : fotos) {
            f.setOrden(ids.indexOf(f.getId()));
            fotoRepo.save(f);
        }
        fotoRepo.flush();
        return dtos(joyaId);
    }

    @Transactional
    public Resultado borrar(Long joyaId, Long fotoId) {
        Long empresaId = TenantContext.requireTenant();
        TiendaJoya joya = joya(joyaId);
        TiendaJoyaFoto foto = fotoRepo.findByIdAndJoyaIdAndEmpresaId(fotoId, joyaId, empresaId)
                .orElseThrow(() -> new NoSuchElementException("Foto no encontrada"));
        boolean eraPrincipal = foto.isPrincipal();
        String publicId = foto.getPublicId();
        fotoRepo.delete(foto);
        fotoRepo.flush();
        borrarEnCloudinary(publicId);
        List<TiendaJoyaFoto> quedan = fotoRepo.findByJoyaIdAndEmpresaIdOrderByOrdenAsc(joyaId, empresaId);
        if (eraPrincipal && !quedan.isEmpty()) {
            quedan.get(0).setPrincipal(true);
            fotoRepo.saveAndFlush(quedan.get(0));
        }
        boolean borrador = false;
        if (quedan.isEmpty() && joya.isPublicada()) {
            joya.setPublicada(false);
            joyaRepo.save(joya);
            borrador = true;
        }
        return new Resultado(dtos(joyaId), borrador);
    }

    /** Borra todas las fotos de una joya (en Cloudinary y en BD); no falla si Cloudinary falla. */
    @Transactional
    public void borrarTodas(TiendaJoya joya) {
        Long empresaId = TenantContext.requireTenant();
        List<TiendaJoyaFoto> fotos = fotoRepo.findByJoyaIdAndEmpresaIdOrderByOrdenAsc(joya.getId(), empresaId);
        for (TiendaJoyaFoto f : fotos) {
            borrarEnCloudinary(f.getPublicId());
        }
        fotoRepo.deleteAll(fotos);
    }

    private void borrarEnCloudinary(String publicId) {
        try {
            cloudinary.deleteImage(publicId);
        } catch (Exception e) {
            log.warn("No se pudo borrar una foto de tienda en Cloudinary: {}", e.getClass().getSimpleName());
        }
    }

    private List<FotoJoyaDto> dtos(Long joyaId) {
        List<FotoJoyaDto> out = new ArrayList<>();
        for (TiendaJoyaFoto f : fotoRepo.findByJoyaIdAndEmpresaIdOrderByOrdenAsc(joyaId, TenantContext.requireTenant())) {
            out.add(new FotoJoyaDto(f.getId(), f.getUrl(), CloudinaryService.transformar(f.getUrl(), MINIATURA),
                    f.isPrincipal(), f.getOrden()));
        }
        return out;
    }
}
