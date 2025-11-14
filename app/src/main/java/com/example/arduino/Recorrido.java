package com.example.arduino;

// Es la plantilla de datos (POJO) para Firebase.
public class Recorrido {

    // Variables (deben coincidir con Firebase)
    private String id;
    private double distanciaMetros;
    private double velocidadMediaKmh;
    private long duracionSegundos;

    // Constructor vacío (Requerido por Firebase)
    public Recorrido() {
    }

    // Constructor para crear nuevos recorridos en la app
    public Recorrido(String id, double distanciaMetros, double velocidadMediaKmh, long duracionSegundos) {
        this.id = id;
        this.distanciaMetros = distanciaMetros;
        this.velocidadMediaKmh = velocidadMediaKmh;
        this.duracionSegundos = duracionSegundos;
    }

    // --- Getters y Setters (Requeridos por Firebase) ---
    public String getId() {
        return id;
    }
    public void setId(String id) {
        this.id = id;
    }

    public double getDistanciaMetros() {
        return distanciaMetros;
    }
    public void setDistanciaMetros(double distanciaMetros) {
        this.distanciaMetros = distanciaMetros;
    }

    public double getVelocidadMediaKmh() {
        return velocidadMediaKmh;
    }
    public void setVelocidadMediaKmh(double velocidadMediaKmh) {
        this.velocidadMediaKmh = velocidadMediaKmh;
    }

    public long getDuracionSegundos() {
        return duracionSegundos;
    }
    public void setDuracionSegundos(long duracionSegundos) {
        this.duracionSegundos = duracionSegundos;
    }
}