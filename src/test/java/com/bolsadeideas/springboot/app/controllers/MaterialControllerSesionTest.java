package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.Producto;
import com.bolsadeideas.springboot.app.models.service.ClienteServiceImpl;
import com.bolsadeideas.springboot.app.models.service.NotificacionService;
import com.bolsadeideas.springboot.app.models.service.ProductoServiceImpl;
import com.bolsadeideas.springboot.app.models.service.ProveedorServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.SessionAttributes;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/**
 * P-130 criterio 12 (parte backend): al editar un material, el producto cargado queda en sesión como
 * "material" y el POST conserva tipoMaterial, pureza, unidadMedida y precioPorGramo aunque no lleguen.
 */
@ExtendWith(MockitoExtension.class)
class MaterialControllerSesionTest {

    @Mock NotificacionService notificacionService;
    @Mock ProveedorServiceImpl proveedorService;
    @Mock ProductoServiceImpl materialService;
    @Mock ClienteServiceImpl clienteService;
    @InjectMocks MaterialController controller;

    MockMvc mvc;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void elAtributoDeSesionCoincideConElDelFormulario() {
        assertArrayEquals(new String[]{"material"}, MaterialController.class.getAnnotation(SessionAttributes.class).value());
    }

    @Test
    void editarYGuardarConservaLosCamposDeJoyeria() throws Exception {
        Producto guardado = new Producto();
        guardado.setId(5L);
        guardado.setCodigo("A-ORO");
        guardado.setNombre("Anillo");
        guardado.setPrecio(10.0);
        guardado.setPrecioCompra(5.0);
        guardado.setCantidad(3.0);
        guardado.setTipoMaterial("ORO");
        guardado.setPureza("750");
        guardado.setUnidadMedida("GR");
        guardado.setPrecioPorGramo(60.0);
        when(materialService.findOne(5L)).thenReturn(guardado);

        MvcResult edicion = mvc.perform(get("/materiales/form/5")).andReturn();
        Object enSesion = edicion.getRequest().getSession().getAttribute("material");
        assertSame(guardado, enSesion);

        mvc.perform(post("/materiales/form")
                        .session((org.springframework.mock.web.MockHttpSession) edicion.getRequest().getSession())
                        .param("codigo", "A-ORO")
                        .param("nombre", "Anillo nuevo")
                        .param("precio", "12")
                        .param("precioCompra", "6")
                        .param("cantidad", "4"))
                .andExpect(redirectedUrl("/materiales/form"));

        ArgumentCaptor<Producto> captor = ArgumentCaptor.forClass(Producto.class);
        verify(materialService).save(captor.capture());
        Producto p = captor.getValue();
        assertEquals(5L, p.getId());
        assertEquals("Anillo nuevo", p.getNombre());
        assertEquals("ORO", p.getTipoMaterial());
        assertEquals("750", p.getPureza());
        assertEquals("GR", p.getUnidadMedida());
        assertEquals(60.0, p.getPrecioPorGramo());
    }

    @Test
    void editarMaterialInexistenteVuelveAlListado() throws Exception {
        when(materialService.findOne(99L)).thenReturn(null);
        mvc.perform(get("/materiales/form/99")).andExpect(redirectedUrl("/materiales/listarMaterial"));
    }
}
