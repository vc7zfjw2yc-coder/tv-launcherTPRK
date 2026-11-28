package com.example.tvlauncher

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------- Veri ----------

data class AppItem(
    val label: String,
    val packageName: String,
    val icon: ImageBitmap,
    val banner: ImageBitmap?,
    val launchIntent: Intent,
)

data class Palette(
    val top: Color,
    val bottom: Color,
    val text: Color,
    val sub: Color,
    val card: Color,
)

val palettes = listOf(
    Palette(Color(0xFFF8F8FB), Color(0xFFDCE1EA), Color(0xFF1C1C1E), Color(0xFF6B7280), Color.White),
    Palette(Color(0xFFEAF3FF), Color(0xFFB9D3F2), Color(0xFF14233A), Color(0xFF55708F), Color.White),
    Palette(Color(0xFFFFF4EC), Color(0xFFF5C8B2), Color(0xFF3A2218), Color(0xFF8A6552), Color.White),
    Palette(Color(0xFF2B2D35), Color(0xFF0E0F13), Color.White, Color(0xFFA0A4AE), Color(0xFF3A3D47)),
)

val sizeNames = listOf("Küçük", "Orta", "Büyük")
val sizeValues = listOf(140, 168, 204)
val radiusNames = listOf("Keskin", "Orta", "Yuvarlak")
val radiusValues = listOf(10, 30, 56)
val themeNames = listOf("Açık gri", "Açık mavi", "Şeftali", "Koyu")

class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE)
    var size by mutableIntStateOf(sp.getInt("size", 1))
    var radius by mutableIntStateOf(sp.getInt("radius", 1))
    var theme by mutableIntStateOf(sp.getInt("theme", 0))
    var banner by mutableStateOf(sp.getBoolean("banner", false))
    var labels by mutableStateOf(sp.getBoolean("labels", true))
    val pinned = mutableStateListOf<String>().apply {
        addAll(sp.getStringSet("pinned", emptySet()) ?: emptySet())
    }

    fun save() {
        sp.edit()
            .putInt("size", size)
            .putInt("radius", radius)
            .putInt("theme", theme)
            .putBoolean("banner", banner)
            .putBoolean("labels", labels)
            .putStringSet("pinned", pinned.toSet())
            .apply()
    }

    fun togglePin(pkg: String) {
        if (pkg in pinned) pinned.remove(pkg) else pinned.add(pkg)
        save()
    }
}

// ---------- Activity ----------

class MainActivity : ComponentActivity() {
    private var refreshTick by mutableIntStateOf(0)
    private lateinit var store: Store

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        setContent { LauncherScreen(store, refreshTick) }
    }

    override fun onResume() {
        super.onResume()
        refreshTick++
    }
}

fun loadApps(ctx: Context): List<AppItem> {
    val pm = ctx.packageManager
    fun query(category: String) = pm.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(category), 0
    )

    val all = query(Intent.CATEGORY_LEANBACK_LAUNCHER) + query(Intent.CATEGORY_LAUNCHER)
    return all
        .distinctBy { it.activityInfo.packageName }
        .filter { it.activityInfo.packageName != ctx.packageName }
        .mapNotNull { ri ->
            val pkg = ri.activityInfo.packageName
            val icon = runCatching {
                ri.loadIcon(pm).toBitmap(256, 256).asImageBitmap()
            }.getOrNull() ?: return@mapNotNull null
            val banner = runCatching {
                (ri.activityInfo.loadBanner(pm) ?: ri.activityInfo.applicationInfo.loadBanner(pm))
                    ?.toBitmap(320, 180)?.asImageBitmap()
            }.getOrNull()
            val intent = Intent(Intent.ACTION_MAIN).apply {
                setClassName(pkg, ri.activityInfo.name)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            AppItem(ri.loadLabel(pm).toString(), pkg, icon, banner, intent)
        }
}

// ---------- Ekranlar ----------

@Composable
fun LauncherScreen(store: Store, refreshTick: Int) {
    val ctx = LocalContext.current
    val apps by produceState(emptyList<AppItem>(), refreshTick) {
        value = withContext(Dispatchers.IO) { loadApps(ctx) }
    }
    var showSettings by remember { mutableStateOf(false) }
    val p = palettes[store.theme]

    BackHandler { showSettings = false }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(p.top, p.bottom)))
    ) {
        if (showSettings) {
            SettingsScreen(store, p) { showSettings = false }
        } else {
            HomeScreen(apps, store, p) { showSettings = true }
        }
    }
}

