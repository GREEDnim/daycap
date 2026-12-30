package dev.greednim.daycap.ui.components

import android.content.Context
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AppIcon(
    packageName: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) {
    val context = LocalContext.current
    // Decode icons off the main thread: lists like Insights can show 60+ apps.
    var bitmap by remember(packageName) { mutableStateOf(AppIconCache.peek(packageName)) }
    LaunchedEffect(packageName) {
        if (bitmap == null) {
            bitmap = withContext(Dispatchers.Default) {
                AppIconCache.load(context.applicationContext, packageName)
            }
        }
    }
    val shape = RoundedCornerShape(size * 0.28f)
    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = null,
            modifier = modifier
                .size(size)
                .clip(shape),
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = packageName.substringAfterLast('.').take(1).uppercase(Locale.US),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private object AppIconCache {
    // Bounded cache: 64 decoded icons (~96x96) is plenty for the picker + Insights.
    private val icons = LruCache<String, ImageBitmap>(64)
    private val missing = mutableSetOf<String>()
    private val lock = Any()

    fun peek(packageName: String): ImageBitmap? = synchronized(lock) { icons.get(packageName) }

    fun load(context: Context, packageName: String): ImageBitmap? {
        synchronized(lock) {
            icons.get(packageName)?.let { return it }
            if (packageName in missing) return null
        }
        val bitmap = try {
            context.packageManager.getApplicationIcon(packageName)
                .toBitmap(96, 96)
                .asImageBitmap()
        } catch (_: Exception) {
            null
        }
        synchronized(lock) {
            if (bitmap != null) {
                icons.put(packageName, bitmap)
                missing.remove(packageName)
            } else {
                missing += packageName
            }
        }
        return bitmap
    }
}
