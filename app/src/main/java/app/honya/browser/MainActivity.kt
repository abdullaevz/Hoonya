package app.honya.browser

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honya.browser.browser.BrowserController
import app.honya.browser.data.AppLocale
import app.honya.browser.data.ThemeChoice
import app.honya.browser.ui.HonyaRoot
import app.honya.browser.ui.HonyaTheme

class MainActivity : ComponentActivity() {
    private val model: HonyaViewModel by viewModels()

    private val browser = lazy { BrowserController(this, model.bridge, model.history) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppLocale.restore(this)
        setContent {
            val settings by model.settings.collectAsStateWithLifecycle()
            HonyaTheme(settings?.theme ?: ThemeChoice.System) { HonyaRoot(model, browser.value) }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // The views get the phone's language right after this call.
        window.decorView.post { AppLocale.restore(this) }
    }

    override fun onStart() {
        super.onStart()
        model.hy.setVisible(true)
    }

    override fun onResume() {
        super.onResume()
        if (browser.isInitialized()) browser.value.onResume()
    }

    override fun onPause() {
        if (browser.isInitialized()) browser.value.onPause()
        super.onPause()
    }

    override fun onStop() {
        // The test would give wrong numbers in the background, and it holds a lot of memory.
        model.speedTest.stop()
        model.hy.setVisible(false)
        super.onStop()
    }

    override fun onDestroy() {
        if (browser.isInitialized()) browser.value.destroy()
        super.onDestroy()
    }
}
