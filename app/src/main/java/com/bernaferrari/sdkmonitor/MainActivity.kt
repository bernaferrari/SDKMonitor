package com.bernaferrari.sdkmonitor

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.bernaferrari.sdkmonitor.core.PackageReceiver
import com.bernaferrari.sdkmonitor.ui.AppNavigation
import com.bernaferrari.sdkmonitor.ui.platform.AndroidAppIconProvider
import com.bernaferrari.sdkmonitor.ui.platform.LocalAppIconProvider
import com.bernaferrari.sdkmonitor.ui.platform.LocalSdkStrings
import com.bernaferrari.sdkmonitor.ui.platform.rememberAndroidSdkStrings
import com.bernaferrari.sdkmonitor.ui.theme.SDKMonitorTheme
import com.bernaferrari.sdkmonitor.ui.theme.ThemeViewModel
import org.koin.compose.viewmodel.koinViewModel

class MainActivity : ComponentActivity() {
    private val packageReceiver = PackageReceiver()
    private var pendingPackageName by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.colorMode = ActivityInfo.COLOR_MODE_WIDE_COLOR_GAMUT

        pendingPackageName =
            if (savedInstanceState == null) {
                intent?.detailsPackage()
            } else {
                savedInstanceState.getString(EXTRA_PACKAGE_NAME)
            }

        setContent {
            val themeViewModel: ThemeViewModel = koinViewModel()
            val sdkStrings = rememberAndroidSdkStrings()
            val appIcons = remember { AndroidAppIconProvider() }

            SDKMonitorTheme(
                darkTheme = themeViewModel.shouldUseDarkTheme(),
                dynamicColor = themeViewModel.shouldUseDynamicColor(),
                themePalette = themeViewModel.currentThemePalette(),
                colorStyle = themeViewModel.currentColorStyle(),
            ) {
                CompositionLocalProvider(
                    LocalSdkStrings provides sdkStrings,
                    LocalAppIconProvider provides appIcons,
                ) {
                    AppNavigation(
                        modifier = Modifier.fillMaxSize(),
                        pendingPackageName = pendingPackageName,
                        onPackageOpened = { packageName ->
                            if (pendingPackageName == packageName) pendingPackageName = null
                        },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
        ContextCompat.registerReceiver(this, packageReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
    }

    override fun onStop() {
        unregisterReceiver(packageReceiver)
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(EXTRA_PACKAGE_NAME, pendingPackageName)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.detailsPackage()?.let { pendingPackageName = it }
    }

    private fun Intent.detailsPackage(): String? = getStringExtra(EXTRA_PACKAGE_NAME)?.takeIf { it.isNotBlank() }

    companion object {
        private const val EXTRA_PACKAGE_NAME = "package_name"

        fun appDetailsPendingIntent(
            context: Context,
            packageName: String,
        ): PendingIntent {
            val intent =
                Intent(context, MainActivity::class.java).apply {
                    data = Uri.fromParts("package", packageName, null)
                    putExtra(EXTRA_PACKAGE_NAME, packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
            return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        }
    }
}
