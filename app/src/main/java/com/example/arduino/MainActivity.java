package com.example.arduino;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.location.Address;
import android.location.Geocoder;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.widget.Button;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    // Vistas
    private Button btnIniciarPararVuelta;
    private Button btnAbrirMapa;
    private RecyclerView recyclerViewRecorridos;
    private TextView tvEstado, tvVelocidad, tvDistancia, tvDuracion;
    private TextView tvFooterUbicacion;

    // Lógica
    private RecorridoAdapter recorridoAdapter;
    private List<Recorrido> listaDeRecorridos;
    private DatabaseReference databaseReference;

    // GPS
    private FusedLocationProviderClient fusedLocationClient;
    // Lanzador de permisos (¡ahora pedirá GPS y Bluetooth!)
    private ActivityResultLauncher<String[]> requestPermissionLauncher; // ¡Cambiado a String Array!

    // Estado del recorrido
    private boolean isVueltaActiva = false; // Solo para el botón

    // Últimos datos recibidos (para guardar en Firebase)
    private String ultimaDistanciaStr = "0 m";

    // Receptor de datos del CiclismoService
    private BroadcastReceiver actualizacionReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent != null && intent.getAction().equals(CiclismoService.ACTION_UPDATE)) {

                // Actualiza Velocidad y Distancia (que siempre llegan)
                tvVelocidad.setText(intent.getStringExtra(CiclismoService.EXTRA_VELOCIDAD));
                ultimaDistanciaStr = intent.getStringExtra(CiclismoService.EXTRA_DISTANCIA);
                tvDistancia.setText(ultimaDistanciaStr);

                // Actualiza el cronómetro de Vuelta
                tvDuracion.setText(intent.getStringExtra(CiclismoService.EXTRA_TIEMPO_VUELTA));

                // Actualiza estado de Bluetooth (opcional)
                boolean conectado = intent.getBooleanExtra(CiclismoService.EXTRA_BT_STATUS, false);
                if (!conectado) {
                    tvEstado.setText("Buscando ESP32...");
                    tvEstado.setTextColor(Color.DKGRAY);
                } else {
                    // Si está conectado y la vuelta no está activa
                    if (!isVueltaActiva) {
                        tvEstado.setText("Conectado. Listo para iniciar.");
                        tvEstado.setTextColor(Color.parseColor("#388E3C"));
                    }
                }
            }
        }
    };


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        inicializarVistas();

        // --- INICIO DE CONFIGURACIÓN DE PERMISOS (GPS + BLUETOOTH) ---
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        // Prepara el popup para pedir AMBOS permisos
        requestPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(), // ¡Cambiado!
                permissions -> {
                    // Revisa permiso de GPS
                    if (Boolean.TRUE.equals(permissions.get(Manifest.permission.ACCESS_FINE_LOCATION))) {
                        Log.d("MainActivity", "Permiso GPS OK.");
                        getLocation();
                    } else {
                        Log.d("MainActivity", "Permiso GPS denegado.");
                        tvFooterUbicacion.setText("Ubicación denegada.");
                    }

                    // Revisa permiso de Bluetooth
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        if (Boolean.TRUE.equals(permissions.get(Manifest.permission.BLUETOOTH_CONNECT))) {
                            Log.d("MainActivity", "Permiso Bluetooth OK.");
                            iniciarServicioPrincipal(); // ¡Solo inicia el servicio si hay permiso!
                        } else {
                            Log.d("MainActivity", "Permiso Bluetooth denegado.");
                            tvEstado.setText("Bluetooth denegado.");
                        }
                    }
                }
        );
        checkAndRequestPermissions(); // Llama al nuevo método
        // --- FIN DE CONFIGURACIÓN DE PERMISOS ---


        databaseReference = FirebaseDatabase.getInstance("https://arduino-10d91-default-rtdb.firebaseio.com").getReference("recorridos");
        configurarRecyclerView();

        // Lógica del botón Iniciar/Parar Vuelta (Cronómetro)
        btnIniciarPararVuelta.setOnClickListener(v -> {
            if (!isVueltaActiva) {
                iniciarVuelta();
            } else {
                pararYGuardarVuelta();
            }
        });

        // Lógica del botón para abrir el mapa
        btnAbrirMapa.setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, MapActivity.class);
            startActivity(intent);
        });

        escucharCambiosEnFirebase();

        // Si no es Android 12+, el permiso de BT no es necesario en runtime
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            iniciarServicioPrincipal();
        }
    }

    // Se suscribe al Service
    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(CiclismoService.ACTION_UPDATE);
        LocalBroadcastManager.getInstance(this).registerReceiver(actualizacionReceiver, filter);
        Log.d("MainActivity", "Receiver registrado.");
    }

    // Se des-suscribe del Service
    @Override
    protected void onPause() {
        super.onPause();
        LocalBroadcastManager.getInstance(this).unregisterReceiver(actualizacionReceiver);
        Log.d("MainActivity", "Receiver des-registrado.");
    }

    // Al cerrar la app, detiene el servicio
    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopService(new Intent(this, CiclismoService.class));
        Log.d("MainActivity", "Servicio detenido desde onDestroy.");
    }

    private void inicializarVistas() {
        btnIniciarPararVuelta = findViewById(R.id.btnIniciarPararVuelta);
        btnAbrirMapa = findViewById(R.id.btnAbrirMapa);
        recyclerViewRecorridos = findViewById(R.id.rvRecorridos);
        tvEstado = findViewById(R.id.tvEstado);
        tvVelocidad = findViewById(R.id.tvVelocidad);
        tvDistancia = findViewById(R.id.tvDistancia);
        tvDuracion = findViewById(R.id.tvDuracion);
        tvFooterUbicacion = findViewById(R.id.tvFooterUbicacion);
    }

    // Inicia el servicio de fondo
    private void iniciarServicioPrincipal() {
        Intent serviceIntent = new Intent(this, CiclismoService.class);
        startService(serviceIntent);
        Log.d("MainActivity", "Servicio Principal iniciado.");
    }

    private void configurarRecyclerView() {
        // (Sin cambios)
        listaDeRecorridos = new ArrayList<>();
        recorridoAdapter = new RecorridoAdapter(listaDeRecorridos);
        recyclerViewRecorridos.setLayoutManager(new LinearLayoutManager(this));
        recyclerViewRecorridos.setAdapter(recorridoAdapter);
    }

    private void escucharCambiosEnFirebase() {
        // (Sin cambios)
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

    // Ahora SÓLO controla el cronómetro de vuelta
    private void iniciarVuelta() {
        isVueltaActiva = true;
        btnIniciarPararVuelta.setText("Parar y Guardar Vuelta");
        btnIniciarPararVuelta.setBackgroundColor(Color.parseColor("#D32F2F"));
        tvEstado.setText("Recorrido en progreso...");
        tvEstado.setTextColor(Color.DKGRAY);

        // Le dice al Service que inicie el crono de vuelta
        Intent serviceIntent = new Intent(this, CiclismoService.class);
        serviceIntent.setAction(CiclismoService.ACTION_START_LAP_TIMER);
        startService(serviceIntent);
        Log.d("MainActivity", "Comando START_LAP_TIMER enviado.");
    }


    private void pararYGuardarVuelta() {
        isVueltaActiva = false;

        // Le dice al Service que pare el crono de vuelta
        Intent serviceIntent = new Intent(this, CiclismoService.class);
        serviceIntent.setAction(CiclismoService.ACTION_STOP_LAP_TIMER);
        startService(serviceIntent);
        Log.d("MainActivity", "Comando STOP_LAP_TIMER enviado.");

        btnIniciarPararVuelta.setText("Iniciar Vuelta");
        btnIniciarPararVuelta.setBackgroundColor(Color.parseColor("#388E3C"));
        tvEstado.setText("Generando ID y guardando...");

        // (Lógica de guardado en Firebase - Sin cambios)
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
        // Obtiene los datos finales desde el Service
        double distanciaFinal;
        try {
            distanciaFinal = Double.parseDouble(ultimaDistanciaStr.replace(" m", ""));
        } catch (NumberFormatException e) {
            distanciaFinal = 0.0;
        }

        long duracionSegundos = CiclismoService.getSegundosTranscurridos(); // Tiempo de la vuelta
        double velocidadMediaKmh = CiclismoService.getVelocidadMedia(); // Media total

        Recorrido nuevoRecorrido = new Recorrido(recorridoId, distanciaFinal, velocidadMediaKmh, duracionSegundos);

        databaseReference.child(recorridoId).setValue(nuevoRecorrido)
                .addOnSuccessListener(aVoid -> {
                    tvEstado.setText("¡Vuelta " + recorridoId + " guardada!");
                    tvEstado.setTextColor(Color.parseColor("#388E3C"));
                })
                .addOnFailureListener(e -> {
                    tvEstado.setText("Error al guardar la vuelta.");
                    tvEstado.setTextColor(Color.RED);
                });
    }

    // --- MÉTODOS DE PERMISOS (¡Actualizado!) ---

    private void checkAndRequestPermissions() {
        // Lista de permisos necesarios
        ArrayList<String> permissionsNeeded = new ArrayList<>();
        permissionsNeeded.add(Manifest.permission.ACCESS_FINE_LOCATION);

        // Android 12 (S) y superior necesitan permisos de Bluetooth en runtime
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissionsNeeded.add(Manifest.permission.BLUETOOTH_SCAN);
            permissionsNeeded.add(Manifest.permission.BLUETOOTH_CONNECT);
        }

        // Revisa cuáles ya están concedidos
        ArrayList<String> permissionsToRequest = new ArrayList<>();
        for (String perm : permissionsNeeded) {
            if (ContextCompat.checkSelfPermission(this, perm) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(perm);
            }
        }

        // Lanza el popup si faltan permisos
        if (!permissionsToRequest.isEmpty()) {
            requestPermissionLauncher.launch(permissionsToRequest.toArray(new String[0]));
        } else {
            // Si ya tenemos todos los permisos, continuamos
            Log.d("MainActivity", "Todos los permisos ya están concedidos.");
            getLocation();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                iniciarServicioPrincipal();
            }
        }
    }

    // --- MÉTODOS DE GPS ---
    // (Sin cambios, pero el Geocoder está mejorado)

    private void getLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
                ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            tvFooterUbicacion.setText("Error: Permiso no concedido.");
            return;
        }

        fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, new CancellationTokenSource().getToken())
                .addOnSuccessListener(this, location -> {
                    if (location != null) {
                        getCityName(location.getLatitude(), location.getLongitude());
                    } else {
                        tvFooterUbicacion.setText("No se pudo obtener ubicación.");
                    }
                })
                .addOnFailureListener(this, e -> {
                    tvFooterUbicacion.setText("Error al obtener ubicación.");
                });
    }

    private void getCityName(double latitude, double longitude) {
        if (!Geocoder.isPresent()) {
            Log.w("MainActivity", "Geocoder no disponible.");
            runOnUiThread(() -> tvFooterUbicacion.setText("Servicio de ubicación no disponible"));
            return;
        }

        new Thread(() -> {
            Geocoder geocoder = new Geocoder(this, Locale.getDefault());
            try {
                List<Address> addresses = geocoder.getFromLocation(latitude, longitude, 1);

                if (addresses != null && !addresses.isEmpty()) {
                    Address address = addresses.get(0);
                    String city = address.getLocality();
                    String country = address.getCountryName();
                    String locationText = (city != null) ? city + ", " + country : country;

                    runOnUiThread(() -> {
                        if (locationText != null && !locationText.isEmpty()) {
                            tvFooterUbicacion.setText(locationText);
                        } else {
                            tvFooterUbicacion.setText("Ubicación desconocida");
                        }
                    });
                } else {
                    runOnUiThread(() -> tvFooterUbicacion.setText("Ubicación desconocida"));
                }
            } catch (IOException e) {
                Log.e("MainActivity", "Error de Geocoder", e);
                runOnUiThread(() -> tvFooterUbicacion.setText("Error de red (ubicación)"));
            }
        }).start();
    }
}