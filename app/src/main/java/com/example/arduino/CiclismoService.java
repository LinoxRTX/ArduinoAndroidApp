package com.example.arduino;

import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import android.widget.Toast; // ¡Import para el Toast!

// --- IMPORTS DE BLUETOOTH CLÁSICO (SPP) ---
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.pm.PackageManager;
import androidx.core.app.ActivityCompat;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import android.Manifest;

public class CiclismoService extends Service {

    // --- Constantes de Comunicación (Broadcast) ---
    public static final String ACTION_UPDATE = "com.example.arduino.ACTION_UPDATE";
    public static final String EXTRA_TIEMPO_VUELTA = "extra_tiempo_vuelta_str";
    public static final String EXTRA_DISTANCIA = "extra_distancia_str";
    public static final String EXTRA_VELOCIDAD = "extra_velocidad_str";
    public static final String EXTRA_VELOCIDAD_MEDIA = "extra_velocidad_media_str";
    public static final String EXTRA_BT_STATUS = "extra_bt_status";

    // --- Comandos para el Service (desde las Activities) ---
    public static final String ACTION_START_LAP_TIMER = "ACTION_START_LAP_TIMER";
    public static final String ACTION_STOP_LAP_TIMER = "ACTION_STOP_LAP_TIMER";

    // --- LÓGICA DE BLUETOOTH CLÁSICO (SPP) ---
    private static final String NOMBRE_ESP32 = "ESP32_Ciclocomputador";
    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB"); // UUID Estándar SPP

    private BluetoothAdapter btAdapter = BluetoothAdapter.getDefaultAdapter();
    private BluetoothSocket btSocket = null;
    private InputStream btInputStream = null;
    private Thread btWorkerThread;
    private boolean isBtConnected = false;
    private StringBuilder sppReadBuffer = new StringBuilder();

    // --- Lógica del Ciclocomputador ---
    private final float PERIMETRO_RUEDA_M = 2.10f;
    private Handler handler = new Handler(Looper.getMainLooper()); // Handler para el Hilo Principal (UI)

    // --- ¡AQUÍ ESTÁ LA CORRECCIÓN! ---
    // Estas variables se marcan como 'volatile' porque se escriben en el
    // Hilo de Bluetooth (btWorkerThread) y se leen en el Hilo de la UI (runnableCalculador).
    private volatile long pulsosTotales = 0;
    private volatile double velocidadActualKmh = 0.0;
    // --- FIN DE LA CORRECCIÓN ---

    private double distanciaAcumuladaMetros = 0.0;
    private static double velocidadMediaKmh = 0.0;
    private long lecturasVelocidad = 0;
    private double sumaVelocidades = 0.0;
    private boolean isVueltaActiva = false;
    private long tiempoInicioVuelta = 0;
    private static long segundosVuelta = 0;


    // Bucle que se ejecuta en el Hilo UI cada segundo
    private Runnable runnableCalculador = new Runnable() {
        @Override
        public void run() {
            // 1. Lee las variables (volatile) de forma segura
            long pulsosAhora = pulsosTotales;
            double velocidadAhora = velocidadActualKmh;

            // 2. Calcula la distancia total
            distanciaAcumuladaMetros = pulsosAhora * PERIMETRO_RUEDA_M;

            // 3. Calcula la velocidad media
            if (velocidadAhora > 0) {
                sumaVelocidades += velocidadAhora;
                lecturasVelocidad++;
            }
            // Evita división por cero si solo hay una lectura
            velocidadMediaKmh = (lecturasVelocidad > 0) ? (sumaVelocidades / lecturasVelocidad) : 0.0;

            // 4. Calcula el tiempo de la vuelta (si está activa)
            if (isVueltaActiva) {
                segundosVuelta = (System.currentTimeMillis() - tiempoInicioVuelta) / 1000;
            }

            // 5. Envía la actualización a las Activities
            enviarActualizacionUI();

            // 6. Se vuelve a llamar a sí mismo 1 segundo después
            handler.postDelayed(this, 1000);
        }
    };

