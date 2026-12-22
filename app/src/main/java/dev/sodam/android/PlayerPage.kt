package dev.sodam.android

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerPage(model: MusicModel) {
    val state = model.playing
    val track = state.track ?: return
    val allDetails by Catalog.details.collectAsStateWithLifecycle()
    val detail = allDetails[track.id]
    var lyrics by rememberSaveable { mutableStateOf(false) }
    var queue by remember { mutableStateOf(false) }

    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            BoxWithConstraints(Modifier.widthIn(max = 900.dp).fillMaxSize()) {
                val horizontal = maxWidth >= 560.dp && maxWidth > maxHeight
                val compact = maxHeight < 610.dp
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(if (compact) 48.dp else 64.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Action(Sign.Down, "收合播放器", size = 26.dp) { model.expanded = false }
                        Text(if (lyrics) "歌詞" else "現正播放", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Action(Sign.Queue, "播放佇列") { queue = true }
                    }
                    val artwork = @Composable { modifier: Modifier ->
                        if (lyrics) LyricView(model, track, detail, modifier)
                        else CoverPanel(model, track, detail, modifier, compact) { lyrics = true }
                    }
                    val controls = @Composable { modifier: Modifier ->
                        ControlPanel(model, track, detail, lyrics, compact, modifier) { lyrics = !lyrics }
                    }
                    if (horizontal) {
                        Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            artwork(Modifier.weight(1f).fillMaxHeight())
                            controls(Modifier.weight(1f).verticalScroll(rememberScrollState()))
                        }
                    } else {
                        artwork(Modifier.fillMaxWidth().weight(1f))
                        controls(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
    if (queue) ModalBottomSheet(
        onDismissRequest = { queue = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.background
    ) {
        Text("播放佇列", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 20.dp, bottom = 16.dp))
        val list = rememberLazyListState(initialFirstVisibleItemIndex = state.index.coerceAtLeast(0))
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp).navigationBarsPadding(), state = list) {
            itemsIndexed(state.queue) { i, song ->
                TrackRow(song, i == state.index, true) {
                    queue = false
                    if (state.index != i) model.jump(i)
                }
            }
        }
    }
}

@Composable
private fun CoverPanel(model: MusicModel, track: Track, detail: Details?, modifier: Modifier,
                       compact: Boolean, onLyrics: () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().weight(1f).clip(MaterialTheme.shapes.large)
            .clickable(enabled = !track.local, onClickLabel = "顯示歌詞", onClick = onLyrics),
            contentAlignment = Alignment.Center) {
            RecordArt(track.cover, Modifier.padding(horizontal = 26.dp, vertical = 8.dp)
                .widthIn(max = 420.dp).fillMaxWidth().aspectRatio(1.31f))
        }
        if (!compact && !track.local) {
            val lines = detail?.lines.orEmpty()
            val index by remember(lines) { derivedStateOf { lines.activeLine(model.progress) } }
            val line = lines.getOrNull(index)?.text ?: when {
                model.playing.error != null -> ""
                model.playing.loading && detail == null -> "正在準備音訊…"
                detail == null -> ""
                lines.isEmpty() -> "暫無歌詞"
                else -> lines.first().text
            }
            Box(Modifier.fillMaxWidth().height(68.dp).clickable(onClick = onLyrics)
                .padding(horizontal = 26.dp), contentAlignment = Alignment.Center) {
                Text(line, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = if (index < 0) colors.onSurfaceVariant else colors.primary)
            }
        }
    }
}

@Composable
private fun LyricView(model: MusicModel, track: Track, detail: Details?, modifier: Modifier) {
    val lines = remember(detail, model.playing.durationMs) {
        if (detail?.preview == true) detail.lines.takeWhile { it.ms < model.playing.durationMs }
        else detail?.lines.orEmpty()
    }
    if (lines.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text(when {
                track.local -> "本機檔案未提供同步歌詞"
                model.playing.error != null -> "無法載入歌詞"
                detail == null -> "正在取得歌詞…"
                else -> "這首歌暫無歌詞"
            }, color = colors.onSurfaceVariant)
        }
        return
    }
    key(track.id) {
        BoxWithConstraints(modifier) {
            val current by remember(lines) { derivedStateOf { lines.activeLine(model.progress) } }
            val padding = maxOf(0.dp, maxHeight / 2 - 30.dp)
            val scroll = rememberLazyListState(initialFirstVisibleItemIndex = current.coerceAtLeast(0))
            val dragging by scroll.interactionSource.collectIsDraggedAsState()
            var browsing by remember { mutableStateOf(false) }
            LaunchedEffect(dragging) {
                if (dragging) browsing = true
                else if (browsing) {
                    delay(4000)
                    browsing = false
                }
            }
            LaunchedEffect(current, browsing) {
                if (!browsing && current >= 0) scroll.animateScrollToItem(current)
            }
            LazyColumn(Modifier.fillMaxSize(), state = scroll, contentPadding = PaddingValues(vertical = padding)) {
                itemsIndexed(lines, key = { _, line -> line.ms }) { i, line ->
                    val highlight = i == current
                    val color by animateColorAsState(if (highlight) colors.primary else colors.onSurfaceVariant,
                        tween(180), label = "line")
                    Box(Modifier.fillMaxWidth().clickable { model.seek(line.ms); browsing = false }
                        .semantics { selected = highlight }
                        .heightIn(min = 60.dp).padding(horizontal = 26.dp, vertical = 10.dp),
                        contentAlignment = Alignment.CenterStart) {
                        Text(line.text, fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 22.sp, lineHeight = 31.sp, color = color)
                    }
                }
            }
            if (browsing && !dragging) {
                FilledTonalButton({ browsing = false }, Modifier.align(Alignment.BottomCenter)) { Text("回到目前歌詞") }
            }
        }
    }
}

