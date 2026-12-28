package com.miui.home.theme.ios

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.kyant.capsule.ContinuousRoundedRectangle
import com.miui.home.BuildConfig
import com.miui.home.R
import com.miui.home.model.HomeState
import com.miui.home.model.Preference
import com.miui.home.ui.settingLabel
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosCardGroupSpacing
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.preference.GlasmioPreferenceEntry
import io.github.neoruaa.glasmio.preference.GlasmioPreferenceGroupTitle
import io.github.neoruaa.glasmio.preference.GlasmioSwitchPreference
import io.github.neoruaa.glasmio.scaffold.GlasmioPinnedListPage
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioPopUpButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val REPOSITORY_URL = "https://github.com/NEORUAA/OpenMiuiHome"

@Composable
internal fun IosSettingsHost(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val activity = LocalContext.current as? Activity
    LaunchedEffect(activity, dark) {
        val window = activity?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    GlasmioTheme(isDark = dark) {
        GlasmioBackdropHost(
            sampledColor = GlasmioTheme.colors.groupedBackground,
            modifier = Modifier.fillMaxSize(),
            overlayContent = { content() },
        )
    }
}

/**
 * Mirrors iOS 27.2 `HomeScreenSettingsList` (`HomeScreenSettings.bundle`) on iPhone using
 * canonical Glasmio Demo scaffold and preference components.
 */
@Composable
internal fun IosHomeSettingsScreen(
    state: HomeState,
    showBack: Boolean,
    onSet: (String, String) -> Unit,
    onOpenAbout: () -> Unit,
    onOpenDefaultLauncher: (() -> Unit)?,
    onBack: () -> Unit,
) {
    IosSettingsHost {
        val accent = GlasmioTheme.colors.accent
        val appearances = Preference.choices.getValue(Preference.APPEARANCE)
        val addToHome = state.enabled(Preference.ADD_TO_HOME)
        GlasmioPinnedListPage(
            title = stringResource(R.string.ios_home_settings_title),
            onNavigateBack = if (showBack) onBack else null,
            navigateBackContentDescription = stringResource(R.string.back),
            verticalArrangement = Arrangement.spacedBy(IosCardGroupSpacing),
        ) {
            item(key = "ios-appearance") {
                GlasmioGroupedList {
                    GlasmioPreferenceEntry(
                        title = { Text(stringResource(R.string.appearance_style)) },
                        showTopSeparator = false,
                        trailingContent = {
                            GlasmioPopUpButton(
                                selected = state.appearance,
                                items = appearances,
                                onSelected = { onSet(Preference.APPEARANCE, it) },
                                label = { settingLabel(Preference.APPEARANCE, it) },
                            )
                        },
                    )
                }
            }
            item(key = "ios-newly-downloaded") {
                Column {
                    GlasmioPreferenceGroupTitle(stringResource(R.string.ios_newly_downloaded_apps))
                    GlasmioGroupedList {
                        GlasmioListRow(
                            title = stringResource(R.string.ios_add_to_home_screen),
                            showTopSeparator = false,
                            onClick = { onSet(Preference.ADD_TO_HOME, "true") },
                            trailing = {
                                if (addToHome) {
                                    SfIcon("checkmark", null, size = 17.dp, tint = accent)
                                }
                            },
                        )
                        GlasmioListRow(
                            title = stringResource(R.string.ios_app_library_only),
                            showTopSeparator = true,
                            onClick = { onSet(Preference.ADD_TO_HOME, "false") },
                            trailing = {
                                if (!addToHome) {
                                    SfIcon("checkmark", null, size = 17.dp, tint = accent)
                                }
                            },
                        )
                    }
                }
            }
            item(key = "ios-notification-badges") {
                val showInLibraryLabel = stringResource(R.string.ios_show_in_app_library)
                Column {
                    GlasmioPreferenceGroupTitle(stringResource(R.string.ios_notification_badges))
                    GlasmioGroupedList {
                        GlasmioSwitchPreference(
                            title = { Text(showInLibraryLabel) },
                            switchContentDescription = showInLibraryLabel,
                            checked = state.enabled(Preference.IOS_LIBRARY_BADGES),
                            onCheckedChange = { onSet(Preference.IOS_LIBRARY_BADGES, it.toString()) },
                            showTopSeparator = false,
                        )
                    }
                }
            }
            item(key = "ios-search") {
                val showOnHomeLabel = stringResource(R.string.ios_show_on_home_screen)
                Column {
                    GlasmioPreferenceGroupTitle(stringResource(R.string.ios_search_section))
                    GlasmioGroupedList {
                        GlasmioSwitchPreference(
                            title = { Text(showOnHomeLabel) },
                            switchContentDescription = showOnHomeLabel,
                            checked = state.enabled(Preference.IOS_SHOW_SEARCH),
                            onCheckedChange = { onSet(Preference.IOS_SHOW_SEARCH, it.toString()) },
                            showTopSeparator = false,
                        )
                    }
                }
            }
            item(key = "ios-host-essentials") {
                GlasmioGroupedList {
                    if (onOpenDefaultLauncher != null) {
                        GlasmioListRow(
                            title = stringResource(R.string.default_launcher),
                            showTopSeparator = false,
                            showDisclosure = true,
                            onClick = onOpenDefaultLauncher,
                        )
                    }
                    GlasmioListRow(
                        title = stringResource(R.string.about),
                        showTopSeparator = onOpenDefaultLauncher != null,
                        showDisclosure = true,
                        onClick = onOpenAbout,
                    )
                }
            }
        }
    }
}

@Composable
internal fun IosAboutScreen(
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    var showLicense by rememberSaveable { mutableStateOf(false) }
    if (showLicense) {
        BackHandler { showLicense = false }
        IosLicenseScreen(onBack = { showLicense = false })
        return
    }
    IosSettingsHost {
        val context = LocalContext.current
        val colors = GlasmioTheme.colors
        val name = stringResource(R.string.project_name)
        val version = stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
        GlasmioPinnedListPage(
            title = stringResource(R.string.about),
            onNavigateBack = onBack,
            navigateBackContentDescription = stringResource(R.string.back),
            verticalArrangement = Arrangement.spacedBy(IosCardGroupSpacing),
        ) {
            item(key = "ios-about-hero") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier.size(80.dp).clip(ContinuousRoundedRectangle(80.dp * 0.26f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(painterResource(context.applicationInfo.icon), null, Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(name, style = IosTypography.title1, color = colors.content, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(4.dp))
                    Text(version, style = IosTypography.subheadline, color = colors.secondaryContent, textAlign = TextAlign.Center)
                }
            }
            item(key = "ios-about-links") {
                GlasmioGroupedList {
                    GlasmioListRow(
                        title = stringResource(R.string.about_source),
                        subtitle = "NEORUAA/OpenMiuiHome",
                        showTopSeparator = false,
                        showDisclosure = true,
                        onClick = { onOpenUrl(REPOSITORY_URL) },
                    )
                    GlasmioListRow(
                        title = stringResource(R.string.about_licenses),
                        subtitle = stringResource(R.string.about_license_name),
                        showTopSeparator = true,
                        showDisclosure = true,
                        onClick = { showLicense = true },
                    )
                    GlasmioListRow(
                        title = stringResource(R.string.about_update),
                        subtitle = stringResource(R.string.about_update_summary),
                        showTopSeparator = true,
                        showDisclosure = true,
                        onClick = { onOpenUrl("$REPOSITORY_URL/releases/tag/prerelease") },
                    )
                }
            }
        }
    }
}

@Composable
private fun IosLicenseScreen(onBack: () -> Unit) {
    IosSettingsHost {
        val assets = LocalContext.current.assets
        val colors = GlasmioTheme.colors
        val paragraphs by produceState(emptyList<String>(), assets) {
            value = withContext(Dispatchers.IO) {
                assets.open("LICENSE").bufferedReader().use { it.readText() }.trim().split(Regex("\\n\\s*\\n"))
            }
        }
        GlasmioPinnedListPage(
            title = stringResource(R.string.about_licenses),
            onNavigateBack = onBack,
            navigateBackContentDescription = stringResource(R.string.back),
            showsLargeTitle = false,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(paragraphs.size) { index ->
                SelectionContainer {
                    Text(
                        text = paragraphs[index].trimIndent(),
                        style = IosTypography.body,
                        color = colors.content,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}
