package com.example

import android.app.PendingIntent
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.MonogramNotificationManager
import com.example.domain.HandshakeCodec
import com.example.domain.NotificationDeepLink
import com.example.domain.ThemeMode
import com.example.ui.MonogramRoot
import com.example.ui.theme.MonogramTheme
import com.example.ui.viewmodel.SessionViewModel

class MainActivity : FragmentActivity() {
    private lateinit var appContainer: AppContainer
    private val pendingNotificationDeepLink = mutableStateOf<NotificationDeepLink?>(null)
    private val pendingHandshakeUri = mutableStateOf<String?>(null)
    private var nfcAdapter: NfcAdapter? = null

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appContainer = AppContainer(applicationContext)
        nfcAdapter = runCatching { NfcAdapter.getDefaultAdapter(this) }.getOrNull()
        pendingNotificationDeepLink.value = MonogramNotificationManager.parseDeepLink(intent)
        pendingHandshakeUri.value = HandshakeCodec.extractUriFromIntent(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val sessionViewModel: SessionViewModel = viewModel(
                factory = SessionViewModel.Factory(appContainer.repository),
            )
            val themeMode by sessionViewModel.themeMode.collectAsStateWithLifecycle()
            val isDark = themeMode == ThemeMode.DARK

            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                )
            }

            MonogramTheme(darkTheme = isDark) {
                MonogramRoot(
                    container = appContainer,
                    widthSizeClass = windowSizeClass.widthSizeClass,
                    sessionViewModel = sessionViewModel,
                    pendingDeepLink = pendingNotificationDeepLink.value,
                    onDeepLinkConsumed = { pendingNotificationDeepLink.value = null },
                    pendingHandshakeUri = pendingHandshakeUri.value,
                    onHandshakeConsumed = { pendingHandshakeUri.value = null },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val adapter = nfcAdapter ?: return
        if (!adapter.isEnabled) return
        runCatching {
            val intent = Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE
            } else {
                0
            }
            val pendingIntent = PendingIntent.getActivity(this, 0, intent, flags)
            val ndefFilter = IntentFilter(NfcAdapter.ACTION_NDEF_DISCOVERED).apply {
                addDataScheme(HandshakeCodec.SCHEME)
                addDataAuthority(HandshakeCodec.HOST, null)
            }
            adapter.enableForegroundDispatch(this, pendingIntent, arrayOf(ndefFilter), null)
        }
    }

    override fun onPause() {
        super.onPause()
        runCatching { nfcAdapter?.disableForegroundDispatch(this) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        MonogramNotificationManager.parseDeepLink(intent)?.let { deepLink ->
            pendingNotificationDeepLink.value = deepLink
        }
        HandshakeCodec.extractUriFromIntent(intent)?.let { uri ->
            pendingHandshakeUri.value = uri
        }
    }
}
