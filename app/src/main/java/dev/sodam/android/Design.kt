package dev.sodam.android

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlin.math.min
import kotlin.random.Random

private val day = lightColorScheme(
    background = Color(0xfff3f8f7), onBackground = Color(0xff10363b),
    surface = Color.White, onSurface = Color(0xff10363b),
    surfaceVariant = Color(0xffe3efec), onSurfaceVariant = Color(0xff506b6c),
    surfaceContainerLow = Color(0xfff9fcfb), surfaceContainerHigh = Color.White,
    primary = Color(0xff006c6d), onPrimary = Color.White,
    primaryContainer = Color(0xffb6ece2), onPrimaryContainer = Color(0xff004a4e),
    secondaryContainer = Color(0xffcdece4), onSecondaryContainer = Color(0xff004a4e),
    outlineVariant = Color(0xffc9dcda), error = Color(0xffa72938)
)
private val night = darkColorScheme(
    background = Color(0xff101f23), onBackground = Color(0xffedf8f6),
    surface = Color(0xff1b3035), onSurface = Color(0xffedf8f6),
    surfaceVariant = Color(0xff203c40), onSurfaceVariant = Color(0xffacc4c4),
    surfaceContainerLow = Color(0xff152a2e), surfaceContainerHigh = Color(0xff20383d),
    primary = Color(0xff8ce3d4), onPrimary = Color(0xff003e40),
    primaryContainer = Color(0xff225558), onPrimaryContainer = Color(0xffc4fff1),
    secondaryContainer = Color(0xff225558), onSecondaryContainer = Color(0xffc4fff1),
    outlineVariant = Color(0xff38565a), error = Color(0xffffa6ac)
)
val colors: ColorScheme @Composable get() = MaterialTheme.colorScheme

@Composable
fun SodaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) night else day, content = content)
}

enum class Sign(val shape: String, val filled: Boolean = false) {
    Shuffle("M3 6H5Q8 6 10 10L14 16Q15 18 18 18H21M18 15L21 18L18 21 M3 18H5Q8 18 10 14M14 8Q15 6 18 6H21M18 3L21 6L18 9"),
    Up("M5 15L12 8L19 15"),
    Search("M16 16L21 21 M18 10.5A7.5 7.5 0 1 1 3 10.5A7.5 7.5 0 1 1 18 10.5"),
    Folder("M2.5 7V5.5Q2.5 4 4 4H9L12 7H20Q21.5 7 21.5 8.5V18Q21.5 20 20 20H4Q2.5 20 2.5 18Z M14 15.3V10.5L16.7 11 M14 15.3A1.8 1.6 0 1 1 10.4 15.3A1.8 1.6 0 1 1 14 15.3"),
    Down("M5 9L12 16L19 9"),
    Back("M10 5L3 12L10 19M3 12H21"),
    Clear("M6 6L18 18 M18 6L6 18"),
    Go("M4 12H20 M13 5L20 12L13 19"),
    Play("M6 4Q6 2 8 3L21 11Q22.5 12 21 13L8 21Q6 22 6 20Z", true),
    Pause("M5 4Q5 3 6 3H9Q10 3 10 4V20Q10 21 9 21H6Q5 21 5 20Z M14 4Q14 3 15 3H18Q19 3 19 4V20Q19 21 18 21H15Q14 21 14 20Z", true),
    Forward("M4 5Q4 3 6 4L16.5 11Q18 12 16.5 13L6 20Q4 21 4 19Z M18 5Q18 4 19 4H20Q21 4 21 5V19Q21 20 20 20H19Q18 20 18 19Z", true),
    Previous("M20 5Q20 3 18 4L7.5 11Q6 12 7.5 13L18 20Q20 21 20 19Z M6 5Q6 4 5 4H4Q3 4 3 5V19Q3 20 4 20H5Q6 20 6 19Z", true),
    Queue("M3 5H21M3 11H12M3 17H10 M19 17V10L22 11 M19 17A2.6 2.3 0 1 1 13.8 17A2.6 2.3 0 1 1 19 17"),
    Words("M5 4H19Q21 4 21 6V16Q21 18 19 18H12L6 21V18H5Q3 18 3 16V6Q3 4 5 4Z M7.5 9H16.5M7.5 13H14"),
    Record("M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12 M14.5 12A2.5 2.5 0 1 1 9.5 12A2.5 2.5 0 1 1 14.5 12 M6.5 12Q6.5 8 10.2 6.8"),
    Repeat("M3 11V9Q3 5 7 5H20L17 2M20 5L17 8M21 13V15Q21 19 17 19H4L7 22M4 19L7 16"),
    One("M3 11V9Q3 5 7 5H20L17 2M20 5L17 8M21 13V15Q21 19 17 19H4L7 22M4 19L7 16 M10.5 10.5L12.5 9V15.5"),
    Bars("M4 9V15M9 5V19M14 8V16M19 6V18"),
    Info("M21 12A9 9 0 1 1 3 12A9 9 0 1 1 21 12M12 11V16M12 7.5V7.6"),
}

