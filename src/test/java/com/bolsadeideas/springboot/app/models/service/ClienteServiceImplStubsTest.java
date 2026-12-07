package com.bolsadeideas.springboot.app.models.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** P-116: los métodos sin implementar de ClienteServiceImpl no ocultan su estado. */
class ClienteServiceImplStubsTest {

    @Test
    @SuppressWarnings("deprecation")
    void countSigueDevolviendoNull() {
        assertNull(new ClienteServiceImpl().count());
    }

    @Test
    @SuppressWarnings("deprecation")
    void findByEnviadoSSLanzaUnsupported() {
        assertThrows(UnsupportedOperationException.class,
                () -> new ClienteServiceImpl().findByClienteAndProveedorAndLugarAndEnviadoSS("a", "b", "c", null));
    }
}
