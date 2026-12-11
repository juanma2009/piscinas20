package com.bolsadeideas.springboot.app.models.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * P-130: modelo del informe de inventario (valorado y stock bajo). Lo rellena
 * {@code InformeInventarioService} y lo pinta {@code InformeInventarioPdfService} sin acceder a la BD.
 * Los subtotales por material vienen de la BD (SUM/GROUP BY); el total general es su suma.
 */
@Getter
@Setter
public class InformeInventario {

    private LocalDateTime fechaHora;
    private Long empresaId;
    private String empresaNombre;
    private String empresaCif;
    private String empresaDireccion;
    private byte[] logo;
    private String usuario;

    private boolean valorado;
    private boolean stockBajo;
    private boolean porGramo;

    /** Grupos por material en el orden ORO, PLATA, PLATINO, OTRO, resto alfabético y "Sin clasificar". */
    private List<Grupo> grupos = new ArrayList<>();
    private List<Linea> lineasStockBajo = new ArrayList<>();

    private long numLineasValoradas;
    private double valorTotal;
    private double valorPorGramoTotal;
    private long sinPrecioPorGramoTotal;
    private double gramosTotal;
    private double unidadesTotal;
    private long sinClasificar;
    /** Hay líneas en ML (se suman con las unidades; nota al pie). */
    private boolean hayMl;

    /** Más del 50 % de las líneas valoradas sin material. */
    public boolean isMayoriaSinClasificar() {
        return numLineasValoradas > 0 && sinClasificar * 2 > numLineasValoradas;
    }

    @Getter
    @Setter
    public static class Grupo {
        /** Material normalizado ("" = sin clasificar). */
        private String clave;
        private String etiqueta;
        private List<Linea> lineas = new ArrayList<>();
        private long numProductos;
        private double gramos;
        private double unidades;
        private double valorCompra;
        private double valorPorGramo;
        private long sinPrecioPorGramo;
    }

    @Getter
    @Setter
    public static class Linea {
        private Long id;
        private String codigo;
        private String nombre;
        private String proveedor;
        private String unidadMedida;
        private double cantidad;
        /** Nulo = "Sin precio". */
        private Double precioCompra;
        private double valorCompra;
        private Double precioPorGramo;
        /** Nulo si no aplica (no es GR, sin precio por gramo o sin stock). */
        private Double valorPorGramo;

        public boolean isSinStock() {
            return cantidad <= 0;
        }

        public boolean isSinPrecio() {
            return precioCompra == null;
        }
    }
}
