package com.mvii.app

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat

val Pink = Color(0xFFFF2D95)
val Card = Color(0xFF141414)

class MainActivity : ComponentActivity() {
    private var granted by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Pink, background = Color.Black,
                    surface = Card, onSurface = Color.White
                )
            ) {
                Surface(Modifier.fillMaxSize(), color = Color.Black) { Screen(granted) }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        granted = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
    }
}

@Composable
fun Screen(granted: Boolean) {
    val ctx = LocalContext.current
    val sp = remember { Prefs.sp(ctx) }
    var accent by remember { mutableIntStateOf(sp.getInt("accent", Prefs.PINK)) }
    var alpha by remember { mutableFloatStateOf(sp.getInt("alpha", 220).toFloat()) }
    var style by remember { mutableIntStateOf(sp.getInt("style", 0)) }
    var pkg by remember { mutableStateOf(sp.getString("pkg", null)) }
    var seekStyle by remember { mutableIntStateOf(sp.getInt("seek", 0)) }
    var lyr by remember { mutableStateOf(sp.getBoolean("lyrics", true)) }
    var bg by remember { mutableStateOf(sp.getString("bg", null)) }
    var avatar by remember { mutableStateOf(sp.getString("avatar", null)) }
    val pickBg = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? ->
        if (u != null) {
            try { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (e: Exception) { }
            val v = ctx.contentResolver.getType(u)?.startsWith("video") == true
            sp.edit().putString("bg", u.toString()).putString("bgType", if (v) "video" else "image").apply()
            bg = u.toString(); MviiWidget.update(ctx)
        }
    }
    val pickAv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? ->
        if (u != null) {
            try { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (e: Exception) { }
            sp.edit().putString("avatar", u.toString()).apply(); avatar = u.toString()
        }
    }

    fun save() {
        sp.edit().putInt("accent", accent).putInt("alpha", alpha.toInt()).putInt("style", style).apply()
        MviiWidget.update(ctx)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("mvii", color = Pink, fontSize = 40.sp, fontWeight = FontWeight.Black)

        if (!granted) {
            Box(Modifier.clip(RoundedCornerShape(20.dp)).background(Card).padding(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Нужен доступ к уведомлениям, чтобы видеть, какой трек играет.")
                    Button(
                        onClick = { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                        colors = ButtonDefaults.buttonColors(containerColor = Pink)
                    ) { Text("Выдать доступ") }
                }
            }
        }

        // Сейчас играет
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Card).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val bmp = MediaState.cover
            Box(Modifier.size(84.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF222222))) {
                if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(MediaState.title, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
                Text(MediaState.artist, color = Color.Gray, maxLines = 1)
                Row {
                    val t = { MediaState.controller?.transportControls }
                    TextButton({ t()?.skipToPrevious() }) { Text("⏮", fontSize = 22.sp, color = Pink) }
                    TextButton({ if (MediaState.playing) t()?.pause() else t()?.play() }) {
                        Text(if (MediaState.playing) "⏸" else "▶", fontSize = 22.sp, color = Pink)
                    }
                    TextButton({ t()?.skipToNext() }) { Text("⏭", fontSize = 22.sp, color = Pink) }
                }
            }
        }

        // Выбор плеера
        Text("Плеер для виджета", fontWeight = FontWeight.Bold)
        if (MediaState.packages.isEmpty()) {
            Text("Запусти музыку в любом приложении — оно появится здесь.", color = Color.Gray)
        }
        MediaState.packages.forEach { p ->
            val label = try {
                ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(p, 0)).toString()
            } catch (e: Exception) { p }
            val sel = p == pkg
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(if (sel) Pink.copy(alpha = 0.25f) else Card)
                    .clickable { pkg = p; sp.edit().putString("pkg", p).apply() }
                    .padding(14.dp)
            ) { Text(label + if (sel) "  ✓" else "") }
        }

        // Кастомизация
        Text("Цвет", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(0xFFFF2D95, 0xFFB14CFF, 0xFF18E0FF, 0xFF7CFF6B, 0xFFFFFFFF).forEach { col ->
                val ci = col.toInt()
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(Color(ci))
                        .clickable { accent = ci; save() }
                )
            }
        }

        Text("Прозрачность фона виджета", fontWeight = FontWeight.Bold)
        Slider(
            value = alpha, onValueChange = { alpha = it }, onValueChangeFinished = { save() },
            valueRange = 0f..255f,
            colors = SliderDefaults.colors(thumbColor = Pink, activeTrackColor = Pink)
        )

        Text("Кнопки", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("Круглые", "Плоские", "Квадратные").forEachIndexed { i, n ->
                FilterChip(
                    selected = style == i, onClick = { style = i; save() }, label = { Text(n) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Pink.copy(alpha = 0.35f))
                )
            }
        }

        Text("Ползунок (плавающее окно)", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("Тонкий", "Толстый", "Точки").forEachIndexed { i, n ->
                FilterChip(
                    selected = seekStyle == i,
                    onClick = { seekStyle = i; sp.edit().putInt("seek", i).apply() },
                    label = { Text(n) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Pink.copy(alpha = 0.35f))
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Текст песни", Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Switch(
                checked = lyr,
                onCheckedChange = { lyr = it; sp.edit().putBoolean("lyrics", it).apply() },
                colors = SwitchDefaults.colors(checkedTrackColor = Pink)
            )
        }
        Text("Фон: фото или видео", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { pickBg.launch(arrayOf("image/*", "video/*")) }) { Text(if (bg == null) "Выбрать" else "Заменить") }
            if (bg != null) TextButton(onClick = {
                sp.edit().remove("bg").remove("bgType").apply(); bg = null; MviiWidget.update(ctx)
            }) { Text("Убрать", color = Pink) }
        }
        Text("Аватарка вместо обложки (крутится)", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { pickAv.launch(arrayOf("image/*")) }) { Text(if (avatar == null) "Выбрать" else "Заменить") }
            if (avatar != null) TextButton(onClick = {
                sp.edit().remove("avatar").apply(); avatar = null
            }) { Text("Убрать", color = Pink) }
        }

        Button(
            onClick = {
                if (!Settings.canDrawOverlays(ctx)) {
                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName)))
                } else if (MediaState.overlayOn) {
                    ctx.stopService(Intent(ctx, OverlayService::class.java))
                } else {
                    ContextCompat.startForegroundService(ctx, Intent(ctx, OverlayService::class.java))
                }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Pink)
        ) { Text(if (MediaState.overlayOn) "Выключить плавающее окно" else "Включить плавающее окно", fontWeight = FontWeight.Bold) }

        Button(
            onClick = {
                val m = AppWidgetManager.getInstance(ctx)
                if (m.isRequestPinAppWidgetSupported)
                    m.requestPinAppWidget(ComponentName(ctx, MviiWidget::class.java), null, null)
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Pink)
        ) { Text("Добавить виджет на экран", fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(24.dp))
    }
}
