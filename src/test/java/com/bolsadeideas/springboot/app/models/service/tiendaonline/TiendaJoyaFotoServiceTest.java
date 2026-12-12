package com.bolsadeideas.springboot.app.models.service.tiendaonline;

import com.bolsadeideas.springboot.app.models.dao.tiendaonline.TiendaJoyaFotoRepository;
import com.bolsadeideas.springboot.app.models.dao.tiendaonline.TiendaJoyaRepository;
import com.bolsadeideas.springboot.app.models.dto.tiendaonline.FotoJoyaDto;
import com.bolsadeideas.springboot.app.models.dto.tiendaonline.ImagenSubida;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoya;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoyaFoto;
import com.bolsadeideas.springboot.app.models.service.CloudinaryService;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TiendaJoyaFotoServiceTest {

    static final byte[] JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0, 0, 0};

    TiendaJoyaRepository joyaRepo = mock(TiendaJoyaRepository.class);
    TiendaJoyaFotoRepository fotoRepo = mock(TiendaJoyaFotoRepository.class);
    CloudinaryService cloud = mock(CloudinaryService.class);
    TiendaJoyaFotoService service = new TiendaJoyaFotoService(joyaRepo, fotoRepo, cloud);
    TiendaJoya joya;
    List<TiendaJoyaFoto> bd = new ArrayList<>();
    long seq = 100;

    @BeforeEach
    void init() throws IOException {
        TenantContext.setCurrentTenant(7L);
        Empresa e = new Empresa();
        e.setId(7L);
        joya = new TiendaJoya();
        joya.setId(5L);
        joya.setEmpresa(e);
        when(joyaRepo.findByIdAndEmpresaId(5L, 7L)).thenReturn(Optional.of(joya));
        when(fotoRepo.countByJoyaId(5L)).thenAnswer(i -> (long) bd.size());
        when(fotoRepo.findByJoyaIdAndEmpresaIdOrderByOrdenAsc(5L, 7L)).thenAnswer(i -> {
            List<TiendaJoyaFoto> l = new ArrayList<>(bd);
            l.sort(Comparator.comparingInt(TiendaJoyaFoto::getOrden));
            return l;
        });
        when(fotoRepo.findByIdAndJoyaIdAndEmpresaId(anyLong(), eq(5L), eq(7L))).thenAnswer(i ->
                bd.stream().filter(f -> f.getId().equals(i.getArgument(0))).findFirst());
        when(fotoRepo.save(any())).thenAnswer(i -> {
            TiendaJoyaFoto f = i.getArgument(0);
            if (f.getId() == null) { f.setId(seq++); bd.add(f); }
            return f;
        });
        when(fotoRepo.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        doAnswer(i -> { bd.remove(i.<TiendaJoyaFoto>getArgument(0)); return null; }).when(fotoRepo).delete(any());
        when(cloud.subirImagen(any(InputStream.class), anyString(), anyString())).thenAnswer(i ->
                new ImagenSubida("https://res.cloudinary.com/x/image/upload/v1/" + i.getArgument(2),
                        i.getArgument(1) + "/" + i.getArgument(2)));
    }

    @AfterEach
    void limpiar() { TenantContext.clear(); }

    MockMultipartFile jpg(String n) { return new MockMultipartFile("fotos[]", n, "image/jpeg", JPG); }

    MockMultipartFile[] jpgs(int n) {
        MockMultipartFile[] a = new MockMultipartFile[n];
        for (int i = 0; i < n; i++) a[i] = jpg("f" + i + ".jpg");
        return a;
    }

    @Test
    void primeraFotoEsPrincipalYCarpetaPorEmpresa() throws IOException {
        service.subir(5L, jpgs(2));
        ArgumentCaptor<String> carpeta = ArgumentCaptor.forClass(String.class);
        verify(cloud, times(2)).subirImagen(any(), carpeta.capture(), anyString());
        assertEquals("tienda/7/5", carpeta.getValue());
        assertEquals(1, bd.stream().filter(TiendaJoyaFoto::isPrincipal).count());
        assertTrue(bd.get(0).isPrincipal());
    }

    @Test
    void septimaFotoSeRechazaSinLlamarACloudinary() throws IOException {
        service.subir(5L, jpgs(6));
        clearInvocations(cloud);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> service.subir(5L, jpgs(1)));
        assertEquals("Máximo 6 fotos por joya", e.getMessage());
        verifyNoInteractions(cloud);
        assertEquals(6, bd.size());
    }

    @Test
    void formatoInvalidoSinLlamarACloudinary() {
        MockMultipartFile gif = new MockMultipartFile("fotos[]", "a.gif", "image/gif", JPG);
        MockMultipartFile falso = new MockMultipartFile("fotos[]", "a.jpg", "image/jpeg", "no soy imagen".getBytes());
        MockMultipartFile sinExt = new MockMultipartFile("fotos[]", "a.png", "image/jpeg", JPG);
        for (MockMultipartFile f : List.of(gif, falso, sinExt)) {
            assertThrows(IllegalArgumentException.class, () -> service.subir(5L, new MockMultipartFile[]{jpg("ok.jpg"), f}));
        }
        verifyNoInteractions(cloud);
        assertTrue(bd.isEmpty());
    }

    @Test
    void masDe10MbSeRechaza() {
        MockMultipartFile grande = new MockMultipartFile("fotos[]", "g.jpg", "image/jpeg", new byte[10 * 1024 * 1024 + 1]);
        assertThrows(IllegalArgumentException.class, () -> service.subir(5L, new MockMultipartFile[]{grande}));
        verifyNoInteractions(cloud);
    }

    @Test
    void otraEmpresaNoVeLaJoyaNiLasFotos() throws IOException {
        service.subir(5L, jpgs(1));
        TenantContext.setCurrentTenant(8L);
        assertThrows(NoSuchElementException.class, () -> service.subir(5L, jpgs(1)));
        assertThrows(NoSuchElementException.class, () -> service.borrar(5L, bd.get(0).getId()));
        assertThrows(NoSuchElementException.class, () -> service.marcarPrincipal(5L, bd.get(0).getId()));
        assertEquals(1, bd.size());
        verify(cloud, times(1)).subirImagen(any(), anyString(), anyString());
    }

    @Test
    void fotoDeOtraJoyaDaNoEncontrada() throws IOException {
        service.subir(5L, jpgs(1));
        assertThrows(NoSuchElementException.class, () -> service.borrar(5L, 9999L));
    }

    @Test
    void soloUnaPrincipal() {
        service.subir(5L, jpgs(3));
        Long tercera = bd.get(2).getId();
        List<FotoJoyaDto> r = service.marcarPrincipal(5L, tercera);
        assertEquals(1, r.stream().filter(FotoJoyaDto::principal).count());
        assertTrue(r.stream().filter(FotoJoyaDto::principal).allMatch(f -> f.id().equals(tercera)));
    }

    @Test
    void reordenarYRechazarListaIncompleta() {
        service.subir(5L, jpgs(3));
        List<Long> ids = new ArrayList<>(List.of(bd.get(2).getId(), bd.get(0).getId(), bd.get(1).getId()));
        List<FotoJoyaDto> r = service.reordenar(5L, ids);
        assertEquals(ids, r.stream().map(FotoJoyaDto::id).toList());
        assertThrows(IllegalArgumentException.class, () -> service.reordenar(5L, List.of(ids.get(0))));
    }

    @Test
    void borrarUsaPublicIdYPromueveSiguiente() throws IOException {
        service.subir(5L, jpgs(2));
        TiendaJoyaFoto principal = bd.get(0);
        String pid = principal.getPublicId();
        TiendaJoyaFotoService.Resultado r = service.borrar(5L, principal.getId());
        verify(cloud).deleteImage(pid);
        assertEquals(1, r.fotos().size());
        assertTrue(r.fotos().get(0).principal());
    }

    @Test
    void falloDeCloudinaryAlBorrarNoImpideQuitarla() throws IOException {
        service.subir(5L, jpgs(1));
        when(cloud.deleteImage(anyString())).thenThrow(new IOException("caido"));
        service.borrar(5L, bd.get(0).getId());
        assertTrue(bd.isEmpty());
    }

    @Test
    void joyaPublicadaSinFotosPasaABorrador() {
        service.subir(5L, jpgs(1));
        joya.setPublicada(true);
        assertTrue(service.borrar(5L, bd.get(0).getId()).pasadaABorrador());
        assertFalse(joya.isPublicada());
    }

    @Test
    void falloDeSubidaDevuelveExcepcionYNoGuarda() throws IOException {
        when(cloud.subirImagen(any(), anyString(), anyString())).thenThrow(new IOException("caido"));
        assertThrows(TiendaJoyaFotoService.SubidaFallidaException.class, () -> service.subir(5L, jpgs(1)));
        assertTrue(bd.isEmpty());
    }
}
