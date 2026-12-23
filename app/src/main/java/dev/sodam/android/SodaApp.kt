@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dev.sodam.android

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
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
        val view = LocalView.current
        val light = !model.expanded && !isSystemInDarkTheme()
        SideEffect {
            val window = (view.context as? android.app.Activity)?.window
            if (window != null) WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = light
                isAppearanceLightNavigationBars = light
            }
        }
        BackHandler(!model.expanded && (model.playing.track != null || model.query.isNotEmpty())) {
            if (model.query.isEmpty()) model.showPlayer() else {
                model.edit("")
                focus.clearFocus()
            }
        }

        val writer = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/mpeg"), model.mp3::save)
        val libraryState = rememberLazyListState()
        LaunchedEffect(model.submitted) { libraryState.scrollToItem(0) }
        PlayerDrawer(model, saveMp3 = { name -> writer.launch(name) }) { drag ->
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
                            Text("SodaM", Modifier.padding(start = 7.dp).widthIn(max = 91.dp), maxLines = 1, fontSize = 23.sp, letterSpacing = (-1).sp,
                                fontWeight = FontWeight.ExtraBold, color = colors.onBackground, fontFamily = FontFamily.SansSerif)
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { model.requestStart() }, enabled = model.connected) {
                                Text("隨機聽", maxLines = 1)
                            }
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
                    Library(model, Modifier.weight(1f), libraryState)
                    if (!keyboard && model.playing.track != null) MiniPlayer(model, drag)
                }
            }
        }
        var legal by remember { mutableStateOf(false) }
        if (legal) LicenseReader { legal = false }
        else if (info) AlertDialog(onDismissRequest = { info = false },
            title = { Text("SodaM  ${BuildConfig.VERSION_NAME}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("開啟時播放剪貼簿連結", Modifier.weight(1f))
                        Switch(model.readClipboard, model::clipboardEnabled)
                    }
                    Text("只在回到前景時辨識新複製的汽水單曲或抖音影片。抖音播放影片原聲，仍會使用影片流量。")
                    Spacer(Modifier.height(12.dp))
                    Text("首頁使用汽水訪客推薦，無法取得時改用公開歌單。最近播放只存在本機。搜尋詞會經過 SodaM 社群的 HTTPS 簽名服務。")
                    Spacer(Modifier.height(12.dp))
                    Text("非官方客戶端，採 AGPL-3.0-or-later，不提供擔保。使用 libresoda、Media3 和 LAME 3.100（LGPL）。")
                }
            },
            dismissButton = { TextButton({ legal = true }) { Text("開源授權") } },
            confirmButton = { TextButton({ info = false }) { Text("關閉") } })
    }
}

