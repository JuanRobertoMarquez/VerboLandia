package com.example.verbolandia

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.FrameLayout
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.verbolandia.data.AuthException
import com.example.verbolandia.data.AuthProvider
import com.example.verbolandia.data.VerbRepository
import com.example.verbolandia.databinding.ActivityProfileBinding
import com.example.verbolandia.model.UserProfile
import com.example.verbolandia.ui.AppBarHelper
import com.example.verbolandia.ui.LeftSlot
import com.example.verbolandia.util.AuthErrorMapper
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

class ProfileActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProfileBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        AppBarHelper.configure(
            binding = binding.appBar,
            left = LeftSlot.Back { finish() },
            eyebrow = getString(R.string.profile_eyebrow),
            title = getString(R.string.profile_title)
        )

        val user = AuthProvider.getRepository(this).currentUser()
        if (user == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        bindProfile(user)
        loadLocalStats()

        // Sincronizar favoritos locales si el perfil en caché ya tiene datos
        if (user.favorites.isNotEmpty()) {
            lifecycleScope.launch {
                VerbRepository.getInstance(this@ProfileActivity).mergeFavorites(user.favorites)
            }
        }

        binding.btnSyncNow.setOnClickListener { syncNow() }
        binding.btnResetProgress.setOnClickListener { confirmResetProgress() }
        binding.btnLogout.setOnClickListener {
            AuthProvider.getRepository(this).logout()
            navigateToLogin()
        }
        binding.btnDeleteAccount.setOnClickListener { confirmDeleteAccount() }
    }

    private fun bindProfile(user: UserProfile) {
        binding.tvProfileName.text = user.name
        binding.tvProfileEmail.text = user.email
        binding.tvProfileLocation.text = getString(R.string.profile_location_format, user.city, user.country)
        binding.tvProfilePhone.text = getString(R.string.profile_phone_format, user.phone)
        updateSyncTimestamp(user.lastSyncedAt)
    }

    private fun loadLocalStats() {
        lifecycleScope.launch {
            val summary = VerbRepository.getInstance(this@ProfileActivity).getProgressSummary()
            binding.tvSyncMetrics.text = getString(
                R.string.profile_metrics_format,
                summary.masteredVerbsCount,
                summary.todayCompletedCount
            )
        }
    }

    private fun syncNow() {
        binding.btnSyncNow.isEnabled = false
        lifecycleScope.launch {
            val verbRepo = VerbRepository.getInstance(this@ProfileActivity)
            val summary = verbRepo.getProgressSummary()
            val localFavorites = verbRepo.getAllFavorites()
            val result = AuthProvider.getRepository(this@ProfileActivity)
                .syncProgress(
                    masteredCount = summary.masteredVerbsCount,
                    totalPracticed = summary.todayCompletedCount,
                    favorites = localFavorites
                )
            binding.btnSyncNow.isEnabled = true

            result.onSuccess { updated ->
                if (updated.favorites.isNotEmpty()) {
                    verbRepo.mergeFavorites(updated.favorites)
                }
                loadLocalStats()
                updateSyncTimestamp(updated.lastSyncedAt)
                Snackbar.make(binding.root, R.string.profile_sync_success, Snackbar.LENGTH_SHORT).show()
            }.onFailure { throwable ->
                val messageRes = if ((throwable as? AuthException)?.code == AuthException.ErrorCode.NETWORK_ERROR) {
                    R.string.auth_error_network
                } else {
                    R.string.auth_error_generic
                }
                Snackbar.make(binding.root, messageRes, Snackbar.LENGTH_LONG).show()
            }
        }
    }

    private fun updateSyncTimestamp(timestampMs: Long) {
        val formatted = if (timestampMs > 0L) {
            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                .format(Date(timestampMs))
        } else {
            getString(R.string.profile_sync_never)
        }
        binding.tvLastSynced.text = getString(R.string.profile_last_synced_format, formatted)
    }

    private fun confirmResetProgress() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.profile_reset_dialog_title)
            .setMessage(R.string.profile_reset_dialog_message)
            .setNegativeButton(R.string.dialog_cancel, null)
            .setPositiveButton(R.string.profile_reset_dialog_confirm) { _, _ ->
                executeResetProgress()
            }
            .show()
    }

    private fun executeResetProgress() {
        binding.btnResetProgress.isEnabled = false
        binding.btnSyncNow.isEnabled = false
        lifecycleScope.launch {
            val result = AuthProvider.getRepository(this@ProfileActivity).resetUserProgress()
            if (result.isSuccess) {
                VerbRepository.getInstance(this@ProfileActivity).resetProgress()
                loadLocalStats()
                result.getOrNull()?.let { updateSyncTimestamp(it.lastSyncedAt) }
                Snackbar.make(binding.root, R.string.profile_reset_success, Snackbar.LENGTH_SHORT).show()
            } else {
                val messageRes = AuthErrorMapper.messageFor(result.exceptionOrNull() ?: Exception())
                Snackbar.make(binding.root, messageRes, Snackbar.LENGTH_LONG).show()
            }
            binding.btnResetProgress.isEnabled = true
            binding.btnSyncNow.isEnabled = true
        }
    }

    private fun confirmDeleteAccount() {
        val horizontalMargin = resources.getDimensionPixelSize(R.dimen.spacing_md)
        val topMargin = resources.getDimensionPixelSize(R.dimen.spacing_sm)

        val inputLayout = TextInputLayout(this).apply {
            hint = getString(R.string.profile_delete_password_hint)
            endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
        }
        val input = TextInputEditText(inputLayout.context).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        inputLayout.addView(input)

        val container = FrameLayout(this).apply {
            setPadding(horizontalMargin, topMargin, horizontalMargin, 0)
            addView(inputLayout)
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.profile_delete_dialog_title)
            .setMessage(R.string.profile_delete_dialog_message)
            .setView(container)
            .setNegativeButton(R.string.dialog_cancel, null)
            .setPositiveButton(R.string.profile_delete_dialog_confirm) { _, _ ->
                val password = input.text?.toString().orEmpty()
                executeDeleteAccount(password)
            }
            .show()
    }

    private fun executeDeleteAccount(password: String) {
        binding.btnDeleteAccount.isEnabled = false
        binding.btnLogout.isEnabled = false
        lifecycleScope.launch {
            val result = AuthProvider.getRepository(this@ProfileActivity).deleteAccount(password)
            if (result.isSuccess) {
                VerbRepository.getInstance(this@ProfileActivity).resetProgress()
                navigateToLogin()
            } else {
                binding.btnDeleteAccount.isEnabled = true
                binding.btnLogout.isEnabled = true
                val messageRes = AuthErrorMapper.messageFor(result.exceptionOrNull() ?: Exception())
                Snackbar.make(binding.root, messageRes, Snackbar.LENGTH_LONG).show()
            }
        }
    }

    private fun navigateToLogin() {
        val intent = Intent(this, LoginActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(intent)
        finish()
    }
}
