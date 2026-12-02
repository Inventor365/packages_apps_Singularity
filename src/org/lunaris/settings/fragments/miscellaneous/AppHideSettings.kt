/*
 * Copyright (C) 2026 Lunaris AOSP
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package org.lunaris.settings.fragments.miscellaneous

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.android.internal.logging.nano.MetricsProto
import com.android.settings.R
import com.android.settings.SettingsPreferenceFragment
import com.android.settings.widget.setSettingsContent
import com.android.settingslib.spa.framework.theme.SettingsTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

private enum class AppHideTab {
    OVERVIEW, APPS, TEMPLATES, PRESETS, STATS
}

class AppHideSettings : SettingsPreferenceFragment() {

    private var onExternalConfigReload: (() -> Unit)? = null

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val text = requireContext().contentResolver.openInputStream(uri)
                        ?.bufferedReader(StandardCharsets.UTF_8)
                        ?.use { it.readText() }
                        ?: return@withContext false
                    AppHideClient.writeRawConfigJson(text)
                } catch (_: Throwable) {
                    false
                }
            }
            Toast.makeText(
                requireContext(),
                if (ok) R.string.app_hide_import_success else R.string.app_hide_import_failed,
                Toast.LENGTH_SHORT,
            ).show()
            if (ok) onExternalConfigReload?.invoke()
        }
    }

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    val cfg = AppHideClient.readConfig()
                    val json = cfg.toJsonString(pretty = true)
                    requireContext().contentResolver.openOutputStream(uri)?.use { os ->
                        os.write(json.toByteArray(StandardCharsets.UTF_8))
                        os.flush()
                    } ?: return@withContext false
                    true
                } catch (_: Throwable) {
                    false
                }
            }
            Toast.makeText(
                requireContext(),
                if (ok) R.string.app_hide_export_success else R.string.app_hide_export_failed,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requireActivity().title = getString(R.string.app_hide_title)
    }

    override fun getMetricsCategory(): Int = MetricsProto.MetricsEvent.LUNARIS

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {}

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = ComposeView(requireContext()).apply {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
        )
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setSettingsContent {
            SettingsTheme {
                AppHideSettingsScreen(
                    context = requireContext(),
                    onRegisterReload = { cb -> onExternalConfigReload = cb },
                    onImportJson = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                    onExportJson = { exportLauncher.launch("lunaris-apphide-config.json") },
                )
            }
        }
    }
}

@Composable
private fun AppHideSettingsScreen(
    context: Context,
    onRegisterReload: ((() -> Unit) -> Unit),
    onImportJson: () -> Unit,
    onExportJson: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val am = remember { context.getSystemService(ActivityManager::class.java) }

    var isLoading by remember { mutableStateOf(true) }
    var activeTab by remember { mutableStateOf(AppHideTab.OVERVIEW) }
    var masterEnabled by remember {
        mutableStateOf(
            Settings.System.getInt(context.contentResolver, AppHideClient.MASTER_ENABLED_KEY, 1) != 0
        )
    }
    var config by remember { mutableStateOf(AppHideConfigModel()) }
    var status by remember { mutableStateOf(AppHideStatusModel()) }
    var installedApps by remember { mutableStateOf<List<AppListEntry>>(emptyList()) }
    var statsTotal by remember { mutableIntStateOf(0) }
    var statsEntries by remember { mutableStateOf<List<AppHideFilterStatEntry>>(emptyList()) }
    val presetPackages = remember { mutableStateMapOf<String, List<String>>() }

    // Sub-editor targets (when non-null, renders full editor view)
    var editingAppPkg by remember { mutableStateOf<String?>(null) }
    var editingDefaultConfig by remember { mutableStateOf(false) }

    fun reloadAll() {
        scope.launch {
            isLoading = true
            val loadedConfig = AppHideClient.readConfig()
            val loadedStatus = AppHideClient.getStatus()
            val loadedStats = AppHideClient.getFilterStats()
            val apps = withContext(Dispatchers.IO) {
                val pm = context.packageManager
                pm.getInstalledApplications(0).map { ai ->
                    val isSys = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                        (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                    val label = runCatching { pm.getApplicationLabel(ai).toString() }
                        .getOrDefault(ai.packageName)
                    val icon = runCatching { pm.getApplicationIcon(ai) }.getOrNull()
                    AppListEntry(ai.packageName, label, icon, isSys, false)
                }.sortedBy { it.label.lowercase() }
            }
            AppHideClient.APP_PRESETS.forEach { preset ->
                presetPackages[preset.id] = AppHideClient.getPresetPackages(preset.id)
            }
            config = loadedConfig
            status = loadedStatus
            statsTotal = loadedStats.first
            statsEntries = loadedStats.second
            installedApps = apps
            isLoading = false
        }
    }

    fun persistConfig(updated: AppHideConfigModel, toastRes: Int? = null) {
        config = updated
        scope.launch {
            val ok = AppHideClient.writeConfig(updated)
            status = AppHideClient.getStatus()
            if (ok) {
                if (toastRes != null) {
                    Toast.makeText(context, toastRes, Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(context, R.string.app_hide_config_save_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(Unit) {
        onRegisterReload { reloadAll() }
        reloadAll()
    }

    if (isLoading) {
        SpoofingLoadingBox(modifier = Modifier.fillMaxSize())
        return
    }

    // Per-app policy editor (or DefaultConfig editor)
    if (editingAppPkg != null || editingDefaultConfig) {
        val isDefaultMode = editingDefaultConfig
        val targetPkg = editingAppPkg
        val currentAppConfig = if (isDefaultMode) {
            config.defaultConfig ?: AppHideAppConfigModel()
        } else {
            config.scope[targetPkg]
        }
        val appLabel = if (isDefaultMode) {
            "Default Config (New Installs)"
        } else {
            installedApps.firstOrNull { it.packageName == targetPkg }?.label ?: targetPkg.orEmpty()
        }
        val hiddenSources = if (!isDefaultMode && targetPkg != null) {
            AppHideClient.hidingSourcesForTarget(targetPkg, config, presetPackages)
        } else {
            emptyList()
        }
        AppPolicyEditorScreen(
            title = appLabel,
            subtitle = if (isDefaultMode) "Auto-applied when new apps are installed" else targetPkg.orEmpty(),
            isDefaultMode = isDefaultMode,
            isEnabled = currentAppConfig != null,
            isUnrestricted = !isDefaultMode && targetPkg != null && config.unrestrictedCallers.contains(targetPkg),
            hiddenFromOthersSources = hiddenSources,
            initialConfig = currentAppConfig ?: AppHideAppConfigModel(),
            globalConfig = config,
            installedApps = installedApps,
            onBack = {
                editingAppPkg = null
                editingDefaultConfig = false
            },
            onForceStop = if (!isDefaultMode && targetPkg != null) {
                {
                    stopPackage(am, targetPkg)
                    Toast.makeText(context, "Stopped $targetPkg", Toast.LENGTH_SHORT).show()
                }
            } else null,
            onSave = { enabled, unrestricted, newAppCfg ->
                val updated = if (isDefaultMode) {
                    config.copy(defaultConfig = if (enabled) newAppCfg else null)
                } else {
                    val pkg = targetPkg!!
                    val nextScope = LinkedHashMap(config.scope)
                    val nextUnrestricted = LinkedHashSet(config.unrestrictedCallers)
                    if (enabled) {
                        nextScope[pkg] = newAppCfg
                        nextUnrestricted.remove(pkg)
                    } else {
                        nextScope.remove(pkg)
                        if (unrestricted) nextUnrestricted.add(pkg) else nextUnrestricted.remove(pkg)
                    }
                    config.copy(scope = nextScope, unrestrictedCallers = nextUnrestricted)
                }
                persistConfig(updated, R.string.app_hide_config_saved)
                editingAppPkg = null
                editingDefaultConfig = false
            },
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(rememberNestedScrollInteropConnection()),
    ) {
        // Tab selector pills
        HmaPillTabs(
            tabs = listOf(
                AppHideTab.OVERVIEW to context.getString(R.string.app_hide_tab_overview),
                AppHideTab.APPS to "${context.getString(R.string.app_hide_tab_apps)} (${config.scope.size})",
                AppHideTab.TEMPLATES to "${context.getString(R.string.app_hide_tab_templates)} (${config.templates.size + config.settingsTemplates.size})",
                AppHideTab.PRESETS to context.getString(R.string.app_hide_tab_presets),
                AppHideTab.STATS to "${context.getString(R.string.app_hide_tab_stats)} ($statsTotal)",
            ),
            selected = activeTab,
            onSelect = { activeTab = it },
        )

        when (activeTab) {
            AppHideTab.OVERVIEW -> OverviewTab(
                masterEnabled = masterEnabled,
                onToggleMaster = { enabled ->
                    masterEnabled = enabled
                    Settings.System.putInt(
                        context.contentResolver,
                        AppHideClient.MASTER_ENABLED_KEY,
                        if (enabled) 1 else 0,
                    )
                    scope.launch { status = AppHideClient.getStatus() }
                },
                config = config,
                status = status,
                onUpdateConfig = { persistConfig(it) },
                onEditDefaultConfig = { editingDefaultConfig = true },
                onLoadMeow = {
                    scope.launch {
                        val meow = AppHideClient.loadBuiltInMeowPreset(context)
                        val ok = AppHideClient.writeConfig(meow)
                        if (ok) {
                            config = meow
                            status = AppHideClient.getStatus()
                            Toast.makeText(context, R.string.app_hide_meow_loaded, Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, R.string.app_hide_config_save_failed, Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onImportJson = onImportJson,
                onExportJson = onExportJson,
                onReloadPresets = {
                    scope.launch {
                        AppHideClient.reloadPresets()
                        Toast.makeText(context, R.string.app_hide_presets_reloading, Toast.LENGTH_SHORT).show()
                        AppHideClient.APP_PRESETS.forEach { preset ->
                            presetPackages[preset.id] = AppHideClient.getPresetPackages(preset.id)
                        }
                    }
                },
                onResetConfig = {
                    persistConfig(AppHideConfigModel(), R.string.app_hide_config_saved)
                },
            )

            AppHideTab.APPS -> ScopedAppsTab(
                config = config,
                installedApps = installedApps,
                presetPackages = presetPackages,
                onSelectApp = { pkg -> editingAppPkg = pkg },
                onToggleAppScope = { pkg, enabled ->
                    val nextScope = LinkedHashMap(config.scope)
                    val nextUnrestricted = LinkedHashSet(config.unrestrictedCallers)
                    if (enabled) {
                        nextScope[pkg] = config.defaultConfig ?: AppHideAppConfigModel()
                        nextUnrestricted.remove(pkg)
                    } else {
                        nextScope.remove(pkg)
                    }
                    persistConfig(
                        config.copy(scope = nextScope, unrestrictedCallers = nextUnrestricted),
                    )
                },
            )
            AppHideTab.TEMPLATES -> TemplatesTab(
                config = config,
                installedApps = installedApps,
                onUpdateConfig = { persistConfig(it, R.string.app_hide_config_saved) },
            )

            AppHideTab.PRESETS -> PresetsTab(
                config = config,
                presetPackages = presetPackages,
                installedApps = installedApps,
                onUpdateConfig = { persistConfig(it, R.string.app_hide_config_saved) },
                onReloadPresets = {
                    scope.launch {
                        AppHideClient.reloadPresets()
                        Toast.makeText(context, R.string.app_hide_presets_reloading, Toast.LENGTH_SHORT).show()
                        AppHideClient.APP_PRESETS.forEach { preset ->
                            presetPackages[preset.id] = AppHideClient.getPresetPackages(preset.id)
                        }
                    }
                },
            )

            AppHideTab.STATS -> StatsTab(
                totalCount = statsTotal,
                entries = statsEntries,
                installedApps = installedApps,
                onRefresh = {
                    scope.launch {
                        val loaded = AppHideClient.getFilterStats()
                        statsTotal = loaded.first
                        statsEntries = loaded.second
                    }
                },
                onClear = {
                    scope.launch {
                        AppHideClient.clearFilterStats()
                        statsTotal = 0
                        statsEntries = emptyList()
                        Toast.makeText(context, R.string.app_hide_stats_cleared, Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }
    }
}

@Composable
private fun OverviewTab(
    masterEnabled: Boolean,
    onToggleMaster: (Boolean) -> Unit,
    config: AppHideConfigModel,
    status: AppHideStatusModel,
    onUpdateConfig: (AppHideConfigModel) -> Unit,
    onEditDefaultConfig: () -> Unit,
    onLoadMeow: () -> Unit,
    onImportJson: () -> Unit,
    onExportJson: () -> Unit,
    onReloadPresets: () -> Unit,
    onResetConfig: () -> Unit,
) {
    var showMeowConfirm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    if (showMeowConfirm) {
        AlertDialog(
            onDismissRequest = { showMeowConfirm = false },
            title = { Text("Load Meow v10.1 Preset?") },
            text = {
                Text(
                    "Replaces current templates, settings templates, default new-app policy, and " +
                        "190 scoped banking/detector rules with the built-in v10.1-HMA-OOS-meow.json preset."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showMeowConfirm = false
                    onLoadMeow()
                }) { Text("Load") }
            },
            dismissButton = {
                TextButton(onClick = { showMeowConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset Hide Applist (HMA-OSS)?") },
            text = { Text("Clears all scoped apps, templates, and custom settings overrides.") },
            confirmButton = {
                TextButton(onClick = {
                    showResetConfirm = false
                    onResetConfig()
                }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") }
            },
        )
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(rememberNestedScrollInteropConnection()),
        contentPadding = PaddingValues(
            start = HmaDimens.ScreenPadding,
            top = 8.dp,
            end = HmaDimens.ScreenPadding,
            bottom = navBarBottom + 32.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(HmaDimens.GroupGap),
    ) {
        // Hero: master switch and what is protected
        item {
            val heroBg by animateColorAsState(
                if (masterEnabled) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceBright,
                animationSpec = tween(300),
                label = "hmaHeroBg",
            )
            val heroFg = if (masterEnabled) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSurface
            HmaCard(
                containerColor = heroBg,
                contentColor = heroFg,
                contentPadding = PaddingValues(start = 20.dp, top = 22.dp, end = 20.dp, bottom = 18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HmaIconBadge(
                        icon = Icons.Rounded.Shield,
                        size = 56.dp,
                        containerColor = if (masterEnabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerHighest,
                        iconColor = if (masterEnabled) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.app_hide_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            if (masterEnabled) "Active · built into the ROM" else "Paused · apps see everything",
                            style = MaterialTheme.typography.bodyMedium,
                            color = heroFg.copy(alpha = 0.8f),
                        )
                    }
                    CheckCloseSwitch(checked = masterEnabled, onCheckedChange = onToggleMaster)
                }
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val tileBg = if (masterEnabled) MaterialTheme.colorScheme.surfaceBright.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surfaceContainerHigh
                    HmaStatTile(
                        value = config.scope.size.toString(),
                        label = "Scoped apps",
                        containerColor = tileBg,
                        contentColor = heroFg,
                        modifier = Modifier.weight(1f),
                    )
                    HmaStatTile(
                        value = config.templates.size.toString(),
                        label = "Templates",
                        containerColor = tileBg,
                        contentColor = heroFg,
                        modifier = Modifier.weight(1f),
                    )
                    HmaStatTile(
                        value = status.totalFilterCount.toString(),
                        label = "Blocked",
                        containerColor = tileBg,
                        contentColor = heroFg,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Schema v${status.configVersion} · AppDataIsoProp=${status.appDataIsolationProp} · " +
                        "VoldIsoProp=${status.voldAppDataIsolationProp} · FUSE=${status.fuseEnabled}",
                    style = MaterialTheme.typography.labelSmall,
                    color = heroFg.copy(alpha = 0.7f),
                    fontFamily = FontFamily.Monospace,
                )
            }
        }

        // Default config for new installs
        item {
            Spacer(Modifier.height(HmaDimens.SectionGap))
            HmaSectionHeader("New installs")
        }
        item {
            HmaGroupRow(index = 0, count = 1, onClick = onEditDefaultConfig) {
                HmaIconBadge(Icons.Rounded.AutoAwesome)
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Default config for new apps",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        if (config.defaultConfig != null) {
                            "Active · ${config.defaultConfig.applyTemplates.size} templates, " +
                                "${config.defaultConfig.applyPresets.size} presets"
                        } else {
                            "Off · tap to hide apps from new installs automatically"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    Icons.Rounded.Edit,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Preset & JSON actions
        item {
            Spacer(Modifier.height(HmaDimens.SectionGap))
            HmaSectionHeader("Presets & backup (HMA-OSS v95 JSON)")
        }
        item {
            HmaCard(shape = hmaGroupShape(0, 2)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HmaIconBadge(
                        Icons.Rounded.Layers,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        iconColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Meow v10.1 preset", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Banking and detector rules, templates and a new-app policy",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = { showMeowConfirm = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.app_hide_load_meow))
                }
            }
        }
        item {
            HmaCard(shape = hmaGroupShape(1, 2), contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = onImportJson,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.app_hide_import_json))
                    }
                    FilledTonalButton(
                        onClick = onExportJson,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.app_hide_export_json))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onReloadPresets,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.app_hide_reload_presets))
                    }
                    OutlinedButton(
                        onClick = { showResetConfirm = true },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.app_hide_reset_config))
                    }
                }
            }
        }

        // Global isolation & protection switches
        item {
            Spacer(Modifier.height(HmaDimens.SectionGap))
            HmaSectionHeader("Isolation & launch protection")
        }
        val globalSwitches = listOf(
            Triple(
                "Force mount app data (SDK < 30)",
                "Enforces /data/data bind-mount isolation for scoped legacy-SDK apps",
                config.forceMountData,
            ) to { v: Boolean -> onUpdateConfig(config.copy(forceMountData = v)) },
            Triple(
                "Disable activity launch protection",
                "Global default for blocking hidden component launches & broadcasts (invertible per app)",
                config.disableActivityLaunchProtection,
            ) to { v: Boolean -> onUpdateConfig(config.copy(disableActivityLaunchProtection = v)) },
            Triple(
                "Propless App Data Isolation",
                "Force app data isolation in ProcessList without setting persist.zygote.app_data_isolation",
                config.altAppDataIsolation,
            ) to { v: Boolean -> onUpdateConfig(config.copy(altAppDataIsolation = v)) },
            Triple(
                "Propless Vold Storage Isolation",
                "Force FUSE Android/data isolation without setting persist.sys.vold_app_data_isolation_enabled",
                config.altVoldAppDataIsolation,
            ) to { v: Boolean -> onUpdateConfig(config.copy(altVoldAppDataIsolation = v)) },
            Triple(
                "Skip system apps for Vold isolation",
                "Prevents bootloops by excluding system apps from propless Vold remounts",
                config.skipSystemAppDataIsolation,
            ) to { v: Boolean -> onUpdateConfig(config.copy(skipSystemAppDataIsolation = v)) },
        )
        globalSwitches.forEachIndexed { i, (meta, onChange) ->
            item(key = "global_$i") {
                HmaGroupRow(
                    index = i,
                    count = globalSwitches.size,
                    onClick = { onChange(!meta.third) },
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(meta.first, style = MaterialTheme.typography.titleMedium)
                        Text(
                            meta.second,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    CheckCloseSwitch(checked = meta.third, onCheckedChange = onChange)
                }
            }
        }

        item {
            Spacer(Modifier.height(HmaDimens.SectionGap))
            HmaCredit()
        }
    }
}

@Composable
private fun ScopedAppsTab(
    config: AppHideConfigModel,
    installedApps: List<AppListEntry>,
    presetPackages: Map<String, List<String>>,
    onSelectApp: (String) -> Unit,
    onToggleAppScope: (String, Boolean) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var configuredOnly by remember { mutableStateOf(false) }
    var showSystem by remember { mutableStateOf(false) }

    // Combine installed apps + scoped packages not currently installed (e.g. from Meow preset)
    val displayList = remember(installedApps, config.scope, config.unrestrictedCallers, query, configuredOnly, showSystem) {
        val entries = mutableListOf<AppListEntry>()
        val seen = HashSet<String>()
        for (app in installedApps) {
            val scoped = config.scope.containsKey(app.packageName)
            val unrestricted = config.unrestrictedCallers.contains(app.packageName)
            if (configuredOnly && !scoped && !unrestricted) continue
            if (!showSystem && app.isSystem && !scoped && !unrestricted) continue
            if (query.isNotBlank() &&
                !app.label.contains(query, ignoreCase = true) &&
                !app.packageName.contains(query, ignoreCase = true)
            ) continue
            entries.add(app.copy(isSelected = scoped))
            seen.add(app.packageName)
        }
        // Append scoped packages not currently installed if searching or viewing configured
        if (configuredOnly || query.isNotBlank()) {
            for (pkg in config.scope.keys) {
                if (seen.contains(pkg)) continue
                if (query.isNotBlank() && !pkg.contains(query, ignoreCase = true)) continue
                entries.add(AppListEntry(pkg, "$pkg (not installed)", null, false, true))
            }
        }
        entries.sortedWith(
            compareByDescending<AppListEntry> { it.isSelected }
                .thenByDescending { config.unrestrictedCallers.contains(it.packageName) }
                .thenBy { it.label.lowercase() }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HmaDimens.ScreenPadding, vertical = 4.dp),
            placeholder = { Text("Search apps or package names") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceBright,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceBright,
                unfocusedBorderColor = Color.Transparent,
            ),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = configuredOnly,
                onClick = { configuredOnly = !configuredOnly },
                label = { Text("Configured (${config.scope.size})") },
                shape = CircleShape,
            )
            FilterChip(
                selected = showSystem,
                onClick = { showSystem = !showSystem },
                label = { Text("System apps") },
                shape = CircleShape,
            )
        }

        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(rememberNestedScrollInteropConnection()),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = 8.dp,
                end = 16.dp,
                bottom = navBarBottom + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(HmaDimens.GroupGap),
        ) {
            itemsIndexed(displayList, key = { _, entry -> entry.packageName }) { index, app ->
                val appCfg = config.scope[app.packageName]
                val isUnrestricted = appCfg == null && config.unrestrictedCallers.contains(app.packageName)
                val hiddenSources = remember(app.packageName, config.templates, config.ignoredPackagesForPresets, presetPackages.size) {
                    AppHideClient.hidingSourcesForTarget(app.packageName, config, presetPackages)
                }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectApp(app.packageName) },
                    shape = hmaGroupShape(index, displayList.size),
                    colors = CardDefaults.cardColors(
                        containerColor = when {
                            appCfg != null -> MaterialTheme.colorScheme.secondaryContainer
                            isUnrestricted -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                            else -> MaterialTheme.colorScheme.surfaceBright
                        }
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIconOrPlaceholder(app.packageName, app.icon, APP_ICON_SIZE_CARD)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    app.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (app.isSystem) {
                                    Spacer(Modifier.width(6.dp))
                                    SystemAppBadge()
                                }
                            }
                            Text(
                                app.packageName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (appCfg != null) {
                                val mode = if (appCfg.useWhitelist) "Whitelist" else "Blacklist"
                                val summary = buildString {
                                    append("HMA ON · ")
                                    append(mode)
                                    if (appCfg.applyTemplates.isNotEmpty()) {
                                        append(" · ${appCfg.applyTemplates.size} tpl")
                                    }
                                    if (appCfg.applyPresets.isNotEmpty()) {
                                        append(" · ${appCfg.applyPresets.size} presets")
                                    }
                                    if (appCfg.applySettingsPresets.isNotEmpty() ||
                                        appCfg.applySettingTemplates.isNotEmpty()
                                    ) {
                                        append(" · Settings")
                                    }
                                    if (appCfg.hideInstallationSource) append(" · Installer")
                                    if (appCfg.restrictedZygotePermissions.isNotEmpty()) {
                                        append(" · GIDs:${appCfg.restrictedZygotePermissions.joinToString(",")}")
                                    }
                                }
                                Text(
                                    summary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            } else if (isUnrestricted) {
                                Text(
                                    "HMA OFF · Unrestricted (sees all apps, bypasses ROM hide)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                )
                            } else {
                                Text(
                                    "HMA OFF · Sees normal apps (tap to configure)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (hiddenSources.isNotEmpty()) {
                                Text(
                                    "Hidden from scoped apps via: ${hiddenSources.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        CheckCloseSwitch(
                            checked = appCfg != null,
                            onCheckedChange = { on -> onToggleAppScope(app.packageName, on) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppPolicyEditorScreen(
    title: String,
    subtitle: String,
    isDefaultMode: Boolean,
    isEnabled: Boolean,
    isUnrestricted: Boolean,
    hiddenFromOthersSources: List<String>,
    initialConfig: AppHideAppConfigModel,
    globalConfig: AppHideConfigModel,
    installedApps: List<AppListEntry>,
    onBack: () -> Unit,
    onForceStop: (() -> Unit)?,
    onSave: (Boolean, Boolean, AppHideAppConfigModel) -> Unit,
) {
    var enabled by remember { mutableStateOf(isEnabled) }
    var unrestricted by remember { mutableStateOf(isUnrestricted) }
    var cfg by remember { mutableStateOf(initialConfig) }
    var pickExtraAppsMode by remember { mutableStateOf<String?>(null) } // "extra" or "opposite"
    var showAddSettingDialog by remember { mutableStateOf(false) }

    if (pickExtraAppsMode != null) {
        val isOpposite = pickExtraAppsMode == "opposite"
        AppMultiPickerDialog(
            title = if (isOpposite) "Extra Opposite Apps" else "Extra Apps",
            installedApps = installedApps,
            initialSelection = if (isOpposite) cfg.extraOppositeAppList else cfg.extraAppList,
            onDismiss = { pickExtraAppsMode = null },
            onConfirm = { selected ->
                cfg = if (isOpposite) {
                    cfg.copy(extraOppositeAppList = selected)
                } else {
                    cfg.copy(extraAppList = selected)
                }
                pickExtraAppsMode = null
            },
        )
    }

    if (showAddSettingDialog) {
        AddSettingOverrideDialog(
            onDismiss = { showAddSettingDialog = false },
            onAdd = { item ->
                val list = cfg.extraSettings.settingsList
                    .filterNot { it.name == item.name && it.database == item.database } + item
                cfg = cfg.copy(extraSettings = AppHideSettingsTemplateModel(list))
                showAddSettingDialog = false
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(rememberNestedScrollInteropConnection()),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalIconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onForceStop != null) {
                TextButton(onClick = onForceStop) { Text("Stop") }
            }
            Button(onClick = { onSave(enabled, unrestricted, cfg) }) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save")
            }
        }

        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(rememberNestedScrollInteropConnection()),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = 12.dp,
                end = 16.dp,
                bottom = navBarBottom + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!isDefaultMode && hiddenFromOthersSources.isNotEmpty()) {
                item {
                    Card(
                        shape = HmaCardShape,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        ),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                "Hidden from other scoped apps",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Matched by: ${hiddenFromOthersSources.joinToString(", ")}. " +
                                    "Turning HMA OFF below lets this app see other apps while keeping it hidden from detectors and banking apps.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                }
            }

            item {
                HmaCard(contentPadding = PaddingValues(4.dp)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        SwitchRow(
                            title = if (isDefaultMode) "Enable default config for new apps" else "Enable HMA for this app",
                            summary = if (isDefaultMode) {
                                "Automatically adds new installs to scope (skips root/Shizuku managers)"
                            } else {
                                "ON = hide selected apps/settings from this app · OFF = this app can see other apps"
                            },
                            checked = enabled,
                            onCheckedChange = { on ->
                                enabled = on
                                if (on) unrestricted = false
                            },
                        )
                        if (!isDefaultMode && !enabled) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            SwitchRow(
                                title = "Bypass built-in ROM hide (see all apps)",
                                summary = "Allows root managers like BakaSU to see built-in ROM and root packages too while staying hidden from other apps",
                                checked = unrestricted,
                                onCheckedChange = { unrestricted = it },
                            )
                        }
                    }
                }
            }

            if (enabled) {
                // Mode & templates
                item {
                    HmaCard(contentPadding = PaddingValues(4.dp)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Package Visibility Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(6.dp))
                            SwitchRow(
                                title = "Whitelist mode",
                                summary = if (cfg.useWhitelist) "Hides everything EXCEPT selected templates & apps"
                                else "Hides ONLY selected templates, presets & apps",
                                checked = cfg.useWhitelist,
                                onCheckedChange = { cfg = cfg.copy(useWhitelist = it) },
                            )
                            if (cfg.useWhitelist) {
                                SwitchRow(
                                    title = "Exclude system apps",
                                    summary = "Keep system packages visible in whitelist mode",
                                    checked = cfg.excludeSystemApps,
                                    onCheckedChange = { cfg = cfg.copy(excludeSystemApps = it) },
                                )
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            Text("App Templates", style = MaterialTheme.typography.labelLarge)
                            val matchingTemplates = globalConfig.templates.entries
                                .filter { it.value.isWhitelist == cfg.useWhitelist }
                            if (matchingTemplates.isEmpty()) {
                                Text(
                                    "No ${if (cfg.useWhitelist) "whitelist" else "blacklist"} templates created yet",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 4.dp),
                                )
                            } else {
                                matchingTemplates.forEach { (name, tpl) ->
                                    val selected = cfg.applyTemplates.contains(name)
                                    CheckRow(
                                        title = "$name (${tpl.appList.size} apps)",
                                        checked = selected,
                                        onCheckedChange = { on ->
                                            val next = LinkedHashSet(cfg.applyTemplates)
                                            if (on) next.add(name) else next.remove(name)
                                            cfg = cfg.copy(applyTemplates = next)
                                        },
                                    )
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { pickExtraAppsMode = "extra" },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Extra (${cfg.extraAppList.size})")
                                }
                                OutlinedButton(
                                    onClick = { pickExtraAppsMode = "opposite" },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Opposite (${cfg.extraOppositeAppList.size})")
                                }
                            }
                        }
                    }
                }

                // Dynamic App Presets
                item {
                    HmaCard(contentPadding = PaddingValues(4.dp)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Dynamic App Presets", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                            AppHideClient.APP_PRESETS.forEach { preset ->
                                val selected = cfg.applyPresets.contains(preset.id)
                                CheckRow(
                                    title = preset.label,
                                    summary = preset.description,
                                    checked = selected,
                                    onCheckedChange = { on ->
                                        val next = LinkedHashSet(cfg.applyPresets)
                                        if (on) next.add(preset.id) else next.remove(preset.id)
                                        cfg = cfg.copy(applyPresets = next)
                                    },
                                )
                            }
                        }
                    }
                }

                // Settings Spoofing (Presets + Templates + Extra)
                item {
                    HmaCard(contentPadding = PaddingValues(4.dp)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Settings Spoofing", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                            AppHideClient.SETTINGS_PRESETS.forEach { preset ->
                                val selected = cfg.applySettingsPresets.contains(preset.id)
                                CheckRow(
                                    title = preset.label,
                                    summary = preset.description,
                                    checked = selected,
                                    onCheckedChange = { on ->
                                        val next = LinkedHashSet(cfg.applySettingsPresets)
                                        if (on) next.add(preset.id) else next.remove(preset.id)
                                        cfg = cfg.copy(applySettingsPresets = next)
                                    },
                                )
                            }
                            if (globalConfig.settingsTemplates.isNotEmpty()) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                                Text("Settings Templates", style = MaterialTheme.typography.labelLarge)
                                globalConfig.settingsTemplates.forEach { (name, st) ->
                                    val selected = cfg.applySettingTemplates.contains(name)
                                    CheckRow(
                                        title = "${name.replace("\n", " ")} (${st.settingsList.size})",
                                        checked = selected,
                                        onCheckedChange = { on ->
                                            val next = LinkedHashSet(cfg.applySettingTemplates)
                                            if (on) next.add(name) else next.remove(name)
                                            cfg = cfg.copy(applySettingTemplates = next)
                                        },
                                    )
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Extra Settings (${cfg.extraSettings.settingsList.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { showAddSettingDialog = true }) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add")
                                }
                            }
                            cfg.extraSettings.settingsList.forEach { item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "[${item.database}] ${item.name} = ${item.value ?: "<null>"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(onClick = {
                                        val next = cfg.extraSettings.settingsList.filterNot { it == item }
                                        cfg = cfg.copy(extraSettings = AppHideSettingsTemplateModel(next))
                                    }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Remove", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Installer, Launch & Isolation
                item {
                    HmaCard(contentPadding = PaddingValues(4.dp)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Installer, Launch & Isolation", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                            SwitchRow(
                                title = "Spoof installation source",
                                summary = "Reports com.android.vending + Play Store signature for user apps",
                                checked = cfg.hideInstallationSource,
                                onCheckedChange = { cfg = cfg.copy(hideInstallationSource = it) },
                            )
                            if (cfg.hideInstallationSource) {
                                SwitchRow(
                                    title = "Spoof system app install source",
                                    summary = "Reports null / preload for system apps",
                                    checked = cfg.hideSystemInstallationSource,
                                    onCheckedChange = { cfg = cfg.copy(hideSystemInstallationSource = it) },
                                )
                                SwitchRow(
                                    title = "Exclude self from install source spoof",
                                    summary = "App sees its own genuine installer",
                                    checked = cfg.excludeTargetInstallationSource,
                                    onCheckedChange = { cfg = cfg.copy(excludeTargetInstallationSource = it) },
                                )
                            }
                            SwitchRow(
                                title = "Invert activity launch protection",
                                summary = "Flips the global activity/broadcast blocking flag for this app",
                                checked = cfg.invertActivityLaunchProtection,
                                onCheckedChange = { cfg = cfg.copy(invertActivityLaunchProtection = it) },
                            )
                            SwitchRow(
                                title = "Exclude from Vold storage isolation",
                                summary = "Skips FUSE Android/data isolation for this app",
                                checked = cfg.excludeVoldIsolation,
                                onCheckedChange = { cfg = cfg.copy(excludeVoldIsolation = it) },
                            )
                        }
                    }
                }

                // Restricted Zygote GIDs
                item {
                    HmaCard(contentPadding = PaddingValues(4.dp)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Restricted Zygote Permissions (GIDs)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                            AppHideClient.RESTRICTED_GIDS.forEach { gidMeta ->
                                val selected = cfg.restrictedZygotePermissions.contains(gidMeta.gid)
                                CheckRow(
                                    title = gidMeta.name,
                                    summary = gidMeta.description,
                                    checked = selected,
                                    onCheckedChange = { on ->
                                        val next = cfg.restrictedZygotePermissions.toMutableList()
                                        if (on && !next.contains(gidMeta.gid)) next.add(gidMeta.gid)
                                        if (!on) next.remove(gidMeta.gid)
                                        cfg = cfg.copy(restrictedZygotePermissions = next)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplatesTab(
    config: AppHideConfigModel,
    installedApps: List<AppListEntry>,
    onUpdateConfig: (AppHideConfigModel) -> Unit,
) {
    var showNewAppTemplate by remember { mutableStateOf(false) }
    var editingAppTemplateName by remember { mutableStateOf<String?>(null) }
    var showNewSettingsTemplate by remember { mutableStateOf(false) }
    var editingSettingsTemplateName by remember { mutableStateOf<String?>(null) }

    if (showNewAppTemplate) {
        var name by remember { mutableStateOf("") }
        var isWhitelist by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showNewAppTemplate = false },
            title = { Text("New App Template") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Template name") },
                        singleLine = true,
                    )
                    SwitchRow(
                        title = "Whitelist template",
                        summary = if (isWhitelist) "Apps allowed to remain visible" else "Apps to hide",
                        checked = isWhitelist,
                        onCheckedChange = { isWhitelist = it },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        val trimmed = name.trim()
                        val next = LinkedHashMap(config.templates)
                        next[trimmed] = AppHideTemplateModel(isWhitelist, emptySet())
                        showNewAppTemplate = false
                        editingAppTemplateName = trimmed
                        onUpdateConfig(config.copy(templates = next))
                    },
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewAppTemplate = false }) { Text("Cancel") }
            },
        )
    }

    editingAppTemplateName?.let { tplName ->
        val tpl = config.templates[tplName]
        if (tpl != null) {
            AppMultiPickerDialog(
                title = "$tplName (${if (tpl.isWhitelist) "Whitelist" else "Blacklist"})",
                installedApps = installedApps,
                initialSelection = tpl.appList,
                onDismiss = { editingAppTemplateName = null },
                onConfirm = { selected ->
                    val next = LinkedHashMap(config.templates)
                    if (selected.isEmpty()) next.remove(tplName)
                    else next[tplName] = tpl.copy(appList = selected)
                    onUpdateConfig(config.copy(templates = next))
                    editingAppTemplateName = null
                },
            )
        }
    }

    if (showNewSettingsTemplate) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewSettingsTemplate = false },
            title = { Text("New Settings Template") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Template name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        val trimmed = name.trim()
                        val next = LinkedHashMap(config.settingsTemplates)
                        next[trimmed] = AppHideSettingsTemplateModel(emptyList())
                        showNewSettingsTemplate = false
                        editingSettingsTemplateName = trimmed
                        onUpdateConfig(config.copy(settingsTemplates = next))
                    },
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewSettingsTemplate = false }) { Text("Cancel") }
            },
        )
    }

    editingSettingsTemplateName?.let { stName ->
        val st = config.settingsTemplates[stName] ?: AppHideSettingsTemplateModel()
        SettingsTemplateEditorDialog(
            name = stName,
            template = st,
            onDismiss = { editingSettingsTemplateName = null },
            onSave = { updated ->
                val next = LinkedHashMap(config.settingsTemplates)
                if (updated.settingsList.isEmpty()) next.remove(stName)
                else next[stName] = updated
                onUpdateConfig(config.copy(settingsTemplates = next))
                editingSettingsTemplateName = null
            },
        )
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(rememberNestedScrollInteropConnection()),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 12.dp,
            end = 16.dp,
            bottom = navBarBottom + 32.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "App Templates (${config.templates.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(onClick = { showNewAppTemplate = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }
            }
        }
        items(config.templates.entries.toList(), key = { "app:${it.key}" }) { (name, tpl) ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { editingAppTemplateName = name },
                shape = HmaCardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceBright),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            "${if (tpl.isWhitelist) "Whitelist" else "Blacklist"} · ${tpl.appList.size} packages",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = {
                        val next = LinkedHashMap(config.templates)
                        next.remove(name)
                        onUpdateConfig(config.copy(templates = next))
                    }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete")
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Settings Templates (${config.settingsTemplates.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(onClick = { showNewSettingsTemplate = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }
            }
        }
        items(config.settingsTemplates.entries.toList(), key = { "set:${it.key}" }) { (name, st) ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { editingSettingsTemplateName = name },
                shape = HmaCardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceBright),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            name.replace("\n", " "),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            "${st.settingsList.size} overrides",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = {
                        val next = LinkedHashMap(config.settingsTemplates)
                        next.remove(name)
                        onUpdateConfig(config.copy(settingsTemplates = next))
                    }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete")
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetsTab(
    config: AppHideConfigModel,
    presetPackages: Map<String, List<String>>,
    installedApps: List<AppListEntry>,
    onUpdateConfig: (AppHideConfigModel) -> Unit,
    onReloadPresets: () -> Unit,
) {
    var expandedPreset by remember { mutableStateOf<String?>(null) }
    var showIgnoredPicker by remember { mutableStateOf(false) }

    if (showIgnoredPicker) {
        AppMultiPickerDialog(
            title = "Ignored Packages for Presets",
            installedApps = installedApps,
            initialSelection = config.ignoredPackagesForPresets,
            onDismiss = { showIgnoredPicker = false },
            onConfirm = { selected ->
                onUpdateConfig(config.copy(ignoredPackagesForPresets = selected))
                showIgnoredPicker = false
            },
        )
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(rememberNestedScrollInteropConnection()),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 12.dp,
            end = 16.dp,
            bottom = navBarBottom + 32.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onReloadPresets,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Rescan APKs")
                }
                OutlinedButton(
                    onClick = { showIgnoredPicker = true },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Ignored (${config.ignoredPackagesForPresets.size})")
                }
            }
        }

        items(AppHideClient.APP_PRESETS, key = { it.id }) { preset ->
            val pkgs = presetPackages[preset.id].orEmpty()
            val expanded = expandedPreset == preset.id
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expandedPreset = if (expanded) null else preset.id },
                shape = HmaCardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceBright),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "${preset.label} (${pkgs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        preset.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (expanded && pkgs.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(6.dp))
                        Text(
                            pkgs.joinToString("\n"),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text(
                "Built-in Settings Presets",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        items(AppHideClient.SETTINGS_PRESETS, key = { "sp:${it.id}" }) { preset ->
            Card(
                shape = HmaCardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceBright),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(preset.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text(
                        preset.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatsTab(
    totalCount: Int,
    entries: List<AppHideFilterStatEntry>,
    installedApps: List<AppListEntry>,
    onRefresh: () -> Unit,
    onClear: () -> Unit,
) {
    val labelMap = remember(installedApps) { installedApps.associateBy { it.packageName } }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(rememberNestedScrollInteropConnection()),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = 12.dp,
            end = 16.dp,
            bottom = navBarBottom + 32.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Card(
                shape = HmaCardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceBright),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Total Filtered Queries: $totalCount",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            "${entries.size} active caller packages recorded",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                    }
                    IconButton(onClick = onClear) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Clear")
                    }
                }
            }
        }

        if (entries.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "No filtered queries recorded yet.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(entries, key = { it.packageName }) { stat ->
                val app = labelMap[stat.packageName]
                Card(
                shape = HmaCardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceBright),
                modifier = Modifier.fillMaxWidth(),
            ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIconOrPlaceholder(stat.packageName, app?.icon, APP_ICON_SIZE_LIST)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                app?.label ?: stat.packageName,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                stat.breakdown.entries.joinToString(" · ") { "${it.key}: ${it.value}" },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            stat.total.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    summary: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (!summary.isNullOrEmpty()) {
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        CheckCloseSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun CheckRow(
    title: String,
    summary: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (!summary.isNullOrEmpty()) {
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AppMultiPickerDialog(
    title: String,
    installedApps: List<AppListEntry>,
    initialSelection: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var manualPkg by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(initialSelection) }

    val filtered = remember(installedApps, selected, query) {
        val list = installedApps.filter {
            query.isBlank() ||
                it.label.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }.toMutableList()
        val installedSet = installedApps.mapTo(HashSet()) { it.packageName }
        for (pkg in selected) {
            if (pkg !in installedSet && (query.isBlank() || pkg.contains(query, ignoreCase = true))) {
                list.add(AppListEntry(pkg, "$pkg (uninstalled)", null, false, true))
            }
        }
        list.sortedWith(
            compareByDescending<AppListEntry> { selected.contains(it.packageName) }
                .thenBy { it.label.lowercase() }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$title (${selected.size})") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search installed apps") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = manualPkg,
                        onValueChange = { manualPkg = it },
                        placeholder = { Text("Add package ID manually") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        enabled = manualPkg.isNotBlank(),
                        onClick = {
                            selected = selected + manualPkg.trim()
                            manualPkg = ""
                        },
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add package")
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(filtered, key = { it.packageName }) { app ->
                        val isChecked = selected.contains(app.packageName)
                        CheckRow(
                            title = app.label,
                            summary = app.packageName,
                            checked = isChecked,
                            onCheckedChange = { on ->
                                selected = if (on) selected + app.packageName
                                else selected - app.packageName
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selected) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun AddSettingOverrideDialog(
    onDismiss: () -> Unit,
    onAdd: (AppHideReplacementItem) -> Unit,
) {
    var database by remember { mutableStateOf("global") }
    var name by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var isNullValue by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Setting Override") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("global", "secure", "system").forEach { db ->
                        FilterChip(
                            selected = database == db,
                            onClick = { database = db },
                            label = { Text(db) },
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Setting key (e.g. adb_enabled)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                CheckRow(
                    title = "Spoof as unset / null",
                    checked = isNullValue,
                    onCheckedChange = { isNullValue = it },
                )
                if (!isNullValue) {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        label = { Text("Spoofed value") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onAdd(
                        AppHideReplacementItem(
                            name = name.trim(),
                            value = if (isNullValue) null else value,
                            database = database,
                        )
                    )
                },
            ) { Text("Add") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun SettingsTemplateEditorDialog(
    name: String,
    template: AppHideSettingsTemplateModel,
    onDismiss: () -> Unit,
    onSave: (AppHideSettingsTemplateModel) -> Unit,
) {
    var itemsList by remember { mutableStateOf(template.settingsList) }
    var showAdd by remember { mutableStateOf(false) }

    if (showAdd) {
        AddSettingOverrideDialog(
            onDismiss = { showAdd = false },
            onAdd = { item ->
                itemsList = itemsList.filterNot {
                    it.name == item.name && it.database == item.database
                } + item
                showAdd = false
            },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(name.replace("\n", " ")) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(
                    onClick = { showAdd = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Override")
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                    items(itemsList) { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "[${item.database}] ${item.name} = ${item.value ?: "<null>"}",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { itemsList = itemsList.filterNot { it == item } }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(AppHideSettingsTemplateModel(itemsList)) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
