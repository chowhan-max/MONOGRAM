package com.example

import android.content.ContextWrapper
import android.content.res.Resources
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.MonogramRoutes
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ResourceIdDiagTest {

    @Test
    fun testMainActivityLaunch() {
        ShadowLog.setupLogging()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        controller.pause().resume()
        val logs = ShadowLog.getLogs().filter {
            it.msg.contains("NavController") || it.msg.contains("package") || it.msg.contains("78d845ec")
        }
        println("DIAG_MAIN_LOGS_COUNT: ${logs.size}")
        logs.forEach { println("DIAG_LOG: ${it.tag}: ${it.msg}") }
    }

    @Test
    fun testPopUpToWhenPopped() {
        ShadowLog.setupLogging()
        val activity = Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup().get()
        // Check what happens with various NavHost / NavController actions
        val logs = ShadowLog.getLogs()
        println("DIAG_ALL_LOGS: ${logs.size}")
    }
}
