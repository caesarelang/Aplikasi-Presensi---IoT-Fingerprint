package tugas.akhir.presensipegawai.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import tugas.akhir.presensipegawai.R
import tugas.akhir.presensipegawai.model.PresensiModel

class PresensiAdapter(
    private val weeklyRecapList: List<PresensiModel>,
    private val onItemClick: (String) -> Unit
) : RecyclerView.Adapter<PresensiAdapter.WeeklyRecapViewHolder>() {

    class WeeklyRecapViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val dateTextView: TextView = itemView.findViewById(R.id.dateTextView)
        val presentTextView: TextView = itemView.findViewById(R.id.presentTextView)
        val absentTextView: TextView = itemView.findViewById(R.id.absentTextView)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): WeeklyRecapViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_presensi, parent, false)
        return WeeklyRecapViewHolder(view)
    }

    override fun onBindViewHolder(holder: WeeklyRecapViewHolder, position: Int) {
        val recapItem = weeklyRecapList[position]
        holder.dateTextView.text = recapItem.date
        holder.presentTextView.text = "${recapItem.totalPresent}"
        holder.absentTextView.text = "${recapItem.totalAbsent}"

        holder.itemView.setOnClickListener {
            onItemClick(recapItem.date)
        }
    }

    override fun getItemCount() = weeklyRecapList.size
}