@Composable
fun Glyph(sign: Sign, tint: Color = colors.onSurface, size: Dp = 24.dp) {
    val path = remember(sign) { PathParser().parsePathString(sign.shape).toPath() }
    Canvas(Modifier.size(size)) {
        scale(this.size.width / 24, this.size.height / 24, Offset.Zero) {
            drawPath(path, tint, style = if (sign.filled) Fill else Stroke(1.85f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun Action(sign: Sign, label: String, enabled: Boolean = true, tint: Color = colors.onSurface,
           size: Dp = 24.dp, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(48.dp).semantics { contentDescription = label }, enabled) {
        Glyph(sign, if (enabled) tint else tint.copy(alpha = .28f), size)
    }
}

@Composable
fun PlayButton(state: Playing, large: Boolean, click: () -> Unit) {
    val diameter = if (large) 76.dp else 48.dp
    val fg = if (large) colors.onPrimary else Color(0xffc2f7ed)
    val label = if (state.error != null) "重試播放" else if (state.active) "暫停" else "播放"
    IconButton(click, Modifier.size(diameter).semantics { contentDescription = label }
        .background(if (large) colors.primary else Color.Transparent, CircleShape)) {
        if (state.loading) CircularProgressIndicator(Modifier.size(diameter - 8.dp), fg, strokeWidth = 2.dp)
        Glyph(if (state.active) Sign.Pause else Sign.Play, fg, if (large) 34.dp else 25.dp)
    }
}

@Composable
fun Cover(url: String, modifier: Modifier, radius: Dp = 10.dp) {
    Box(modifier.clip(RoundedCornerShape(radius))) {
        Sleeve(Modifier.matchParentSize())
        if (url.isNotBlank()) AsyncImage(model = url, contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
    }
}

// The sleeve is also the offline artwork. The record peeks out of a square print.
@Composable
fun RecordArt(url: String, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        BoxWithConstraints(Modifier.aspectRatio(1.31f)) {
            val side = minOf(maxWidth / 1.31f, maxHeight)
            Canvas(Modifier.align(Alignment.CenterEnd).size(side * .94f)) {
                val r = size.minDimension / 2f
                val vinyl = Color(0xff112d37)
                val steel = Color(0xff3c5b65)
                drawCircle(Brush.sweepGradient(listOf(vinyl, steel, vinyl, vinyl, steel, vinyl, vinyl)))
                for (i in 1..29) {
                    drawCircle(Color.White.copy(alpha = if (i % 6 == 0) .26f else .105f),
                        r * (1f - .021f * i), style = Stroke(r * .004f))
                }
                drawCircle(Color(0xffffc178), r * .335f)
                drawCircle(Color(0xffea7959), r * .29f, style = Stroke(r * .02f))
                drawCircle(Color(0xff14343b), r * .06f)
            }
            Cover(url, Modifier.align(Alignment.CenterStart).size(side), 12.dp)
        }
    }
}

@Composable
fun Sleeve(modifier: Modifier) {
    Canvas(modifier) {
        if (size.width == 0f) return@Canvas
        scale(size.width / 320, size.height / 320, Offset.Zero) {
            drawRect(Brush.verticalGradient(listOf(Color(0xff6ed9cb), Color(0xffffe7b1)), endY = 195f),
                size = androidx.compose.ui.geometry.Size(320f, 320f))
            drawCircle(Color(0xffff8256), 60f, Offset(203f, 130f))
            drawPath(Path().apply {
                moveTo(0f, 118f); lineTo(30f, 102f); lineTo(65f, 136f); lineTo(78f, 128f)
                lineTo(128f, 169f); lineTo(159f, 157f); lineTo(216f, 186f); lineTo(320f, 153f)
                lineTo(320f, 320f); lineTo(0f, 320f); close()
            }, Color(0xff369e9c))
            drawPath(Path().apply {
                moveTo(0f, 207f); lineTo(140f, 191f); lineTo(221f, 166f); lineTo(256f, 128f)
                lineTo(269f, 132f); lineTo(320f, 82f); lineTo(320f, 320f); lineTo(0f, 320f); close()
            }, Color(0xff0c636e))
            drawRect(Color(0xff35b4b7), Offset(0f, 194f), androidx.compose.ui.geometry.Size(320f, 126f))
            val random = Random(26)
            repeat(36) {
                val y = 196f + random.nextFloat() * 118f
                val x = 193f + (random.nextFloat() - .5f) * (y - 130) * .6f
                drawLine(Color(0xffffd694), Offset(x, y), Offset(x + random.nextFloat() * 30f, y), 2.3f)
            }
            drawPath(Path().apply {
                moveTo(0f, 143f); cubicTo(49f, 150f, 78f, 189f, 165f, 201f)
                lineTo(0f, 214f); close()
                moveTo(0f, 254f); cubicTo(132f, 242f, 137f, 334f, 320f, 256f)
                lineTo(320f, 320f); lineTo(0f, 320f); close()
            }, Color(0xff114956))
            drawPath(Path().apply {
                moveTo(92f, 226f); lineTo(112f, 191f); lineTo(112f, 226f); close()
                moveTo(115f, 226f); lineTo(115f, 204f); lineTo(126f, 226f); close()
                moveTo(88f, 229f); lineTo(130f, 229f); lineTo(121f, 234f); lineTo(94f, 234f); close()
            }, Color(0xfffff4d5))
            for ((x,y) in listOf(65f to 69f, 96f to 57f, 107f to 82f)) {
                drawPath(Path().apply { moveTo(x-11,y-4); quadraticTo(x-5,y-4,x,y+2); quadraticTo(x+2,y-4,x+9,y-6) },
                    Color(0xff194955), style = Stroke(2.8f, cap = StrokeCap.Round))
            }
            if (min(size.width, size.height) > 180f) repeat(1100) {
                drawCircle(Color.White.copy(alpha=.14f), .65f, Offset(random.nextFloat()*320f, random.nextFloat()*320f))
            }
        }
    }
}