@Composable
private fun LicenseReader(close: () -> Unit) {
    val assets = LocalContext.current.assets
    val files = remember {
        mapOf("專案與第三方聲明" to "sodam/NOTICE.md", "AGPL 3.0" to "sodam/LICENSE",
            "libresoda" to "sodam/licenses/libresoda-NOTICE.md",
            "LAME" to "lame/LICENSE", "LGPL 2.0" to "lame/COPYING",
            "Apache 2.0" to "sodam/licenses/Apache-2.0.txt", "Gradle" to "sodam/licenses/Gradle-NOTICE.txt")
    }
    var selected by remember { mutableStateOf<String?>(null) }
    val title = selected
    val back = { if (title == null) close() else selected = null }
    AlertDialog(onDismissRequest = back, title = { Text(title ?: "開源授權") },
        text = {
            if (title == null) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    files.keys.forEach { TextButton(onClick = { selected = it }) { Text(it) } }
                }
            } else {
                val paragraphs by produceState(emptyList<String>(), title) {
                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        assets.open(files.getValue(title)).bufferedReader().use { it.readText() }.split("\n\n")
                    }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(paragraphs.size) { Text(paragraphs[it], style = MaterialTheme.typography.bodySmall) }
                }
            }
        },
        confirmButton = { TextButton(onClick = back) { Text("返回") } })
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
            Action(Sign.Back, "清除結果") { model.edit(""); changeFocus() }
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
                if (model.query.isEmpty()) Text("歌名、歌手或分享連結", color = colors.onSurfaceVariant,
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
private fun Library(model: MusicModel, modifier: Modifier, state: androidx.compose.foundation.lazy.LazyListState) {
    val focus = LocalFocusManager.current
    val home = model.submitted.isBlank()
    val songs = if (home) model.recent else model.results
    val keyboard = WindowInsets.isImeVisible
    val notice = model.notice
    var clear by remember { mutableStateOf(false) }
    val submitted = model.submitted
    val context = LocalContext.current
    LazyColumn(modifier.fillMaxWidth(), state = state, contentPadding = PaddingValues(bottom = 18.dp)) {
        if (!home && !Share.hasLink(submitted) && !Share.isId(submitted) && submitted.length <= 100) {
            item {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (model.readClipboard) "複製分享連結後回來播放" else "分享影片連結至 SodaM 播放", color = colors.onSurfaceVariant,
                        fontSize = 13.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        val uri = android.net.Uri.Builder().scheme("https").authority("www.douyin.com")
                            .appendPath("search").appendPath(submitted).build()
                        try {
                            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri))
                        } catch (_: android.content.ActivityNotFoundException) {
                            android.widget.Toast.makeText(context, "找不到瀏覽器或抖音", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }) { Text("到抖音找 ↗") }
                }
            }
        }
        when {
            model.searching && songs.isEmpty() -> item {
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
                        model.choose(songs, i, search = !home)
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
            Text(song.byline, color = colors.onSurfaceVariant, fontSize = 14.sp, lineHeight = 20.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (song.douyin || song.douyinEdition) {
            Text(if (song.douyin) "抖音原聲" else "抖音版", fontSize = 12.sp, color = colors.primary,
                modifier = Modifier.padding(end = 8.dp).background(colors.surfaceVariant, CircleShape)
                    .padding(horizontal = 8.dp, vertical = 4.dp))
        }
        if (current) Glyph(Sign.Bars, colors.primary)
        else if (song.seconds > 0) Text(clockText(song.seconds * 1000), color = colors.onSurfaceVariant, fontSize = 13.sp)
    }
}

@Composable
private fun MiniPlayer(model: MusicModel, modifier: Modifier) {
    val state = model.playing
    val item = state.track ?: return
    val white = Color(0xfff0fffb)
    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth()
        .clip(RoundedCornerShape(20.dp)).background(Color(0xff103f46))
        .then(modifier).clickable(onClickLabel = "展開播放器") { model.showPlayer() }) {
        Handle(Modifier.align(Alignment.CenterHorizontally), white)
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Cover(item.cover, Modifier.size(46.dp), 9.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(item.title, color = white, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (state.error != null) "播放失敗，點此查看" else item.byline, color = white.copy(alpha=.75f),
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


@Composable
internal fun Handle(modifier: Modifier, color: Color) {
    Spacer(modifier.padding(vertical = 6.dp).size(36.dp, 4.dp).background(color.copy(alpha = .55f), CircleShape))
}

// Only the mini-player and the expanded header own this gesture. The cover pager and
// lyrics keep their own vertical scrolling, including while the drawer is settling.
@Composable
private fun PlayerDrawer(model: MusicModel, saveMp3: (String) -> Unit, library: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = constraints.maxHeight.coerceAtLeast(1).toFloat()
        val density = LocalDensity.current
        val threshold = with(density) { 72.dp.toPx() }.coerceAtMost(height * .33f)
        val fling = with(density) { 600.dp.toPx() }
        var dragging by remember { mutableStateOf(false) }
        var offset by remember { mutableFloatStateOf(0f) }
        val position by animateFloatAsState(if (dragging) offset else if (model.expanded) 1f else 0f,
            animationSpec = if (dragging) snap() else tween(230), label = "播放器抽屜")
        val drag = Modifier.draggable(
            rememberDraggableState { dy -> offset = (offset - dy / height).coerceIn(0f, 1f) },
            Orientation.Vertical,
            onDragStarted = { offset = position; dragging = true },
            onDragStopped = { velocity ->
                val expand = when {
                    velocity < -fling -> true
                    velocity > fling -> false
                    model.expanded -> (1f - offset) * height < threshold
                    else -> offset * height >= threshold
                }
                if (expand) model.showPlayer() else model.browse()
                dragging = false
            }
        )
        if (position < 1f || dragging || !model.expanded) {
            library(drag)
            if (position > 0f) Spacer(Modifier.matchParentSize().background(Color.Black.copy(alpha = position * .36f)))
        }
        if (position > 0f || model.expanded) {
            Box(Modifier.fillMaxSize().graphicsLayer { translationY = (1f - position) * height }) {
                PlayerPage(model, drag, saveMp3)
            }
        }
    }
}
