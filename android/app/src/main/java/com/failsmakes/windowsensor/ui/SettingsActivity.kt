package com.failsmakes.windowsensor.ui

import android.content.Context
import android.os.Bundle
import android.text.InputType
import android.view.MenuItem
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.failsmakes.windowsensor.databinding.ActivitySettingsBinding

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private var tokenVisible = false

    companion object {
        const val PREFS_NAME   = "failsmakes_prefs"
        const val KEY_FB_TOKEN = "firebase_token"

        /** Uygulama genelinden token okumak için yardımcı fonksiyon */
        fun getToken(context: Context): String {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_FB_TOKEN, "") ?: ""
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            title = "Ayarlar"
        }

        // Kayıtlı token'ı yükle
        val saved = getToken(this)
        binding.etFirebaseToken.setText(saved)

        // Göster / gizle butonu
        binding.btnToggleToken.setOnClickListener {
            tokenVisible = !tokenVisible
            binding.etFirebaseToken.inputType = if (tokenVisible)
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            else
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            // İmleci sona taşı
            binding.etFirebaseToken.setSelection(binding.etFirebaseToken.text?.length ?: 0)
            binding.btnToggleToken.text = if (tokenVisible) "Gizle" else "Göster"
        }

        // Kaydet
        binding.btnSave.setOnClickListener {
            val token = binding.etFirebaseToken.text?.toString()?.trim() ?: ""
            if (token.isEmpty()) {
                binding.tilFirebaseToken.error = "Token boş olamaz"
                return@setOnClickListener
            }
            binding.tilFirebaseToken.error = null

            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_FB_TOKEN, token)
                .apply()

            Toast.makeText(this, "✅ Token kaydedildi", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> { onBackPressedDispatcher.onBackPressed(); true }
            else -> super.onOptionsItemSelected(item)
        }
    }
}
