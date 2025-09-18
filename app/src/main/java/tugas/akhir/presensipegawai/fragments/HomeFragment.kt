package tugas.akhir.presensipegawai.fragments

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import tugas.akhir.presensipegawai.R
import tugas.akhir.presensipegawai.adapter.HomeRecapAdapter
import tugas.akhir.presensipegawai.model.HomeRecapModel
import tugas.akhir.presensipegawai.model.User
import tugas.akhir.presensipegawai.model.AbsensiRecord
import java.text.SimpleDateFormat
import java.util.*

class HomeFragment : Fragment() {
    private lateinit var recyclerView: RecyclerView
    private lateinit var dailyRecapAdapter: HomeRecapAdapter
    private val dailyRecapList = mutableListOf<HomeRecapModel>()
    private lateinit var tvTotalPresent: TextView
    private lateinit var tvTotalAbsent: TextView
    private var usersListener: ValueEventListener? = null
    private var absensiListener: ValueEventListener? = null

    // Map untuk menyimpan nama karyawan berdasarkan fingerprint ID
    private val employeeNames = mutableMapOf<Int, String>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_home, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        recyclerView = view.findViewById(R.id.HomeRekapRecyclerView)
        tvTotalPresent = view.findViewById(R.id.tvTotalPresent)
        tvTotalAbsent = view.findViewById(R.id.tvTotalAbsent)

        recyclerView.layoutManager = LinearLayoutManager(context)
        dailyRecapAdapter = HomeRecapAdapter(dailyRecapList)
        recyclerView.adapter = dailyRecapAdapter

        // Load nama karyawan yang sudah disimpan
        loadEmployeeNames()

