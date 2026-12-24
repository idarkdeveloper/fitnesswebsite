package io.github.idarkdeveloper.mizan

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.idarkdeveloper.mizan.data.AppLock
import io.github.idarkdeveloper.mizan.ui.LockView
import io.github.idarkdeveloper.mizan.ui.MizanTheme

/**
 * The lock screen, a screen of its own on top of the app, so open pop-ups are covered too and nothing you were typing is lost.
 * With [CONFIRM] it only asks and reports back (switching the lock on or off).
 */
class LockActivity : ComponentActivity() {
    private var message by mutableStateOf("")
    private var stoppedAt = 0L
    private var asking = false
    private var cancel: CancellationSignal? = null
    private val confirm get() = intent.getBooleanExtra(CONFIRM, false)

    /** Android's own PIN, pattern or password screen, for phones before Android 10 or without a fingerprint. */
    private val credential = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        asking = false
        if (r.resultCode == RESULT_OK) success() else message = "Not unlocked."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Back leaves the app instead of slipping past the lock.
        onBackPressedDispatcher.addCallback(this) { if (confirm) finish() else moveTaskToBack(true) }
        setContent { MizanTheme { LockView(message, confirm, intent.getStringExtra(TITLE)) { ask() } } }
    }

    override fun onResume() {
        super.onResume()
        // The phone's screen lock was removed meanwhile: there is nothing left to ask for.
        if (!confirm && !AppLock.needed(this)) { finish(); return }
        if (!asking && message.isEmpty()) ask()
    }

    /** Coming back after a while asks again by itself. (A moment away is only Android's own PIN screen closing.) */
    override fun onStart() { super.onStart(); if (stoppedAt > 0 && android.os.SystemClock.elapsedRealtime() - stoppedAt > 3000 && message.isNotEmpty()) message = "" }
    override fun onStop() { super.onStop(); stoppedAt = android.os.SystemClock.elapsedRealtime() }

    override fun onDestroy() { cancel?.cancel(); super.onDestroy() }

    private fun ask() {
        if (asking) return
        asking = true; message = ""
        if (Build.VERSION.SDK_INT < 29) { askCredential(); return }
        val b = BiometricPrompt.Builder(this).setTitle(intent.getStringExtra(TITLE) ?: if (confirm) "Confirm it is you" else "Unlock Mizan").setConfirmationRequired(false)
        if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
        else @Suppress("DEPRECATION") b.setDeviceCredentialAllowed(true)
        val signal = CancellationSignal().also { cancel = it }
        try {
            b.build().authenticate(signal, mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { asking = false; success() }
                override fun onAuthenticationError(code: Int, text: CharSequence) {
                    asking = false
                    message = when (code) {
                        BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED, BiometricPrompt.BIOMETRIC_ERROR_CANCELED -> "Not unlocked."
                        else -> text.toString().ifBlank { "Not unlocked." }
                    }
                }
            })
        } catch (e: Exception) { askCredential() }      // some phones refuse the combined question: use the screen lock
    }

    private fun askCredential() {
        @Suppress("DEPRECATION")
        val intent = getSystemService(KeyguardManager::class.java)?.createConfirmDeviceCredentialIntent(if (confirm) "Confirm it is you" else "Unlock Mizan", null)
        if (intent == null) { asking = false; message = "Set a screen lock in your phone's settings first."; return }
        try { credential.launch(intent) } catch (e: Exception) { asking = false; message = "Your phone could not show its screen lock. Try again." }
    }

    private fun success() {
        AppLock.unlocked()      // also after confirming in Profile: you just proved it is you
        setResult(RESULT_OK); finish()
    }

    companion object {
        const val CONFIRM = "confirm"
        const val TITLE = "title"
        /** [title]: what is being opened, instead of "Confirm it is you". */
        fun intent(context: Context, confirm: Boolean, title: String? = null): Intent = Intent(context, LockActivity::class.java).putExtra(CONFIRM, confirm).putExtra(TITLE, title).addFlags(if (confirm) 0 else Intent.FLAG_ACTIVITY_NO_ANIMATION)
    }
}
