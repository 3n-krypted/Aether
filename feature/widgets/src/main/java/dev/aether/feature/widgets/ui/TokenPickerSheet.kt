package dev.aether.feature.widgets.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.aether.core.designsystem.components.IosModalSheet
import dev.aether.core.designsystem.theme.AetherColors
import dev.aether.core.designsystem.theme.AetherTypography
import dev.aether.core.designsystem.theme.rememberAetherHaptics
import dev.aether.core.designsystem.theme.tactileClick

private data class TokenChipItem(
    val label: String,
    val token: String
)

private data class TokenSection(
    val title: String,
    val items: List<TokenChipItem>
)

private val TokenSections: List<TokenSection> = listOf(
    TokenSection(
        title = "Time & Date",
        items = listOf(
            TokenChipItem("Time 24h", "{{time:HH:mm}}"),
            TokenChipItem("Time 12h", "{{time:h:mm}}"),
            TokenChipItem("Time + Sec", "{{time:HH:mm:ss}}"),
            TokenChipItem("AM / PM", "{{ampm}}"),
            TokenChipItem("Short Date", "{{date:EEE, MMM d}}"),
            TokenChipItem("Full Date", "{{date:MMMM d, yyyy}}"),
            TokenChipItem("Weekday", "{{day_of_week}}"),
            TokenChipItem("Day Short", "{{day_short}}"),
            TokenChipItem("Day Number", "{{day_num}}"),
            TokenChipItem("Month Short", "{{month_short}}"),
            TokenChipItem("Year", "{{year}}"),
            TokenChipItem("Day of Year", "{{day_of_year}}"),
            TokenChipItem("Next Alarm", "{{next_alarm}}"),
            TokenChipItem("Alarm Time", "{{next_alarm_time}}"),
            TokenChipItem("Hour D1", "{{hour_d1}}"),
            TokenChipItem("Hour D2", "{{hour_d2}}"),
            TokenChipItem("Hour 12 D1", "{{hour12_d1}}"),
            TokenChipItem("Hour 12 D2", "{{hour12_d2}}"),
            TokenChipItem("Hour 24 D1", "{{hour24_d1}}"),
            TokenChipItem("Hour 24 D2", "{{hour24_d2}}"),
            TokenChipItem("Min D1", "{{min_d1}}"),
            TokenChipItem("Min D2", "{{min_d2}}"),
            TokenChipItem("Sec D1", "{{sec_d1}}"),
            TokenChipItem("Sec D2", "{{sec_d2}}")
        )
    ),
    TokenSection(
        title = "Battery & System",
        items = listOf(
            TokenChipItem("Battery", "{{battery}}"),
            TokenChipItem("Charge State", "{{battery_state}}"),
            TokenChipItem("Temp", "{{battery_temp}}"),
            TokenChipItem("Charge Icon", "{{charging_symbol}}"),
            TokenChipItem("RAM Used", "{{ram_used}}"),
            TokenChipItem("Storage Free", "{{storage_free}}"),
            TokenChipItem("Toggle State", "{{state:toggle_1}}")
        )
    ),
    TokenSection(
        title = "Live Media",
        items = listOf(
            TokenChipItem("Title", "{{media_title}}"),
            TokenChipItem("Artist", "{{media_artist}}"),
            TokenChipItem("Album", "{{media_album}}"),
            TokenChipItem("Play State", "{{media_state}}"),
            TokenChipItem("Play Icon", "{{media_play_icon}}"),
            TokenChipItem("Position", "{{media_pos}}"),
            TokenChipItem("Duration", "{{media_dur}}"),
            TokenChipItem("Media App", "{{media_app}}")
        )
    ),
    TokenSection(
        title = "Progress (0–1)",
        items = listOf(
            TokenChipItem("Battery", "{{battery_pct}}"),
            TokenChipItem("RAM", "{{ram_pct}}"),
            TokenChipItem("Storage", "{{storage_pct}}"),
            TokenChipItem("Media", "{{media_pct}}"),
            TokenChipItem("Day", "{{day_pct}}"),
            TokenChipItem("Month", "{{month_pct}}"),
            TokenChipItem("Year", "{{year_pct}}")
        )
    ),
    TokenSection(
        title = "Angles",
        items = listOf(
            TokenChipItem("Hour Angle", "{{hour_angle}}"),
            TokenChipItem("Minute Angle", "{{minute_angle}}"),
            TokenChipItem("Second Angle", "{{second_angle}}"),
            TokenChipItem("Battery Angle", "{{battery_angle}}")
        )
    )
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TokenPickerSheet(
    visible: Boolean,
    onInsertToken: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberAetherHaptics()

    IosModalSheet(
        visible = visible,
        title = "Insert Dynamic Token",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            TokenSections.forEach { section ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(AetherColors.Accent)
                            )
                            BasicText(
                                text = section.title.uppercase(),
                                style = AetherTypography.SectionTitle
                            )
                        }
                        BasicText(
                            text = "${section.items.size}",
                            style = AetherTypography.Caption.copy(
                                color = AetherColors.LabelSecondary,
                                fontSize = 11.5.sp
                            )
                        )
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        section.items.forEach { item ->
                            TokenChip(
                                item = item,
                                onClick = {
                                    haptics.tick()
                                    onInsertToken(item.token)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun TokenChip(
    item: TokenChipItem,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .clip(shape)
            .background(AetherColors.SurfaceSecondary)
            .border(0.5.dp, AetherColors.Hairline, shape)
            .tactileClick(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        BasicText(
            text = item.label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = AetherTypography.Caption.copy(
                color = AetherColors.LabelPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                lineHeight = 15.sp
            )
        )
        BasicText(
            text = item.token,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = AetherTypography.Mono.copy(
                color = AetherColors.LabelSecondary,
                fontSize = 11.sp,
                lineHeight = 14.sp
            )
        )
    }
}
