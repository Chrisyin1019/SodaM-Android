package dev.sodam.android

import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.core.graphics.get
import kotlinx.coroutines.flow.drop
import kotlin.math.absoluteValue

val playerColors = darkColorScheme(
    background = Color(0xff0a191f), onBackground = Color(0xfff3fcfa),
    surface = Color(0xff16292e), onSurface = Color(0xfff3fcfa),
    surfaceVariant = Color(0xff253b41), onSurfaceVariant = Color(0xffc0d2d3),
    primary = Color(0xffa5f5df), onPrimary = Color(0xff0c393b),
    primaryContainer = Color(0xff265152), onPrimaryContainer = Color(0xffbdf5e6),
    outlineVariant = Color(0xff466165), error = Color(0xffffb5ac)
)

// A small sample of the displayed bitmap gives each sleeve a matching background, even on API 26.
private fun sampleTint(image: BitmapDrawable): Color {
    val bitmap = image.bitmap
    var r = 0
    var g = 0
    var b = 0
    var total = 0
    for (x in 1..9) for (y in 1..9) {
        val point = bitmap[bitmap.width * x / 10, bitmap.height * y / 10]
        val red = android.graphics.Color.red(point)
        val green = android.graphics.Color.green(point)
        val blue = android.graphics.Color.blue(point)
        val weight = 1 + (maxOf(red, green, blue) - minOf(red, green, blue)) / 24
        r += red * weight
        g += green * weight
        b += blue * weight
        total += weight
    }
    return Color(r / total, g / total, b / total)
}

@Composable
fun PlayerBackdrop(tint: Color, content: @Composable () -> Unit) {
    val accent by animateColorAsState(tint, tween(320), label = "專輯色")
    val base = colors.background
    val brush = Brush.verticalGradient(0f to lerp(base, accent, .35f),
        .32f to lerp(base, accent, .57f), .74f to lerp(base, accent, .13f), 1f to base)
    Box(Modifier.fillMaxSize().background(brush)) { content() }
}

@Composable
fun CoverPager(model: MusicModel, details: Map<String, Details>, modifier: Modifier,
               compact: Boolean, showTitle: Boolean, onTint: (Color) -> Unit, onLyrics: () -> Unit) {
    val state = model.playing
    if (state.queue.isEmpty()) return
    val pager = rememberPagerState(initialPage = state.index) { state.queue.size }
    // Sync transport buttons, natural advance and the lock screen before listening for a user swipe.
    LaunchedEffect(pager, state.index, state.track?.id) {
        if (pager.currentPage != state.index) pager.scrollToPage(state.index)
        snapshotFlow { pager.settledPage }.drop(1).collect { page ->
            if (page != state.index && model.playing.track?.id == state.track?.id) model.jump(page)
        }
    }
    VerticalPager(state = pager, modifier = modifier, beyondViewportPageCount = 1,
        key = { state.queue[it].id }, userScrollEnabled = state.queue.size > 1) { page ->
        val song = state.queue[page]
        val active = page == state.index
        var tint by remember(song.cover) { mutableStateOf(Color(0xff38676f)) }
        LaunchedEffect(tint, active) { if (active) onTint(tint) }
        Column(Modifier.fillMaxSize().graphicsLayer {
            val distance = pager.getOffsetDistanceInPages(page).absoluteValue.coerceIn(0f, 1f)
            alpha = 1f - distance * .7f
            scaleX = 1f - distance * .085f
            scaleY = scaleX
        }, horizontalAlignment = Alignment.CenterHorizontally) {
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)
                .padding(horizontal = if (compact) 19.dp else 24.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center) {
                val side = minOf(maxWidth, maxHeight, 478.dp)
                val shape = RoundedCornerShape(16.dp)
                Box(Modifier.size(side).shadow(14.dp, shape).clip(shape)
                    .clickable(enabled = song.hasLyrics, onClickLabel = "顯示歌詞", onClick = onLyrics)) {
                    var hasCover by remember(song.cover) { mutableStateOf(false) }
                    if (song.douyin && hasCover) Spacer(Modifier.matchParentSize().background(colors.background))
                    else if (!hasCover) Sleeve(Modifier.matchParentSize())
                    if (song.cover.isNotBlank()) {
                        val context = LocalContext.current
                        val image = remember(song.cover, context) {
                            ImageRequest.Builder(context).data(song.cover).size(1024)
                                .allowHardware(false).crossfade(160).build()
                        }
                        AsyncImage(image, song.title + "封面", Modifier.matchParentSize(),
                            contentScale = if (song.douyin) ContentScale.Fit else ContentScale.Crop,
                            onSuccess = {
                                hasCover = true
                                (it.result.drawable as? BitmapDrawable)?.let { d -> tint = sampleTint(d) }
                            },
                            onError = { hasCover = false })
                    }
                }
            }
            if (!compact && song.hasLyrics) {
                val lines = details[song.id]?.lines.orEmpty()
                val index by remember(lines, active) {
                    derivedStateOf { if (active) lines.activeLine(model.progress) else -1 }
                }
                val text = lines.getOrNull(index)?.text ?: when {
                    !active -> song.title
                    state.error != null -> ""
                    state.loading && details[song.id] == null -> "正在準備音訊…"
                    lines.isEmpty() -> "暫無歌詞"
                    else -> lines.first().text
                }
                Box(Modifier.fillMaxWidth().height(62.dp).clickable(onClick = onLyrics)
                    .padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                    Text(text, fontSize = 17.sp, maxLines = 2, lineHeight = 24.sp,
                        textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
                        color = if (index < 0) colors.onSurfaceVariant else colors.primary)
                }
            }
            if (showTitle) {
                TrackHeading(song, compact, active && details[song.id]?.preview == true, state.durationMs,
                    hint = page == 0 && state.queue.size > 1,
                    modifier = Modifier.padding(horizontal = if (compact) 16.dp else 23.dp)
                        .padding(top = if (compact) 4.dp else 12.dp))
            }
        }
    }
}
