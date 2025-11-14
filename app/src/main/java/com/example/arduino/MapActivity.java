package com.example.arduino;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Looper; // NUEVO IMPORT
import android.util.Log;
import android.widget.Button;
import android.widget.TextView;

// Imports del Mapa
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.MarkerOptions;

// Imports de GPS
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback; // NUEVO IMPORT
import com.google.android.gms.location.LocationRequest; // NUEVO IMPORT
import com.google.android.gms.location.LocationResult; // NUEVO IMPORT
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority; // NUEVO IMPORT


// --- IMPORT CORREGIDO ---
// Import que faltaba para @NonNull
import androidx.annotation.NonNull;


public class MapActivity extends AppCompatActivity implements OnMapReadyCallback {

    private GoogleMap miMapa;
    private Button btnRegresar;

    // Vistas
    private TextView tvVelocidad, tvDistancia, tvDuracion;
    private TextView footerUbicacion; // Nota: este TextView no se usa en el código

    // Cliente de GPS
    private FusedLocationProviderClient fusedLocationClient;
    private LocationRequest locationRequest;
    private LocationCallback locationCallback;
    private boolean isCameraCentered = false; // Para centrar la cámara solo una vez

    // Constante para el permiso
    private static final int LOCATION_PERMISSION_REQUEST_CODE = 1;


    // Receptor del Service (Sin cambios)
    private BroadcastReceiver actualizacionReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent != null && intent.getAction().equals(CiclismoService.ACTION_UPDATE)) {

                String velocidadStr = intent.getStringExtra(CiclismoService.EXTRA_VELOCIDAD);
                String distanciaStr = intent.getStringExtra(CiclismoService.EXTRA_DISTANCIA);
                String tiempoStr = intent.getStringExtra(CiclismoService.EXTRA_TIEMPO_VUELTA); // Corregido

                if(tvVelocidad != null) tvVelocidad.setText(velocidadStr);
                if(tvDistancia != null) tvDistancia.setText(distanciaStr);
                if(tvDuracion != null) tvDuracion.setText(tiempoStr);
            }
        }
    };


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_map);

        // Inicializa el cliente de GPS
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        // Encontrar las vistas
        tvVelocidad = findViewById(R.id.tvVelocidad);
        tvDistancia = findViewById(R.id.tvDistancia);
        tvDuracion = findViewById(R.id.tvDuracion);
        footerUbicacion = findViewById(R.id.footerUbicacion);
        btnRegresar = findViewById(R.id.btnRegresar);

        // Cargar el fragmento del mapa
        SupportMapFragment mapFragment = (SupportMapFragment) getSupportFragmentManager()
                .findFragmentById(R.id.map);

        if (mapFragment != null) {
            mapFragment.getMapAsync(this);
        }

        // Botón Regresar
        btnRegresar.setOnClickListener(v -> finish());

        // --- NUEVO: Configurar la solicitud de ubicación ---
        crearSolicitudUbicacion();

        // --- NUEVO: Definir qué hacer cuando llega la ubicación ---
        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult locationResult) {
                if (locationResult == null) {
                    return;
                }
                // Obtiene la ubicación más reciente
                LatLng miPosicion = new LatLng(
                        locationResult.getLastLocation().getLatitude(),
                        locationResult.getLastLocation().getLongitude()
                );

                // Mueve la cámara a la nueva posición, PERO solo la primera vez
                if (!isCameraCentered) {
                    miMapa.moveCamera(CameraUpdateFactory.newLatLngZoom(miPosicion, 16f));
                    isCameraCentered = true; // Ya no centramos automáticamente
                }
            }
        };
    }

    // --- NUEVO: Método helper para configurar la solicitud de GPS ---
    private void crearSolicitudUbicacion() {
        locationRequest = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000) // 5 segundos
                .setWaitForAccurateLocation(true)
                .setMinUpdateIntervalMillis(2000) // 2 segundos
                .setMaxUpdateDelayMillis(10000) // 10 segundos
                .build();
    }

    // Suscripción al Service
    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(CiclismoService.ACTION_UPDATE);
        LocalBroadcastManager.getInstance(this).registerReceiver(actualizacionReceiver, filter);
        Log.d("MapActivity", "Receiver registrado.");

        // --- NUEVO: Inicia las actualizaciones de ubicación al volver a la app ---
        // (Solo si el mapa ya está listo y tenemos permiso)
        if (miMapa != null) {
            activarMiUbicacion();
        }
    }

    // Des-suscripción del Service
    @Override
    protected void onPause() {
        super.onPause();
        LocalBroadcastManager.getInstance(this).unregisterReceiver(actualizacionReceiver);
        Log.d("MapActivity", "Receiver des-registrado.");

        // --- NUEVO: Detiene las actualizaciones de ubicación para ahorrar batería ---
        fusedLocationClient.removeLocationUpdates(locationCallback);
        Log.d("MapActivity", "Actualizaciones de ubicación detenidas.");
    }

    // Se llama cuando el mapa está listo
    @Override
    public void onMapReady(GoogleMap googleMap) {
        miMapa = googleMap;

        // Llama al metodo para activar la ubicación
        activarMiUbicacion();
    }

    // Activa la capa de "mi ubicación" y centra la cámara
    // ¡SuppressLint es necesario para requestLocationUpdates con el check de permiso!
    @SuppressLint("MissingPermission")
    private void activarMiUbicacion() {
        // 1. Revisa si tenemos permiso
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {

            // 2. Si hay permiso, activa el "punto azul"
            miMapa.setMyLocationEnabled(true);
            isCameraCentered = false; // Permitir que se centre de nuevo

            // 3. --- MODIFICADO: Solicita actualizaciones en vivo ---
            fusedLocationClient.requestLocationUpdates(locationRequest,
                    locationCallback,
                    Looper.getMainLooper());

            // (Ya no usamos getLastLocation, porque el callback se encargará)

        } else {
            // 4. Si no hay permiso, lo pide
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION},
                    LOCATION_PERMISSION_REQUEST_CODE);

            // Como no hay permiso, dejamos el mapa en la ubicación de respaldo
            Log.w("MapActivity", "Permiso no concedido. Mostrando respaldo.");
            LatLng ubicacionRespaldo = new LatLng(19.4326, -99.1332);
            miMapa.addMarker(new MarkerOptions().position(ubicacionRespaldo).title("Ubicación de respaldo"));
            miMapa.moveCamera(CameraUpdateFactory.newLatLngZoom(ubicacionRespaldo, 12f));
        }
    }

    //Metodo Corregido (Añadido @Override)
    // Este metodo se llama después de que el usuario responde al popup de permisos
    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == LOCATION_PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // Si el usuario da permiso, vuelve a intentar activar la ubicación
                // (onResume() o onMapReady() se encargarán de llamarlo)
                Log.d("MapActivity", "Permiso concedido. Activando ubicación.");
                activarMiUbicacion();
            } else {
                Log.w("MapActivity", "Permiso de ubicación denegado en la pantalla del mapa.");
            }
        }
    }
}