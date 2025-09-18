package tugas.akhir.presensipegawai.model

data class User(
    var fingerprintId: Int = 0,
    var enrolled: Boolean = false,
    var enrollmentTime: String = "",    // Sesuai "enrollment_time" di Firebase

    // Field untuk admin user
    var email: String = "",
    var name: String = "",
    var phone: String = "",
    var role: String = "",

    // Field tambahan untuk UI
    var displayName: String = ""
) {
    constructor() : this(0, false, "", "", "", "", "", "")

    // Getter untuk compatibility dengan Firebase field names
    fun getEnrollment_time(): String = enrollmentTime
    fun setEnrollment_time(value: String) { enrollmentTime = value }

    fun getFingerprint_id(): Int = fingerprintId
    fun setFingerprint_id(value: Int) { fingerprintId = value }
}

data class AbsensiRecord(
    val id: String = "",
    val checkinTime: String = "",
    val checkinUnixTs: Long = 0,
    val checkoutTime: String = "",
    val checkoutUnixTs: Long = 0,
    val confidence: Int = 0,
    val deviceId: String = "",
    val fingerprintId: Int = 0,
    val status: String = "",
    val timestamp: String = "",
    var employeeName: String = "", // Nama karyawan
    var isLate: Boolean = false // Status keterlambatan
)

data class HomeRecapModel(
    val name: String,
    val fingerprintId: Int,
    val status: String,
    val checkIn: String,
    val checkOut: String,
    val isLate: Boolean = false
)