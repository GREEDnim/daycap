package dev.greednim.daycap.enforcement

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
 * Full-screen hard block. Native XML only, no Compose, own singleInstance
 * task excluded from recents. Normal mode shows Go home + Use 5-minute pass;
 * strict mode hides the pass. The activity stays alive when the user switches
 * away (Home/Recents) so it can be brought back when the app is reopened; it
 * only finishes on Go home, pass, or an explicit dismiss.
 */
class BlockActivity : ComponentActivity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var passArmed = false
    private var finishing = false
    private val resetPassRunnable = Runnable { resetPassButton() }

    private val dismissReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            finishNow()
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

        findViewById<Button>(R.id.block_go_home).setOnClickListener {
            notifyBlockFinished()
            goHomeAndFinish()
        }
        val passButton = findViewById<Button>(R.id.block_use_pass)
        passButton.setOnClickListener { onPassTapped(passButton) }

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    notifyBlockFinished()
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
        if (!isChangingConfigurations && !finishing) {
            sendBroadcast(Intent(ACTION_BLOCK_HIDDEN).setPackage(packageName))
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(resetPassRunnable)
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
        val showPass = intent.getBooleanExtra(EXTRA_SHOW_PASS, false)

        findViewById<TextView>(R.id.block_label).text = intent.getStringExtra(EXTRA_LABEL)
            ?: getString(R.string.strict_label)
        findViewById<TextView>(R.id.block_app_name).text = appName
        findViewById<TextView>(R.id.block_reason).text = intent.getStringExtra(EXTRA_REASON)
        findViewById<TextView>(R.id.block_usage).text = intent.getStringExtra(EXTRA_USAGE)

        val iconView = findViewById<ImageView>(R.id.block_app_icon)
        iconView.contentDescription = null
        iconView.setImageDrawable(
            try {
                packageManager.getApplicationIcon(packageName)
            } catch (_: PackageManager.NameNotFoundException) {
                ContextCompat.getDrawable(this, android.R.drawable.sym_def_app_icon)
            },
        )

        passArmed = false
        findViewById<Button>(R.id.block_use_pass).visibility = if (showPass) View.VISIBLE else View.GONE
    }

    private fun onPassTapped(passButton: Button) {
        if (!passArmed) {
            passArmed = true
            passButton.text = getString(R.string.action_use_pass_confirm)
            mainHandler.removeCallbacks(resetPassRunnable)
            mainHandler.postDelayed(resetPassRunnable, PASS_CONFIRM_WINDOW_MS)
            return
        }
        resetPassButton()
        finishing = true
        sendBroadcast(Intent(ACTION_USE_PASS).setPackage(packageName))
        finish()
    }

    private fun resetPassButton() {
        passArmed = false
        mainHandler.removeCallbacks(resetPassRunnable)
        findViewById<Button>(R.id.block_use_pass).text = getString(R.string.action_use_pass)
    }

    private fun notifyBlockFinished() {
        sendBroadcast(Intent(ACTION_BLOCK_FINISHED).setPackage(packageName))
    }

    private fun goHomeAndFinish() {
        val home = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(home)
        } catch (_: RuntimeException) {
            // Still finish so the block screen cannot stay stuck.
        }
        finishing = true
        finish()
    }

    private fun finishNow() {
        finishing = true
        finish()
    }

    companion object {
        const val ACTION_DISMISS = "dev.greednim.daycap.action.DISMISS_BLOCK"
        const val ACTION_BLOCK_FINISHED = "dev.greednim.daycap.action.BLOCK_FINISHED"
        const val ACTION_BLOCK_HIDDEN = "dev.greednim.daycap.action.BLOCK_HIDDEN"
        const val ACTION_USE_PASS = "dev.greednim.daycap.action.USE_PASS"

        private const val PASS_CONFIRM_WINDOW_MS = 3_000L
        private const val EXTRA_PACKAGE = "extra_package"
        private const val EXTRA_APP_NAME = "extra_app_name"
        private const val EXTRA_LABEL = "extra_label"
        private const val EXTRA_REASON = "extra_reason"
        private const val EXTRA_USAGE = "extra_usage"
        private const val EXTRA_SHOW_PASS = "extra_show_pass"

        fun createIntent(context: Context, content: BlockContent): Intent =
            Intent(context, BlockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_PACKAGE, content.packageName)
                .putExtra(EXTRA_APP_NAME, content.appName)
                .putExtra(EXTRA_LABEL, content.label)
                .putExtra(EXTRA_REASON, content.reason)
                .putExtra(EXTRA_USAGE, content.usage)
                .putExtra(EXTRA_SHOW_PASS, content.showPass)

        fun dismissIntent(context: Context): Intent =
            Intent(ACTION_DISMISS).setPackage(context.packageName)
    }
}
