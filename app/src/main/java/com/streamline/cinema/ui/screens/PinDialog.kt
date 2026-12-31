package com.streamline.cinema.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.streamline.cinema.ui.AppIcon
import com.streamline.cinema.ui.CinemaDimens
import com.streamline.cinema.ui.CinemaType
import com.streamline.cinema.ui.PinDisplay
import com.streamline.cinema.ui.PinPad
import com.streamline.cinema.ui.TvButton
import com.streamline.cinema.ui.TvButtonStyle
import com.streamline.cinema.ui.glassSurface
import com.streamline.cinema.ui.pinKeyInput
import kotlinx.coroutines.delay

/**
 * Leanback parental PIN gate. Used for every Kids Mode lockout: leaving a Kids
 * profile, opening Search / Imports / Settings and changing approved content.
 */
@Composable
fun PinDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Boolean
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val firstKey = remember { FocusRequester() }
    val unlockFocus = remember { FocusRequester() }
    val cancelFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        repeat(5) {
            delay(if (it == 0) 180 else 100)
            if (runCatching { firstKey.requestFocus() }.getOrDefault(false)) {
                return@LaunchedEffect
            }
        }
        runCatching { unlockFocus.requestFocus() }
        runCatching { cancelFocus.requestFocus() }
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .width(420.dp)
                .pinKeyInput(
                    onDigit = {
                        if (pin.length < 4) pin += it
                        error = null
                    },
                    onBackspace = { pin = pin.dropLast(1) }
                )
                .glassSurface(
                    shape = RoundedCornerShape(CinemaDimens.CardRadius),
                    base = MaterialTheme.colorScheme.surfaceContainerHigh
                )
                .padding(24.dp)
        ) {
            Text(title, color = MaterialTheme.colorScheme.onSurface, style = CinemaType.SectionTitle)
            Spacer(Modifier.height(6.dp))
            Text(
                message,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(16.dp))
            PinDisplay(label = "Parental PIN", value = pin, active = true)
            Spacer(Modifier.height(14.dp))
            PinPad(
                value = pin,
                onValueChange = {
                    pin = it.take(4)
                    error = null
                },
                firstFocus = firstKey
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = error ?: " ",
                color = if (error != null) MaterialTheme.colorScheme.error else Color.Transparent,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvButton(
                    label = "UNLOCK",
                    icon = AppIcon.PLAY,
                    style = TvButtonStyle.PRIMARY,
                    enabled = pin.length == 4,
                    focusRequester = unlockFocus,
                    onClick = {
                        if (onSubmit(pin)) {
                            onDismiss()
                        } else {
                            error = "That PIN is not correct"
                            pin = ""
                            runCatching { firstKey.requestFocus() }
                        }
                    }
                )
                TvButton("CANCEL", onDismiss, style = TvButtonStyle.GHOST, focusRequester = cancelFocus)
            }
        }
    }
}
