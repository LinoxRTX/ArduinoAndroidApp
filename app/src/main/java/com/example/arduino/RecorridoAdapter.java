package com.example.arduino;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit; // Import para formatear el tiempo

// Esta clase es el "puente" (Adaptador) entre la lista de datos y la lista visual (RecyclerView)
public class RecorridoAdapter extends RecyclerView.Adapter<RecorridoAdapter.RecorridoViewHolder> {

    // La lista de datos que vamos a mostrar
    private List<Recorrido> listaDeRecorridos;

    // Constructor: recibe la lista de datos desde MainActivity
    public RecorridoAdapter(List<Recorrido> listaDeRecorridos) {
        this.listaDeRecorridos = listaDeRecorridos;
    }

    // Crea una nueva fila visual (layout) cuando es necesario
    @NonNull
    @Override
    public RecorridoViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // "Infla" (dibuja) el layout de la fila de tu XML: item_recorrido.xml
        View itemView = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_recorrido, parent, false);
        return new RecorridoViewHolder(itemView);
    }

    // Rellena la fila con los datos correctos
    @Override
    public void onBindViewHolder(@NonNull RecorridoViewHolder holder, int position) {
        // Obtiene el dato de la lista para esta posición
        Recorrido recorridoActual = listaDeRecorridos.get(position);

        // --- Asignación de datos basada en tu XML ---

        // ID
        holder.tvRecorridoId.setText("Vuelta #" + recorridoActual.getId());

        // Distancia (tu XML la quiere en km, no metros)
        holder.tvRecorridoDistancia.setText(String.format(Locale.getDefault(), "Distancia: %.2f km", recorridoActual.getDistanciaMetros() / 1000.0));

        // Velocidad Media
        holder.tvRecorridoVelocidad.setText(String.format(Locale.getDefault(), "Vel. Media: %.1f km/h", recorridoActual.getVelocidadMediaKmh()));

        // Duración (formateada como HH:MM:SS para consistencia)
        long duracionTotalSegundos = recorridoActual.getDuracionSegundos();
        long horas = TimeUnit.SECONDS.toHours(duracionTotalSegundos);
        long minutos = TimeUnit.SECONDS.toMinutes(duracionTotalSegundos) % 60;
        long segundos = duracionTotalSegundos % 60;
        holder.tvRecorridoDuracion.setText(String.format(Locale.getDefault(), "Duración: %02d:%02d:%02d", horas, minutos, segundos));
    }

    // Devuelve el número total de elementos en la lista
    @Override
    public int getItemCount() {
        return listaDeRecorridos.size();
    }

    // --- ViewHolder CORREGIDO ---
    // Esta clase interna ahora usa los IDs correctos de tu XML
    static class RecorridoViewHolder extends RecyclerView.ViewHolder {

        TextView tvRecorridoId, tvRecorridoDistancia, tvRecorridoVelocidad, tvRecorridoDuracion;

        public RecorridoViewHolder(@NonNull View itemView) {
            super(itemView);

            // Conecta con los IDs de tu 'item_recorrido.xml'
            tvRecorridoId = itemView.findViewById(R.id.tvRecorridoId);
            tvRecorridoDistancia = itemView.findViewById(R.id.tvRecorridoDistancia);
            tvRecorridoVelocidad = itemView.findViewById(R.id.tvRecorridoVelocidad);
            tvRecorridoDuracion = itemView.findViewById(R.id.tvRecorridoDuracion);
        }
    }
}