@Composable
fun HomeScreen(apps: List<AppItem>, store: Store, p: Palette, onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current
    val first = remember { FocusRequester() }
    LaunchedEffect(apps.size) { runCatching { first.requestFocus() } }

    val ordered = apps.sortedWith(
        compareByDescending<AppItem> { it.packageName in store.pinned }
            .thenBy { it.label.lowercase() }
    )
    val size = sizeValues[store.size]
    val cardW = if (store.banner) (size * 1.78f).toInt() else size
    val radius = radiusValues[store.radius].dp

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 64.dp, vertical = 40.dp)
    ) {
        TopBar(apps.size, p)
        Spacer(Modifier.weight(1f))
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .height((size + 150).dp),
            horizontalArrangement = Arrangement.spacedBy(32.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 40.dp),
        ) {
            itemsIndexed(ordered, key = { _, a -> a.packageName }) { index, app ->
                val useBanner = store.banner && app.banner != null
                TvCard(
                    width = cardW.dp,
                    height = size.dp,
                    radius = radius,
                    p = p,
                    label = app.label,
                    alwaysLabel = store.labels,
                    pinned = app.packageName in store.pinned,
                    onClick = { runCatching { ctx.startActivity(app.launchIntent) } },
                    onLongClick = { store.togglePin(app.packageName) },
                    modifier = if (index == 0) Modifier.focusRequester(first) else Modifier,
                ) {
                    if (useBanner) {
                        Image(
                            bitmap = app.banner!!,
                            contentDescription = app.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            bitmap = app.icon,
                            contentDescription = app.label,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding((size * 0.1f).dp)
                        )
                    }
                }
            }
            item(key = "settings") {
                TvCard(
                    width = size.dp,
                    height = size.dp,
                    radius = radius,
                    p = p,
                    label = "Ayarlar",
                    alwaysLabel = store.labels,
                    pinned = false,
                    onClick = onOpenSettings,
                    onLongClick = onOpenSettings,
                    modifier = if (ordered.isEmpty()) Modifier.focusRequester(first) else Modifier,
                ) {
                    Text("⚙", fontSize = (size * 0.4f).sp, color = p.sub)
                }
            }
        }
        Spacer(Modifier.height(48.dp))
    }
}

@Composable
fun TopBar(appCount: Int, p: Palette) {
    val now by produceState(Date()) {
        while (true) {
            value = Date()
            delay(10_000)
        }
    }
    val time = remember(now) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(now) }
    val date = remember(now) {
        SimpleDateFormat("d MMMM, EEEE", Locale("tr", "TR")).format(now)
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$appCount uygulama", fontSize = 18.sp, color = p.sub)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(date, fontSize = 20.sp, color = p.sub)
            Spacer(Modifier.width(20.dp))
            Text(time, fontSize = 34.sp, fontWeight = FontWeight.SemiBold, color = p.text)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvCard(
    width: Dp,
    height: Dp,
    radius: Dp,
    p: Palette,
    label: String,
    alwaysLabel: Boolean,
    pinned: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.15f else 1f, label = "scale")
    val lift by animateDpAsState(if (focused) (-12).dp else 0.dp, label = "lift")
    val elevation by animateDpAsState(if (focused) 28.dp else 4.dp, label = "elevation")
    val labelAlpha by animateFloatAsState(if (focused || alwaysLabel) 1f else 0f, label = "la")
    val shape = RoundedCornerShape(radius)

    Column(
        Modifier.width(width),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier
                .size(width, height)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationY = lift.toPx()
                }
                .shadow(
                    elevation, shape,
                    ambientColor = Color(0x33000000),
                    spotColor = Color(0x66000000)
                )
                .clip(shape)
                .background(p.card)
                .onFocusChanged { focused = it.isFocused }
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
            contentAlignment = Alignment.Center
        ) {
            content()
            if (pinned) {
                Text(
                    "★",
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                    fontSize = 18.sp,
                    color = Color(0xFFFFB300)
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        Text(
            label,
            modifier = Modifier.alpha(labelAlpha),
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium,
            color = p.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun SettingsScreen(store: Store, p: Palette, onClose: () -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { first.requestFocus() } }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 140.dp, vertical = 48.dp)
    ) {
        Text("Ayarlar", fontSize = 36.sp, fontWeight = FontWeight.Bold, color = p.text)
        Spacer(Modifier.height(24.dp))

        SettingRow("Kart boyutu", sizeNames[store.size], p, Modifier.focusRequester(first)) {
            store.size = (store.size + 1) % sizeNames.size; store.save()
        }
        SettingRow("Köşe yuvarlaklığı", radiusNames[store.radius], p) {
            store.radius = (store.radius + 1) % radiusNames.size; store.save()
        }
        SettingRow("Tema", themeNames[store.theme], p) {
            store.theme = (store.theme + 1) % themeNames.size; store.save()
        }
        SettingRow("Kart görünümü", if (store.banner) "Banner (geniş)" else "Kare ikon", p) {
            store.banner = !store.banner; store.save()
        }
        SettingRow("Uygulama adları", if (store.labels) "Hep görünür" else "Sadece seçilince", p) {
            store.labels = !store.labels; store.save()
        }
        SettingRow("Favorileri temizle", "${store.pinned.size} sabit", p) {
            store.pinned.clear(); store.save()
        }
        SettingRow("Kapat", "", p) { onClose() }

        Spacer(Modifier.height(20.dp))
        Text(
            "Bir değeri değiştirmek için seçip OK'a bas. Ana ekranda bir uygulamaya " +
                "uzun basarak favorilere sabitleyebilirsin (★).",
            fontSize = 16.sp,
            color = p.sub
        )
    }
}

@Composable
fun SettingRow(
    title: String,
    value: String,
    p: Palette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(if (focused) p.card else Color.Transparent, label = "bg")
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 22.sp, color = p.text)
        Text(value, fontSize = 22.sp, color = p.sub)
    }
}
