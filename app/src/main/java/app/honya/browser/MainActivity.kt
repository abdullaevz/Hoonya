package app.honya.browser

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import app.honya.browser.browser.BrowserController
import app.honya.browser.ui.HonyaRoot
import app.honya.browser.ui.HonyaTheme

class MainActivity : ComponentActivity() {
    private val model: HonyaViewModel by viewModels()

    // Starting a WebView is slow, so it waits until the browser tab is opened.
    private val browser = lazy { BrowserController(this, model.bridge) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HonyaTheme { HonyaRoot(model, browser) }
        }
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