        // Fetch data users dan absensi
        fetchUsersData()
        fetchAbsensiData()
    }

    private fun loadEmployeeNames() {
        val sharedPref = requireContext().getSharedPreferences("employee_names", Context.MODE_PRIVATE)
        val allEntries = sharedPref.all

        for ((key, value) in allEntries) {
            try {
                val fingerprintId = key.toInt()
                employeeNames[fingerprintId] = value.toString()
            } catch (e: NumberFormatException) {
                Log.e("HomeFragment", "Invalid fingerprint ID in SharedPreferences: $key")
            }
        }
    }

    private fun saveEmployeeName(fingerprintId: Int, name: String) {
        val sharedPref = requireContext().getSharedPreferences("employee_names", Context.MODE_PRIVATE)
        with(sharedPref.edit()) {
            putString(fingerprintId.toString(), name)
            apply()
        }
        employeeNames[fingerprintId] = name
    }

    private fun getEmployeeName(fingerprintId: Int): String {
        return employeeNames[fingerprintId] ?: "Karyawan $fingerprintId"
    }

    private fun fetchUsersData() {
        val database = FirebaseDatabase.getInstance().reference.child("users")

        usersListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!isAdded) return // Fragment sudah di-destroy

                // Clear existing employee names dari SharedPreferences untuk sync ulang
                // Hanya ambil data yang benar-benar ada di Firebase
                val validFingerprintIds = mutableSetOf<Int>()

                for (userSnapshot in snapshot.children) {
                    val key = userSnapshot.key ?: continue

                    // Cek apakah key adalah fingerprint ID (angka)
                    val fingerprintId = key.toIntOrNull()
                    if (fingerprintId != null) {
                        // Validasi apakah ini benar-benar data fingerprint user yang valid
                        val enrolled = userSnapshot.child("enrolled").getValue(Boolean::class.java) ?: false
                        val storedFingerprintId = userSnapshot.child("fingerprint_id").getValue(Int::class.java)

                        // Hanya proses jika enrolled = true dan fingerprint_id sesuai
                        if (enrolled && storedFingerprintId == fingerprintId) {
                            validFingerprintIds.add(fingerprintId)

                            // Jika belum ada nama untuk fingerprint ID ini, buat default
                            if (!employeeNames.containsKey(fingerprintId)) {
                                val defaultName = "Karyawan $fingerprintId"
                                saveEmployeeName(fingerprintId, defaultName)
                            }

                            Log.d("HomeFragment", "Valid Fingerprint User loaded: FP ID $fingerprintId, Enrolled: $enrolled, Name: ${getEmployeeName(fingerprintId)}")
                        } else {
                            Log.w("HomeFragment", "Invalid or incomplete fingerprint user data: FP ID $fingerprintId, Enrolled: $enrolled, Stored FP ID: $storedFingerprintId")
                        }
                    } else {
                        // Ini adalah data admin user (dengan email, name, dll)
                        val adminUser = userSnapshot.getValue(User::class.java)
                        Log.d("HomeFragment", "Admin User loaded: ${adminUser?.name}")
                    }
                }

                // Hapus employee names yang tidak valid dari SharedPreferences dan memory
                val currentEmployeeIds = employeeNames.keys.toSet()
                val invalidIds = currentEmployeeIds - validFingerprintIds

                if (invalidIds.isNotEmpty() && isAdded) {
                    Log.d("HomeFragment", "Removing invalid employee IDs: $invalidIds")
                    try {
                        val sharedPref = requireContext().getSharedPreferences("employee_names", Context.MODE_PRIVATE)
                        val editor = sharedPref.edit()

                        for (invalidId in invalidIds) {
                            editor.remove(invalidId.toString())
                            employeeNames.remove(invalidId)
                        }
                        editor.apply()
                    } catch (e: Exception) {
                        Log.e("HomeFragment", "Error removing invalid employee names: ${e.message}")
                    }
                }

                Log.d("HomeFragment", "Final valid employees: ${employeeNames.keys}")
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("HomeFragment", "Error fetching users: ${error.message}")
            }
        }

        database.addValueEventListener(usersListener!!)
    }

    private fun fetchAbsensiData() {
        val database = FirebaseDatabase.getInstance().reference.child("absensi")

        absensiListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!isAdded) return // Fragment sudah di-destroy

                dailyRecapList.clear()
                val todayRecords = mutableMapOf<Int, AbsensiRecord>()

                for (recordSnapshot in snapshot.children) {
                    // Baca field manual sesuai struktur Firebase
                    val fingerprintId = recordSnapshot.child("fingerprint_id").getValue(Int::class.java) ?: continue
                    val checkinTime = recordSnapshot.child("checkin_time").getValue(String::class.java) ?: ""
                    val checkoutTime = recordSnapshot.child("checkout_time").getValue(String::class.java) ?: ""
                    val status = recordSnapshot.child("status").getValue(String::class.java) ?: ""
                    val timestamp = recordSnapshot.child("timestamp").getValue(String::class.java) ?: ""
                    val checkinUnixTs = recordSnapshot.child("checkin_unix_ts").getValue(Long::class.java) ?: 0L
                    val checkoutUnixTs = recordSnapshot.child("checkout_unix_ts").getValue(Long::class.java) ?: 0L

                    // Pastikan record memiliki fingerprint_id yang valid
                    if (fingerprintId <= 0) {
                        Log.w("HomeFragment", "Invalid fingerprint_id: $fingerprintId")
                        continue
                    }

                    // Buat object AbsensiRecord manual
                    val record = AbsensiRecord(
                        id = recordSnapshot.key ?: "",
                        fingerprintId = fingerprintId,
                        checkinTime = checkinTime,
                        checkoutTime = checkoutTime,
                        status = status,
                        timestamp = timestamp,
                        checkinUnixTs = checkinUnixTs,
                        checkoutUnixTs = checkoutUnixTs,
                        employeeName = getEmployeeName(fingerprintId),
                        isLate = checkIfLate(checkinTime)
                    )

                    Log.d("HomeFragment", "Record loaded: FP=$fingerprintId, Status=$status, CheckIn=$checkinTime, CheckOut=$checkoutTime")

                    // Filter untuk hari ini saja
                    if (isToday(timestamp)) {
                        // Simpan atau update record untuk fingerprint ID ini
                        val existingRecord = todayRecords[fingerprintId]
                        if (existingRecord == null || checkinUnixTs > existingRecord.checkinUnixTs) {
                            todayRecords[fingerprintId] = record
                        }
                    }
                }

                // Buat daftar semua karyawan yang terdaftar (hanya yang memiliki fingerprint)
                val allEmployees = employeeNames.keys.toSet()
                val presentEmployees = todayRecords.keys.toSet()
                val absentEmployees = allEmployees - presentEmployees

                // Convert record yang hadir ke HomeRecapModel
                for (record in todayRecords.values) {
                    val displayStatus = when {
                        record.checkoutTime.isNotEmpty() && record.checkoutTime != "" -> "Pulang"
                        record.checkinTime.isNotEmpty() && record.checkinTime != "" -> "Hadir"
                        else -> "Belum Absen"
                    }

                    dailyRecapList.add(
                        HomeRecapModel(
                            name = record.employeeName,
                            fingerprintId = record.fingerprintId,
                            status = displayStatus,
                            checkIn = if (record.checkinTime.isNotEmpty() && record.checkinTime != "") record.checkinTime else "-",
                            checkOut = if (record.checkoutTime.isNotEmpty() && record.checkoutTime != "") record.checkoutTime else "-",
                            isLate = record.isLate
                        )
                    )
                }

                // Tambahkan karyawan yang tidak hadir
                for (fingerprintId in absentEmployees) {
                    dailyRecapList.add(
                        HomeRecapModel(
                            name = getEmployeeName(fingerprintId),
                            fingerprintId = fingerprintId,
                            status = "Tidak Hadir",
                            checkIn = "-",
                            checkOut = "-",
                            isLate = false
                        )
                    )
                }

                // Update statistik
                val totalPresent = dailyRecapList.count { it.status == "Hadir" || it.status == "Pulang" }
                val totalAbsent = dailyRecapList.count { it.status == "Tidak Hadir" }

                tvTotalPresent.text = "Total Hadir: $totalPresent"
                tvTotalAbsent.text = "Total Tidak Hadir: $totalAbsent"

                // Sort berdasarkan status (Hadir/Pulang dulu, kemudian Tidak Hadir)
                dailyRecapList.sortWith { a, b ->
                    when {
                        a.status == "Tidak Hadir" && b.status != "Tidak Hadir" -> 1
                        a.status != "Tidak Hadir" && b.status == "Tidak Hadir" -> -1
                        else -> a.name.compareTo(b.name)
                    }
                }

                dailyRecapAdapter.notifyDataSetChanged()

                Log.d("HomeFragment", "Data loaded - Present: $totalPresent, Absent: $totalAbsent, Total employees: ${employeeNames.size}")
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("HomeFragment", "Error fetching absensi: ${error.message}")
            }
        }

        database.addValueEventListener(absensiListener!!)
    }

    // Don't forget to clean up the listeners when the fragment is destroyed
    override fun onDestroyView() {
        super.onDestroyView()

        // Remove listeners to prevent memory leaks
        usersListener?.let {
            FirebaseDatabase.getInstance().reference.child("users").removeEventListener(it)
        }

        absensiListener?.let {
            FirebaseDatabase.getInstance().reference.child("absensi").removeEventListener(it)
        }
    }

    private fun isToday(timestamp: String): Boolean {
        return try {
            val dateFormat = SimpleDateFormat("HH:mm dd-MM-yyyy", Locale.getDefault())
            val recordDate = dateFormat.parse(timestamp)
            val today = Calendar.getInstance().time
            val todayFormat = SimpleDateFormat("dd-MM-yyyy", Locale.getDefault())

            todayFormat.format(recordDate) == todayFormat.format(today)
        } catch (e: Exception) {
            Log.e("HomeFragment", "Error parsing date: $timestamp", e)
            true // Default ke true jika tidak bisa parse
        }
    }

    private fun checkIfLate(checkinTime: String): Boolean {
        if (checkinTime.isEmpty()) return false

        return try {
            val timeFormat = SimpleDateFormat("HH:mm dd-MM-yyyy", Locale.getDefault())
            val checkinDate = timeFormat.parse(checkinTime) ?: return false

            val calendar = Calendar.getInstance()
            calendar.time = checkinDate
            val checkinHour = calendar.get(Calendar.HOUR_OF_DAY)
            val checkinMinute = calendar.get(Calendar.MINUTE)

            // Jam 7:00 = 420 menit dari 00:00
            // Jam 8:00 = 480 menit dari 00:00 (batas telat 1 jam)
            val checkinInMinutes = checkinHour * 60 + checkinMinute
            val lateThreshold = 8 * 60 // 08:00

            checkinInMinutes > lateThreshold
        } catch (e: Exception) {
            Log.e("HomeFragment", "Error checking late status: $checkinTime", e)
            false
        }
    }

    // Function untuk mengubah nama karyawan (bisa dipanggil dari activity lain)
    fun updateEmployeeName(fingerprintId: Int, newName: String) {
        saveEmployeeName(fingerprintId, newName)
        // Refresh data
        fetchAbsensiData()
    }
}