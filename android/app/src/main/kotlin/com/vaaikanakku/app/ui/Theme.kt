package com.vaaikanakku.app.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaaikanakku.app.R

// The colours and their meanings are in docs/DESIGN.md.
val Ink = Color(0xFF1C3F94)
val InkPressed = Color(0xFF0F2A6E)
val Night = Color(0xFF15192B)
val Paper = Color.White
val Mark = Color(0xFFFFE45C)
val Pencil = Color(0xFF575D74)
val Rule = Color(0xFFC9D6EE)
val Margin = Color(0xFF8FB0E8)
val Wash = Color(0xFFEEF3FC)
private val Off = Color(0xFFE3E6EE)
private val OffText = Color(0xFF5F6579)

val Anek = FontFamily(Font(R.font.anek_regular, FontWeight.Normal), Font(R.font.anek_semibold, FontWeight.SemiBold), Font(R.font.anek_bold, FontWeight.Bold))
val AnekNarrow = FontFamily(Font(R.font.anek_narrow, FontWeight.SemiBold))
val Corner = RoundedCornerShape(8.dp)

@Composable
fun Text(
    text: String, modifier: Modifier = Modifier, size: TextUnit = 18.sp, color: Color = Night, weight: FontWeight = FontWeight.Normal,
    align: TextAlign = TextAlign.Start, family: FontFamily = Anek, maxLines: Int = Int.MAX_VALUE, struck: Boolean = false,
) = androidx.compose.foundation.text.BasicText(
    text, modifier, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
    style = TextStyle(color = color, fontSize = size, fontWeight = weight, textAlign = align, fontFamily = family, lineHeight = size * 1.28f, textDecoration = if (struck) androidx.compose.ui.text.style.TextDecoration.LineThrough else null, fontFeatureSettings = "tnum"),
)

@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, fill: Color = Ink, icon: ImageVector? = null, size: TextUnit = 20.sp) {
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState()
    val back = if (!enabled) Off else if (down) lerp(fill, Color.Black, .25f) else fill
    Row(
        modifier.heightIn(min = 60.dp).clip(Corner).background(back)
            .clickable(touch, null, enabled, role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        val c = if (enabled) Paper else OffText
        if (icon != null) Icon(icon, null, c)
        Text(text, size = size, color = c, weight = FontWeight.SemiBold, align = TextAlign.Center)
    }
}

/** An outlined button. [small] goes under the text. */
@Composable
fun LineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, small: String? = null, color: Color = Ink, center: Boolean = small == null) {
    Column(
        modifier.heightIn(min = 56.dp).clip(Corner).border(2.dp, color, Corner).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        Arrangement.Center, if (center) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Text(text, size = 20.sp, color = color, weight = FontWeight.SemiBold, align = if (center) TextAlign.Center else TextAlign.Start)
        if (small != null) Text(small, size = 15.sp, color = Pencil)
    }
}

@Composable
fun TextLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = Ink) = Box(
    modifier.heightIn(min = 48.dp).clip(Corner).clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 6.dp), Alignment.Center,
) { Text(text, size = 17.sp, color = if (enabled) color else Pencil, weight = if (enabled) FontWeight.SemiBold else FontWeight.Normal) }

/** A question on yellow: the owner's answer is needed before the bill. */
@Composable
fun Choice(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) = Box(
    modifier.heightIn(min = 48.dp).clip(Corner).background(Mark).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 6.dp), Alignment.Center,
) { Text(text, size = 18.sp, weight = FontWeight.SemiBold) }

@Composable
fun Chip(text: String, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, tight: Boolean = false) = Box(
    modifier.heightIn(min = 50.dp).clip(Corner).background(if (on) Ink else Wash).clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = if (tight) 1.dp else 8.dp, vertical = 6.dp), Alignment.Center,
) { Text(text, size = if (tight) 16.sp else 18.sp, color = if (on) Paper else Ink, weight = FontWeight.SemiBold, align = TextAlign.Center) }

