package com.streamline.cinema.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.streamline.cinema.ui.Cinema
import com.streamline.cinema.ui.CinemaDimens
import com.streamline.cinema.ui.CinemaType
import com.streamline.cinema.ui.Glass
import com.streamline.cinema.ui.TvButton
import com.streamline.cinema.ui.TvButtonStyle
import com.streamline.cinema.ui.glassSurface
import kotlinx.coroutines.delay

/**
 * Two-tier recovery card shown on network failures and while a reconnect is in
 * flight: an in-app reset/reconnect button and the system Wi-Fi settings
 * fallback. The settings button is focused automatically when the TV is offline.
 */
@Composable
fun NetworkRecoverySection(
    state: NetworkRecoveryUiState,
    onResetNetwork: () -> Unit,
    onOpenWiFiSettings: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settingsFocusRequester = remember { FocusRequester() }

    LaunchedEffect(state.showOpenSettingsButton) {
        if (state.showOpenSettingsButton) {
            runCatching { settingsFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(state.status) {
        if (state.status == NetworkResetStatus.RECONNECTED) {
            delay(3_000L)
            onDismissBanner()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassSurface(
                shape = RoundedCornerShape(CinemaDimens.CardRadius),
                base = Glass.Sheet
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Network & stream recovery",
            style = CinemaType.SectionTitle,
            color = Cinema.TextPrimary
        )

        state.statusMessage?.let { message ->
            Text(
                text = message,
                color = if (state.showOpenSettingsButton) Cinema.Offline else Cinema.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TvButton(
                label = if (state.status == NetworkResetStatus.RESETTING) {
                    "RESETTING…"
                } else {
                    "RESET NETWORK"
                },
                onClick = onResetNetwork,
                enabled = state.status != NetworkResetStatus.RESETTING,
                style = TvButtonStyle.PRIMARY
            )

            TvButton(
                label = "OPEN WI-FI SETTINGS",
                onClick = onOpenWiFiSettings,
                style = TvButtonStyle.SECONDARY,
                focusRequester = settingsFocusRequester
            )
        }

        Text(
            text = "Open Wi-Fi Settings leaves the app temporarily. Playback position is saved first.",
            color = Cinema.TextMuted,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.Normal
        )
    }
}
