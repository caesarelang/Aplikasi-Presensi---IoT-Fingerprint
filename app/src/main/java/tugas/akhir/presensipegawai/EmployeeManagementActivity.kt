package tugas.akhir.presensipegawai

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import tugas.akhir.presensipegawai.adapter.EmployeeManagementAdapter

class EmployeeManagementActivity : Fragment() {
    private lateinit var recyclerView: RecyclerView
    private lateinit var btnRefresh: Button
    private lateinit var tvTotalEmployees: TextView
    private lateinit var adapter: EmployeeManagementAdapter
    private val usersList = mutableListOf<Map<String, Any>>()
    private val employeeNames = mutableMapOf<Int, String>()

    private var usersListener: ValueEventListener? = null
    private val database = FirebaseDatabase.getInstance().reference.child("users")

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.activity_employee_management, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        initViews(view)
        loadEmployeeNames()
        setupAdapter()
        setupRefreshButton()
        fetchUsers()
    }

    private fun initViews(view: View) {
        recyclerView = view.findViewById(R.id.recyclerViewEmployees)
        btnRefresh = view.findViewById(R.id.btnRefresh)
        tvTotalEmployees = view.findViewById(R.id.tvTotalEmployees)
        recyclerView.layoutManager = LinearLayoutManager(requireContext())
    }

    private fun loadEmployeeNames() {
        if (!isAdded || context == null) return

        val sharedPref = requireContext().getSharedPreferences("employee_names", Context.MODE_PRIVATE)
        val allEntries = sharedPref.all

        employeeNames.clear()
        for ((key, value) in allEntries) {
            try {
                val fingerprintId = key.toInt()
                employeeNames[fingerprintId] = value.toString()
            } catch (e: NumberFormatException) {
                // Handle error silently
            }
        }
    }

    private fun saveEmployeeName(fingerprintId: Int, name: String) {
        if (!isAdded || context == null) return

        val sharedPref = requireContext().getSharedPreferences("employee_names", Context.MODE_PRIVATE)
        with(sharedPref.edit()) {
            putString(fingerprintId.toString(), name)
            apply()
        }
        employeeNames[fingerprintId] = name
    }

    private fun removeEmployeeName(fingerprintId: Int) {
        if (!isAdded || context == null) return

        val sharedPref = requireContext().getSharedPreferences("employee_names", Context.MODE_PRIVATE)
        with(sharedPref.edit()) {
            remove(fingerprintId.toString())
            apply()
        }
        employeeNames.remove(fingerprintId)
    }

    private fun setupAdapter() {
        adapter = EmployeeManagementAdapter(
            usersList,
            employeeNames,
            { user -> showEditDialog(user) },
            { user -> showDeleteDialog(user) }
        )
        recyclerView.adapter = adapter
    }

    private fun setupRefreshButton() {
        btnRefresh.setOnClickListener {
            fetchUsers()
            if (isAdded && context != null) {
                Toast.makeText(requireContext(), "Data refreshed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun updateTotalEmployees(count: Int) {
        if (isAdded && ::tvTotalEmployees.isInitialized) {
            tvTotalEmployees.text = "Total Karyawan: $count"
        }
    }

    private fun showEditDialog(user: Map<String, Any>) {
        if (!isAdded || context == null) return

        val context = requireContext()
        val fingerprintId = user["fingerprint_id"] as? Int ?: 0
        val currentShift = user["shift"] as? String ?: "pagi"

        // Create custom layout
        val customLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(60, 40, 60, 40)

            val gradientDrawable = GradientDrawable().apply {
                colors = intArrayOf(
                    Color.parseColor("#667eea"),
                    Color.parseColor("#764ba2")
                )
                orientation = GradientDrawable.Orientation.TOP_BOTTOM
                cornerRadius = 24f
            }
            background = gradientDrawable
        }

        // Add title
        val titleView = TextView(context).apply {
            text = "Edit Karyawan"
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 8
            }
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        customLayout.addView(titleView)

        // Add fingerprint ID info
        val fingerprintView = TextView(context).apply {
            text = "ID Sidik Jari: $fingerprintId"
            textSize = 14f
            setTextColor(Color.parseColor("#E8E8E8"))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 24
            }
        }
        customLayout.addView(fingerprintView)

        // Add name label
        val nameLabel = TextView(context).apply {
            text = "Nama Karyawan:"
            textSize = 14f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 8
            }
        }
        customLayout.addView(nameLabel)

        // Add edit text for name
        val editText = EditText(context).apply {
            setText(employeeNames[fingerprintId] ?: "Karyawan $fingerprintId")
            textSize = 16f
            setTextColor(Color.parseColor("#333333"))
            setHintTextColor(Color.parseColor("#999999"))
            hint = "Masukkan nama karyawan"

            val editTextBg = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = 12f
                setStroke(2, Color.parseColor("#E0E0E0"))
            }
            background = editTextBg
            setPadding(32, 24, 32, 24)

            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 24
            }
        }
        customLayout.addView(editText)

        // Add shift label
        val shiftLabel = TextView(context).apply {
            text = "Pilih Shift:"
            textSize = 14f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 8
            }
        }
        customLayout.addView(shiftLabel)

        // Add radio group for shift selection
        val radioGroup = RadioGroup(context).apply {
            orientation = RadioGroup.HORIZONTAL
            gravity = Gravity.CENTER

            val radioLayoutBg = GradientDrawable().apply {
                setColor(Color.parseColor("#40FFFFFF"))
                cornerRadius = 12f
            }
            background = radioLayoutBg
            setPadding(24, 16, 24, 16)

            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 32
            }
        }

        val radioPagi = RadioButton(context).apply {
            id = View.generateViewId()
            text = "🌅 Pagi"
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = currentShift == "pagi"
            layoutParams = RadioGroup.LayoutParams(
                0,
                RadioGroup.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                marginEnd = 16
            }
        }

        val radioSiang = RadioButton(context).apply {
            id = View.generateViewId()
            text = "☀️ Siang"
            textSize = 14f
            setTextColor(Color.WHITE)
            isChecked = currentShift == "siang"
            layoutParams = RadioGroup.LayoutParams(
                0,
                RadioGroup.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                marginStart = 16
            }
        }

        radioGroup.addView(radioPagi)
        radioGroup.addView(radioSiang)
        customLayout.addView(radioGroup)

        // Add buttons container
        val buttonsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val cancelButton = Button(context).apply {
            text = "Batal"
            setTextColor(Color.WHITE)
            textSize = 14f

            val cancelBg = GradientDrawable().apply {
                setColor(Color.parseColor("#FF6B6B"))
                cornerRadius = 20f
            }
            background = cancelBg

            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                rightMargin = 16
            }
            setPadding(24, 16, 24, 16)
        }

        val saveButton = Button(context).apply {
            text = "Simpan"
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = android.graphics.Typeface.DEFAULT_BOLD

            val saveBg = GradientDrawable().apply {
                setColor(Color.parseColor("#4ECDC4"))
                cornerRadius = 20f
            }
            background = saveBg

            layoutParams = LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                leftMargin = 16
            }
            setPadding(24, 16, 24, 16)
        }

        buttonsContainer.addView(cancelButton)
        buttonsContainer.addView(saveButton)
        customLayout.addView(buttonsContainer)

        // Create dialog
        val dialog = AlertDialog.Builder(context)
            .setView(customLayout)
            .setCancelable(true)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        // Set button click listeners
        cancelButton.setOnClickListener {
            dialog.dismiss()
        }

        saveButton.setOnClickListener {
            val newName = editText.text.toString().trim()
            val selectedShift = if (radioGroup.checkedRadioButtonId == radioPagi.id) "pagi" else "siang"

            if (newName.isNotEmpty()) {
                // Save name to SharedPreferences
                saveEmployeeName(fingerprintId, newName)

                // Update shift in Firebase
                database.child(fingerprintId.toString()).child("shift").setValue(selectedShift)
                    .addOnSuccessListener {
                        if (isAdded && context != null) {
                            Toast.makeText(requireContext(), "✅ Data berhasil diubah", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .addOnFailureListener { error ->
                        if (isAdded && context != null) {
                            Toast.makeText(requireContext(), "❌ Gagal mengubah shift: ${error.message}", Toast.LENGTH_SHORT).show()
                        }
                    }

                dialog.dismiss()
            } else {
                editText.startAnimation(android.view.animation.AnimationUtils.loadAnimation(context, android.R.anim.slide_in_left))
                Toast.makeText(context, "⚠️ Nama tidak boleh kosong", Toast.LENGTH_SHORT).show()
            }
        }

        dialog.show()
    }

    private fun showDeleteDialog(user: Map<String, Any>) {
        if (!isAdded || context == null) return

        val context = requireContext()
        val fingerprintId = user["fingerprint_id"] as? Int ?: 0
        val employeeName = employeeNames[fingerprintId] ?: "Karyawan $fingerprintId"

        val dialog = AlertDialog.Builder(context)
            .setTitle("⚠️ Konfirmasi Hapus")
            .setMessage("Apakah Anda yakin ingin menghapus karyawan:\n\n$employeeName (ID: $fingerprintId)\n\nData absensi karyawan ini juga akan terhapus!")
            .setPositiveButton("Ya, Hapus") { _, _ ->
                deleteEmployee(fingerprintId, employeeName)
            }
            .setNegativeButton("Batal", null)
            .create()

        dialog.show()

        // Customize dialog colors
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(Color.RED)
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(Color.GRAY)
    }

    private fun deleteEmployee(fingerprintId: Int, employeeName: String) {
        // Delete from Firebase
        database.child(fingerprintId.toString()).removeValue()
            .addOnSuccessListener {
                // Remove from SharedPreferences
                removeEmployeeName(fingerprintId)

                // Also delete related attendance data
                FirebaseDatabase.getInstance().reference.child("absensi")
                    .orderByChild("fingerprint_id")
                    .equalTo(fingerprintId.toDouble())
                    .addListenerForSingleValueEvent(object : ValueEventListener {
                        override fun onDataChange(snapshot: DataSnapshot) {
                            for (childSnapshot in snapshot.children) {
                                childSnapshot.ref.removeValue()
                            }
                        }

                        override fun onCancelled(error: DatabaseError) {
                            // Handle error silently
                        }
                    })

                if (isAdded && context != null) {
                    Toast.makeText(requireContext(), "🗑️ $employeeName berhasil dihapus", Toast.LENGTH_SHORT).show()
                }
            }
            .addOnFailureListener { error ->
                if (isAdded && context != null) {
                    Toast.makeText(requireContext(), "❌ Gagal menghapus: ${error.message}", Toast.LENGTH_SHORT).show()
                }
            }
    }

    private fun fetchUsers() {
        usersListener?.let { listener ->
            database.removeEventListener(listener)
        }

        usersListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                usersList.clear()
                val uniqueFingerprintIds = mutableSetOf<Int>()

                for (userSnapshot in snapshot.children) {
                    val key = userSnapshot.key ?: continue

                    val fingerprintId = key.toIntOrNull()
                    if (fingerprintId != null) {
                        val enrolled = userSnapshot.child("enrolled").getValue(Boolean::class.java) ?: false
                        val enrollmentTime = userSnapshot.child("enrollment_time").getValue(String::class.java) ?: ""
                        val shift = userSnapshot.child("shift").getValue(String::class.java) ?: "pagi"

                        if (enrolled) {
                            val userMap = mapOf(
                                "fingerprint_id" to fingerprintId,
                                "enrolled" to enrolled,
                                "enrollment_time" to enrollmentTime,
                                "shift" to shift
                            )

                            usersList.add(userMap)
                            uniqueFingerprintIds.add(fingerprintId)

                            if (!employeeNames.containsKey(fingerprintId)) {
                                saveEmployeeName(fingerprintId, "Karyawan $fingerprintId")
                            }
                        }
                    }
                }

                usersList.sortedBy { (it["fingerprint_id"] as? Int) ?: 0 }
                updateTotalEmployees(uniqueFingerprintIds.size)
                adapter.notifyDataSetChanged()
            }

            override fun onCancelled(error: DatabaseError) {
                if (isAdded && context != null) {
                    Toast.makeText(requireContext(),
                        "Error: ${error.message}", Toast.LENGTH_SHORT).show()
                }
                updateTotalEmployees(0)
            }
        }

        database.addValueEventListener(usersListener!!)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        usersListener?.let { listener ->
            database.removeEventListener(listener)
        }
        usersListener = null
    }

    override fun onDetach() {
        super.onDetach()
        usersListener?.let { listener ->
            database.removeEventListener(listener)
        }
        usersListener = null
    }
}