    // (onStartCommand - Sin cambios)
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getAction() != null) {
            String action = intent.getAction();
            Log.d("CiclismoService", "Comando recibido: " + action);
            if (action.equals(ACTION_START_LAP_TIMER)) {
                isVueltaActiva = true;
                tiempoInicioVuelta = System.currentTimeMillis();
                segundosVuelta = 0;
            } else if (action.equals(ACTION_STOP_LAP_TIMER)) {
                isVueltaActiva = false;
            }
        }
        return START_STICKY;
    }


    @Override
    public void onCreate() {
        super.onCreate();
        Log.d("CiclismoService", "Servicio Creado (Bluetooth Clásico).");
        handler.post(runnableCalculador); // Inicia el bucle de cálculos

        // Inicia el intento de conexión en un hilo separado
        new Thread(this::conectarBluetooth).start();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(runnableCalculador);
        desconectarBluetooth(); // Cierra la conexión BT
        Log.d("CiclismoService", "Servicio Destruido (Bluetooth Clásico).");
    }

    // (enviarActualizacionUI - Sin cambios)
    private void enviarActualizacionUI() {
        Intent intent = new Intent(ACTION_UPDATE);
        String tiempoVueltaStr = String.format(Locale.getDefault(), "%02d:%02d:%02d",
                segundosVuelta / 3600, (segundosVuelta % 3600) / 60, segundosVuelta % 60);

        // Usa las variables leídas al inicio del 'runnableCalculador'
        String velocidadStr = String.format(Locale.US, "%.1f km/h", velocidadActualKmh);
        String distanciaStr = String.format(Locale.US, "%.0f m", distanciaAcumuladaMetros);
        String velMediaStr = String.format(Locale.US, "%.1f km/h", velocidadMediaKmh);

        intent.putExtra(EXTRA_TIEMPO_VUELTA, tiempoVueltaStr);
        intent.putExtra(EXTRA_VELOCIDAD, velocidadStr);
        intent.putExtra(EXTRA_DISTANCIA, distanciaStr);
        intent.putExtra(EXTRA_VELOCIDAD_MEDIA, velMediaStr);
        intent.putExtra(EXTRA_BT_STATUS, isBtConnected);

        LocalBroadcastManager.getInstance(this).sendBroadcast(intent);
    }

    // ===============================================
    // --- LÓGICA DE BLUETOOTH CLÁSICO (SPP) ---
    // ===============================================

    private void conectarBluetooth() {
        if (btAdapter == null) {
            Log.e("CiclismoService", "Bluetooth no soportado");
            return;
        }

        try {
            // Revisa el permiso (necesario en Android 12+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                    Log.e("CiclismoService", "Falta permiso BLUETOOTH_CONNECT");
                    return;
                }
            }

            BluetoothDevice esp32 = null;
            // Obtiene la lista de dispositivos YA VINCULADOS (emparejados)
            Set<BluetoothDevice> pairedDevices = btAdapter.getBondedDevices();

            if (pairedDevices.size() > 0) {
                for (BluetoothDevice device : pairedDevices) {
                    if (device.getName() != null && device.getName().equals(NOMBRE_ESP32)) {
                        esp32 = device;
                        break; // Encontramos nuestro dispositivo
                    }
                }
            }

            if (esp32 == null) {
                Log.e("CiclismoService", "Dispositivo '" + NOMBRE_ESP32 + "' no encontrado en la lista de vinculados.");
                Log.w("CiclismoService", "¡Recuerda vincularlo manualmente en los Ajustes de Bluetooth del teléfono!");
                return;
            }

            Log.d("CiclismoService", "Dispositivo encontrado. Conectando a " + esp32.getName());
            btSocket = esp32.createRfcommSocketToServiceRecord(SPP_UUID);
            btSocket.connect(); // Esta es una llamada bloqueante
            btInputStream = btSocket.getInputStream();
            isBtConnected = true;
            Log.d("CiclismoService", "¡Bluetooth Clásico Conectado!");

            // --- ¡TOAST DE ÉXITO! ---
            // Usamos el 'handler' del Hilo Principal para mostrar el Toast
            handler.post(() -> Toast.makeText(getApplicationContext(), "¡Sensor Conectado!", Toast.LENGTH_LONG).show());

            // Inicia el hilo que escucha los datos
            iniciarEscuchaBluetooth();

        } catch (IOException e) {
            Log.e("CiclismoService", "Error al conectar Bluetooth: " + e.getMessage());
            isBtConnected = false;
            try {
                if (btSocket != null) btSocket.close();
            } catch (IOException ioException) { /* ignorar */ }
        } catch (SecurityException se) {
            Log.e("CiclismoService", "SecurityException. ¿Permisos de BT concedidos?", se);
        }
    }

    // Este es el Hilo 1 (Bluetooth)
    private void iniciarEscuchaBluetooth() {
        btWorkerThread = new Thread(() -> {
            byte[] buffer = new byte[1024];
            int bytes;

            while (!Thread.currentThread().isInterrupted() && isBtConnected) {
                try {
                    bytes = btInputStream.read(buffer);
                    String read = new String(buffer, 0, bytes, StandardCharsets.UTF_8);

                    Log.d("CiclismoService_DEBUG", "DATO CRUDO RECIBIDO: " + read);

                    sppReadBuffer.append(read);

                    int newlineIndex;
                    while ((newlineIndex = sppReadBuffer.indexOf("\n")) >= 0) {
                        String line = sppReadBuffer.substring(0, newlineIndex).trim();
                        sppReadBuffer.delete(0, newlineIndex + 1);

                        // Parsear: "P:1234,V:5.67"
                        try {
                            String[] parts = line.split(",");
                            if (parts.length == 2 && parts[0].startsWith("P:") && parts[1].startsWith("V:")) {
                                // --- Escritura Segura (volatile) ---
                                pulsosTotales = Long.parseLong(parts[0].substring(2));
                                velocidadActualKmh = Double.parseDouble(parts[1].substring(2));
                            }
                        } catch (Exception e) {
                            Log.w("CiclismoService", "Dato SPP malformado: " + line);
                        }
                    }

                } catch (IOException e) {
                    Log.e("CiclismoService", "Error al leer de Bluetooth. Desconectado.");
                    isBtConnected = false;
                    break;
                }
            }
        });
        btWorkerThread.start();
    }

    private void desconectarBluetooth() {
        if (btWorkerThread != null) {
            btWorkerThread.interrupt();
            btWorkerThread = null;
        }
        try {
            if (btInputStream != null) btInputStream.close();
            if (btSocket != null) btSocket.close();
        } catch (IOException e) {
            /* ignorar */
        }
        isBtConnected = false;
        Log.d("CiclismoService", "Bluetooth Clásico Desconectado.");
    }


    // (Métodos para guardar - Sin cambios)
    public static long getSegundosTranscurridos() {
        return segundosVuelta;
    }
    public static double getVelocidadMedia() {
        return velocidadMediaKmh;
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}