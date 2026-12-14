package com.bolsadeideas.springboot.app.controllers;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * P-180: versión desplegada, pública y sin datos sensibles. Solo devuelve el
 * commit de Git de la versión activa (el repositorio es público), para que la
 * prueba automática tras cada despliegue compruebe que el commit desplegado es
 * el activo. El commit sale de HEROKU_SLUG_COMMIT (metadatos del dyno de
 * Heroku) o SOURCE_VERSION; si no hay o no tiene forma de hash, «desconocido».
 */
@RestController
public class VersionController {

    private static final Pattern HASH = Pattern.compile("[0-9a-f]{7,40}");
    static final String DESCONOCIDO = "desconocido";

    private final String commit;

    public VersionController(@Value("${HEROKU_SLUG_COMMIT:${SOURCE_VERSION:}}") String commit) {
        String c = commit == null ? "" : commit.trim().toLowerCase(Locale.ROOT);
        this.commit = HASH.matcher(c).matches() ? c : DESCONOCIDO;
    }

    @GetMapping(value = "/version", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, String>> version() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Collections.singletonMap("commit", commit));
    }
}
