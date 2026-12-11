package com.bolsadeideas.springboot.app.models.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CloudinaryServiceTransformarTest {

    @Test
    void insertaTrasUpload() {
        assertEquals("https://res.cloudinary.com/x/image/upload/c_fill,w_200/v1/tienda/1/2/a.jpg",
                CloudinaryService.transformar("https://res.cloudinary.com/x/image/upload/v1/tienda/1/2/a.jpg", "c_fill,w_200"));
    }

    @Test
    void urlAjenaONulaSeDejaIgual() {
        assertEquals("https://otro.com/a.jpg", CloudinaryService.transformar("https://otro.com/a.jpg", "c_fill"));
        assertEquals("https://otro.com/upload/a.jpg", CloudinaryService.transformar("https://otro.com/upload/a.jpg", "c_fill"));
        assertNull(CloudinaryService.transformar(null, "c_fill"));
    }
}
