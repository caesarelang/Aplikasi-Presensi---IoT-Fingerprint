package tugas.akhir.presensipegawai

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.view.animation.AnimationUtils
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        // Referensi ke elemen UI
        val logo: ImageView = findViewById(R.id.imageLogo)

        // Load animasi
        val slideInAnimation = AnimationUtils.loadAnimation(this, R.anim.fade_in)
        logo.startAnimation(slideInAnimation)
        logo.visibility = android.view.View.VISIBLE // Menampilkan logo sebelum animasi

        // Set listener untuk animasi
        slideInAnimation.setAnimationListener(object : android.view.animation.Animation.AnimationListener {
            override fun onAnimationStart(animation: android.view.animation.Animation?) {
                // Tidak ada aksi di awal animasi
            }

            override fun onAnimationEnd(animation: android.view.animation.Animation?) {
                // Menampilkan logo beberapa saat sebelum pindah activity
                Handler().postDelayed({
                    // Periksa status login
                    val sharedPreferences = getSharedPreferences("UserPreferences", MODE_PRIVATE)
                    val isLoggedIn = sharedPreferences.getBoolean("isLoggedIn", false)

                    if (isLoggedIn) {
                        // Jika pengguna sudah login, langsung ke MainActivity
                        val intent = Intent(this@SplashActivity, MainActivity::class.java)
                        startActivity(intent)
                    } else {
                        // Jika belum login, pindah ke LoginActivity
                        val intent = Intent(this@SplashActivity, LoginActivity::class.java)
                        startActivity(intent)
                    }
                    finish() // Tutup SplashActivity
                }, 2000) // Durasi delay 2 detik
            }

            override fun onAnimationRepeat(animation: android.view.animation.Animation?) {
                // Tidak ada aksi saat animasi berulang
            }
        })
    }
}
