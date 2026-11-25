package app.hydronudge.widgets

import android.content.Context
import android.os.Build
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.*
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.*
import androidx.glance.layout.*
import androidx.glance.material3.ColorProviders
import androidx.glance.text.*
import app.hydronudge.HydroApplication
import app.hydronudge.MainActivity
import app.hydronudge.data.local.DrinkEntry
import app.hydronudge.data.preferences.ThemeMode
import app.hydronudge.data.preferences.WidgetPreset
import app.hydronudge.data.preferences.WidgetThemeStyle
import app.hydronudge.domain.*
import app.hydronudge.reminders.ReminderScheduler
import app.hydronudge.ui.theme.paletteColorScheme
import app.hydronudge.ui.theme.kissatenColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.*
import java.util.UUID


class HydroWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as HydroApplication
        val initial = app.repository.snapshot()
        val initialSettings = app.preferences.settings.first()
        provideContent {
            val entries by app.repository.entries.collectAsState(initial.entries)
            val favorites by app.repository.favorites.collectAsState(initial.favorites)
            val settings by app.preferences.settings.collectAsState(initialSettings)
            val zone = ZoneId.systemDefault()
            val date = LocalDate.now(zone)
            val window = dayWindow(date, zone, settings.dayStartMinute)
            val today = entries.filter { it.isWater() && it.timestamp >= window.start && it.timestamp < window.endExclusive }
            val total = today.sumOf { it.amountMl.toLong() }
            val goal = settings.effectiveGoalMl(date.dayOfWeek.value)
            val token = remember(entries, settings, favorites) { UUID.randomUUID().toString() }
            val size = LocalSize.current
            val tight = size.width < 118.dp
            val short = size.height < 100.dp
            val large = size.height >= 160.dp
            val amount1 = settings.widgetQuickAmounts.getOrElse(0) { 250 }.coerceIn(1, 20000)
            val amount2 = settings.widgetQuickAmounts.getOrElse(1) { 500 }.coerceIn(1, 20000)
            val amounts = if (settings.widgetPreset == WidgetPreset.FAVORITE_SHORTCUTS) {
                favorites.filter { it.category == "WATER" }.map { it.amountMl }.take(2).ifEmpty { listOf(amount1, amount2) }
            } else listOf(amount1, amount2)
            val light = kissatenColors(paletteColorScheme(settings.palette, dark = false, oled = false, customAccentHex = settings.customAccentHex))
            val dark = kissatenColors(paletteColorScheme(settings.palette, dark = true, oled = false, customAccentHex = settings.customAccentHex))
            val oled = kissatenColors(paletteColorScheme(settings.palette, dark = true, oled = true, customAccentHex = settings.customAccentHex), oled = true)
            val providers = when (settings.widgetThemeStyle) {
                WidgetThemeStyle.PASTEL_MIST, WidgetThemeStyle.LIGHT -> ColorProviders(light, light)
                WidgetThemeStyle.DARK -> ColorProviders(dark, dark)
                WidgetThemeStyle.OLED_BLACK -> ColorProviders(oled, oled)
                else -> when (settings.theme) {
                    ThemeMode.LIGHT -> ColorProviders(light, light)
                    ThemeMode.DARK -> ColorProviders(dark, dark)
                    ThemeMode.OLED -> ColorProviders(oled, oled)
                    ThemeMode.SYSTEM -> ColorProviders(light, dark)
                }
            }

            GlanceTheme(colors = providers) {
                val background = if (settings.widgetThemeStyle == WidgetThemeStyle.TRANSPARENT) {
                    GlanceModifier.background(Color(0xCC061522))
                } else GlanceModifier.background(GlanceTheme.colors.surface)
                val frame = background.fillMaxSize().appWidgetBackground()
                val rounded = if (Build.VERSION.SDK_INT >= 31) frame.cornerRadius(android.R.dimen.system_app_widget_background_radius)
                    else frame.cornerRadius(16.dp)

                Column(rounded.padding(if (tight || short) 4.dp else 10.dp),
                    verticalAlignment = Alignment.Vertical.CenterVertically) {
                    val amountLabel = settings.unit.format(total)
                    if (tight && short) {
                        Text(amountLabel, maxLines = 1,
                            modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity<MainActivity>()),
                            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp))
                    } else if (short) {
                        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                            Text(amountLabel, maxLines = 1,
                                modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>()),
                                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 15.sp))
                            WaterAction(settings.unit, amounts.first(), "$token:0", GlanceModifier)
                        }
                    } else {
                        if (!tight) Text("Water today", style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 12.sp), maxLines = 1)
                        Text(amountLabel, maxLines = 1,
                            modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>()),
                            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = if (tight) 15.sp else 22.sp))
                        if (goal > 0 && size.height >= 120.dp) {
                            LinearProgressIndicator(
                                progress = (total.toFloat() / goal).coerceIn(0f, 1f),
                                modifier = GlanceModifier.fillMaxWidth().height(4.dp),
                                color = GlanceTheme.colors.primary,
                                backgroundColor = GlanceTheme.colors.surfaceVariant
                            )
                        }
                        if (large && !tight) {
                            val last = today.maxByOrNull { it.timestamp }
                            Text(last?.let { "Last entry " + settings.unit.format(it.amountMl.toLong()) } ?: "No entries yet",
                                maxLines = 1, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 12.sp))
                        }
                        Row(GlanceModifier.fillMaxWidth()) {
                            amounts.take(if (size.width >= 210.dp) 2 else 1).forEachIndexed { index, amount ->
                                if (index > 0) Spacer(GlanceModifier.width(4.dp))
                                WaterAction(settings.unit, amount, "$token:$index", GlanceModifier.defaultWeight())
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WaterAction(unit: VolumeUnit, amount: Int, token: String, modifier: GlanceModifier) {
    Button(
        text = "+ " + unit.format(amount.toLong()),
        modifier = modifier.height(48.dp),
        onClick = actionRunCallback<WidgetDrinkAction>(
            actionParametersOf(WidgetDrinkAction.Amount to amount, WidgetDrinkAction.Token to token)
        )
    )
}

class WidgetDrinkAction : ActionCallback {
    companion object {
        val Amount = ActionParameters.Key<Int>("amount")
        val Token = ActionParameters.Key<String>("token")
    }

    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val amount = parameters[Amount] ?: return
        val token = parameters[Token] ?: return
        if (amount !in 1..20000) return
        val app = context.applicationContext as HydroApplication
        app.repository.add(
            DrinkEntry(
                id = "widget:$glanceId:$token",
                name = "Water",
                category = "WATER",
                amountMl = amount
            )
        )
        HydroWidget().updateAll(context)
    }
}

class HydroWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = HydroWidget()
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        schedule(context)
    }

    private fun schedule(context: Context) {
        val app = context.applicationContext as HydroApplication
        app.applicationScope.launch {
            ReminderScheduler.apply(context, app.preferences.settings.first())
        }
    }
}
