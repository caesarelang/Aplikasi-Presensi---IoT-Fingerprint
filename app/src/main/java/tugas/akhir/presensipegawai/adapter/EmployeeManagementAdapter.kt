package tugas.akhir.presensipegawai.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import tugas.akhir.presensipegawai.R

class EmployeeManagementAdapter(
    private val usersList: List<Map<String, Any>>,
    private val employeeNames: Map<Int, String>,
    private val onEditClick: (Map<String, Any>) -> Unit,
    private val onDeleteClick: (Map<String, Any>) -> Unit
) : RecyclerView.Adapter<EmployeeManagementAdapter.EmployeeViewHolder>() {

    class EmployeeViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val tvEmployeeName: TextView = itemView.findViewById(R.id.tvEmployeeName)
        val tvFingerprintId: TextView = itemView.findViewById(R.id.tvFingerprintId)
        val tvEnrollmentTime: TextView = itemView.findViewById(R.id.tvEnrollmentTime)
        val tvShift: TextView = itemView.findViewById(R.id.tvShift)
        val btnEdit: Button = itemView.findViewById(R.id.btnEdit)
        val btnDelete: Button = itemView.findViewById(R.id.btnDelete)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EmployeeViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_employee, parent, false)
        return EmployeeViewHolder(view)
    }

    override fun onBindViewHolder(holder: EmployeeViewHolder, position: Int) {
        val user = usersList[position]
        val fingerprintId = user["fingerprint_id"] as? Int ?: 0
        val displayName = employeeNames[fingerprintId] ?: "Karyawan $fingerprintId"
        val shift = user["shift"] as? String ?: "Tidak ditentukan"
        val enrollmentTime = user["enrollment_time"] as? String ?: ""

        holder.tvEmployeeName.text = displayName
        holder.tvFingerprintId.text = "Fingerprint ID: $fingerprintId"

        // Tampilkan shift dengan emoji untuk mempercantik
        val shiftText = when(shift.lowercase()) {
            "pagi" -> "🌅 Shift: Pagi"
            "siang" -> "☀️ Shift: Siang"
            else -> "❓ Shift: Tidak ditentukan"
        }
        holder.tvShift.text = shiftText

        // Gunakan enrollmentTime yang sudah dimapping dengan benar
        val enrollmentText = if (enrollmentTime.isNotEmpty()) {
            "Terdaftar: $enrollmentTime"
        } else {
            "Terdaftar: -"
        }
        holder.tvEnrollmentTime.text = enrollmentText

        holder.btnEdit.setOnClickListener {
            onEditClick(user)
        }

        holder.btnDelete.setOnClickListener {
            onDeleteClick(user)
        }
    }

    override fun getItemCount() = usersList.size
}