package com.mangacn.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF111418)) { App() }
            }
        }
    }
}

fun decodeScaled(file: File, maxDim: Int): Bitmap? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, o)
    var s = 1
    while (maxOf(o.outWidth, o.outHeight) / s > maxDim) s *= 2
    return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = s })
}

@Composable
fun App() {
    val ctx = LocalContext.current
    var projects by remember { mutableStateOf(Store.list(ctx)) }
    var current by remember { mutableStateOf<Project?>(null) }
    val cur = current
    if (cur == null) {
        Library(projects, onOpen = { current = it }, onChanged = { projects = Store.list(ctx) })
    } else {
        BackHandler { current = null }
        Reader(cur, onBack = { current = null })
    }
}

@Composable
fun Library(projects: List<Project>, onOpen: (Project) -> Unit, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var toDelete by remember { mutableStateOf<Project?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            busy = true
            scope.launch {
                val err = withContext(Dispatchers.IO) { Importer.import(ctx, uris) }
                busy = false
                msg = err
                onChanged()
            }
        }
    }

    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text("MangaCN AI", fontSize = 14.sp, color = Color(0xFF4ADE80))
            Text("漫画汉化工作站", fontSize = 28.sp, color = Color.White)
            Text("把日文漫画变成中文漫画", fontSize = 14.sp, color = Color.Gray)
            Spacer(Modifier.height(16.dp))
            if (projects.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("暂无漫画，点右下角「导入」\n支持 图片 / PDF / ZIP / CBZ", color = Color.Gray)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    items(projects, key = { it.id }) { p ->
                        Column(
                            Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFF262C38))
                                .clickable { onOpen(p) }.padding(8.dp)
                        ) {
                            val cover by produceState<ImageBitmap?>(null, p.id) {
                                value = withContext(Dispatchers.IO) {
                                    p.pages.firstOrNull()?.let { decodeScaled(it, 500)?.asImageBitmap() }
                                }
                            }
                            Box(Modifier.fillMaxWidth().aspectRatio(0.7f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1B2029))) {
                                cover?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(p.title, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${p.pageCount} 页", color = Color.Gray, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                TextButton(onClick = { toDelete = p }) { Text("删除", fontSize = 12.sp) }
                            }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { if (!busy) picker.launch(arrayOf("*/*")) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp).navigationBarsPadding()
        ) { Text(if (busy) "导入中…" else "＋ 导入漫画") }

        if (busy) {
            Box(Modifier.fillMaxSize().background(Color(0x88000000)), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
    }

    msg?.let {
        AlertDialog(onDismissRequest = { msg = null }, confirmButton = { TextButton(onClick = { msg = null }) { Text("好") } }, text = { Text(it) })
    }
    toDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("删除「${p.title}」？") },
            confirmButton = { TextButton(onClick = { Store.delete(p); toDelete = null; onChanged() }) { Text("删除") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("取消") } }
        )
    }
}

@Composable
fun Reader(p: Project, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("progress", Context.MODE_PRIVATE) }
    val pages = remember(p.id) { p.pages }
    val pager = rememberPagerState(initialPage = prefs.getInt(p.id, 0).coerceIn(0, pages.size - 1)) { pages.size }
    var rtl by remember { mutableStateOf(prefs.getBoolean("rtl", true)) }
    var bars by remember { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }

    LaunchedEffect(pager.currentPage) { prefs.edit().putInt(p.id, pager.currentPage).apply() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            state = pager,
            reverseLayout = rtl,
            userScrollEnabled = !zoomed,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize()
        ) { i ->
            PageView(pages[i], onZoom = { zoomed = it }, onTap = { bars = !bars })
        }
        if (bars) {
            Row(
                Modifier.fillMaxWidth().background(Color(0xCC000000)).statusBarsPadding().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onBack) { Text("← 返回") }
                Text("${pager.currentPage + 1} / ${pages.size}", color = Color.White, modifier = Modifier.weight(1f))
                TextButton(onClick = { rtl = !rtl; prefs.edit().putBoolean("rtl", rtl).apply() }) {
                    Text(if (rtl) "右→左" else "左→右")
                }
            }
        }
    }
}

@Composable
fun PageView(file: File, onZoom: (Boolean) -> Unit, onTap: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val bmp by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { decodeScaled(file, 2400)?.asImageBitmap() }
    }

    fun clamp(o: Offset, s: Float): Offset {
        val mx = size.width * (s - 1f) / 2f
        val my = size.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }

    val state = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 5f)
        offset = if (scale <= 1f) Offset.Zero else clamp(offset + pan, scale)
        onZoom(scale > 1f)
    }

    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (scale > 1f) { scale = 1f; offset = Offset.Zero; onZoom(false) }
                        else { scale = 2.5f; onZoom(true) }
                    }
                )
            }
            .transformable(state, canPan = { scale > 1f }),
        contentAlignment = Alignment.Center
    ) {
        val b = bmp
        if (b == null) CircularProgressIndicator()
        else Image(
            b, null,
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale; scaleY = scale
                translationX = offset.x; translationY = offset.y
            },
            contentScale = ContentScale.Fit
        )
    }
}
