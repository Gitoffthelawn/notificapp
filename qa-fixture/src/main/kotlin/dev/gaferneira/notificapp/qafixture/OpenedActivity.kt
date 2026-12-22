package dev.gaferneira.notificapp.qafixture

import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.widget.TextView

class OpenedActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val message = "Opened ${intent.getStringExtra(MainActivity.EXTRA_MARKER).orEmpty()}"
        setContentView(
            TextView(this).apply {
                gravity = Gravity.CENTER
                text = message
            },
        )
        Log.i("QaFixture", message)
    }
}
