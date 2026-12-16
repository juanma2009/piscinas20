package com.bolsadeideas.springboot.app.models.dto;

import com.bolsadeideas.springboot.app.models.entity.SeccionApp;

import java.util.Objects;

/**
 * P-134 fase 2b: casillas de un rol en una sección para la pantalla de permisos (solo lectura).
 * Los valores ya vienen normalizados (crear o modificar implican ver; Panel solo ver; en las
 * secciones "Ver y crear / modificar", crear y modificar iguales).
 */
public final class FilaPermiso {

    private final SeccionApp seccion;
    private final boolean ver;
    private final boolean crear;
    private final boolean modificar;

    public FilaPermiso(SeccionApp seccion, boolean ver, boolean crear, boolean modificar) {
        this.seccion = Objects.requireNonNull(seccion, "seccion");
        this.ver = ver;
        this.crear = crear;
        this.modificar = modificar;
    }

    public SeccionApp getSeccion() {
        return seccion;
    }

    /** Código de la sección (valor de {@code filas[i].seccion} en el formulario). */
    public String getCodigo() {
        return seccion.name();
    }

    public boolean isVer() {
        return ver;
    }

    public boolean isCrear() {
        return crear;
    }

    public boolean isModificar() {
        return modificar;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof FilaPermiso)) return false;
        FilaPermiso otra = (FilaPermiso) o;
        return seccion == otra.seccion && ver == otra.ver && crear == otra.crear && modificar == otra.modificar;
    }

    @Override
    public int hashCode() {
        return Objects.hash(seccion, ver, crear, modificar);
    }

    @Override
    public String toString() {
        return "FilaPermiso{" + seccion + ", ver=" + ver + ", crear=" + crear + ", modificar=" + modificar + "}";
    }
}
