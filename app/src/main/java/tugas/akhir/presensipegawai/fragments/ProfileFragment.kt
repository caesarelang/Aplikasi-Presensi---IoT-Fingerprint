package tugas.akhir.presensipegawai.fragments

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import tugas.akhir.presensipegawai.LoginActivity
import tugas.akhir.presensipegawai.R

class ProfileFragment : Fragment() {
    private lateinit var auth: FirebaseAuth

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_profile, container, false)

        auth = FirebaseAuth.getInstance()
        val user = auth.currentUser

        val nameTextView = view.findViewById<TextView>(R.id.nameTextView)
        val phoneTextView = view.findViewById<TextView>(R.id.phoneTextView)
        val emailTextView = view.findViewById<TextView>(R.id.emailTextView)
        val logoutButton = view.findViewById<Button>(R.id.logoutButton)

        // Mengambil data dari Firebase Realtime Database
        if (user != null) {
            val uid = user.uid
            val userRef = FirebaseDatabase.getInstance().getReference("users/$uid")

            userRef.addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val nama = snapshot.child("name").value?.toString() ?: "Nama Tidak Tersedia"
                    val telepon = snapshot.child("phone").value?.toString() ?: "Telepon Tidak Tersedia"
                    val email = snapshot.child("email").value?.toString() ?: "Email Tidak Tersedia"

                    nameTextView.text = "$nama"
                    phoneTextView.text = "Telepon : $telepon"
                    emailTextView.text = "Email : $email"
                }

                override fun onCancelled(error: DatabaseError) {
                    // Handle error
                    nameTextView.text = "Gagal memuat data"
                }
            })
        }

        logoutButton.setOnClickListener {
            auth.signOut()

            val sharedPreferences = activity?.getSharedPreferences("UserPreferences", Context.MODE_PRIVATE)
            val editor = sharedPreferences?.edit()
            editor?.putBoolean("isLoggedIn", false)
            editor?.apply()

            startActivity(Intent(activity, LoginActivity::class.java))
            activity?.finish()
        }

        return view
    }
}