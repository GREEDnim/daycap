package dev.greednim.daycap.enforcement

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import dev.greednim.daycap.R

/**
 * Strict-mode hard block. Native XML only, no Compose, own singleInstance
 * task excluded from recents; finishes on normal onStop so no stale screen
 * remains after Home, screen off, or switching away.
 */
class BlockActivity : ComponentActivity() {
    private val dismissReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.view_block_overlay)

        val root = findViewById<View>(R.id.block_root)
        val baseHorizontal = resources.getDimensionPixelSize(R.dimen.block_padding_horizontal)
        val baseVertical = resources.getDimensionPixelSize(R.dimen.block_padding_vertical)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            view.setPadding(
                baseHorizontal,
                baseVertical + bars.top,
                baseHorizontal,
                baseVertical + bars.bottom,
            )
            insets
        }

        findViewById<Button>(R.id.block_go_home).setOnClickListener { goHomeAndFinish() }
        findViewById<Button>(R.id.block_use_pass).visibility = View.GONE

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    goHomeAndFinish()
                }
            },
        )

        ContextCompat.registerReceiver(
            this,
            dismissReceiver,
            IntentFilter(ACTION_DISMISS),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        bind(getIntent())
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        bind(intent)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) finish()
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(dismissReceiver)
        } catch (_: IllegalArgumentException) {
            // Already unregistered.
        }
        super.onDestroy()
    }

    private fun bind(intent: Intent?) {
        val packageName = intent?.getStringExtra(EXTRA_PACKAGE) ?: return
        val appName = intent.getStringExtra(EXTRA_APP_NAME) ?: packageName

        findViewById<TextView>(R.id.block_label).text = intent.getStringExtra(EXTRA_LABEL)
            ?: getString(R.string.strict_label)
        findViewById<TextView>(R.id.block_app_name).text = appName
        findViewById<TextView>(R.id.block_reason).text = intent.getStringExtra(EXTRA_REASON)
        findViewById<TextView>(R.id.block_usage).text = intent.getStringExtra(EXTRA_USAGE)

        val iconView = findViewById<ImageView>(R.id.block_app_icon)
        iconView.contentDescription = appName
        iconView.setImageDrawable(
            try {
                packageManager.getApplicationIcon(packageName)
            } catch (_: PackageManager.NameNotFoundException) {
                ContextCompat.getDrawable(this, android.R.drawable.sym_def_app_icon)
            },
        )
    }

    private fun goHomeAndFinish() {
        val home = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(home)
        } catch (_: RuntimeException) {
            // Still finish so the strict screen cannot stay stuck.
        }
        finish()
    }

    companion object {
        const val ACTION_DISMISS = "dev.greednim.daycap.action.DISMISS_BLOCK"

        private const val EXTRA_PACKAGE = "extra_package"
        private const val EXTRA_APP_NAME = "extra_app_name"
        private const val EXTRA_LABEL = "extra_label"
        private const val EXTRA_REASON = "extra_reason"
        private const val EXTRA_USAGE = "extra_usage"

        fun createIntent(context: Context, content: BlockContent): Intent =
            Intent(context, BlockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_PACKAGE, content.packageName)
                .putExtra(EXTRA_APP_NAME, content.appName)
                .putExtra(EXTRA_LABEL, content.label)
                .putExtra(EXTRA_REASON, content.reason)
                .putExtra(EXTRA_USAGE, content.usage)

        fun dismissIntent(context: Context): Intent =
            Intent(ACTION_DISMISS).setPackage(context.packageName)
    }
}
