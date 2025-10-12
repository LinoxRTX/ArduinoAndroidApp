package com.example.arduino;

import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.TimeUnit;

public class MainActivity extends AppCompatActivity {

    // aqui se declaran las variables para los elementos visuales de la pantalla.
    // Son como "accesos directos" a los botones y textos que diseñamos en el XML.
    private Button btnIniciarPararVuelta;
    private RecyclerView recyclerViewRecorridos; // La tabla del historial.
    private TextView tvEstado, tvVelocidad, tvDistancia, tvDuracion;

    // aqui se declaran las variables para la lógica principal de la aplicación.
    private RecorridoAdapter recorridoAdapter; // El "puente" que conecta los datos con la tabla.
    private List<Recorrido> listaDeRecorridos; // La lista que guarda los datos del historial.
    private DatabaseReference databaseReference; // El objeto principal para hablar con nuestra base de datos en Firebase.

    // aqui se guardan los datos del recorrido que está sucediendo ahora mismo.
    private boolean isRecorridoActivo = false; // Nos dice si una vuelta está en curso o no.
    private long tiempoInicioMilisegundos = 0; // Guarda el momento exacto en que se inició la vuelta.
    private double velocidadActualKmh = 0.0;
    private double distanciaAcumuladaMetros = 0.0;
    private int contadorLecturasVelocidad = 0; // Para calcular la velocidad media al final.
    private double sumaTotalVelocidades = 0.0;

