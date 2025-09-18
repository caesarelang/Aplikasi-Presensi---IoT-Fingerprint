package tugas.akhir.presensipegawai.adapter

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import tugas.akhir.presensipegawai.R
import tugas.akhir.presensipegawai.model.HomeRecapModel

class HomeRecapAdapter(private val dailyRecapList: List<HomeRecapModel>) :
    RecyclerView.Adapter<HomeRecapAdapter.DailyRecapViewHolder>() {

    class DailyRecapViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val nameTextView: TextView = itemView.findViewById(R.id.nameTextView)
        val statusTextView: TextView = itemView.findViewById(R.id.statusTextView)
        val checkInTextView: TextView = itemView.findViewById(R.id.checkInTextView)
        val checkOutTextView: TextView = itemView.findViewById(R.id.checkOutTextView)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DailyRecapViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_rekap, parent, false)
        return DailyRecapViewHolder(view)
    }

    override fun onBindViewHolder(holder: DailyRecapViewHolder, position: Int) {
        val recapItem = dailyRecapList[position]

        holder.nameTextView.text = "${recapItem.name} (FP: ${recapItem.fingerprintId})"
        holder.statusTextView.text = recapItem.status
        holder.checkInTextView.text = recapItem.checkIn
        holder.checkOutTextView.text = recapItem.checkOut

        // Set warna berdasarkan status keterlambatan
        if (recapItem.isLate && recapItem.checkIn != "-") {
            holder.checkInTextView.setTextColor(Color.RED)
            holder.nameTextView.setTextColor(Color.RED)
        } else {
            holder.checkInTextView.setTextColor(Color.GREEN)
            holder.nameTextView.setTextColor(Color.BLACK)
        }

        // Set warna status
        when (recapItem.status) {
            "Hadir" -> holder.statusTextView.setTextColor(Color.WHITE)
            "Pulang" -> holder.statusTextView.setTextColor(Color.YELLOW)
            else -> holder.statusTextView.setTextColor(Color.RED)
        }
    }

    override fun getItemCount() = dailyRecapList.size
}
