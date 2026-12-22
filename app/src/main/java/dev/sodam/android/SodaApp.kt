@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.sodam.android

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SodaApp(model: MusicModel) {
    SodaTheme {
        val focus = LocalFocusManager.current
        var info by remember { mutableStateOf(false) }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
            if (it != null) model.openFile(it)
        }
        BackHandler(enabled = model.expanded || model.query.isNotEmpty()) {
            if (model.expanded) model.expanded = false else {
                model.edit("")
                focus.clearFocus()
            }
        }

        Box(Modifier.fillMaxSize().background(colors.background)) {
            Column(Modifier.align(Alignment.TopCenter).widthIn(max = 720.dp).fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)) {
                val keyboard = WindowInsets.isImeVisible
                if (!keyboard) {
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp).height(70.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(37.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xff005d64)),
                            contentAlignment = Alignment.Center) {
                            Image(painterResource(R.drawable.ic_soda), null, Modifier.requiredSize(56.dp))
                        }
                        Text("SodaM", Modifier.padding(start = 9.dp), fontSize = 28.sp, letterSpacing = (-1).sp,
                            fontWeight = FontWeight.ExtraBold, color = colors.onBackground, fontFamily = FontFamily.SansSerif)
                        Spacer(Modifier.weight(1f))
                        Action(Sign.Folder, "開啟音訊或影片", model.connected) {
                            picker.launch(arrayOf("audio/*", "video/*"))
                        }
                        Action(Sign.Info, "關於 SodaM", size = 22.dp) { info = true }
                    }
                }
                SearchField(model)
                if (model.serviceError) {
                    TextButton(model::connect, Modifier.padding(horizontal = 12.dp)) {
                        Text("播放器連線中斷，點此重連", color = colors.error)
                    }
                }
                Library(model, Modifier.weight(1f))
                if (!keyboard && model.playing.track != null) MiniPlayer(model)
            }
            AnimatedVisibility(visible = model.expanded && model.playing.track != null,
                enter = slideInVertically(tween(260)) { it } + fadeIn(tween(130)),
                exit = slideOutVertically(tween(210)) { it }) {
                PlayerPage(model)
            }
        }
        if (info) AlertDialog(onDismissRequest = { info = false },
            title = { Text("SodaM  0.1.0") },
            text = { Text("目前使用訪客模式。搜尋關鍵字會經過 SodaM 社群的 HTTPS 簽名服務，再向汽水音樂查詢。播放與歌詞直接向平台取得。\n\n最近播放只保存在本機。右上角的資料夾可以開啟音訊或影片，影片只播放聲音。\n\n本程式為非官方客戶端，使用 libresoda 和 Media3。") },
            confirmButton = { TextButton({ info = false }) { Text("關閉") } })
    }
}

@Composable
private fun SearchField(model: MusicModel) {
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val changeFocus = { focus.clearFocus() }
    fun submit() {
        changeFocus()
        model.search()
    }
    val shape = RoundedCornerShape(20.dp)
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)
        .clip(shape).background(colors.surface)
        .border(if (focused) 1.5.dp else 1.dp, if (focused) colors.primary else colors.outlineVariant, shape)
        .heightIn(min = 58.dp).padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        if (model.submitted.isNotBlank()) {
            Action(Sign.Back, "返回首頁") { model.edit(""); changeFocus() }
        } else {
            Action(Sign.Search, "輸入關鍵字", tint = colors.primary) { requester.requestFocus() }
        }
        BasicTextField(
            model.query, model::edit,
            Modifier.weight(1f).focusRequester(requester).onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = "搜尋歌曲或歌手" },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
            decorationBox = { field ->
                if (model.query.isEmpty()) Text("歌名、歌手或汽水分享連結", color = colors.onSurfaceVariant,
                    fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                field()
            }
        )
        if (model.query.isNotEmpty()) {
            Action(Sign.Clear, "清除搜尋", tint = colors.onSurfaceVariant, size = 20.dp) {
                model.edit("")
                requester.requestFocus()
            }
            IconButton(::submit, Modifier.size(48.dp).semantics { contentDescription = "搜尋" },
                enabled = model.query.isNotBlank() && !model.searching) {
                Box(Modifier.size(40.dp).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                    if (model.searching) CircularProgressIndicator(Modifier.size(20.dp), colors.onPrimary, 2.dp)
                    else Glyph(Sign.Go, colors.onPrimary, 22.dp)
                }
            }
        }
    }
}

