package com.example.arduino;

// aqui se define la clase Recorrido. Model
// que nos dice qué información va a tener cada vuelta que guardemos.
public class Recorrido {

    // aqui se declaran las variables que guardarán los datos de cada recorrido.
    // Son 'private' para que solo se puedan modificar usando los métodos de esta clase.
    private String id; // El ID único del recorrido (ej: "000001").
    private double distanciaMetros; // La distancia total recorrida, en metros.
    private double velocidadMediaKmh; // La velocidad promedio, en kilómetros por hora.
    private long duracionSegundos; // La duración total del recorrido, en segundos.

    // aqui se define el constructor vacío.
    // Es OBLIGATORIO para que Firebase pueda tomar los datos de la nube
    // y convertirlos automáticamente a un objeto de tipo Recorrido.
    public Recorrido() {
    }

    // aqui se define el constructor principal.
    // Lo usamos en nuestro código (en MainActivity) para crear un nuevo objeto 'Recorrido'
    // con todos sus datos antes de guardarlo en la base de datos.
    public Recorrido(String id, double distanciaMetros, double velocidadMediaKmh, long duracionSegundos) {
        this.id = id;
        this.distanciaMetros = distanciaMetros;
        this.velocidadMediaKmh = velocidadMediaKmh;
        this.duracionSegundos = duracionSegundos;
    }

    //Getters y Setters
    //aqui empiezan los métodos públicos que Firebase necesita para poder acceder
    //a las variables privadas de arriba y así guardar (get) y leer (set) sus valores.

    public String getId() {
        return id; // Devuelve el ID.
    }
    public void setId(String id) {
        this.id = id; // Establece el ID.
    }

    public double getDistanciaMetros() {
        return distanciaMetros; // Devuelve la distancia.
    }
    public void setDistanciaMetros(double distanciaMetros) {
        this.distanciaMetros = distanciaMetros; // Establece la distancia.
    }

    public double getVelocidadMediaKmh() {
        return velocidadMediaKmh; // Devuelve la velocidad media.
    }
    public void setVelocidadMediaKmh(double velocidadMediaKmh) {
        this.velocidadMediaKmh = velocidadMediaKmh; // Establece la velocidad media.
    }

    public long getDuracionSegundos() {
        return duracionSegundos; // Devuelve la duración en segundos.
    }
    public void setDuracionSegundos(long duracionSegundos) {
        this.duracionSegundos = duracionSegundos; // Establece la duración en segundos.
    }
}