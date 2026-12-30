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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.aether.core.designsystem.components.AetherIcon
import dev.aether.core.designsystem.components.AetherModalSheet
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
            TokenChipItem("Time 12h + AM/PM", "{{time:h:mm a}}"),
            TokenChipItem("Time + Sec", "{{time:HH:mm:ss}}"),
            TokenChipItem("Hour 24", "{{time:HH}}"),
            TokenChipItem("Hour 12", "{{time:hh}}"),
            TokenChipItem("Minute", "{{time:mm}}"),
            TokenChipItem("Second", "{{time:ss}}"),
            TokenChipItem("AM / PM", "{{ampm}}"),
            TokenChipItem("Greeting", "{{greeting}}"),
            TokenChipItem("Short Date", "{{date:EEE, MMM d}}"),
            TokenChipItem("Full Date", "{{date:MMMM d, yyyy}}"),
            TokenChipItem("Numeric Date", "{{date:MM/dd/yyyy}}"),
            TokenChipItem("ISO Date", "{{date:yyyy-MM-dd}}"),
            TokenChipItem("Day & Month", "{{date:d MMM}}"),
            TokenChipItem("Weekday", "{{day_of_week}}"),
            TokenChipItem("Day Short", "{{day_short}}"),
            TokenChipItem("Day Number", "{{day_num}}"),
            TokenChipItem("Month Full", "{{month_full}}"),
            TokenChipItem("Month Short", "{{month_short}}"),
            TokenChipItem("Month Number", "{{month_num}}"),
            TokenChipItem("Year", "{{year}}"),
            TokenChipItem("Week of Year", "{{week_of_year}}"),
            TokenChipItem("Day of Year", "{{day_of_year}}"),
            TokenChipItem("Days Left", "{{days_left_year}}"),
            TokenChipItem("Timezone", "{{timezone}}"),
            TokenChipItem("Timezone ID", "{{timezone_id}}"),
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
        title = "Battery & Power",
        items = listOf(
            TokenChipItem("Battery", "{{battery}}"),
            TokenChipItem("Battery %", "{{battery_full}}"),
            TokenChipItem("Charge State", "{{battery_state}}"),
            TokenChipItem("Power Source", "{{battery_plugged}}"),
            TokenChipItem("Temp °C", "{{battery_temp}}"),
            TokenChipItem("Temp °F", "{{battery_temp_f}}"),
            TokenChipItem("Voltage", "{{battery_voltage}}"),
            TokenChipItem("Health", "{{battery_health}}"),
            TokenChipItem("Charge Icon", "{{charging_symbol}}"),
            TokenChipItem("Power Save", "{{power_save}}")
        )
    ),
    TokenSection(
        title = "Device & System",
        items = listOf(
            TokenChipItem("Model", "{{device_model}}"),
            TokenChipItem("Brand", "{{device_brand}}"),
            TokenChipItem("Device Name", "{{device_name}}"),
            TokenChipItem("Android Ver", "{{android_version}}"),
            TokenChipItem("API Level", "{{api_level}}"),
            TokenChipItem("Uptime", "{{uptime}}"),
            TokenChipItem("RAM Used %", "{{ram_used}}"),
            TokenChipItem("RAM Used GB", "{{ram_used_gb}}"),
            TokenChipItem("RAM Free GB", "{{ram_free_gb}}"),
            TokenChipItem("RAM Total GB", "{{ram_total_gb}}"),
            TokenChipItem("Storage Used %", "{{storage_used}}"),
            TokenChipItem("Storage Free", "{{storage_free}}"),
            TokenChipItem("Storage Total", "{{storage_total}}"),
            TokenChipItem("Theme Mode", "{{theme_mode}}"),
            TokenChipItem("Brightness", "{{brightness}}"),
            TokenChipItem("Ringer Mode", "{{ringer_mode}}"),
            TokenChipItem("Media Vol", "{{volume_media}}"),
            TokenChipItem("Ring Vol", "{{volume_ring}}"),
            TokenChipItem("Alarm Vol", "{{volume_alarm}}"),
            TokenChipItem("Toggle State", "{{state:toggle_1}}")
        )
    ),
    TokenSection(
        title = "Network & Connectivity",
        items = listOf(
            TokenChipItem("Network", "{{network_type}}"),
            TokenChipItem("Wi-Fi", "{{wifi_state}}"),
            TokenChipItem("Airplane Mode", "{{airplane_mode}}")
        )
    ),
    TokenSection(
        title = "Weather",
        items = listOf(
            TokenChipItem("Temp °C", "{{weather_temp}}"),
            TokenChipItem("Temp °F", "{{weather_temp_f}}"),
            TokenChipItem("Feels Like", "{{weather_feels}}"),
            TokenChipItem("Condition", "{{weather_cond}}"),
            TokenChipItem("Weather Icon", "{{weather_icon}}"),
            TokenChipItem("High", "{{weather_hi}}"),
            TokenChipItem("Low", "{{weather_lo}}"),
            TokenChipItem("Humidity", "{{weather_humidity}}"),
            TokenChipItem("Wind", "{{weather_wind}}"),
            TokenChipItem("City", "{{weather_city}}")
        )
    ),
    TokenSection(
        title = "Calendar",
        items = listOf(
            TokenChipItem("Next Event", "{{cal_title}}"),
            TokenChipItem("Event Time", "{{cal_time}}"),
            TokenChipItem("Event Date", "{{cal_date}}"),
            TokenChipItem("Location", "{{cal_location}}"),
            TokenChipItem("Countdown", "{{cal_countdown}}")
        )
    ),
    TokenSection(
        title = "Notifications",
        items = listOf(
            TokenChipItem("Unread Count", "{{notif_count}}"),
            TokenChipItem("Latest Title", "{{notif_title}}"),
            TokenChipItem("Latest App", "{{notif_app}}")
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
            TokenChipItem("Media Vol", "{{volume_media_pct}}"),
            TokenChipItem("Brightness", "{{brightness_pct}}"),
            TokenChipItem("Day", "{{day_pct}}"),
            TokenChipItem("Month", "{{month_pct}}"),
            TokenChipItem("Year", "{{year_pct}}")
        )
    ),
    TokenSection(
        title = "Angles (0–360°)",
        items = listOf(
            TokenChipItem("Hour Angle", "{{hour_angle}}"),
            TokenChipItem("Minute Angle", "{{minute_angle}}"),
            TokenChipItem("Second Angle", "{{second_angle}}"),
            TokenChipItem("Battery Angle", "{{battery_angle}}")
        )
    ),
    TokenSection(
        title = "Formulas",
        items = listOf(
            TokenChipItem("If Playing", "\$if(mi(state)=PLAYING, Play, Pause)\$"),
            TokenChipItem("If Charging", "\$if(bi(charging)=1, Charging, Battery)\$"),
            TokenChipItem("Uppercase", "\$tc(up, df(MMMM d))\$"),
            TokenChipItem("Lowercase", "\$tc(low, df(EEEE))\$"),
            TokenChipItem("Ellipsis", "\$tc(ell, mi(title), 24)\$"),
            TokenChipItem("Alpha Color", "\$ce(#FFFFFFFF, alpha, 50)\$"),
            TokenChipItem("Make Color", "\$cm(255, 90, 200, 250)\$"),
            TokenChipItem("Duration", "\$tf(mi(pos), mm:ss)\$"),
            TokenChipItem("Math Round", "\$mu(round, bi(level))\$")
        )
    )
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TokenPickerSheet(
    visible: Boolean,
    weatherCity: String = "",
    calendarGranted: Boolean = false,
    onSetWeatherCity: (String) -> Unit = {},
    onRefreshWeather: () -> Unit = {},
    onRequestCalendarPermission: () -> Unit = {},
    onInsertToken: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = rememberAetherHaptics()
    var query by remember { mutableStateOf("") }
    var cityDraft by remember { mutableStateOf(weatherCity) }
    var showCityEditor by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (visible) {
            query = ""
            showCityEditor = false
        }
    }
    LaunchedEffect(visible, weatherCity) {
        if (visible) {
            cityDraft = weatherCity
        }
    }
    val trimmed = query.trim()
    val filteredSections = remember(trimmed) {
        if (trimmed.isEmpty()) {
            TokenSections
        } else {
            TokenSections.mapNotNull { section ->
                val sectionMatches = section.title.contains(trimmed, ignoreCase = true)
                val items = if (sectionMatches) {
                    section.items
                } else {
                    section.items.filter {
                        it.label.contains(trimmed, ignoreCase = true) ||
                            it.token.contains(trimmed, ignoreCase = true)
                    }
                }
                if (items.isEmpty()) null else section.copy(items = items)
            }
        }
    }

    AetherModalSheet(
        visible = visible,
        title = "Insert Dynamic Token",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(AetherColors.SurfaceSecondary)
                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AetherIcon(
                    imageVector = Icons.Rounded.Search,
                    tint = AetherColors.LabelTertiary,
                    modifier = Modifier.size(16.dp)
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        BasicText(
                            text = "Search tokens (time, battery, wifi, model…)",
                            style = AetherTypography.BodyCompact.copy(
                                color = AetherColors.LabelTertiary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = AetherTypography.BodyCompact.copy(
                            color = AetherColors.LabelPrimary
                        ),
                        cursorBrush = SolidColor(AetherColors.Accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .tactileClick(pressedScale = 0.88f) { query = "" },
                        contentAlignment = Alignment.Center
                    ) {
                        AetherIcon(
                            imageVector = Icons.Rounded.Close,
                            tint = AetherColors.LabelTertiary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Live Data Setup pill row (Weather City + Calendar Permission)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (showCityEditor) AetherColors.Accent else AetherColors.SurfaceSecondary)
                        .border(0.5.dp, if (showCityEditor) AetherColors.Accent else AetherColors.Hairline, CircleShape)
                        .tactileClick(pressedScale = 0.94f) {
                            haptics.tick()
                            showCityEditor = !showCityEditor
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    BasicText(
                        text = if (weatherCity.isNotBlank()) "Weather · $weatherCity" else "Set Weather City",
                        style = AetherTypography.MicroLabel.copy(
                            color = if (showCityEditor) AetherColors.OnAccent else AetherColors.LabelPrimary,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!calendarGranted) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(AetherColors.SurfaceSecondary)
                            .border(0.5.dp, AetherColors.Accent.copy(alpha = 0.55f), CircleShape)
                            .tactileClick(pressedScale = 0.94f) {
                                haptics.tick()
                                onRequestCalendarPermission()
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        BasicText(
                            text = "Grant Calendar",
                            style = AetherTypography.MicroLabel.copy(
                                color = AetherColors.Accent,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1
                        )
                    }
                }
            }

            if (showCityEditor) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = cityDraft,
                        onValueChange = { cityDraft = it },
                        singleLine = true,
                        textStyle = AetherTypography.BodyCompact.copy(
                            color = AetherColors.LabelPrimary
                        ),
                        cursorBrush = SolidColor(AetherColors.Accent),
                        decorationBox = { inner ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AetherColors.SurfaceSecondary)
                                    .border(0.5.dp, AetherColors.Hairline, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                if (cityDraft.isEmpty()) {
                                    BasicText(
                                        text = "e.g. Manila, Tokyo, London",
                                        style = AetherTypography.BodyCompact.copy(
                                            color = AetherColors.LabelTertiary
                                        )
                                    )
                                }
                                inner()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(AetherColors.Accent)
                            .tactileClick(pressedScale = 0.94f) {
                                haptics.confirm()
                                if (cityDraft.isNotBlank()) onSetWeatherCity(cityDraft.trim())
                                else onRefreshWeather()
                                showCityEditor = false
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        BasicText(
                            text = if (cityDraft.isNotBlank()) "Save" else "Refresh",
                            style = AetherTypography.LabelEmphasis.copy(
                                color = AetherColors.OnAccent,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                if (filteredSections.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(
                            text = "No matching tokens",
                            style = AetherTypography.Caption.copy(color = AetherColors.LabelTertiary)
                        )
                    }
                } else {
                    filteredSections.forEach { section ->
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
                            style = AetherTypography.LabelEmphasis.copy(
                                color = AetherColors.LabelSecondary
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
                }
                Spacer(modifier = Modifier.height(4.dp))
            }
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
            style = AetherTypography.LabelEmphasis.copy(
                color = AetherColors.LabelPrimary,
                fontWeight = FontWeight.SemiBold
            )
        )
        BasicText(
            text = item.token,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = AetherTypography.MonoSmall.copy(
                color = AetherColors.LabelSecondary
            )
        )
    }
}
