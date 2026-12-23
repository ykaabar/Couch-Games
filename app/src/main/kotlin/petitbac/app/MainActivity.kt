package petitbac.app

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import petitbac.server.PetitBacServer
import java.io.File
import kotlin.concurrent.thread

/** Démarre le serveur sur le Fire Stick et affiche l'écran de la télé. */
class MainActivity : Activity() {
    private lateinit var web: WebView
    private var server: PetitBacServer? = null
    private var lastBack = 0L

    @SuppressLint("SetJavaScriptEnabled") // On n'affiche que nos propres pages.
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            webViewClient = WebViewClient()
            setBackgroundColor(0xFF2A3A9C.toInt())
        }
        setContentView(web)
        thread {
            try {
                val started = PetitBacServer(File(filesDir, "classement.json")).also { it.start() }
                runOnUiThread {
                    if (isDestroyed) thread { started.stop() } else {
                        server = started
                        web.loadUrl("http://127.0.0.1:${started.port}/tv")
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, "Le jeu n'a pas démarré : ${e.message}", Toast.LENGTH_LONG).show() }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) web.evaluateJavascript("window.ok && ok()", null)
                return true
            }
            KeyEvent.KEYCODE_BACK -> {
                if (event.action == KeyEvent.ACTION_UP) {
                    val now = System.currentTimeMillis()
                    if (now - lastBack < 3000) finish()
                    else Toast.makeText(this, "Appuie encore sur Retour pour quitter la partie", Toast.LENGTH_SHORT).show()
                    lastBack = now
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        server?.let { s -> thread { s.stop() } }
        web.destroy()
        super.onDestroy()
    }
}
