package com.abhi.musicapp.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abhi.musicapp.ui.theme.GrayText
import com.abhi.musicapp.ui.theme.Hairline
import com.abhi.musicapp.ui.theme.InkBlack
import com.abhi.musicapp.ui.theme.Raised

/** One look for every text input in the app (search, playlist names, links, keys, sleep time). */
object InputSpec {
    val Height = 52.dp
    val Radius = 12.dp
    val TextSize = 16.sp
}

/**
 * The app's text input: 52dp, 12dp corners, raised fill, hairline border that turns into a firmer neutral line
 * while focused (no orange). The whole box takes taps, so a tap anywhere on it opens the keyboard.
 * [leading] gets whether the field is focused (for an icon tint); [trailing] holds buttons such as Paste or Clear.
 * [fieldModifier] goes on the text field itself (test tags, focus requesters).
 */
@Composable
fun InputBox(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier,
    enabled: Boolean = true,
    textStyle: TextStyle = TextStyle(fontSize = InputSpec.TextSize),
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    leading: (@Composable (focused: Boolean) -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    var focused by remember { mutableStateOf(false) }
    val edge by animateColorAsState(if (focused) GrayText else Hairline, tween(160), label = "inputEdge")
    val shape = RoundedCornerShape(InputSpec.Radius)
    Row(
        modifier.fillMaxWidth().height(InputSpec.Height).clip(shape).background(Raised)
            .border(if (focused) 1.5.dp else 1.dp, edge, shape)
            .padding(start = 14.dp, end = if (trailing != null) 6.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { leading(focused); Spacer(Modifier.width(10.dp)) }
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(hint, style = textStyle.copy(color = GrayText), maxLines = 1)
            BasicTextField(
                value, onValueChange, singleLine = true, enabled = enabled,
                textStyle = textStyle.copy(color = InkBlack),
                cursorBrush = SolidColor(InkBlack),
                keyboardOptions = keyboardOptions, keyboardActions = keyboardActions,
                visualTransformation = visualTransformation,
                decorationBox = CenteredFieldBox,
                modifier = Modifier.fillMaxWidth().fillMaxHeight().onFocusChanged { focused = it.isFocused }.then(fieldModifier),
            )
        }
        if (trailing != null) trailing()
    }
}
