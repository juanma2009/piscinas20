package com.bolsadeideas.springboot.app.models.dto.tiendaonline;

/** Foto de joya para el navegador (sin public_id ni empresa). */
public record FotoJoyaDto(Long id, String url, String miniatura, boolean principal, int orden) { }
