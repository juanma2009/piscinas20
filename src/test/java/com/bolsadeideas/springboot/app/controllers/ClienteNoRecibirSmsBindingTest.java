package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.Cliente;
import org.junit.jupiter.api.Test;
import org.springframework.beans.MutablePropertyValues;
import org.springframework.web.bind.WebDataBinder;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-126 fase 2 (criterio 28): ClienteController.guardar enlaza @Valid Cliente desde el formulario.
 * El th:field de checkbox envía "noRecibirSms=true" si está marcada y siempre el oculto "_noRecibirSms",
 * así que al desmarcar queda en false (también sobre el cliente de @SessionAttributes en una edición).
 */
class ClienteNoRecibirSmsBindingTest {

    private static void bind(Cliente c, MutablePropertyValues valores) {
        new WebDataBinder(c, "cliente").bind(valores);
    }

    @Test
    void casillaMarcadaQuedaEnTrue() {
        Cliente c = new Cliente();
        MutablePropertyValues v = new MutablePropertyValues();
        v.add("noRecibirSms", "true");
        v.add("_noRecibirSms", "on");
        bind(c, v);
        assertTrue(c.isNoRecibirSms());
    }

    @Test
    void desmarcarEnUnaEdicionQuedaEnFalse() {
        Cliente enSesion = new Cliente();
        enSesion.setNoRecibirSms(true);
        MutablePropertyValues v = new MutablePropertyValues();
        v.add("nombre", "Ana");
        v.add("_noRecibirSms", "on");
        bind(enSesion, v);
        assertFalse(enSesion.isNoRecibirSms());
    }

    @Test
    void sinTocarLaCasillaUnClienteNuevoQuedaEnFalse() {
        Cliente c = new Cliente();
        MutablePropertyValues v = new MutablePropertyValues();
        v.add("nombre", "Ana");
        bind(c, v);
        assertFalse(c.isNoRecibirSms());
    }
}
