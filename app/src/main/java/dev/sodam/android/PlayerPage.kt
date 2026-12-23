package dev.sodam.android

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.ui.graphics.Color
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

@Composable
fun PlayerPage(model: MusicModel, modifier: Modifier, saveMp3: (String) -> Unit) {
    MaterialTheme(colorScheme = playerColors) {
        var tint by remember { mutableStateOf(Color(0xff38676f)) }
        CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
            PlayerBackdrop(tint) {
                if (model.opening || model.openError != null || model.serviceError || model.playing.track == null) {
                    Opening(model)
                } else {
                    NowPlaying(model, modifier, saveMp3) { tint = it }
                }
            }
        }
    }
}

@Composable
private fun Opening(model: MusicModel) {
    val error = if (model.serviceError) "播放器連線中斷" else model.openError
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        RecordArt("", Modifier.widthIn(max = 330.dp).fillMaxWidth(.92f).aspectRatio(1.31f))
        Spacer(Modifier.height(34.dp))
        if (error != null) {
            Text(error, color = colors.onSurface, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Spacer(Modifier.height(15.dp))
            Button(onClick = { if (model.serviceError) model.connect() else model.requestStart(model.link) }) {
                Text("再試一次")
            }
            if (model.playing.track != null && !model.serviceError) {
                TextButton(onClick = model::showPlayer) { Text("回到播放器") }
            } else if (model.link != null) {
                TextButton(onClick = { model.requestStart() }) { Text("改聽汽水推薦") }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text(if (model.link == null) "正在挑選歌曲…" else "正在開啟分享連結…", color = colors.onSurface)
            }
        }
        TextButton(onClick = model::browse) { Text("搜尋或開啟本機檔案") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NowPlaying(model: MusicModel, modifier: Modifier, saveMp3: (String) -> Unit, onTint: (Color) -> Unit) {
    val state = model.playing
    val track = state.track ?: return
    val allDetails by Catalog.details.collectAsStateWithLifecycle()
    val detail = allDetails[track.id]
    var lyrics by rememberSaveable(track.hasLyrics) { mutableStateOf(false) }
    var queue by remember { mutableStateOf(false) }
    BackHandler(lyrics) { lyrics = false }
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        BoxWithConstraints(Modifier.widthIn(max = 900.dp).fillMaxSize()) {
            val horizontal = maxWidth >= 520.dp && maxWidth > maxHeight
            val compact = maxHeight < 610.dp
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxWidth().then(modifier)) {
                    if (!compact) Handle(Modifier.align(Alignment.CenterHorizontally), colors.onSurface)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(50.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (lyrics) {
                            Action(Sign.Back, "返回封面") { lyrics = false }
                            Text("歌詞", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            LiveSwitch(false, state.active, detail)
                        } else {
                            Action(Sign.Down, "收合播放器", onClick = model::browse)
                            val title = when {
                                track.douyin -> "抖音原聲"
                                track.local -> "本機播放"
                                else -> track.station?.label ?: "現正播放"
                            }
                            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.onSurface,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            if (track.hasLyrics && this@BoxWithConstraints.maxWidth >= 360.dp) LiveSwitch(true, state.active, detail)
                            val percent = model.mp3.percent
                            TextButton(onClick = {
                                if (percent != null) model.mp3.cancel()
                                else if (model.mp3.prepare(track, model.fileOf(track.id), detail)) saveMp3(track.mp3Name())
                            }, modifier = Modifier.semantics {
                                contentDescription = if (percent == null) "另存 MP3" else "取消下載，已完成 $percent%"
                            }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                Text(if (percent == null) "↓ MP3" else "$percent% ×", maxLines = 1,
                                    color = if (percent != null || track.local || detail?.offline == true) colors.primary else colors.onSurfaceVariant)
                            }
                            Action(Sign.Search, "搜尋與最近播放", onClick = model::browse)
                        }
                        Action(Sign.Queue, "播放佇列") { queue = true }
                    }
                }
                val artwork = @Composable { modifier: Modifier ->
                    if (lyrics) LyricView(model, track, detail, modifier)
                    else CoverPager(model, allDetails, modifier, compact, !horizontal, onTint) { lyrics = true }
                }
                val controls = @Composable { modifier: Modifier ->
                    ControlPanel(model, track, detail, lyrics, compact, horizontal || lyrics, modifier) { lyrics = !lyrics }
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
internal fun TrackHeading(track: Track, compact: Boolean, preview: Boolean, durationMs: Long,
                          hint: Boolean, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Text(track.title, fontWeight = FontWeight.Bold, fontSize = if (compact) 21.sp else 25.sp, lineHeight = 32.sp,
            maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
        Row(Modifier.heightIn(min = if (compact) 25.dp else 38.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(track.byline, color = colors.onSurfaceVariant, fontSize = 16.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (preview) PreviewInfo(track, durationMs)
            if (hint) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 6.dp)) {
                    Glyph(Sign.Up, colors.onSurfaceVariant, 15.dp)
                    Text("上滑切歌", fontSize = 13.sp, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ControlPanel(model: MusicModel, track: Track, detail: Details?, lyrics: Boolean,
                         compact: Boolean, showTitle: Boolean, modifier: Modifier, toggleLyrics: () -> Unit) {
    val state = model.playing
    Column(modifier.padding(horizontal = if (compact) 16.dp else 23.dp)
        .padding(top = if (showTitle && !compact) 16.dp else 0.dp, bottom = if (compact) 8.dp else 26.dp)) {
        if (showTitle) TrackHeading(track, compact, detail?.preview == true, state.durationMs, false)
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
            when {
                !track.hasLyrics -> Action(Sign.Shuffle, "回到汽水推薦") { model.requestStart() }
                else -> Action(if (lyrics) Sign.Record else Sign.Words, if (lyrics) "顯示封面" else "顯示歌詞",
                    tint = if (lyrics) colors.primary else colors.onSurfaceVariant, onClick = toggleLyrics)
            }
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
