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
import android.Manifest; // Para los permisos
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.util.Log;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import com.google.android.gms.location.FusedLocationProviderClient; // El cliente de GPS
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;
import java.io.IOException;

public class MainActivity extends AppCompatActivity {

    // aqui se declaran las variables para los elementos visuales de la pantalla.
    private Button btnIniciarPararVuelta;
    private RecyclerView recyclerViewRecorridos;
    private TextView tvEstado, tvVelocidad, tvDistancia, tvDuracion;
    private TextView tvFooterUbicacion; // <-- VARIABLE AGREGADA para el footer

    // aqui se declaran las variables para la lógica principal de la aplicación.
    private RecorridoAdapter recorridoAdapter;
    private List<Recorrido> listaDeRecorridos;
    private DatabaseReference databaseReference;

    // --- Variables de GPS que estamos agregando ---
    private FusedLocationProviderClient fusedLocationClient;
    private ActivityResultLauncher<String> requestPermissionLauncher;

    // aqui se guardan los datos del recorrido que está sucediendo ahora mismo.
    private boolean isRecorridoActivo = false;
    private long tiempoInicioMilisegundos = 0;
    private double velocidadActualKmh = 0.0;
    private double distanciaAcumuladaMetros = 0.0;
    private int contadorLecturasVelocidad = 0;
    private double sumaTotalVelocidades = 0.0;