@Composable
private fun ControlPanel(model: MusicModel, track: Track, detail: Details?, lyrics: Boolean,
                         compact: Boolean, modifier: Modifier, toggleLyrics: () -> Unit) {
    val state = model.playing
    Column(modifier.padding(horizontal = if (compact) 16.dp else 23.dp)
        .padding(top = if (compact) 4.dp else 18.dp, bottom = if (compact) 8.dp else 26.dp)) {
        Text(track.title, fontWeight = FontWeight.Bold, fontSize = if (compact) 21.sp else 25.sp, lineHeight = 32.sp,
            maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(track.artist, color = colors.onSurfaceVariant, fontSize = 16.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (detail?.preview == true) {
                PreviewInfo(track, state.durationMs)
            }
        }
        if (state.error != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(state.error, color = colors.error, fontSize = 14.sp, lineHeight = 20.sp,
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
                TextButton(model::toggle) { Text("重試") }
            }
        } else {
            Timeline(model, track.id, state.durationMs)
        }
        val repeatText = when (state.repeat) {
            Player.REPEAT_MODE_ONE -> "單曲循環"
            Player.REPEAT_MODE_ALL -> "列表循環"
            else -> "循序播放"
        }
        Row(Modifier.fillMaxWidth().padding(top = if (compact) 5.dp else 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Action(if (state.repeat == Player.REPEAT_MODE_ONE) Sign.One else Sign.Repeat, repeatText,
                tint = if (state.repeat == Player.REPEAT_MODE_OFF) colors.onSurfaceVariant else colors.primary,
                onClick = model::repeat)
            Action(Sign.Previous, "上一首", size = 28.dp) {
                if (state.index > 0) model.jump(state.index - 1)
                else if (state.repeat == Player.REPEAT_MODE_ALL) model.jump(state.queue.lastIndex)
                else model.seek(0)
            }
            PlayButton(state, true, model::toggle)
            Action(Sign.Forward, "下一首", state.hasNext, size = 28.dp, onClick = model::next)
            Action(if (lyrics) Sign.Record else Sign.Words, if (lyrics) "顯示封面" else "顯示歌詞",
                !track.local || lyrics, if (lyrics) colors.primary else colors.onSurfaceVariant, onClick = toggleLyrics)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Timeline(model: MusicModel, id: String, duration: Long) {
    var drag by remember(id) { mutableStateOf<Float?>(null) }
    val value = drag ?: (model.progress.toFloat() / duration.coerceAtLeast(1)).coerceIn(0f,1f)
    Slider(value = value, onValueChange = { drag = it }, enabled = duration > 0,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "播放進度" },
        onValueChangeFinished = { drag?.let { model.seek((it*duration).toLong()) }; drag = null },
        thumb = { Box(Modifier.size(15.dp).background(colors.primary, CircleShape)) },
        track = {
            Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(colors.outlineVariant)) {
                Box(Modifier.fillMaxWidth(value).fillMaxHeight().background(colors.primary))
            }
        })
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(clockText(drag?.let { (it * duration).toLong() } ?: model.progress), fontSize = 13.sp, color = colors.onSurfaceVariant)
        Text(if (duration > 0) clockText(duration) else "–:––", fontSize = 13.sp, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun PreviewInfo(track: Track, durationMs: Long) {
    val context = LocalContext.current
    var open by remember(track.id) { mutableStateOf(false) }
    Box(Modifier.heightIn(min = 42.dp).clip(CircleShape)
        .clickable(onClickLabel = "查看試聽限制") { open = true }, contentAlignment = Alignment.Center) {
        Row(Modifier.background(colors.primaryContainer, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("試聽", fontSize = 13.sp, color = colors.onPrimaryContainer)
            Spacer(Modifier.width(4.dp))
            Glyph(Sign.Info, colors.onPrimaryContainer, 15.dp)
        }
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("這首歌只提供試聽") },
        text = {
            Text("訪客可聽 " + clockText(durationMs) + "。你可以選擇其他版本，或到汽水音樂登入並確認完整播放權限。")
        },
        confirmButton = {
            TextButton({
                val link = ("https://www.qishui.com/share/track?track_id=" + track.id).toUri()
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, link))
                    open = false
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, "找不到可開啟連結的應用程式", Toast.LENGTH_SHORT).show()
                }
            }) { Text("前往汽水音樂") }
        },
        dismissButton = { TextButton({ open = false }) { Text("留在這裡") } }
    )
}
