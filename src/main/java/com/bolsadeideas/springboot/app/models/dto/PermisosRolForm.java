package com.bolsadeideas.springboot.app.models.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * P-134 fase 2b: datos del POST de {@code /superadmin/roles/{id}/permisos}. No enlaza entidades: cada fila
 * trae el código de la sección ({@code filas[i].seccion}) y sus casillas; una casilla no marcada no se envía
 * y llega como {@code null} (= {@code false}). Los códigos desconocidos los ignora el controlador.
 */
public class PermisosRolForm {

    private List<FilaPermisoForm> filas = new ArrayList<>();

    public List<FilaPermisoForm> getFilas() {
        return filas;
    }

    public void setFilas(List<FilaPermisoForm> filas) {
        this.filas = filas;
    }

    /** Una fila del formulario (una sección). */
    public static class FilaPermisoForm {
        private String seccion;
        private Boolean ver;
        private Boolean crear;
        private Boolean modificar;

        public String getSeccion() {
            return seccion;
        }

        public void setSeccion(String seccion) {
            this.seccion = seccion;
        }

        public Boolean getVer() {
            return ver;
        }

        public void setVer(Boolean ver) {
            this.ver = ver;
        }

        public Boolean getCrear() {
            return crear;
        }

        public void setCrear(Boolean crear) {
            this.crear = crear;
        }

        public Boolean getModificar() {
            return modificar;
        }

        public void setModificar(Boolean modificar) {
            this.modificar = modificar;
        }
    }
}
