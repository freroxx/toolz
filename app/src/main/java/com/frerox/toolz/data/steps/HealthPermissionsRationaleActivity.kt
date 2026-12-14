package com.frerox.toolz.data.steps

import android.os.Bundle
import android.view.Gravity
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.frerox.toolz.R

/**
 * Shown from the Health Connect permissions screen when the user taps the
 * privacy-policy / rationale link. Required by Health Connect for step access:
 * the activity alias in the manifest handles the API 34+ intent.
 */
class HealthPermissionsRationaleActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val body = resources.getString(R.string.health_permissions_rationale_body)
        val view = TextView(this).apply {
            text = body
            textSize = 16f
            gravity = Gravity.START
            val pad = (24 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        setContentView(view)
    }
}
