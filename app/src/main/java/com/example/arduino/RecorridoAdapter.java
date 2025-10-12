package com.example.arduino;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;
import java.util.Locale;

// aqui se define la clase RecorridoAdapter. Es el "puente" que conecta la lista de datos
// (listaDeRecorridos) con la tabla visual (RecyclerView) que ve el usuario.
public class RecorridoAdapter extends RecyclerView.Adapter<RecorridoAdapter.RecorridoViewHolder> {

    // aqui se guarda la lista de todos los recorridos que se van a mostrar en la pantalla.
    private List<Recorrido> listaDeRecorridos;

    // aqui se define el constructor. Cuando creamos el Adapter en MainActivity,
    // le pasamos la lista de datos que debe manejar.
    public RecorridoAdapter(List<Recorrido> listaDeRecorridos) {
        this.listaDeRecorridos = listaDeRecorridos;
    }

    // aqui se ejecuta el código cuando la tabla necesita crear una nueva fila visual desde cero.
    // Esto solo pasa unas pocas veces, al principio, para las filas que caben en la pantalla.
    @NonNull
    @Override
    public RecorridoViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // aqui se "infla" (dibuja) el diseño que definimos en item_recorrido.xml para crear la apariencia de una fila.
        View itemView = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_recorrido, parent, false);
        return new RecorridoViewHolder(itemView); // Devuelve la fila ya creada y lista para ser rellenada.
    }

    // aqui se ejecuta el código para rellenar una fila específica con los datos correspondientes.
    // Android llama a este método constantemente mientras el usuario se desplaza por la lista.
    @Override
    public void onBindViewHolder(@NonNull RecorridoViewHolder holder, int position) {
        // aqui se obtiene el recorrido específico de la lista según su posición (la primera fila, la segunda, etc.).
        Recorrido recorridoActual = listaDeRecorridos.get(position);

        // aqui se asigna cada dato del 'recorridoActual' al TextView correspondiente dentro de la fila.
        holder.tvRecorridoId.setText(String.format("ID: %s", recorridoActual.getId()));
        holder.tvRecorridoDistancia.setText(String.format(Locale.getDefault(), "Distancia: %.2f km", recorridoActual.getDistanciaMetros() / 1000.0));
        holder.tvRecorridoVelocidad.setText(String.format(Locale.getDefault(), "Vel. Media: %.1f km/h", recorridoActual.getVelocidadMediaKmh()));

        // aqui se convierte la duración de segundos a un formato de Minutos:Segundos (MM:SS).
        long duracionTotalSegundos = recorridoActual.getDuracionSegundos();
        long minutos = duracionTotalSegundos / 60; // División para obtener los minutos.
        long segundos = duracionTotalSegundos % 60; // Módulo para obtener los segundos restantes.
        holder.tvRecorridoDuracion.setText(String.format(Locale.getDefault(), "Duración: %02d:%02d", minutos, segundos));
    }

    // aqui simplemente se le dice a la tabla cuántos elementos en total hay en la lista.
    @Override
    public int getItemCount() {
        return listaDeRecorridos.size();
    }

    // aqui se define la clase interna ViewHolder. Es como un "molde" para una sola fila.
    // Su propósito es guardar las referencias a los TextViews para no tener que buscarlos cada vez,
    // lo que hace que la lista funcione mucho más rápido.
    static class RecorridoViewHolder extends RecyclerView.ViewHolder {
        // aqui se declaran las variables para cada TextView que hay dentro de una fila.
        TextView tvRecorridoId, tvRecorridoDistancia, tvRecorridoVelocidad, tvRecorridoDuracion;

        public RecorridoViewHolder(@NonNull View itemView) {
            super(itemView);
            // aqui se conectan las variables con los TextViews del archivo XML (item_recorrido.xml).
            // Esto solo se hace una vez por cada fila, lo que es muy eficiente.
            tvRecorridoId = itemView.findViewById(R.id.tvRecorridoId);
            tvRecorridoDistancia = itemView.findViewById(R.id.tvRecorridoDistancia);
            tvRecorridoVelocidad = itemView.findViewById(R.id.tvRecorridoVelocidad);
            tvRecorridoDuracion = itemView.findViewById(R.id.tvRecorridoDuracion);
        }
    }
}