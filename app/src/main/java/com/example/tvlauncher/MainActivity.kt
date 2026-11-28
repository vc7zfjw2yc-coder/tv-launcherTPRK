package com.example.tvlauncher

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AppItem(
    val label: String,
    val packageName: String,
    val icon: ImageBitmap,
    val launchIntent: Intent,
)

class MainActivity : ComponentActivity() {
    private var refreshTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { LauncherScreen(refreshTick) }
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
        .map { ri ->
            val pkg = ri.activityInfo.packageName
            val intent = Intent(Intent.ACTION_MAIN).apply {
                setClassName(pkg, ri.activityInfo.name)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            AppItem(
                label = ri.loadLabel(pm).toString(),
                packageName = pkg,
                icon = ri.loadIcon(pm).toBitmap(256, 256).asImageBitmap(),
                launchIntent = intent,
            )
        }
        .sortedBy { it.label.lowercase() }
}

@Composable
fun LauncherScreen(refreshTick: Int) {
    val ctx = LocalContext.current
    val apps by produceState(emptyList<AppItem>(), refreshTick) {
        value = withContext(Dispatchers.IO) { loadApps(ctx) }
    }

    // Launcher'da Geri tuşu bir şey yapmasın
    BackHandler {}

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFFF8F8FB), Color(0xFFDCE1EA)))
            )
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 64.dp, vertical = 40.dp)
        ) {
            TopBar()
            Spacer(Modifier.weight(1f))
            AppRow(apps)
            Spacer(Modifier.height(56.dp))
        }
    }
}

@Composable
fun TopBar() {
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
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(date, fontSize = 20.sp, color = Color(0xFF6B7280))
        Spacer(Modifier.width(20.dp))
        Text(time, fontSize = 34.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF1C1C1E))
    }
}

@Composable
fun AppRow(apps: List<AppItem>) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(apps.isNotEmpty()) {
        if (apps.isNotEmpty()) runCatching { firstFocus.requestFocus() }
    }
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .height(300.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 36.dp),
    ) {
        itemsIndexed(apps, key = { _, a -> a.packageName }) { index, app ->
            AppCard(
                app = app,
                modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier
            )
        }
    }
}

@Composable
fun AppCard(app: AppItem, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.15f else 1f, label = "scale")
    val lift by animateDpAsState(if (focused) (-12).dp else 0.dp, label = "lift")
    val elevation by animateDpAsState(if (focused) 28.dp else 4.dp, label = "elevation")
    val labelAlpha by animateFloatAsState(if (focused) 1f else 0f, label = "labelAlpha")
    val shape = RoundedCornerShape(30.dp)

    Column(
        Modifier.width(168.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier
                .size(168.dp)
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
                .background(Color.White)
                .onFocusChanged { focused = it.isFocused }
                .clickable {
                    runCatching { ctx.startActivity(app.launchIntent) }
                },
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = app.icon,
                contentDescription = app.label,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp)
            )
        }
        Spacer(Modifier.height(22.dp))
        Text(
            app.label,
            modifier = Modifier.alpha(labelAlpha),
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium,
            color = Color(0xFF1C1C1E),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
