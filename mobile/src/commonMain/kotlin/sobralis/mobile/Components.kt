package sobralis.mobile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.imageResource
import org.jetbrains.compose.resources.painterResource
import sobralis.mobile.resources.Res
import sobralis.mobile.resources.covers
import sobralis.mobile.resources.ic_refresh
import kotlin.math.roundToInt

internal val Paper = Color(0xFFFAF9F6)
internal val Ink = Color(0xFF231F32)
internal val Muted = Color(0xFF676374)
internal val Primary = Color(0xFF6243D8)
internal val Lilac = Color(0xFFEEE9FF)
internal val Line = Color(0xFFE4E1E9)
internal val Peach = Color(0xFFFFC6A7)
internal val Green = Color(0xFFD3F4E6)
internal val GreenInk = Color(0xFF126245)
internal val Yellow = Color(0xFFFFE7AA)
internal val YellowInk = Color(0xFF744316)
internal val Red = Color(0xFFFFE5E1)
internal val RedInk = Color(0xFFA42E40)
internal val Gray = Color(0xFFEBE8F0)
internal val Rounded = RoundedCornerShape(17.dp)

@Composable
internal fun SobralisApp(state: AppState) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Primary, onPrimary = Color.White, surface = Paper, onSurface = Ink,
            background = Paper, onBackground = Ink, error = RedInk, outline = Line,
        ),
    ) {
        Box(
            Modifier.fillMaxSize().background(Paper).safeDrawingPadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.widthIn(max = 520.dp).fillMaxHeight().fillMaxWidth()) {
                when (val screen = state.screen) {
                    Screen.Auth -> AuthScreen(state)
                    Screen.Feed -> FeedScreen(state)
                    Screen.Create -> CreateScreen(state)
                    is Screen.Detail -> DetailScreen(state, screen.id)
                    is Screen.Applications -> ApplicationsScreen(state, screen.id)
                }
            }
        }
    }
}

@Composable
internal fun Brand() {
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).clip(RoundedCornerShape(100)).background(Primary), contentAlignment = Alignment.Center) {
            Text("✦", color = Color.White, fontSize = 21.sp)
        }
        Text("sobralis", fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp)
    }
}

@Composable
internal fun Heading(text: String, size: Int = 29) {
    Text(text, fontSize = size.sp, lineHeight = (size + 5).sp, fontWeight = FontWeight.ExtraBold)
}

@Composable
internal fun Header(
    title: String,
    back: () -> Unit,
    refresh: (() -> Unit)? = null,
    enabled: Boolean = true,
    refreshing: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = back, enabled = enabled, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("‹ Назад") }
        Text(title, Modifier.weight(1f), fontSize = 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (refresh != null) {
            Box(Modifier.width(64.dp), contentAlignment = Alignment.CenterEnd) {
                RoundIconButton(Res.drawable.ic_refresh, "Обновить", refresh, enabled = !refreshing)
            }
        } else {
            Spacer(Modifier.width(64.dp))
        }
    }
}

@Composable
internal fun RoundIconButton(
    icon: DrawableResource,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    surface: Color = Lilac,
    foreground: Color = Primary,
) {
    FilledIconButton(
        onClick = onClick,
        modifier = modifier.size(48.dp),
        enabled = enabled,
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = surface, contentColor = foreground),
    ) {
        Icon(painterResource(icon), contentDescription = description, modifier = Modifier.size(24.dp))
    }
}

@Composable
internal fun ActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    surface: Color = Primary,
    textColor: Color = Color.White,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        shape = Rounded,
        colors = ButtonDefaults.buttonColors(containerColor = surface, contentColor = textColor),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(label, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun FieldInput(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    placeholder: String = "",
    error: String? = null,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    password: Boolean = false,
    multiline: Boolean = false,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = value, onValueChange = onChange, modifier = Modifier.fillMaxWidth(),
            enabled = enabled, shape = RoundedCornerShape(14.dp), singleLine = !multiline,
            minLines = if (multiline) 2 else 1, maxLines = if (multiline) 6 else 1,
            keyboardOptions = keyboard, isError = error != null,
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            placeholder = if (placeholder.isBlank()) null else ({ Text(placeholder, color = Muted) }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
                errorContainerColor = Color.White, disabledContainerColor = Color.White,
            ),
        )
        error?.let { Text(it, color = RedInk, fontSize = 13.sp) }
    }
}

@Composable
internal fun ErrorBox(message: String?, retry: (() -> Unit)? = null) {
    if (message == null) return
    Column(Modifier.fillMaxWidth().clip(Rounded).background(Red).padding(14.dp)) {
        Text(message, color = RedInk)
        if (retry != null) TextButton(onClick = retry) { Text("Повторить", color = RedInk, fontWeight = FontWeight.Bold) }
    }
}

@Composable
internal fun Loading(message: String = "Загрузка…") {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        Text(message, color = Muted)
    }
}

@Composable
internal fun Badge(text: String, surface: Color = Lilac, foreground: Color = Ink) {
    Text(
        text, Modifier.clip(RoundedCornerShape(13.dp)).background(surface).padding(horizontal = 12.dp, vertical = 7.dp),
        color = foreground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
    )
}

@Composable
internal fun StatusBadge(status: ApplicationStatus) {
    when (status) {
        ApplicationStatus.PENDING -> Badge(status.label, Yellow, YellowInk)
        ApplicationStatus.APPROVED -> Badge(status.label, Green, GreenInk)
        ApplicationStatus.REJECTED -> Badge(status.label, Red, RedInk)
        ApplicationStatus.WITHDRAWN -> Badge(status.label, Gray, Muted)
    }
}

internal enum class CoverScene { SKATING, GAMES, PHOTO, JAZZ }

internal fun Meeting.cover(): CoverScene {
    val text = "$title $description".lowercase()
    return when {
        listOf("каток", "катке", "коньк", "лёд", "ледов").any(text::contains) -> CoverScene.SKATING
        listOf("фото", "прогул", "экскурс").any(text::contains) -> CoverScene.PHOTO
        listOf("джаз", "концерт", "музык").any(text::contains) -> CoverScene.JAZZ
        else -> CoverScene.GAMES
    }
}

@Composable
internal fun Cover(scene: CoverScene, modifier: Modifier) {
    val image = imageResource(Res.drawable.covers)
    Canvas(modifier.background(Lilac)) {
        if (size.width < 1f || size.height < 1f) return@Canvas
        val tileWidth = image.width / 2
        val tileHeight = image.height / 2
        val crop = coverCrop(tileWidth, tileHeight)
        val x = if (scene == CoverScene.GAMES || scene == CoverScene.JAZZ) tileWidth else 0
        val y = if (scene == CoverScene.PHOTO || scene == CoverScene.JAZZ) tileHeight else 0
        drawImage(
            image, srcOffset = IntOffset(x + (tileWidth - crop.width) / 2, y + (tileHeight - crop.height) / 2),
            srcSize = crop, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        )
    }
}

private fun DrawScope.coverCrop(width: Int, height: Int): IntSize {
    val aspect = size.width / size.height
    val usableWidth = width - 18
    val usableHeight = height - 18
    return if (usableWidth.toFloat() / usableHeight > aspect) {
        IntSize((usableHeight * aspect).roundToInt().coerceAtLeast(1), usableHeight)
    } else {
        IntSize(usableWidth, (usableWidth / aspect).roundToInt().coerceAtLeast(1))
    }
}