@Composable
fun Marked(text: String, size: TextUnit = 18.sp) = Text(text, Modifier.background(Mark, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 1.dp), size, weight = FontWeight.SemiBold)

@Composable
fun Note(text: String?) { if (text != null) Text(text, Modifier.fillMaxWidth().background(Mark, RoundedCornerShape(4.dp)).padding(horizontal = 10.dp, vertical = 6.dp), 17.sp, weight = FontWeight.SemiBold) }

@Composable
fun Field(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, before: String? = null, size: TextUnit = 21.sp,
    keyboard: KeyboardType = KeyboardType.Text, align: TextAlign = TextAlign.Start, showLabel: Boolean = true, hint: Boolean = !showLabel, focus: Boolean = false, onDone: (() -> Unit)? = null,
) = Column(modifier) {
    val focusOn = remember { androidx.compose.ui.focus.FocusRequester() }
    var shown by remember { mutableStateOf(false) }
    if (focus) LaunchedEffect(Unit) { focusOn.requestFocus() }
    if (showLabel) Text(label, Modifier.padding(bottom = 4.dp), 17.sp)
    BasicTextField(
        value, onChange, Modifier.fillMaxWidth().focusRequester(focusOn).semantics { contentDescription = label }, singleLine = true,
        textStyle = TextStyle(color = Night, fontSize = size, fontWeight = FontWeight.SemiBold, fontFamily = Anek, textAlign = align),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = androidx.compose.ui.text.input.ImeAction.Done), keyboardActions = KeyboardActions(onAny = { if (onDone != null) onDone() else defaultKeyboardAction(androidx.compose.ui.text.input.ImeAction.Done) }),
        cursorBrush = SolidColor(Ink),
        visualTransformation = if (keyboard == KeyboardType.Password && !shown) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        decorationBox = { inner ->
            Row(Modifier.heightIn(min = 56.dp).border(2.dp, Ink, Corner).padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                if (before != null) Text(before, size = size, weight = FontWeight.SemiBold)
                Box(Modifier.weight(1f), if (align == TextAlign.Center) Alignment.Center else Alignment.CenterStart) {
                    if (value.isEmpty() && hint) Text(label, size = size, color = Pencil)
                    inner()
                }
                if (keyboard == KeyboardType.Password) TextLink(if (shown) LocalWords.current.hidePassword else LocalWords.current.show, { shown = !shown })
            }
        },
    )
}

@Composable
fun Icon(v: ImageVector, label: String?, tint: Color = Ink, modifier: Modifier = Modifier) = Image(
    rememberVectorPainter(v), label, modifier.size(26.dp), colorFilter = ColorFilter.tint(tint),
)

@Composable
fun IconButton(v: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    Box(modifier.size(52.dp).clip(Corner).clickable(role = Role.Button, onClick = onClick), Alignment.Center) { Icon(v, label) }

object Icons {
    private fun of(path: String) = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).addPath(
        PathParser().parsePathString(path).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    ).build()
    val mic = of("M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3zM5 11a7 7 0 0 0 14 0M12 18v3")
    val scan = of("M3 8V4h4M17 4h4v4M21 16v4h-4M7 20H3v-4M7 8v8M10.5 8v8M14 8v8M17 8v8")
    val pen = of("M4 20l1-5L16 4l4 4L9 19zM13 7l4 4")
    val book = of("M5 3h14v18H5zM9 3v18M12 8h4M12 12h4")
    val back = of("M15 5l-7 7 7 7")
    val tick = of("M5 12l5 5L19 7")
    val light = of("M9 3h6l-1 6h3l-7 12 1-8H7z")
    val keys = of("M3 6h18v12H3zM7 10h.01M12 10h.01M17 10h.01M8 14h8")
    val close = of("M6 6l12 12M18 6L6 18")
}

/** Follows the book. Always on the screen's own thread: a phone does that anyway, the test clock does not. */
@Composable
fun <T> kotlinx.coroutines.flow.Flow<T>.onScreen(first: T): androidx.compose.runtime.State<T> = collectAsState(first, kotlinx.coroutines.Dispatchers.Main.immediate)
