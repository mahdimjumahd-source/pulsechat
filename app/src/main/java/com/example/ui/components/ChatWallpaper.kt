package com.example.ui.components

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.i18n.LocalAppStrings
import java.io.File

data class WallpaperPreset(
    val id: String,
    val lightColors: List<Color>,
    val darkColors: List<Color>,
)

val CHAT_WALLPAPER_PRESETS = listOf(
    WallpaperPreset(
        id = "preset:emerald_mist",
        lightColors = listOf(Color(0xFFEAF7F3), Color(0xFFD6EFE8), Color(0xFFF2FAF7)),
        darkColors = listOf(Color(0xFF0A1916), Color(0xFF0F2621), Color(0xFF081411)),
    ),
    WallpaperPreset(
        id = "preset:midnight_aurora",
        lightColors = listOf(Color(0xFFE5F0FB), Color(0xFFE0F4F1), Color(0xFFECEAFD)),
        darkColors = listOf(Color(0xFF0A1324), Color(0xFF0D2829), Color(0xFF17132B)),
    ),
    WallpaperPreset(
        id = "preset:warm_sand",
        lightColors = listOf(Color(0xFFFCF3E6), Color(0xFFF6E7D4), Color(0xFFFAF6F0)),
        darkColors = listOf(Color(0xFF1B1611), Color(0xFF241D15), Color(0xFF15120E)),
    ),
    WallpaperPreset(
        id = "preset:ocean_breeze",
        lightColors = listOf(Color(0xFFE2F4FA), Color(0xFFD5EAF6), Color(0xFFECF6FB)),
        darkColors = listOf(Color(0xFF091B24), Color(0xFF0D2633), Color(0xFF08151C)),
    ),
    WallpaperPreset(
        id = "preset:lavender_dusk",
        lightColors = listOf(Color(0xFFF3ECFC), Color(0xFFE9E2F8), Color(0xFFF9EDF4)),
        darkColors = listOf(Color(0xFF171124), Color(0xFF211730), Color(0xFF1D1322)),
    ),
)

fun saveCustomWallpaperToInternal(context: Context, uri: Uri): String? {
    return runCatching {
        val target = File(context.filesDir, "chat_wallpaper_${System.currentTimeMillis()}.jpg")
        // Clean up older custom wallpapers
        context.filesDir.listFiles { f -> f.name.startsWith("chat_wallpaper_") }?.forEach {
            runCatching { it.delete() }
        }
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        "file:${target.absolutePath}"
    }.getOrNull()
}

@Composable
fun ChatWallpaperBackdrop(
    wallpaper: String,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        when {
            wallpaper.startsWith("file:") -> {
                val file = File(wallpaper.removePrefix("file:"))
                if (file.exists()) {
                    AsyncImage(
                        model = file,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    // Subtle readability scrim so chat bubbles always stand out clearly
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                if (isDark) Color.Black.copy(alpha = 0.42f)
                                else Color.White.copy(alpha = 0.24f)
                            )
                    )
                } else {
                    PresetBackdrop(CHAT_WALLPAPER_PRESETS.first(), isDark)
                }
            }
            wallpaper.startsWith("preset:") -> {
                val preset = CHAT_WALLPAPER_PRESETS.firstOrNull { it.id == wallpaper }
                    ?: CHAT_WALLPAPER_PRESETS.first()
                PresetBackdrop(preset, isDark)
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                )
            }
        }
    }
}

@Composable
private fun PresetBackdrop(
    preset: WallpaperPreset,
    isDark: Boolean,
) {
    val colors = if (isDark) preset.darkColors else preset.lightColors
    val dotColor = if (isDark) Color.White.copy(alpha = 0.045f) else Color.Black.copy(alpha = 0.035f)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(colors = colors))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 52.dp.toPx()
            var y = step / 2f
            var row = 0
            while (y < size.height) {
                var x = if (row % 2 == 0) step / 2f else step
                while (x < size.width) {
                    drawCircle(color = dotColor, radius = 2.2.dp.toPx(), center = Offset(x, y))
                    x += step
                }
                y += step * 0.85f
                row++
            }
        }
    }
}

@Composable
fun WallpaperPickerDialog(
    currentWallpaper: String,
    isDark: Boolean,
    onSelectWallpaper: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current

    // Zero-permission Android Photo Picker (Google Play policy compliant)
    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                val saved = saveCustomWallpaperToInternal(context, uri)
                if (saved != null) {
                    onSelectWallpaper(saved)
                    onDismiss()
                }
            }
        },
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Wallpaper,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.chatWallpaperTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = strings.close)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Presets Grid (2 rows x 3 items including Default)
                    val rows = (listOf<WallpaperPreset?>(null) + CHAT_WALLPAPER_PRESETS).chunked(3)
                    rows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowItems.forEach { preset ->
                                val id = preset?.id ?: "none"
                                val selected = currentWallpaper == id
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    border = BorderStroke(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(78.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable {
                                            onSelectWallpaper(id)
                                            onDismiss()
                                        }
                                        .testTag("wallpaper_swatch_${id.replace(':', '_')}"),
                                ) {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        if (preset != null) {
                                            PresetBackdrop(preset, isDark)
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(MaterialTheme.colorScheme.background),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = strings.wallpaperDefault,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        if (selected) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(6.dp)
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    Icons.Filled.Check,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("pick_custom_wallpaper_button"),
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.wallpaperPickPhoto)
                    }

                    if (currentWallpaper != "none") {
                        OutlinedButton(
                            onClick = {
                                onSelectWallpaper("none")
                                onDismiss()
                            },
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.wallpaperReset)
                        }
                    }
                }
            }
        }
    }
}
