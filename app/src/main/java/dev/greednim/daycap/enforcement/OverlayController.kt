package dev.greednim.daycap.enforcement

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.os.Build
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import dev.greednim.daycap.R

/**
 * Owns the single `TYPE_ACCESSIBILITY_OVERLAY` window. The layout is inflated
 * once and rebound for each block; no Compose runtime is loaded here.
 */
class OverlayController(
    private val service: DaycapAccessibilityService,
    private val onGoHome: () -> Unit,
    private val onUsePass: () -> Unit,
) {
    private val themedContext: Context = ContextThemeWrapper(service, R.style.Theme_Daycap)
    private val windowManager = service.getSystemService(WindowManager::class.java)

    private val rootView: View by lazy { inflateRoot() }

    // The root is attached directly to WindowManager; there is no parent view
    // to supply layout params, so a null root here is intentional.
    @SuppressLint("InflateParams")
    private fun inflateRoot(): View =
        LayoutInflater.from(themedContext).inflate(R.layout.view_block_overlay, null)
    private val views: Views by lazy { Views(rootView) }
    private var passArmed = false
    private val resetPassRunnable = Runnable { resetPassButton() }

    var shownPackage: String? = null
        private set

    val isShowing: Boolean get() = shownPackage != null

    init {
        rootView.setOnClickListener { /* consume taps so the blocked app never receives them */ }
    }

    /** Returns false when the window could not be added (permission revoked or token failure). */
    fun show(content: BlockContent): Boolean {
        if (isShowing && shownPackage == content.packageName) {
            bind(content)
            return true
        }
        if (isShowing) remove()
        bind(content)
        return try {
            windowManager.addView(rootView, buildLayoutParams())
            shownPackage = content.packageName
            true
        } catch (_: RuntimeException) {
            shownPackage = null
            false
        }
    }

    fun remove() {
        if (!isShowing) return
        try {
            windowManager.removeViewImmediate(rootView)
        } catch (_: RuntimeException) {
            // Window may already be gone after service disconnect or rotation.
        }
        shownPackage = null
        rootView.removeCallbacks(resetPassRunnable)
        passArmed = false
    }

    private fun bind(content: BlockContent) {
        val v = views
        rootView.removeCallbacks(resetPassRunnable)
        passArmed = false
        v.label.text = content.label
        v.appName.text = content.appName
        v.reason.text = content.reason
        v.usage.text = content.usage
        v.icon.contentDescription = null
        v.icon.setImageDrawable(loadAppIcon(content.packageName))
        v.goHome.setOnClickListener { onGoHome() }
        v.usePass.text = themedContext.getString(R.string.action_use_pass)
        v.usePass.setOnClickListener { onPassTapped() }
        v.usePass.visibility = if (content.showPass) View.VISIBLE else View.GONE
    }

    private fun onPassTapped() {
        if (!passArmed) {
            passArmed = true
            views.usePass.text = themedContext.getString(R.string.action_use_pass_confirm)
            rootView.removeCallbacks(resetPassRunnable)
            rootView.postDelayed(resetPassRunnable, PASS_CONFIRM_WINDOW_MS)
        } else {
            resetPassButton()
            onUsePass()
        }
    }

    private fun resetPassButton() {
        passArmed = false
        rootView.removeCallbacks(resetPassRunnable)
        views.usePass.text = themedContext.getString(R.string.action_use_pass)
    }

    private fun loadAppIcon(packageName: String) = try {
        service.packageManager.getApplicationIcon(packageName)
    } catch (_: PackageManager.NameNotFoundException) {
        ContextCompat.getDrawable(service, android.R.drawable.sym_def_app_icon)
    }

    private fun buildLayoutParams(): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                @Suppress("DEPRECATION")
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            windowAnimations = 0
            title = "DaycapBlockOverlay"
        }

    private class Views(root: View) {
        val label: TextView = root.findViewById(R.id.block_label)
        val icon: ImageView = root.findViewById(R.id.block_app_icon)
        val appName: TextView = root.findViewById(R.id.block_app_name)
        val reason: TextView = root.findViewById(R.id.block_reason)
        val usage: TextView = root.findViewById(R.id.block_usage)
        val goHome: Button = root.findViewById(R.id.block_go_home)
        val usePass: Button = root.findViewById(R.id.block_use_pass)
    }

    private companion object {
        const val PASS_CONFIRM_WINDOW_MS = 3_000L
    }
}
