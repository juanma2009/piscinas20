package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.SecurityConfig;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorMessageService;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorVerificationService;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.dto.tiendaonline.FotoJoyaDto;
import com.bolsadeideas.springboot.app.models.dto.tiendaonline.MetalAdmitidoForm;
import com.bolsadeideas.springboot.app.models.dto.tiendaonline.TiendaJoyaForm;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.CategoriaJoya;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoya;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import com.bolsadeideas.springboot.app.models.service.UserService;
import com.bolsadeideas.springboot.app.models.service.tiendaonline.TiendaJoyaFotoService;
import com.bolsadeideas.springboot.app.models.service.tiendaonline.TiendaJoyaService;
import com.bolsadeideas.springboot.app.models.service.tiendaonline.TiendaOnlineAcceso;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import com.bolsadeideas.springboot.app.models.service.CustomUserDetails;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P-118 F1 (frontend): las 3 vistas de Tienda online se procesan con el modelo real del controlador. */
@WebMvcTest(controllers = {TiendaOnlineController.class, TiendaOnlineFotoController.class})
@Import({SecurityConfig.class, TwoFactorVerificationService.class, TiendaOnlineAcceso.class})
class TiendaOnlineTemplatesTest {

    private static final String BASE = "/tienda-online/joyas";

    @Autowired MockMvc mvc;
    @MockBean TiendaJoyaService joyaService;
    @MockBean TiendaJoyaFotoService fotoService;
    @MockBean EmpresaRepository empresaRepository;
    @MockBean UserRepository userRepository;
    @MockBean UserService userService;
    @MockBean TwoFactorMessageService twoFactorMessageService;
    @MockBean IUploadFileService uploadFileService;

    @BeforeEach
    void usuarioActivo() {
        User u = new User();
        u.setActive(true);
        Empresa e = new Empresa();
        e.setId(1L);
        u.setEmpresa(e);
        when(userRepository.findByUsername("admin")).thenReturn(u);
        when(empresaRepository.permiteAcceso(eq(1L), any())).thenReturn(true);
    }

    private static Authentication admin() {
        CustomUserDetails p = new CustomUserDetails("admin", "x", true, true, true, true,
                AuthorityUtils.createAuthorityList("ROLE_ADMIN"), 1L, "Taller", "Admin", null);
        return new UsernamePasswordAuthenticationToken(p, null, p.getAuthorities());
    }

    private static TiendaJoya joya(long id, String nombre, boolean publicada) {
        TiendaJoya j = new TiendaJoya();
        j.setId(id);
        j.setReferencia("AN-000" + id);
        j.setNombre(nombre);
        j.setCategoria(CategoriaJoya.ANILLO);
        j.setPublicada(publicada);
        return j;
    }

    private static TiendaJoyaForm formulario() {
        TiendaJoyaForm f = new TiendaJoyaForm();
        MetalAdmitidoForm oro = new MetalAdmitidoForm();
        oro.setMetalId(1L);
        oro.setNombre("Oro 18k");
        MetalAdmitidoForm plata = new MetalAdmitidoForm();
        plata.setMetalId(2L);
        plata.setNombre("Plata");
        f.setMetales(Arrays.asList(oro, plata));
        f.setMedidas(Arrays.asList("12", "14"));
        return f;
    }

    @Test
    void listadoPintaFilasFiltrosYAcciones() throws Exception {
        List<TiendaJoya> lista = Arrays.asList(joya(1, "Solitario <b>x</b>", true), joya(2, "Alianza", false));
        when(joyaService.listar(any(), any())).thenReturn(new PageImpl<>(lista, PageRequest.of(0, 10), 2));
        when(joyaService.preciosDesde(anyList())).thenReturn(Map.of(1L, new BigDecimal("120.5")));
        when(joyaService.hayMetales()).thenReturn(false);
        mvc.perform(get(BASE).with(authentication(admin())).param("estado", "PUBLICADA"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"tablaTienda\"")))
                .andExpect(content().string(containsString("120,50 €")))
                .andExpect(content().string(containsString("Solitario &lt;b&gt;x&lt;/b&gt;")))
                .andExpect(content().string(containsString("Publicada")))
                .andExpect(content().string(containsString("Borrador")))
                .andExpect(content().string(containsString("id=\"tiendaFiltros-panel\"")))
                .andExpect(content().string(containsString("tiendaFiltros-fab")))
                .andExpect(content().string(containsString("No hay metales configurados")))
                .andExpect(content().string(containsString("/tienda-online/joyas/1/editar")))
                .andExpect(content().string(containsString("/tienda-online/joyas/2/eliminar")));
    }

    @Test
    void listadoVacio() throws Exception {
        when(joyaService.listar(any(), any())).thenReturn(new PageImpl<>(Collections.emptyList(), PageRequest.of(0, 10), 0));
        when(joyaService.hayMetales()).thenReturn(true);
        mvc.perform(get(BASE).with(authentication(admin()))).andExpect(status().isOk())
                .andExpect(content().string(containsString("No hay joyas con estos filtros")))
                .andExpect(content().string(not(containsString("id=\"tablaTienda\""))));
    }

    @Test
    void formularioNuevoSinFotos() throws Exception {
        when(joyaService.formularioNuevo()).thenReturn(formulario());
        when(joyaService.hayMetales()).thenReturn(true);
        mvc.perform(get(BASE + "/nueva").with(authentication(admin()))).andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"metales[0].admite\"")))
                .andExpect(content().string(containsString("name=\"metales[1].suplemento\"")))
                .andExpect(content().string(containsString("Oro 18k")))
                .andExpect(content().string(containsString("name=\"medidas\"")))
                .andExpect(content().string(containsString("Guarda la joya para poder añadir fotos")))
                .andExpect(content().string(not(containsString("id=\"tiendaFotos\""))));
    }

    @Test
    void formularioEdicionConFotosYEjemplos() throws Exception {
        when(joyaService.formularioDe(7L)).thenReturn(formulario());
        when(joyaService.hayMetales()).thenReturn(true);
        when(fotoService.listar(7L)).thenReturn(Collections.singletonList(
                new FotoJoyaDto(5L, "https://x/f.jpg", "https://x/m.jpg", true, 0)));
        when(joyaService.ejemplosPrecio(anyLong())).thenReturn(Collections.emptyList());
        mvc.perform(get(BASE + "/7/editar").with(authentication(admin()))).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"tiendaFotos\"")))
                .andExpect(content().string(containsString("data-url=\"/tienda-online/joyas/7/fotos\"")))
                .andExpect(content().string(containsString("data-csrf-token=")))
                .andExpect(content().string(containsString("data-id=\"5\"")))
                .andExpect(content().string(containsString("tienda-fotos.js")));
    }

    @Test
    void confirmacionDeEliminar() throws Exception {
        TiendaJoya j = joya(3, "Alianza <i>", false);
        when(joyaService.obtener(3L)).thenReturn(j);
        mvc.perform(get(BASE + "/3/eliminar").with(authentication(admin()))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Alianza &lt;i&gt;")))
                .andExpect(content().string(containsString("action=\"/tienda-online/joyas/3/eliminar\"")));
    }
}