    // aqui se declaran herramientas para la simulación.
    private final Handler actualizadorUI = new Handler(Looper.getMainLooper()); // Un "ayudante" que puede ejecutar tareas repetitivas cada cierto tiempo.
    private final Random random = new Random(); // Para generar números aleatorios en la simulación.
    private static final int INTERVALO_ACTUALIZACION_MS = 1000; // Define que la pantalla se actualizará cada 1000 milisegundos (1 segundo).

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // aqui se ejecuta todo el código de configuración cuando la app se inicia.
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main); // Carga el diseño visual desde activity_main.xml.

        inicializarVistas(); // Conecta las variables con los elementos visuales.
        databaseReference = FirebaseDatabase.getInstance("https://arduino-10d91-default-rtdb.firebaseio.com").getReference("recorridos"); // Establece la conexión con Firebase.
        configurarRecyclerView(); // Prepara la tabla del historial.

        // aqui se le dice al botón qué hacer cuando el usuario le hace clic.
        btnIniciarPararVuelta.setOnClickListener(v -> {
            if (!isRecorridoActivo) {
                iniciarVuelta(); // Si no hay una vuelta activa, la inicia.
            } else {
                pararYGuardarVuelta(); // Si ya hay una vuelta activa, la detiene y guarda.
            }
        });

        escucharCambiosEnFirebase(); // Pone a la app a "escuchar" si hay datos nuevos en la nube.
    }

    private void inicializarVistas() {
        // aqui se conectan las variables del código con los botones y textos del diseño usando su ID.
        btnIniciarPararVuelta = findViewById(R.id.btnIniciarPararVuelta);
        recyclerViewRecorridos = findViewById(R.id.rvRecorridos);
        tvEstado = findViewById(R.id.tvEstado);
        tvVelocidad = findViewById(R.id.tvVelocidad);
        tvDistancia = findViewById(R.id.tvDistancia);
        tvDuracion = findViewById(R.id.tvDuracion);
    }

    private void configurarRecyclerView() {
        // aqui se prepara la tabla (RecyclerView) para que esté lista para mostrar el historial.
        listaDeRecorridos = new ArrayList<>(); // Crea una lista vacía para los datos.
        recorridoAdapter = new RecorridoAdapter(listaDeRecorridos); // Crea el "puente" y le pasa la lista.
        recyclerViewRecorridos.setLayoutManager(new LinearLayoutManager(this)); // Le dice a la tabla que muestre las filas una debajo de la otra.
        recyclerViewRecorridos.setAdapter(recorridoAdapter); // Conecta la tabla con el "puente".
    }

    private void escucharCambiosEnFirebase() {
        // aqui la app se queda escuchando si hay datos nuevos en Firebase para actualizar la tabla.
        // Se ejecuta una vez al inicio y luego cada vez que algo cambia en la base de datos.
        databaseReference.orderByKey().addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                listaDeRecorridos.clear(); // Borra la lista local para no duplicar los datos.
                for (DataSnapshot snapshot : dataSnapshot.getChildren()) {
                    Recorrido recorrido = snapshot.getValue(Recorrido.class); // Convierte los datos de Firebase a un objeto Recorrido.
                    if (recorrido != null) {
                        listaDeRecorridos.add(0, recorrido); // Añade el recorrido al principio de la lista para que el más nuevo salga primero.
                    }
                }
                recorridoAdapter.notifyDataSetChanged(); // Avisa a la tabla que tiene nuevos datos y debe redibujarse.
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                // aqui se ejecuta si hay un error de conexión o permisos.
                tvEstado.setText("Error al cargar datos.");
                tvEstado.setTextColor(Color.RED);
            }
        });
    }

    private void iniciarVuelta() {
        // aqui funciona la lógica cuando se presiona el botón "Iniciar Vuelta".
        isRecorridoActivo = true; // Cambia el estado para indicar que la vuelta está en curso.
        btnIniciarPararVuelta.setText("Parar y Guardar Vuelta");
        btnIniciarPararVuelta.setBackgroundColor(Color.parseColor("#D32F2F")); // Cambia el color del botón a rojo.
        tvEstado.setText("Recorrido en progreso...");
        tvEstado.setTextColor(Color.DKGRAY);

        // aqui se reinician todos los contadores a cero para empezar la nueva vuelta.
        distanciaAcumuladaMetros = 0.0;
        sumaTotalVelocidades = 0.0;
        contadorLecturasVelocidad = 0;
        tiempoInicioMilisegundos = System.currentTimeMillis(); // Guarda la hora exacta del inicio.

        actualizadorUI.post(actualizadorDeDatos); // Inicia el ciclo de actualización de datos.
    }

    private final Runnable actualizadorDeDatos = new Runnable() {
        @Override
        public void run() {
            // aqui se simulan los datos del Arduino cada segundo.
            if (!isRecorridoActivo) return; // Si la vuelta se detuvo, este código deja de ejecutarse.

            // AQUI es donde se leerían los datos reales del Arduino. Por ahora, se inventan.
            velocidadActualKmh = 15 + random.nextDouble() * 10; // Genera una velocidad aleatoria entre 15 y 25.
            double metrosPorSegundo = velocidadActualKmh * 1000 / 3600;
            distanciaAcumuladaMetros += metrosPorSegundo; // Suma la distancia recorrida en el último segundo.

            sumaTotalVelocidades += velocidadActualKmh;
            contadorLecturasVelocidad++;

            // aqui se calcula el tiempo transcurrido y se le da el formato HH:MM:SS.
            long millisTranscurridos = System.currentTimeMillis() - tiempoInicioMilisegundos;
            long horas = TimeUnit.MILLISECONDS.toHours(millisTranscurridos);
            long minutos = TimeUnit.MILLISECONDS.toMinutes(millisTranscurridos) % 60;
            long segundos = TimeUnit.MILLISECONDS.toSeconds(millisTranscurridos) % 60;
            String tiempoFormateado = String.format(Locale.US, "%02d:%02d:%02d", horas, minutos, segundos);

            // aqui se actualizan los textos en la pantalla con los nuevos valores.
            tvVelocidad.setText(String.format(Locale.US, "%.1f km/h", velocidadActualKmh));
            tvDistancia.setText(String.format(Locale.US, "%.0f m", distanciaAcumuladaMetros));
            tvDuracion.setText(tiempoFormateado);

            // aqui se le dice al sistema que vuelva a ejecutar este mismo bloque en 1 segundo.
            actualizadorUI.postDelayed(this, INTERVALO_ACTUALIZACION_MS);
        }
    };

    private void pararYGuardarVuelta() {
        // aqui funciona la lógica cuando se presiona "Parar y Guardar Vuelta".
        isRecorridoActivo = false; // Detiene el estado activo.
        actualizadorUI.removeCallbacks(actualizadorDeDatos); // Detiene el ciclo de actualizaciones.
        btnIniciarPararVuelta.setText("Iniciar Vuelta");
        btnIniciarPararVuelta.setBackgroundColor(Color.parseColor("#388E3C")); // Cambia el color del botón a verde.
        tvEstado.setText("Generando ID y guardando...");

        // aqui se busca el último ID en Firebase para crear el siguiente de forma incremental.
        Query ultimaVueltaQuery = databaseReference.orderByKey().limitToLast(1); // Pide solo el último registro.
        ultimaVueltaQuery.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                String nuevoId;
                if (dataSnapshot.exists()) {
                    // Si ya hay datos, toma el último ID, lo convierte a número y le suma 1.
                    String ultimoId = dataSnapshot.getChildren().iterator().next().getKey();
                    int siguienteNumeroId = Integer.parseInt(ultimoId) + 1;
                    nuevoId = String.format(Locale.US, "%06d", siguienteNumeroId); // Lo formatea para que tenga 6 dígitos (ej: 000002).
                } else {
                    // Si no hay datos, este es el primer recorrido.
                    nuevoId = "000001";
                }
                guardarDatosDeVuelta(nuevoId); // Llama al método que guarda todo en Firebase.
            }

            @Override
            public void onCancelled(@NonNull DatabaseError databaseError) {
                tvEstado.setText("Error al generar ID.");
                tvEstado.setTextColor(Color.RED);
            }
        });
    }

    private void guardarDatosDeVuelta(String recorridoId) {
        // aqui se calculan los datos finales y se guardan en Firebase.
        long duracionSegundos = TimeUnit.MILLISECONDS.toSeconds(System.currentTimeMillis() - tiempoInicioMilisegundos);
        double velocidadMediaKmh = (contadorLecturasVelocidad > 0) ? sumaTotalVelocidades / contadorLecturasVelocidad : 0.0; // Calcula el promedio.

        // aqui se crea el objeto Recorrido con todos los datos finales.
        Recorrido nuevoRecorrido = new Recorrido(recorridoId, distanciaAcumuladaMetros, velocidadMediaKmh, duracionSegundos);

        // aqui se sube el objeto a Firebase usando el ID incremental.
        databaseReference.child(recorridoId).setValue(nuevoRecorrido)
                .addOnSuccessListener(aVoid -> {
                    // aqui se ejecuta si los datos se guardaron con éxito.
                    tvEstado.setText("¡Vuelta " + recorridoId + " guardada!");
                    tvEstado.setTextColor(Color.parseColor("#388E3C"));
                })
                .addOnFailureListener(e -> {
                    // aqui se ejecuta si hubo un error al guardar.
                    tvEstado.setText("Error al guardar la vuelta.");
                    tvEstado.setTextColor(Color.RED);
                });

        tiempoInicioMilisegundos = 0; // Reinicia el temporizador.
    }
}