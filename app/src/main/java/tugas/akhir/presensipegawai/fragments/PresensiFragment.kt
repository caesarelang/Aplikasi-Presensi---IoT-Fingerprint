package tugas.akhir.presensipegawai.fragments

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Environment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import tugas.akhir.presensipegawai.R
import tugas.akhir.presensipegawai.adapter.PresensiAdapter
import tugas.akhir.presensipegawai.model.PresensiModel
import java.io.File
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.pm.PackageManager
import android.util.Log
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import java.io.IOException
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.*
import kotlin.collections.HashMap

class PresensiFragment : Fragment() {
    private lateinit var recyclerView: RecyclerView
    private lateinit var weeklyRecapAdapter: PresensiAdapter
    private val weeklyRecapList = mutableListOf<PresensiModel>()
    private val dateFormat = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())
    private val displayDateFormat = SimpleDateFormat("EEEE, dd MMM yyyy", Locale("id", "ID"))
    private val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

    // Bluetooth properties
    private var bluetoothAdapter: BluetoothAdapter? = null
    private var bluetoothSocket: BluetoothSocket? = null
    private var outputStream: OutputStream? = null
    private val REQUEST_BLUETOOTH_PERMISSION = 1001

    // UUID for serial communication with printers
    private val MY_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    // Constants for attendance status
    companion object {
        const val STATUS_HADIR = "Hadir"
        const val STATUS_TERLAMBAT = "Terlambat"
        const val STATUS_TIDAK_HADIR = "Tidak Hadir"
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_presensi, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        recyclerView = view.findViewById(R.id.PresensiRecyclerView)
        recyclerView.layoutManager = LinearLayoutManager(context)

        weeklyRecapAdapter = PresensiAdapter(weeklyRecapList) { selectedDate ->
            showDailyDetailDialog(selectedDate)
        }
        recyclerView.adapter = weeklyRecapAdapter

        fetchWeeklyRecapData()

        view.findViewById<View>(R.id.btnExportExcel).setOnClickListener {
            exportToExcel()
        }

        // Initialize Bluetooth adapter
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
    }

    // MODIFIED: Function to determine attendance status based on check-in time
    private fun getAttendanceStatus(checkinTime: String): String {
        return try {
            val time = timeFormat.parse(checkinTime)
            val calendar = Calendar.getInstance()
            calendar.time = time!!

            val hour = calendar.get(Calendar.HOUR_OF_DAY)
            val minute = calendar.get(Calendar.MINUTE)
            val totalMinutes = hour * 60 + minute

            when {
                // Morning shift: 6:30 - 7:15 AM = On time (Hadir)
                totalMinutes in 390..435 -> STATUS_HADIR // 7:00 - 7:15

                // Afternoon shift: 11:30 - 12:15 PM = On time (Hadir)
                totalMinutes in 690..735 -> STATUS_HADIR // 12:00 - 12:15

                // Morning late: 7:16 - 11:59 AM = Late (Terlambat)
                totalMinutes in 436..719 -> STATUS_TERLAMBAT // 7:16 - 11:59

                // Afternoon late: 12:16 - 17:00 PM = Late (Terlambat)
                totalMinutes in 736..1020 -> STATUS_TERLAMBAT // 12:16 - 17:00

                // All other times = Tidak Hadir
                else -> STATUS_TIDAK_HADIR
            }
        } catch (e: Exception) {
            STATUS_TIDAK_HADIR
        }
    }
    // NEW: Function to get status icon
    private fun getStatusIcon(status: String): String {
        return when (status) {
            STATUS_HADIR -> "✅"
            STATUS_TERLAMBAT -> "⚠️"
            STATUS_TIDAK_HADIR -> "❌"
            else -> "❓"
        }
    }

    private fun checkBluetoothPermissionAndPrint() {
        val permissions = arrayOf(
            Manifest.permission.BLUETOOTH,
            Manifest.permission.BLUETOOTH_ADMIN,
            Manifest.permission.BLUETOOTH_CONNECT
        )

        val permissionsNeeded = permissions.filter {
            ContextCompat.checkSelfPermission(requireContext(), it) != PackageManager.PERMISSION_GRANTED
        }

        if (permissionsNeeded.isNotEmpty()) {
            ActivityCompat.requestPermissions(
                requireActivity(),
                permissionsNeeded.toTypedArray(),
                REQUEST_BLUETOOTH_PERMISSION
            )
        } else {
            showBluetoothDeviceSelection()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == REQUEST_BLUETOOTH_PERMISSION) {
            if (grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
                showBluetoothDeviceSelection()
            } else {
                Toast.makeText(requireContext(), "Permission Bluetooth diperlukan untuk mencetak", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showBluetoothDeviceSelection() {
        if (bluetoothAdapter == null) {
            Toast.makeText(requireContext(), "Bluetooth tidak tersedia", Toast.LENGTH_SHORT).show()
            return
        }

        if (!bluetoothAdapter!!.isEnabled) {
            val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
            startActivity(enableBtIntent)
            return
        }

        try {
            val pairedDevices = bluetoothAdapter!!.bondedDevices
            val deviceNames = pairedDevices.map { "${it.name} (${it.address})" }.toTypedArray()

            if (deviceNames.isEmpty()) {
                Toast.makeText(requireContext(), "Tidak ada perangkat Bluetooth yang dipasangkan", Toast.LENGTH_SHORT).show()
                return
            }

            AlertDialog.Builder(requireContext())
                .setTitle("Pilih Printer Bluetooth")
                .setItems(deviceNames) { _, which ->
                    val selectedDevice = pairedDevices.elementAt(which)
                    connectToBluetoothDevice(selectedDevice)
                }
                .setNegativeButton("Batal", null)
                .show()

        } catch (securityException: SecurityException) {
            Toast.makeText(requireContext(), "Tidak dapat mengakses perangkat Bluetooth", Toast.LENGTH_SHORT).show()
        }
    }

    private fun connectToBluetoothDevice(device: BluetoothDevice) {
        try {
            bluetoothSocket = device.createRfcommSocketToServiceRecord(MY_UUID)
            bluetoothSocket?.connect()
            outputStream = bluetoothSocket?.outputStream

            // Generate and print the report
            generateAndPrintReport()

        } catch (e: IOException) {
            Log.e("BluetoothPrint", "Error connecting to device: ${e.message}")
            Toast.makeText(requireContext(), "Gagal terhubung ke printer: ${e.message}", Toast.LENGTH_SHORT).show()
        } catch (securityException: SecurityException) {
            Toast.makeText(requireContext(), "Tidak dapat terhubung ke perangkat", Toast.LENGTH_SHORT).show()
        }
    }

    private fun generateAndPrintReport() {
        val database = FirebaseDatabase.getInstance()
        val absensiRef = database.reference.child("absensi")
        val usersRef = database.reference.child("users")

        // Get last 7 days
        val calendar = Calendar.getInstance()
        val last7Days = mutableListOf<String>()
        for (i in 6 downTo 0) {
            calendar.time = Date()
            calendar.add(Calendar.DAY_OF_MONTH, -i)
            last7Days.add(dateFormat.format(calendar.time))
        }

        // Load employee names from SharedPreferences
        val sharedPref = requireContext().getSharedPreferences("employee_names", android.content.Context.MODE_PRIVATE)
        val employeeNames = mutableMapOf<String, String>()
        val allEntries = sharedPref.all
        for ((key, value) in allEntries) {
            employeeNames[key] = value.toString()
        }

        usersRef.addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(usersSnapshot: DataSnapshot) {
                val employees = mutableMapOf<String, String>()

                // Get all enrolled fingerprint users
                for (userSnapshot in usersSnapshot.children) {
                    val key = userSnapshot.key ?: continue
                    val fingerprintId = key.toIntOrNull()

                    if (fingerprintId != null) {
                        val enrolled = userSnapshot.child("enrolled").getValue(Boolean::class.java) ?: false
                        val storedFingerprintId = userSnapshot.child("fingerprint_id").getValue(Int::class.java) ?: 0

                        if (enrolled && storedFingerprintId == fingerprintId) {
                            val name = employeeNames[fingerprintId.toString()] ?: "Karyawan $fingerprintId"
                            employees[fingerprintId.toString()] = name
                        }
                    }
                }

                absensiRef.addListenerForSingleValueEvent(object : ValueEventListener {
                    override fun onDataChange(absensiSnapshot: DataSnapshot) {
                        val printData = StringBuilder()

                        // Header
                        printData.append("================================\n")
                        printData.append("      REKAP KEHADIRAN\n")
                        printData.append("        MINGGUAN\n")
                        printData.append("================================\n")
                        printData.append("Tanggal: ${SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())}\n")
                        printData.append("================================\n\n")

                        for (dateStr in last7Days) {
                            val presentEmployees = mutableSetOf<String>()
                            val lateEmployees = mutableSetOf<String>()

                            // Check attendance for this date
                            for (recordSnapshot in absensiSnapshot.children) {
                                val checkinTime = recordSnapshot.child("checkin_time").value?.toString()
                                val fingerprintId = recordSnapshot.child("fingerprint_id").value?.toString()

                                if (checkinTime != null && fingerprintId != null) {
                                    val parts = checkinTime.split(" ")
                                    if (parts.size == 2) {
                                        val recordDate = parts[1]
                                        if (recordDate == dateStr) {
                                            val status = getAttendanceStatus(parts[0])
                                            if (status == STATUS_HADIR) {
                                                presentEmployees.add(fingerprintId)
                                            } else if (status == STATUS_TERLAMBAT) {
                                                lateEmployees.add(fingerprintId)
                                            }
                                        }
                                    }
                                }
                            }

                            val totalPresent = presentEmployees.size
                            val totalLate = lateEmployees.size
                            val totalAbsent = employees.size - totalPresent - totalLate
                            val displayDate = displayDateFormat.format(dateFormat.parse(dateStr)!!)

                            printData.append("Tanggal: $displayDate\n")
                            printData.append("Hadir Tepat Waktu: $totalPresent orang\n")
                            printData.append("Terlambat       : $totalLate orang\n")
                            printData.append("Tidak Hadir     : $totalAbsent orang\n")
                            printData.append("--------------------------------\n")
                        }

                        printData.append("\n================================\n")
                        printData.append("       TERIMA KASIH\n")
                        printData.append("================================\n\n\n\n")

                        // Send to printer
                        sendToPrinter(printData.toString())
                    }

                    override fun onCancelled(error: DatabaseError) {
                        Toast.makeText(requireContext(), "Error mengambil data", Toast.LENGTH_SHORT).show()
                    }
                })
            }

            override fun onCancelled(error: DatabaseError) {
                Toast.makeText(requireContext(), "Error mengambil data pengguna", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun sendToPrinter(data: String) {
        try {
            outputStream?.write(data.toByteArray())
            outputStream?.flush()

            Toast.makeText(requireContext(), "Berhasil mencetak laporan", Toast.LENGTH_SHORT).show()

            // Close connection
            outputStream?.close()
            bluetoothSocket?.close()

        } catch (e: IOException) {
            Log.e("BluetoothPrint", "Error printing: ${e.message}")
            Toast.makeText(requireContext(), "Gagal mencetak: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun fetchWeeklyRecapData() {
        val database = FirebaseDatabase.getInstance()
        val absensiRef = database.reference.child("absensi")
        val usersRef = database.reference.child("users")

        // Get last 7 days
        val calendar = Calendar.getInstance()
        val last7Days = mutableListOf<String>()
        for (i in 6 downTo 0) {
            calendar.time = Date()
            calendar.add(Calendar.DAY_OF_MONTH, -i)
            last7Days.add(dateFormat.format(calendar.time))
        }

        // Load employee names from SharedPreferences
        val sharedPref = requireContext().getSharedPreferences("employee_names", android.content.Context.MODE_PRIVATE)
        val employeeNames = mutableMapOf<String, String>()
        val allEntries = sharedPref.all
        for ((key, value) in allEntries) {
            employeeNames[key] = value.toString()
        }

        // Fetch users data first
        usersRef.addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(usersSnapshot: DataSnapshot) {
                val employees = mutableMapOf<String, String>()

                // Get all enrolled fingerprint users
                for (userSnapshot in usersSnapshot.children) {
                    val key = userSnapshot.key ?: continue
                    val fingerprintId = key.toIntOrNull()

                    if (fingerprintId != null) {
                        val enrolled = userSnapshot.child("enrolled").getValue(Boolean::class.java) ?: false
                        val storedFingerprintId = userSnapshot.child("fingerprint_id").getValue(Int::class.java) ?: 0

                        if (enrolled && storedFingerprintId == fingerprintId) {
                            val name = employeeNames[fingerprintId.toString()] ?: "Karyawan $fingerprintId"
                            employees[fingerprintId.toString()] = name
                        }
                    }
                }

                // Fetch attendance data
                absensiRef.addValueEventListener(object : ValueEventListener {
                    override fun onDataChange(absensiSnapshot: DataSnapshot) {
                        weeklyRecapList.clear()

                        for (dateStr in last7Days) {
                            val presentEmployees = mutableSetOf<String>()
                            val lateEmployees = mutableSetOf<String>()

                            // Check attendance for this date
                            for (recordSnapshot in absensiSnapshot.children) {
                                val checkinTime = recordSnapshot.child("checkin_time").value?.toString()
                                val fingerprintId = recordSnapshot.child("fingerprint_id").value?.toString()

                                if (checkinTime != null && fingerprintId != null) {
                                    // Extract date from checkin_time (format: "13:41 06-06-2025")
                                    val parts = checkinTime.split(" ")
                                    if (parts.size == 2) {
                                        val recordDate = parts[1] // "06-06-2025"
                                        if (recordDate == dateStr) {
                                            val status = getAttendanceStatus(parts[0])
                                            if (status == STATUS_HADIR) {
                                                presentEmployees.add(fingerprintId)
                                            } else if (status == STATUS_TERLAMBAT) {
                                                lateEmployees.add(fingerprintId)
                                            }
                                        }
                                    }
                                }
                            }

                            val totalPresent = presentEmployees.size
                            val totalLate = lateEmployees.size
                            val totalAbsent = employees.size - totalPresent - totalLate

                            // For the adapter, we'll combine present and late as "present" for now
                            // You might want to modify PresensiModel to include late count separately
                            weeklyRecapList.add(
                                PresensiModel(
                                    date = displayDateFormat.format(dateFormat.parse(dateStr)!!),
                                    totalPresent = (totalPresent + totalLate).toString(),
                                    totalAbsent = totalAbsent.toString()
                                )
                            )
                        }

                        weeklyRecapAdapter.notifyDataSetChanged()
                    }

                    override fun onCancelled(error: DatabaseError) {
                        // Handle error
                    }
                })
            }

            override fun onCancelled(error: DatabaseError) {
                // Handle error
            }
        })
    }

    private fun showDailyDetailDialog(selectedDate: String) {
        val database = FirebaseDatabase.getInstance()
        val absensiRef = database.reference.child("absensi")
        val usersRef = database.reference.child("users")

        // Convert display date back to dd-MM-yyyy format
        val parsedDate = displayDateFormat.parse(selectedDate)
        val searchDate = dateFormat.format(parsedDate!!)

        // Load employee names from SharedPreferences
        val sharedPref = requireContext().getSharedPreferences("employee_names", android.content.Context.MODE_PRIVATE)
        val employeeNames = mutableMapOf<String, String>()
        val allEntries = sharedPref.all
        for ((key, value) in allEntries) {
            employeeNames[key] = value.toString()
        }

        usersRef.addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(usersSnapshot: DataSnapshot) {
                val employees = mutableMapOf<String, String>()

                for (userSnapshot in usersSnapshot.children) {
                    val key = userSnapshot.key ?: continue
                    val fingerprintId = key.toIntOrNull()

                    if (fingerprintId != null) {
                        val enrolled = userSnapshot.child("enrolled").getValue(Boolean::class.java) ?: false
                        val storedFingerprintId = userSnapshot.child("fingerprint_id").getValue(Int::class.java) ?: 0

                        if (enrolled && storedFingerprintId == fingerprintId) {
                            val name = employeeNames[fingerprintId.toString()] ?: "Karyawan $fingerprintId"
                            employees[fingerprintId.toString()] = name
                        }
                    }
                }

                absensiRef.addListenerForSingleValueEvent(object : ValueEventListener {
                    override fun onDataChange(absensiSnapshot: DataSnapshot) {
                        val employeeAttendance = mutableMapOf<String, Map<String, String>>()

                        // Find attendance records for selected date
                        for (recordSnapshot in absensiSnapshot.children) {
                            val checkinTime = recordSnapshot.child("checkin_time").value?.toString()
                            val checkoutTime = recordSnapshot.child("checkout_time").value?.toString()
                            val fingerprintId = recordSnapshot.child("fingerprint_id").value?.toString()
                            val confidence = recordSnapshot.child("confidence").value?.toString()

                            if (checkinTime != null && fingerprintId != null) {
                                val parts = checkinTime.split(" ")
                                if (parts.size == 2 && parts[1] == searchDate) {
                                    val status = getAttendanceStatus(parts[0])
                                    employeeAttendance[fingerprintId] = mapOf(
                                        "checkin" to parts[0],
                                        "checkout" to (checkoutTime ?: "-"),
                                        "confidence" to (confidence ?: "0"),
                                        "status" to status
                                    )
                                }
                            }
                        }

                        // Create custom dialog with enhanced UI
                        showEnhancedDetailDialog(selectedDate, employees, employeeAttendance)
                    }

                    override fun onCancelled(error: DatabaseError) {
                        // Handle error
                    }
                })
            }

            override fun onCancelled(error: DatabaseError) {
                // Handle error
            }
        })
    }

    private fun showEnhancedDetailDialog(
        selectedDate: String,
        employees: Map<String, String>,
        employeeAttendance: Map<String, Map<String, String>>
    ) {
        // Create main container
        val mainContainer = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)

            // Set gradient background
            val gradientDrawable = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.parseColor("#667eea"),
                    Color.parseColor("#764ba2")
                )
            )
            gradientDrawable.cornerRadius = 24f
            background = gradientDrawable
        }

        // Header Section
        val headerLayout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, 32)
        }

        val titleText = TextView(requireContext()).apply {
            text = "📊 Detail Presensi"
            textSize = 24f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = android.view.Gravity.CENTER
        }

        val dateText = TextView(requireContext()).apply {
            text = selectedDate
            textSize = 18f
            setTextColor(Color.parseColor("#E8F4FD"))
            gravity = android.view.Gravity.CENTER
            setPadding(0, 8, 0, 0)
        }

        val summaryLayout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
            setPadding(0, 16, 0, 0)
        }

        // Count different statuses
        var totalPresent = 0
        var totalLate = 0
        var totalAbsent = 0

        for ((fingerprintId, _) in employees) {
            if (employeeAttendance.containsKey(fingerprintId)) {
                val status = employeeAttendance[fingerprintId]?.get("status") ?: STATUS_TIDAK_HADIR
                when (status) {
                    STATUS_HADIR -> totalPresent++
                    STATUS_TERLAMBAT -> totalLate++
                }
            } else {
                totalAbsent++
            }
        }

        val hadirCard = createSummaryCard("✅ Hadir", totalPresent.toString(), "#4CAF50")
        val terlambatCard = createSummaryCard("⚠️ Terlambat", totalLate.toString(), "#FF9800")
        val tidakHadirCard = createSummaryCard("❌ Tidak Hadir", totalAbsent.toString(), "#F44336")

        summaryLayout.addView(hadirCard)
        summaryLayout.addView(terlambatCard)
        summaryLayout.addView(tidakHadirCard)

        headerLayout.addView(titleText)
        headerLayout.addView(dateText)
        headerLayout.addView(summaryLayout)

        // Employee List Section
        val employeeContainer = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 16, 0, 0)
        }

        val sectionTitle = TextView(requireContext()).apply {
            text = "👥 Daftar Karyawan"
            textSize = 18f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, 16)
        }
        employeeContainer.addView(sectionTitle)

        // Add employees to list
        for ((fingerprintId, name) in employees) {
            val employeeCard = if (employeeAttendance.containsKey(fingerprintId)) {
                val record = employeeAttendance[fingerprintId]!!
                val status = record["status"]!!
                createEmployeeCard(
                    name = name,
                    status = status,
                    checkin = record["checkin"]!!,
                    checkout = record["checkout"]!!,
                    confidence = record["confidence"]!!,
                    isPresent = status != STATUS_TIDAK_HADIR
                )
            } else {
                createEmployeeCard(
                    name = name,
                    status = STATUS_TIDAK_HADIR,
                    checkin = "-",
                    checkout = "-",
                    confidence = "-",
                    isPresent = false
                )
            }
            employeeContainer.addView(employeeCard)
        }

        mainContainer.addView(headerLayout)
        mainContainer.addView(employeeContainer)

        // Create and show dialog
        AlertDialog.Builder(requireContext())
            .setView(mainContainer)
            .setPositiveButton("Tutup") { dialog, _ -> dialog.dismiss() }
            .create()
            .apply {
                window?.setBackgroundDrawableResource(android.R.color.transparent)
                show()
            }
    }

    private fun createSummaryCard(title: String, value: String, color: String): LinearLayout {
        return LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setPadding(16, 12, 16, 12)

            val params = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            params.setMargins(4, 0, 4, 0)
            layoutParams = params

            val cardDrawable = GradientDrawable().apply {
                setColor(Color.parseColor(color))
                cornerRadius = 12f
                alpha = 230
            }
            background = cardDrawable

            val titleView = TextView(requireContext()).apply {
                text = title
                textSize = 12f
                setTextColor(Color.WHITE)
                gravity = android.view.Gravity.CENTER
            }

            val valueView = TextView(requireContext()).apply {
                text = value
                textSize = 20f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                gravity = android.view.Gravity.CENTER
                setPadding(0, 4, 0, 0)
            }

            addView(titleView)
            addView(valueView)
        }
    }

    private fun createEmployeeCard(
        name: String,
        status: String,
        checkin: String,
        checkout: String,
        confidence: String,
        isPresent: Boolean
    ): LinearLayout {
        return LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 16, 20, 16)

            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.setMargins(0, 0, 0, 12)
            layoutParams = params

            val cardColor = when (status) {
                STATUS_HADIR -> Color.parseColor("#E8F5E8")
                STATUS_TERLAMBAT -> Color.parseColor("#FFF3E0")
                else -> Color.parseColor("#FFEBEE")
            }

            val borderColor = when (status) {
                STATUS_HADIR -> Color.parseColor("#4CAF50")
                STATUS_TERLAMBAT -> Color.parseColor("#FF9800")
                else -> Color.parseColor("#F44336")
            }

            val cardDrawable = GradientDrawable().apply {
                setColor(cardColor)
                cornerRadius = 12f
                setStroke(2, borderColor)
            }
            background = cardDrawable

            // Employee name and status
            val headerLayout = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
            }

            val statusIcon = TextView(requireContext()).apply {
                text = getStatusIcon(status)
                textSize = 20f
                setPadding(0, 0, 12, 0)
            }

            val nameStatusLayout = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val nameText = TextView(requireContext()).apply {
                text = name
                textSize = 16f
                setTextColor(Color.parseColor("#2E2E2E"))
                typeface = Typeface.DEFAULT_BOLD
            }

            val statusText = TextView(requireContext()).apply {
                text = status
                textSize = 14f
                setTextColor(when (status) {
                    STATUS_HADIR -> Color.parseColor("#4CAF50")
                    STATUS_TERLAMBAT -> Color.parseColor("#FF9800")
                    else -> Color.parseColor("#F44336")
                })
                typeface = Typeface.DEFAULT_BOLD
            }

            nameStatusLayout.addView(nameText)
            nameStatusLayout.addView(statusText)

            headerLayout.addView(statusIcon)
            headerLayout.addView(nameStatusLayout)

            // Details section (only for present employees)
            if (isPresent) {
                val detailsLayout = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(32, 12, 0, 0)
                }

                // Normalize confidence value to ensure it doesn't exceed 100%
                val normalizedConfidence = try {
                    val confidenceValue = confidence.replace("%", "").toDouble()
                    val cappedConfidence = minOf(confidenceValue, 100.0)
                    String.format("%.1f", cappedConfidence)
                } catch (e: NumberFormatException) {
                    confidence.replace("%", "")
                }

                val checkinLayout = createDetailItem("🕐 Masuk", checkin)
                val checkoutLayout = createDetailItem("🕐 Keluar", checkout)
                val confidenceLayout = createDetailItem("📊 Akurasi", "${normalizedConfidence}%")

                detailsLayout.addView(checkinLayout)
                detailsLayout.addView(checkoutLayout)
                detailsLayout.addView(confidenceLayout)

                addView(headerLayout)
                addView(detailsLayout)
            } else {
                addView(headerLayout)
            }
        }
    }

    private fun createDetailItem(label: String, value: String): LinearLayout {
        return LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(8, 0, 8, 0)

            val labelText = TextView(requireContext()).apply {
                text = label
                textSize = 12f
                setTextColor(Color.parseColor("#666666"))
                gravity = android.view.Gravity.CENTER
            }

            val valueText = TextView(requireContext()).apply {
                text = value
                textSize = 14f
                setTextColor(Color.parseColor("#2E2E2E"))
                typeface = Typeface.DEFAULT_BOLD
                gravity = android.view.Gravity.CENTER
                setPadding(0, 4, 0, 0)
            }

            addView(labelText)
            addView(valueText)
        }
    }
    // MODIFIED: Export Excel with attendance status - only count passed days
    private fun exportToExcel() {
        // Check permissions first
        if (!checkStoragePermissions()) {
            requestStoragePermissions()
            return
        }

        val database = FirebaseDatabase.getInstance()
        val absensiRef = database.reference.child("absensi")
        val usersRef = database.reference.child("users")

        // Get current month dates
        val calendar = Calendar.getInstance()
        val currentMonth = calendar.get(Calendar.MONTH)
        val currentYear = calendar.get(Calendar.YEAR)
        val today = Calendar.getInstance().time // Get today's date

        calendar.set(currentYear, currentMonth, 1)
        val firstDay = calendar.time

        calendar.set(currentYear, currentMonth, calendar.getActualMaximum(Calendar.DAY_OF_MONTH))
        val lastDay = calendar.time

        val monthDates = mutableListOf<String>()
        val passedDates = mutableListOf<String>() // NEW: Only dates that have passed

        calendar.time = firstDay
        while (!calendar.time.after(lastDay)) {
            val dateStr = dateFormat.format(calendar.time)
            monthDates.add(dateStr)

            // NEW: Only add to passedDates if the date is today or before
            if (!calendar.time.after(today)) {
                passedDates.add(dateStr)
            }

            calendar.add(Calendar.DAY_OF_MONTH, 1)
        }

        // Show loading dialog
        val loadingDialog = AlertDialog.Builder(requireContext())
            .setMessage("Sedang mengekspor data...")
            .setCancelable(false)
            .create()
        loadingDialog.show()

        usersRef.addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(usersSnapshot: DataSnapshot) {
                val employees = mutableMapOf<String, String>()

                // Load employee names from SharedPreferences
                val sharedPref = requireContext().getSharedPreferences("employee_names", android.content.Context.MODE_PRIVATE)
                val employeeNames = mutableMapOf<String, String>()
                val allEntries = sharedPref.all
                for ((key, value) in allEntries) {
                    employeeNames[key] = value.toString()
                }

                for (userSnapshot in usersSnapshot.children) {
                    val key = userSnapshot.key ?: continue
                    val fingerprintId = key.toIntOrNull()

                    if (fingerprintId != null) {
                        val enrolled = userSnapshot.child("enrolled").getValue(Boolean::class.java) ?: false
                        val storedFingerprintId = userSnapshot.child("fingerprint_id").getValue(Int::class.java) ?: 0

                        if (enrolled && storedFingerprintId == fingerprintId) {
                            val name = employeeNames[fingerprintId.toString()] ?: "Karyawan $fingerprintId"
                            employees[fingerprintId.toString()] = name
                        }
                    }
                }

                absensiRef.addListenerForSingleValueEvent(object : ValueEventListener {
                    override fun onDataChange(absensiSnapshot: DataSnapshot) {
                        try {
                            val workbook = XSSFWorkbook()

                            // Create Summary Sheet with status - pass passedDates for calculation
                            createSummarySheetWithStatusAndPassedDays(workbook, employees, absensiSnapshot, monthDates, passedDates)

                            // Create Detailed Sheet with status
                            createDetailedSheetWithStatus(workbook, employees, absensiSnapshot, monthDates)

                            saveWorkbook(workbook, loadingDialog)
                        } catch (e: Exception) {
                            loadingDialog.dismiss()
                            Log.e("ExcelExport", "Error creating workbook: ${e.message}", e)
                            showErrorDialog("Error membuat file Excel: ${e.message}")
                        }
                    }

                    override fun onCancelled(error: DatabaseError) {
                        loadingDialog.dismiss()
                        showErrorDialog("Error mengambil data absensi: ${error.message}")
                    }
                })
            }

            override fun onCancelled(error: DatabaseError) {
                loadingDialog.dismiss()
                showErrorDialog("Error mengambil data pengguna: ${error.message}")
            }
        })
    }

    // NEW: Modified summary sheet creation with separate calculation for passed days
    private fun createSummarySheetWithStatusAndPassedDays(
        workbook: XSSFWorkbook,
        employees: Map<String, String>,
        absensiSnapshot: DataSnapshot,
        monthDates: List<String>,
        passedDates: List<String> // NEW: Only dates that have passed
    ) {
        val sheet = workbook.createSheet("Ringkasan Bulanan")

        // Create styles
        val headerStyle = workbook.createCellStyle().apply {
            val font = workbook.createFont().apply {
                bold = true
                color = org.apache.poi.ss.usermodel.IndexedColors.WHITE.index
            }
            setFont(font)
            setFillForegroundColor(org.apache.poi.ss.usermodel.IndexedColors.DARK_BLUE.index)
            fillPattern = org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND
            setBorderBottom(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderTop(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderRight(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderLeft(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            alignment = org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER
        }

        val dataStyle = workbook.createCellStyle().apply {
            setBorderBottom(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderTop(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderRight(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderLeft(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            alignment = org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER
        }

        // Title
        val titleRow = sheet.createRow(0)
        val titleCell = titleRow.createCell(0)
        val currentDate = SimpleDateFormat("dd MMMM yyyy", Locale("id", "ID")).format(Date())
        titleCell.setCellValue("REKAP ABSENSI BULANAN - ${SimpleDateFormat("MMMM yyyy", Locale("id", "ID")).format(Date())} (s/d $currentDate)")

        val titleStyle = workbook.createCellStyle().apply {
            val font = workbook.createFont().apply {
                bold = true
                fontHeightInPoints = 16
            }
            setFont(font)
            alignment = org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER
        }
        titleCell.cellStyle = titleStyle

        // Merge title cells
        sheet.addMergedRegion(org.apache.poi.ss.util.CellRangeAddress(0, 0, 0, 9)) // Extended to accommodate new column

        // Headers - NEW: Added column for total working days passed
        val headerRow = sheet.createRow(2)
        val headers = arrayOf(
            "No",
            "Nama Karyawan",
            "Hadir Tepat Waktu",
            "Terlambat",
            "Tidak Hadir",
            "Hari Kerja Berlalu", // NEW
            "Total Hari Kerja",
            "Persentase Kehadiran",
            "Persentase Keterlambatan",
            "Status"
        )
        headers.forEachIndexed { index, header ->
            val cell = headerRow.createCell(index)
            cell.setCellValue(header)
            cell.cellStyle = headerStyle
        }

        var rowNum = 3
        var no = 1

        for ((fingerprintId, employeeName) in employees) {
            val attendanceMap = mutableMapOf<String, Map<String, String>>()

            // Collect attendance data for this employee
            for (recordSnapshot in absensiSnapshot.children) {
                val checkinTime = recordSnapshot.child("checkin_time").value?.toString()
                val checkoutTime = recordSnapshot.child("checkout_time").value?.toString()
                val recordFingerprintId = recordSnapshot.child("fingerprint_id").value?.toString()

                if (checkinTime != null && recordFingerprintId == fingerprintId) {
                    val parts = checkinTime.split(" ")
                    if (parts.size == 2) {
                        val recordDate = parts[1]
                        if (monthDates.contains(recordDate)) {
                            val status = getAttendanceStatus(parts[0])
                            attendanceMap[recordDate] = mapOf(
                                "checkin" to parts[0],
                                "checkout" to (checkoutTime ?: "-"),
                                "status" to status
                            )
                        }
                    }
                }
            }

            // Calculate working days for full month (exclude Sundays)
            var totalWorkingDays = 0
            for (dateStr in monthDates) {
                val date = dateFormat.parse(dateStr)!!
                val dayOfWeek = Calendar.getInstance().apply { time = date }.get(Calendar.DAY_OF_WEEK)
                if (dayOfWeek != Calendar.SUNDAY) {
                    totalWorkingDays++
                }
            }

            // NEW: Calculate working days that have passed (exclude Sundays)
            var passedWorkingDays = 0
            var presentDays = 0
            var lateDays = 0

            for (dateStr in passedDates) { // Only count passed dates
                val date = dateFormat.parse(dateStr)!!
                val dayOfWeek = Calendar.getInstance().apply { time = date }.get(Calendar.DAY_OF_WEEK)

                if (dayOfWeek != Calendar.SUNDAY) {
                    passedWorkingDays++
                    if (attendanceMap.containsKey(dateStr)) {
                        val status = attendanceMap[dateStr]?.get("status") ?: STATUS_TIDAK_HADIR
                        when (status) {
                            STATUS_HADIR -> presentDays++
                            STATUS_TERLAMBAT -> lateDays++
                        }
                    }
                }
            }

            val absentDays = passedWorkingDays - presentDays - lateDays

            // NEW: Calculate percentages based on passed working days only
            val attendancePercentage = if (passedWorkingDays > 0) {
                ((presentDays + lateDays).toDouble() / passedWorkingDays * 100)
            } else 100.0 // If no working days have passed yet, consider as 100%

            val latePercentage = if (passedWorkingDays > 0) {
                (lateDays.toDouble() / passedWorkingDays * 100)
            } else 0.0

            val status = when {
                passedWorkingDays == 0 -> "Belum Ada Data"
                attendancePercentage >= 95 && latePercentage <= 5 -> "Sangat Baik"
                attendancePercentage >= 85 && latePercentage <= 15 -> "Baik"
                attendancePercentage >= 75 -> "Cukup"
                else -> "Kurang"
            }

            val row = sheet.createRow(rowNum++)
            row.createCell(0).apply { setCellValue(no.toDouble()); cellStyle = dataStyle }
            row.createCell(1).apply { setCellValue(employeeName); cellStyle = dataStyle }
            row.createCell(2).apply { setCellValue(presentDays.toDouble()); cellStyle = dataStyle }
            row.createCell(3).apply { setCellValue(lateDays.toDouble()); cellStyle = dataStyle }
            row.createCell(4).apply { setCellValue(absentDays.toDouble()); cellStyle = dataStyle }
            row.createCell(5).apply { setCellValue(passedWorkingDays.toDouble()); cellStyle = dataStyle } // NEW
            row.createCell(6).apply { setCellValue(totalWorkingDays.toDouble()); cellStyle = dataStyle }
            row.createCell(7).apply { setCellValue("${String.format("%.1f", attendancePercentage)}%"); cellStyle = dataStyle }
            row.createCell(8).apply { setCellValue("${String.format("%.1f", latePercentage)}%"); cellStyle = dataStyle }
            row.createCell(9).apply { setCellValue(status); cellStyle = dataStyle }

            no++
        }

        // NEW: Add explanation note
        val noteRow = sheet.createRow(rowNum + 2)
        noteRow.createCell(0).setCellValue("Catatan:")
        noteRow.createCell(1).setCellValue("Persentase dihitung berdasarkan hari kerja yang sudah berlalu (${SimpleDateFormat("dd MMMM yyyy", Locale("id", "ID")).format(Date())})")

        // Set column widths
        sheet.setColumnWidth(0, 1500)   // No
        sheet.setColumnWidth(1, 6000)   // Nama Karyawan
        sheet.setColumnWidth(2, 4000)   // Hadir Tepat Waktu
        sheet.setColumnWidth(3, 3000)   // Terlambat
        sheet.setColumnWidth(4, 3500)   // Tidak Hadir
        sheet.setColumnWidth(5, 4000)   // Hari Kerja Berlalu (NEW)
        sheet.setColumnWidth(6, 4000)   // Total Hari Kerja
        sheet.setColumnWidth(7, 4500)   // Persentase Kehadiran
        sheet.setColumnWidth(8, 5000)   // Persentase Keterlambatan
        sheet.setColumnWidth(9, 3000)   // Status
    }
    private fun createDetailedSheetWithStatus(
        workbook: XSSFWorkbook,
        employees: Map<String, String>,
        absensiSnapshot: DataSnapshot,
        monthDates: List<String>
    ) {
        val sheet = workbook.createSheet("Detail Harian")

        // Create styles
        val headerStyle = workbook.createCellStyle().apply {
            val font = workbook.createFont().apply {
                bold = true
                color = org.apache.poi.ss.usermodel.IndexedColors.WHITE.index
            }
            setFont(font)
            setFillForegroundColor(org.apache.poi.ss.usermodel.IndexedColors.DARK_GREEN.index)
            fillPattern = org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND
            setBorderBottom(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderTop(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderRight(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderLeft(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            alignment = org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER
        }

        val presentStyle = workbook.createCellStyle().apply {
            setFillForegroundColor(org.apache.poi.ss.usermodel.IndexedColors.LIGHT_GREEN.index)
            fillPattern = org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND
            setBorderBottom(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderTop(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderRight(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderLeft(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            alignment = org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER
        }

        val lateStyle = workbook.createCellStyle().apply {
            setFillForegroundColor(org.apache.poi.ss.usermodel.IndexedColors.LIGHT_ORANGE.index)
            fillPattern = org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND
            setBorderBottom(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderTop(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderRight(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderLeft(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            alignment = org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER
        }

        val absentStyle = workbook.createCellStyle().apply {
            setFillForegroundColor(org.apache.poi.ss.usermodel.IndexedColors.LIGHT_ORANGE.index)
            fillPattern = org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND
            setBorderBottom(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderTop(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderRight(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderLeft(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            alignment = org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER
        }

        val holidayStyle = workbook.createCellStyle().apply {
            setFillForegroundColor(org.apache.poi.ss.usermodel.IndexedColors.GREY_25_PERCENT.index)
            fillPattern = org.apache.poi.ss.usermodel.FillPatternType.SOLID_FOREGROUND
            setBorderBottom(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderTop(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderRight(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            setBorderLeft(org.apache.poi.ss.usermodel.BorderStyle.THIN)
            alignment = org.apache.poi.ss.usermodel.HorizontalAlignment.CENTER
        }

        // Title
        val titleRow = sheet.createRow(0)
        val titleCell = titleRow.createCell(0)
        titleCell.setCellValue("DETAIL ABSENSI HARIAN - ${SimpleDateFormat("MMMM yyyy", Locale("id", "ID")).format(Date())}")

        // Headers
        val headerRow = sheet.createRow(2)
        val headers = mutableListOf("Nama Karyawan")

        // Add date headers
        monthDates.forEach { dateStr ->
            val date = dateFormat.parse(dateStr)!!
            val dayFormat = SimpleDateFormat("dd", Locale.getDefault())
            headers.add(dayFormat.format(date))
        }

        headers.forEachIndexed { index, header ->
            val cell = headerRow.createCell(index)
            cell.setCellValue(header)
            cell.cellStyle = headerStyle
        }

        var rowNum = 3

        for ((fingerprintId, employeeName) in employees) {
            val attendanceMap = mutableMapOf<String, Map<String, String>>()

            // Collect attendance data for this employee
            for (recordSnapshot in absensiSnapshot.children) {
                val checkinTime = recordSnapshot.child("checkin_time").value?.toString()
                val checkoutTime = recordSnapshot.child("checkout_time").value?.toString()
                val recordFingerprintId = recordSnapshot.child("fingerprint_id").value?.toString()

                if (checkinTime != null && recordFingerprintId == fingerprintId) {
                    val parts = checkinTime.split(" ")
                    if (parts.size == 2) {
                        val recordDate = parts[1]
                        if (monthDates.contains(recordDate)) {
                            val status = getAttendanceStatus(parts[0])
                            attendanceMap[recordDate] = mapOf(
                                "checkin" to parts[0],
                                "checkout" to (checkoutTime ?: "-"),
                                "status" to status
                            )
                        }
                    }
                }
            }

            val row = sheet.createRow(rowNum++)

            // Employee name
            val nameCell = row.createCell(0)
            nameCell.setCellValue(employeeName)
            nameCell.cellStyle = headerStyle

            // Add attendance data for each date
            monthDates.forEachIndexed { index, dateStr ->
                val date = dateFormat.parse(dateStr)!!
                val dayOfWeek = Calendar.getInstance().apply { time = date }.get(Calendar.DAY_OF_WEEK)
                val cell = row.createCell(index + 1)

                when {
                    dayOfWeek == Calendar.SUNDAY -> {
                        cell.setCellValue("L")  // L for Libur (Holiday)
                        cell.cellStyle = holidayStyle
                    }
                    attendanceMap.containsKey(dateStr) -> {
                        val record = attendanceMap[dateStr]!!
                        val status = record["status"]!!
                        when (status) {
                            STATUS_HADIR -> {
                                cell.setCellValue("✓")  // Check mark for present
                                cell.cellStyle = presentStyle
                            }
                            STATUS_TERLAMBAT -> {
                                cell.setCellValue("T")  // T for Terlambat (Late)
                                cell.cellStyle = lateStyle
                            }
                            else -> {
                                cell.setCellValue("✗")  // X for absent
                                cell.cellStyle = absentStyle
                            }
                        }
                    }
                    else -> {
                        cell.setCellValue("✗")  // X for absent
                        cell.cellStyle = absentStyle
                    }
                }
            }
        }

        // Legend
        val legendStartRow = rowNum + 2
        sheet.createRow(legendStartRow).createCell(0).setCellValue("Keterangan:")
        sheet.createRow(legendStartRow + 1).apply {
            createCell(0).apply { setCellValue("✓"); cellStyle = presentStyle }
            createCell(1).setCellValue("= Hadir Tepat Waktu")
        }
        sheet.createRow(legendStartRow + 2).apply {
            createCell(0).apply { setCellValue("T"); cellStyle = lateStyle }
            createCell(1).setCellValue("= Terlambat")
        }
        sheet.createRow(legendStartRow + 3).apply {
            createCell(0).apply { setCellValue("✗"); cellStyle = absentStyle }
            createCell(1).setCellValue("= Tidak Hadir")
        }
        sheet.createRow(legendStartRow + 4).apply {
            createCell(0).apply { setCellValue("L"); cellStyle = holidayStyle }
            createCell(1).setCellValue("= Libur (Minggu)")
        }

        // Set column widths
        sheet.setColumnWidth(0, 6000)  // Manual width for employee names

        // Set uniform width for date columns
        for (i in 1 until headers.size) {
            sheet.setColumnWidth(i, 1000)
        }
    }

    // Storage permission methods
    private fun checkStoragePermissions(): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestStoragePermissions() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            try {
                val intent = Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                intent.data = android.net.Uri.parse("package:${requireContext().packageName}")
                startActivity(intent)
            } catch (e: Exception) {
                val intent = Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                startActivity(intent)
            }
        } else {
            ActivityCompat.requestPermissions(
                requireActivity(),
                arrayOf(
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    Manifest.permission.READ_EXTERNAL_STORAGE
                ),
                REQUEST_STORAGE_PERMISSION
            )
        }
    }

    private val REQUEST_STORAGE_PERMISSION = 1002

    private fun saveWorkbook(workbook: XSSFWorkbook, loadingDialog: AlertDialog) {
        try {
            val downloadFolder = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

            if (!downloadFolder.exists()) {
                loadingDialog.dismiss()
                showErrorDialog("Folder Downloads tidak dapat diakses")
                return
            }

            if (!downloadFolder.canWrite()) {
                loadingDialog.dismiss()
                showErrorDialog("Tidak dapat menulis ke folder Downloads")
                return
            }

            val monthName = SimpleDateFormat("MMMM_yyyy", Locale("id", "ID")).format(Date())
            val timestamp = SimpleDateFormat("ddMMyyyy_HHmmss", Locale.getDefault()).format(Date())
            val fileName = "Rekap_Absensi_${monthName}_$timestamp.xlsx"
            val file = File(downloadFolder, fileName)

            Log.d("ExcelExport", "Saving file to: ${file.absolutePath}")

            val outputStream = file.outputStream()
            workbook.write(outputStream)
            outputStream.flush()
            outputStream.close()
            workbook.close()

            loadingDialog.dismiss()

            if (file.exists() && file.length() > 0) {
                Log.d("ExcelExport", "File created successfully. Size: ${file.length()} bytes")
                showSuccessDialog(file)
            } else {
                showErrorDialog("File gagal dibuat atau berukuran 0 bytes")
            }

        } catch (e: Exception) {
            loadingDialog.dismiss()
            Log.e("ExcelExport", "Error saving workbook: ${e.message}", e)
            showErrorDialog("Terjadi kesalahan saat menyimpan file: ${e.message}")
        }
    }

    private fun showSuccessDialog(file: File) {
        AlertDialog.Builder(requireContext())
            .setTitle("✅ Export Berhasil")
            .setMessage(
                "File Excel berhasil disimpan:\n\n" +
                        "📁 ${file.absolutePath}\n" +
                        "💾 Ukuran: ${file.length() / 1024} KB\n\n" +
                        "📊 File berisi:\n" +
                        "• Sheet Ringkasan Bulanan (dengan status keterlambatan)\n" +
                        "• Sheet Detail Harian (dengan indikator T=Terlambat)"
            )
            .setPositiveButton("OK") { dialog, _ -> dialog.dismiss() }
            .setNeutralButton("Buka Folder") { _, _ ->
                try {
                    val intent = Intent(Intent.ACTION_VIEW)
                    val uri = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                        androidx.core.content.FileProvider.getUriForFile(
                            requireContext(),
                            "${requireContext().packageName}.fileprovider",
                            file.parentFile!!
                        )
                    } else {
                        android.net.Uri.fromFile(file.parentFile)
                    }
                    intent.setDataAndType(uri, "resource/folder")
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    startActivity(intent)
                } catch (e: Exception) {
                    Log.e("ExcelExport", "Error opening folder: ${e.message}")
                    Toast.makeText(requireContext(), "Tidak dapat membuka folder: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    private fun showErrorDialog(message: String) {
        AlertDialog.Builder(requireContext())
            .setTitle("❌ Error Export")
            .setMessage(message)
            .setPositiveButton("OK") { dialog, _ -> dialog.dismiss() }
            .show()
    }
}