    // aqui se declaran herramientas para la simulación (que ahora usaremos para el timer).
    private final Handler actualizadorUI = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private static final int INTERVALO_ACTUALIZACION_MS = 1000;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // aqui se ejecuta todo el codigo de configuración cuando la app se inicia.
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main); // Carga el diseño visual desde activity_main.xml.

        inicializarVistas(); // Conecta las variables con los elementos visuales.

        // --- INICIO DE CONFIGURACIÓN DE GPS ---
        // aqui se inicializa el cliente de GPS.
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        // aqui se prepara el lanzador que gestionará la respuesta del usuario al diálogo de permisos.
        requestPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                isGranted -> {
                    if (isGranted) {
                        Log.d("MainActivity", "Permiso de ubicación concedido.");
                        getLocation(); // Si el usuario da permiso, obtenemos la ubicación.
                    } else {
                        Log.d("MainActivity", "Permiso de ubicación denegado.");
                        tvFooterUbicacion.setText("Ubicación denegada.");
                    }
                }
        );

        // aqui se revisa si ya tenemos permiso; si no, lo pide.
        checkAndRequestLocationPermission();
        // --- FIN DE CONFIGURACIÓN DE GPS ---


        databaseReference = FirebaseDatabase.getInstance("https://arduino-10d91-default-rtdb.firebaseio.com").getReference("recorridos"); // Establece la conexión con Firebase.
        configurarRecyclerView(); // Prepara la tabla del historial.

        // aqui se le dice al botón qué hacer cuando el usuario le hace clic.
        btnIniciarPararVuelta.setOnClickListener(v -> {
            if (!isRecorridoActivo) {
                iniciarVuelta();
            } else {
                pararYGuardarVuelta();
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
        tvFooterUbicacion = findViewById(R.id.tvFooterUbicacion); // <-- LÍNEA AGREGADA
    }

    private void configurarRecyclerView() {
        // aqui se prepara la tabla (RecyclerView) para que esté lista para mostrar el historial.
        listaDeRecorridos = new ArrayList<>();
        recorridoAdapter = new RecorridoAdapter(listaDeRecorridos);
        recyclerViewRecorridos.setLayoutManager(new LinearLayoutManager(this));
        recyclerViewRecorridos.setAdapter(recorridoAdapter);
    }

    private void escucharCambiosEnFirebase() {
        // aqui la app se queda escuchando si hay datos nuevos en Firebase para actualizar la tabla.
        databaseReference.orderByKey().addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                listaDeRecorridos.clear();
                for (DataSnapshot snapshot : dataSnapshot.getChildren()) {
                    Recorrido recorrido = snapshot.getValue(Recorrido.class);
                    if (recorrido != null) {
                        listaDeRecorridos.add(0, recorrido);
                    }
                }
                recorridoAdapter.notifyDataSetChanged();
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                tvEstado.setText("Error al cargar datos.");
                tvEstado.setTextColor(Color.RED);
            }
        });
    }

    private void iniciarVuelta() {
        // aqui funciona la lógica cuando se presiona el botón "Iniciar Vuelta".
        isRecorridoActivo = true;
        btnIniciarPararVuelta.setText("Parar y Guardar Vuelta");
        btnIniciarPararVuelta.setBackgroundColor(Color.parseColor("#D32F2F"));
        tvEstado.setText("Recorrido en progreso...");
        tvEstado.setTextColor(Color.DKGRAY);
        distanciaAcumuladaMetros = 0.0;
        sumaTotalVelocidades = 0.0;
        contadorLecturasVelocidad = 0;
        tiempoInicioMilisegundos = System.currentTimeMillis();
        actualizadorUI.post(actualizadorDeDatos);
    }

    private final Runnable actualizadorDeDatos = new Runnable() {
        @Override
        public void run() {
            // aqui se simulan los datos del Arduino cada segundo.
            if (!isRecorridoActivo) return;

            // AQUI es donde se leerían los datos reales del Arduino. Por ahora, se inventan.
            velocidadActualKmh = 15 + random.nextDouble() * 10;
            double metrosPorSegundo = velocidadActualKmh * 1000 / 3600;
            distanciaAcumuladaMetros += metrosPorSegundo;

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
        isRecorridoActivo = false;
        actualizadorUI.removeCallbacks(actualizadorDeDatos);
        btnIniciarPararVuelta.setText("Iniciar Vuelta");
        btnIniciarPararVuelta.setBackgroundColor(Color.parseColor("#388E3C"));
        tvEstado.setText("Generando ID y guardando...");

        // aqui se busca el último ID en Firebase para crear el siguiente de forma incremental.
        Query ultimaVueltaQuery = databaseReference.orderByKey().limitToLast(1);
        ultimaVueltaQuery.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                String nuevoId;
                if (dataSnapshot.exists()) {
                    String ultimoId = dataSnapshot.getChildren().iterator().next().getKey();
                    int siguienteNumeroId = Integer.parseInt(ultimoId) + 1;
                    nuevoId = String.format(Locale.US, "%06d", siguienteNumeroId);
                } else {
                    nuevoId = "000001";
                }
                guardarDatosDeVuelta(nuevoId);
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
        double velocidadMediaKmh = (contadorLecturasVelocidad > 0) ? sumaTotalVelocidades / contadorLecturasVelocidad : 0.0;
        Recorrido nuevoRecorrido = new Recorrido(recorridoId, distanciaAcumuladaMetros, velocidadMediaKmh, duracionSegundos);
        databaseReference.child(recorridoId).setValue(nuevoRecorrido)
                .addOnSuccessListener(aVoid -> {
                    tvEstado.setText("¡Vuelta " + recorridoId + " guardada!");
                    tvEstado.setTextColor(Color.parseColor("#388E3C"));
                })
                .addOnFailureListener(e -> {
                    tvEstado.setText("Error al guardar la vuelta.");
                    tvEstado.setTextColor(Color.RED);
                });
        tiempoInicioMilisegundos = 0;
    }

    // ===================================================================
    // --- MÉTODOS DE GPS AGREGADOS ---
    // ===================================================================

    // aqui se verifica si la app tiene permiso; si no, lo pide.
    private void checkAndRequestLocationPermission() {
        String permission = android.Manifest.permission.ACCESS_FINE_LOCATION;
        if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) {
            getLocation();
        } else {
            requestPermissionLauncher.launch(permission);
        }
    }

    // aqui se obtiene la ubicación actual del GPS.
    private void getLocation() {
        // aqui se revisa de nuevo si tenemos permiso, por seguridad.
        if (ActivityCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
                ActivityCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            tvFooterUbicacion.setText("Error: Permiso no concedido.");
            return;
        }

        CancellationTokenSource cancellationTokenSource = new CancellationTokenSource();
        fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cancellationTokenSource.getToken())
                .addOnSuccessListener(this, location -> {
                    // aqui se ejecuta si el GPS encontró la ubicación.
                    if (location != null) {
                        Log.d("MainActivity", "Ubicación ACTUAL obtenida: " + location.getLatitude() + ", " + location.getLongitude());
                        getCityName(location.getLatitude(), location.getLongitude());
                    } else {
                        Log.w("MainActivity", "getCurrentLocation devolvió null.");
                        tvFooterUbicacion.setText("No se pudo obtener ubicación.");
                    }
                })
                .addOnFailureListener(this, e -> {
                    // aqui se ejecuta si hubo un error con el GPS.
                    Log.e("MainActivity", "Error al obtener ubicación actual", e);
                    tvFooterUbicacion.setText("Error al obtener ubicación.");
                });
    }

    // aqui se convierten las coordenadas (Latitud, Longitud) en un nombre de Ciudad y País.
    private void getCityName(double latitude, double longitude) {
        // esto debe correr en un hilo secundario para no bloquear la app.
        new Thread(() -> {
            Geocoder geocoder = new Geocoder(this, Locale.getDefault());
            try {
                List<Address> addresses = geocoder.getFromLocation(latitude, longitude, 1);
                if (addresses != null && !addresses.isEmpty()) {
                    Address address = addresses.get(0);
                    String city = address.getLocality();
                    String country = address.getCountryName();
                    String locationText = (city != null) ? city + ", " + country : country;

                    // aqui se actualiza el texto del footer en el hilo principal.
                    runOnUiThread(() -> {
                        if (locationText != null && !locationText.isEmpty()) {
                            tvFooterUbicacion.setText(locationText);
                        } else {
                            tvFooterUbicacion.setText("Ubicación desconocida");
                        }
                    });
                } else {
                    Log.w("MainActivity", "Geocoder no encontró direcciones.");
                    runOnUiThread(() -> tvFooterUbicacion.setText("Ubicación desconocida"));
                }
            } catch (IOException e) {
                Log.e("MainActivity", "Error de Geocoder", e);
                runOnUiThread(() -> tvFooterUbicacion.setText("Error de red de ubicación"));
            }
        }).start();
    }
}