@Composable
private fun Library(model: MusicModel, modifier: Modifier) {
    val focus = LocalFocusManager.current
    val home = model.submitted.isBlank()
    val songs = if (home) model.recent else model.results
    val keyboard = WindowInsets.isImeVisible
    val state = rememberLazyListState()
    val notice = model.notice
    var clear by remember { mutableStateOf(false) }
    LaunchedEffect(model.submitted) { state.scrollToItem(0) }
    LazyColumn(modifier.fillMaxWidth(), state = state, contentPadding = PaddingValues(bottom = 18.dp)) {
        when {
            model.searching -> item {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    LinearProgressIndicator(Modifier.fillMaxWidth(), trackColor = colors.surfaceVariant)
                    Text("正在搜尋…", Modifier.padding(top = 16.dp), color = colors.onSurfaceVariant)
                }
            }
            notice != null -> item {
                Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(notice, color = colors.onSurface, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    TextButton({ model.search() }) { Text("再試一次") }
                }
            }
            home && songs.isEmpty() -> item {
                Column(Modifier.fillParentMaxWidth().then(if (keyboard) Modifier else Modifier.fillParentMaxHeight(.91f))
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    if (!keyboard) {
                        RecordArt("", Modifier.widthIn(max = 316.dp).fillMaxWidth(.80f).aspectRatio(1.31f))
                        Spacer(Modifier.height(36.dp))
                    }
                    Text("想聽什麼？", color = colors.onBackground, fontSize = 27.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text("輸入關鍵字，或試試這些歌名", fontSize = 15.sp, color = colors.onSurfaceVariant)
                    Spacer(Modifier.height(18.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("童年", "晴天", "稻香", "小幸運").forEach { name ->
                            Text(name, color = colors.primary, fontWeight = FontWeight.Medium, fontSize = 15.sp,
                                modifier = Modifier.clip(CircleShape).background(colors.surfaceVariant)
                                    .clickable { focus.clearFocus(); model.search(name) }
                                    .padding(horizontal = 17.dp, vertical = 13.dp))
                        }
                    }
                }
            }
            else -> {
                item {
                    Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).padding(start = 21.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(if (home) "最近播放" else "搜尋結果", color = colors.onSurface,
                            fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        if (home) TextButton({ clear = true }) { Text("清除紀錄") }
                        else Text(songs.size.toString()+" 首", color = colors.onSurfaceVariant, modifier = Modifier.padding(end = 10.dp))
                    }
                }
                itemsIndexed(songs, key = { _, song -> song.id }) { i, song ->
                    TrackRow(song, model.playing.track?.id == song.id, model.connected) {
                        focus.clearFocus()
                        model.choose(songs, i)
                    }
                }
            }
        }
    }
    if (clear) AlertDialog(onDismissRequest = { clear = false },
        title = { Text("清除最近播放？") }, text = { Text("只會移除本機紀錄，播放佇列會保留。") },
        confirmButton = { TextButton({ model.clearHistory(); clear = false }) { Text("清除") } },
        dismissButton = { TextButton({ clear = false }) { Text("取消") } })
}

@Composable
fun TrackRow(song: Track, current: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(song.cover, Modifier.size(54.dp))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(song.title, fontSize = 16.sp, lineHeight = 22.sp, color = if (current) colors.primary else colors.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(3.dp))
            Text(song.artist, color = colors.onSurfaceVariant, fontSize = 14.sp, lineHeight = 20.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (current) Glyph(Sign.Bars, colors.primary)
        else if (song.seconds > 0) Text(clockText(song.seconds * 1000), color = colors.onSurfaceVariant, fontSize = 13.sp)
    }
}

@Composable
private fun MiniPlayer(model: MusicModel) {
    val state = model.playing
    val item = state.track ?: return
    val white = Color(0xfff0fffb)
    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth()
        .clip(RoundedCornerShape(20.dp)).background(Color(0xff103f46))
        .clickable { model.expanded = true }) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Cover(item.cover, Modifier.size(46.dp), 9.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(item.title, color = white, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (state.error != null) "播放失敗，點此查看" else item.artist, color = white.copy(alpha=.75f),
                    maxLines = 1, fontSize = 13.sp, overflow = TextOverflow.Ellipsis)
            }
            PlayButton(state, false, model::toggle)
            Action(Sign.Forward, "下一首", state.hasNext, white, onClick = model::next)
        }
        LinearProgressIndicator(progress = { (model.progress.toFloat()/state.durationMs.coerceAtLeast(1)).coerceIn(0f,1f) },
            modifier = Modifier.fillMaxWidth().height(3.dp), color = Color(0xff7de4d8),
            trackColor = Color(0xff336168), drawStopIndicator = {})
    }
}
