package com.bolsadeideas.springboot.app.util;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Controller;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-134 fase 2a (F2.9.4, criterio 13): toda ruta de los controladores de la aplicación casa con una
 * regla de {@link ReglasAcceso} (pública, superadministrador, solo Administrador, siempre permitida,
 * apoyo o sección). Ninguna cae en {@code anyRequest()} sin clasificar: si se añade un controlador
 * nuevo, este test obliga a darle sección.
 */
class ReglasAccesoCoberturaTest {

    private static final String[] PAQUETES = {
            "com.bolsadeideas.springboot.app.controllers",
            "com.bolsadeideas.springboot.app.apisms"};

    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    /** Rutas de controladores reales (sin las clases de prueba). */
    static List<String[]> rutas() throws ClassNotFoundException {
        ClassPathScanningCandidateComponentProvider escaner = new ClassPathScanningCandidateComponentProvider(false);
        escaner.addIncludeFilter(new AnnotationTypeFilter(Controller.class));
        List<String[]> rutas = new ArrayList<>();
        for (String paquete : PAQUETES) {
            for (BeanDefinition bd : escaner.findCandidateComponents(paquete)) {
                if (bd.getBeanClassName().contains("Test")) {
                    continue; // controladores auxiliares de los tests
                }
                Class<?> clase = Class.forName(bd.getBeanClassName());
                RequestMapping deClase = AnnotatedElementUtils.findMergedAnnotation(clase, RequestMapping.class);
                String[] bases = deClase == null || deClase.path().length == 0 ? new String[]{""} : deClase.path();
                for (Method m : clase.getDeclaredMethods()) {
                    RequestMapping rm = AnnotatedElementUtils.findMergedAnnotation(m, RequestMapping.class);
                    if (rm == null) {
                        continue;
                    }
                    String[] caminos = rm.path().length == 0 ? new String[]{""} : rm.path();
                    RequestMethod[] metodos = rm.method().length == 0
                            ? new RequestMethod[]{RequestMethod.GET, RequestMethod.POST} : rm.method();
                    for (String base : bases) {
                        for (String camino : caminos) {
                            String ruta = MATCHER.combine(base, camino);
                            if (ruta.isEmpty()) {
                                ruta = "/";
                            }
                            ruta = ruta.replaceAll("\\{[^}]*}", "1").replaceAll("/+", "/");
                            for (RequestMethod metodo : metodos) {
                                rutas.add(new String[]{metodo.name(), ruta, clase.getSimpleName() + "." + m.getName()});
                            }
                        }
                    }
                }
            }
        }
        return rutas;
    }

    @Test
    void ningunaRutaDeControladorCaeEnAnyRequest() throws Exception {
        List<String[]> rutas = rutas();
        assertTrue(rutas.size() > 150, "se esperaban todas las rutas de la aplicación, hay " + rutas.size());
        Set<String> sinRegla = new TreeSet<>();
        for (String[] r : rutas) {
            if (ReglasAcceso.reglaPara(HttpMethod.valueOf(r[0]), r[1]) == null) {
                sinRegla.add(r[0] + " " + r[1] + " (" + r[2] + ")");
            }
        }
        assertTrue(sinRegla.isEmpty(), "Rutas sin regla en ReglasAcceso (caerían en anyRequest): " + sinRegla);
    }

    @Test
    void lasRutasConocidasSeDescubren() throws Exception {
        Set<String> todas = new TreeSet<>();
        for (String[] r : rutas()) {
            todas.add(r[0] + " " + r[1]);
        }
        assertTrue(todas.contains("POST /pedidos/form"), todas.toString());
        assertTrue(todas.contains("GET /api/pedido/estadisticas/anios"), todas.toString());
        assertTrue(todas.contains("GET /listar"), todas.toString());
        assertTrue(todas.contains("GET /"), todas.toString());
        assertTrue(todas.contains("PATCH /api/workshop/checklist-items/1"), todas.toString());
        assertTrue(todas.contains("POST /verify_2fa/reenviar"), todas.toString());
    }
}
