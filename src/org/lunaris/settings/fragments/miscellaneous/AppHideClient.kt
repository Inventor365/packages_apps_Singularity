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

package org.lunaris.settings.fragments.miscellaneous

import android.app.ActivityManager
import android.content.Context
import android.os.ParcelFileDescriptor
import android.util.Log
import com.android.settings.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

data class AppHideTemplateModel(
    val isWhitelist: Boolean = false,
    val appList: Set<String> = emptySet(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("isWhitelist", isWhitelist)
        put("appList", JSONArray(appList.toList()))
    }

    companion object {
        fun fromJson(obj: JSONObject): AppHideTemplateModel {
            val wl = obj.optBoolean("isWhitelist", false)
            val arr = obj.optJSONArray("appList")
            val apps = LinkedHashSet<String>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    if (!arr.isNull(i)) {
                        val s = arr.optString(i, "")
                        if (s.isNotEmpty()) apps.add(s)
                    }
                }
            }
            return AppHideTemplateModel(wl, apps)
        }
    }
}

data class AppHideReplacementItem(
    val name: String,
    val value: String?,
    val database: String = "global",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("value", value ?: JSONObject.NULL)
        put("database", database)
    }

    companion object {
        fun fromJson(obj: JSONObject): AppHideReplacementItem? {
            val name = obj.optString("name", "")
            if (name.isEmpty()) return null
            val value = if (obj.isNull("value")) null else obj.optString("value", null)
            val db = obj.optString("database", "global").ifEmpty { "global" }
            return AppHideReplacementItem(name, value, db)
        }
    }
}

data class AppHideSettingsTemplateModel(
    val settingsList: List<AppHideReplacementItem> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        val arr = JSONArray()
        settingsList.forEach { arr.put(it.toJson()) }
        put("settingsList", arr)
    }

    companion object {
        fun fromJson(obj: JSONObject?): AppHideSettingsTemplateModel {
            if (obj == null) return AppHideSettingsTemplateModel()
            val arr = obj.optJSONArray("settingsList") ?: return AppHideSettingsTemplateModel()
            val items = mutableListOf<AppHideReplacementItem>()
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { AppHideReplacementItem.fromJson(it) }?.let {
                    items.add(it)
                }
            }
            return AppHideSettingsTemplateModel(items)
        }
    }
}

data class AppHideHookItem(
    val className: String,
    val methodName: String,
    val argumentCount: Int = -1,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("className", className)
        put("methodName", methodName)
        put("argumentCount", argumentCount)
    }

    companion object {
        fun fromJson(obj: JSONObject) = AppHideHookItem(
            className = obj.optString("className", ""),
            methodName = obj.optString("methodName", ""),
            argumentCount = obj.optInt("argumentCount", -1),
        )
    }
}

data class AppHideAppConfigModel(
    val useWhitelist: Boolean = false,
    val excludeSystemApps: Boolean = true,
    val hideInstallationSource: Boolean = false,
    val hideSystemInstallationSource: Boolean = false,
    val excludeTargetInstallationSource: Boolean = false,
    val invertActivityLaunchProtection: Boolean = false,
    val excludeVoldIsolation: Boolean = false,
    val restrictedZygotePermissions: List<Int> = emptyList(),
    val applyTemplates: Set<String> = emptySet(),
    val applyPresets: Set<String> = emptySet(),
    val applySettingTemplates: Set<String> = emptySet(),
    val applySettingsPresets: Set<String> = emptySet(),
    val extraSettings: AppHideSettingsTemplateModel = AppHideSettingsTemplateModel(),
    val extraAppList: Set<String> = emptySet(),
    val extraOppositeAppList: Set<String> = emptySet(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("useWhitelist", useWhitelist)
        put("excludeSystemApps", excludeSystemApps)
        put("hideInstallationSource", hideInstallationSource)
        put("hideSystemInstallationSource", hideSystemInstallationSource)
        put("excludeTargetInstallationSource", excludeTargetInstallationSource)
        put("invertActivityLaunchProtection", invertActivityLaunchProtection)
        put("excludeVoldIsolation", excludeVoldIsolation)
        put("restrictedZygotePermissions", JSONArray(restrictedZygotePermissions))
        put("applyTemplates", JSONArray(applyTemplates.toList()))
        put("applyPresets", JSONArray(applyPresets.toList()))
        put("applySettingTemplates", JSONArray(applySettingTemplates.toList()))
        put("applySettingsPresets", JSONArray(applySettingsPresets.toList()))
        put("extraSettings", extraSettings.toJson())
        put("extraAppList", JSONArray(extraAppList.toList()))
        put("extraOppositeAppList", JSONArray(extraOppositeAppList.toList()))
    }

    companion object {
        fun fromJson(obj: JSONObject): AppHideAppConfigModel {
            val gids = mutableListOf<Int>()
            obj.optJSONArray("restrictedZygotePermissions")?.let { arr ->
                for (i in 0 until arr.length()) gids.add(arr.optInt(i))
            }
            return AppHideAppConfigModel(
                useWhitelist = obj.optBoolean("useWhitelist", false),
                excludeSystemApps = obj.optBoolean("excludeSystemApps", true),
                hideInstallationSource = obj.optBoolean("hideInstallationSource", false),
                hideSystemInstallationSource = obj.optBoolean("hideSystemInstallationSource", false),
                excludeTargetInstallationSource = obj.optBoolean("excludeTargetInstallationSource", false),
                invertActivityLaunchProtection = obj.optBoolean("invertActivityLaunchProtection", false),
                excludeVoldIsolation = obj.optBoolean("excludeVoldIsolation", false),
                restrictedZygotePermissions = gids,
                applyTemplates = readStringSet(obj.optJSONArray("applyTemplates")),
                applyPresets = readStringSet(obj.optJSONArray("applyPresets")),
                applySettingTemplates = readStringSet(obj.optJSONArray("applySettingTemplates")),
                applySettingsPresets = readStringSet(obj.optJSONArray("applySettingsPresets")),
                extraSettings = AppHideSettingsTemplateModel.fromJson(obj.optJSONObject("extraSettings")),
                extraAppList = readStringSet(obj.optJSONArray("extraAppList")),
                extraOppositeAppList = readStringSet(obj.optJSONArray("extraOppositeAppList")),
            )
        }
    }
}

data class AppHideConfigModel(
    val configVersion: Int = 95,
    val detailLog: Boolean = false,
    val errorOnlyLog: Boolean = false,
    val maxLogSize: Int = 512,
    val forceMountData: Boolean = true,
    val disableActivityLaunchProtection: Boolean = false,
    val altAppDataIsolation: Boolean = false,
    val altVoldAppDataIsolation: Boolean = false,
    val skipSystemAppDataIsolation: Boolean = true,
    val defaultConfig: AppHideAppConfigModel? = null,
    val ignoredPackagesForPresets: Set<String> = emptySet(),
    val unrestrictedCallers: Set<String> = emptySet(),
    val templates: Map<String, AppHideTemplateModel> = emptyMap(),
    val settingsTemplates: Map<String, AppHideSettingsTemplateModel> = emptyMap(),
    val disabledHooks: List<AppHideHookItem> = emptyList(),
    val scope: Map<String, AppHideAppConfigModel> = emptyMap(),
) {
    fun toJsonString(pretty: Boolean = false): String {
        val root = JSONObject().apply {
            put("configVersion", configVersion)
            put("detailLog", detailLog)
            put("errorOnlyLog", errorOnlyLog)
            put("maxLogSize", maxLogSize)
            put("forceMountData", forceMountData)
            put("disableActivityLaunchProtection", disableActivityLaunchProtection)
            put("altAppDataIsolation", altAppDataIsolation)
            put("altVoldAppDataIsolation", altVoldAppDataIsolation)
            put("skipSystemAppDataIsolation", skipSystemAppDataIsolation)
            put("defaultConfig", defaultConfig?.toJson() ?: JSONObject.NULL)
            put("ignoredPackagesForPresets", JSONArray(ignoredPackagesForPresets.toList()))
            if (unrestrictedCallers.isNotEmpty()) {
                put("unrestrictedCallers", JSONArray(unrestrictedCallers.toList()))
            }
            put("templates", JSONObject().apply {
                templates.forEach { (k, v) -> put(k, v.toJson()) }
            })
            put("settingsTemplates", JSONObject().apply {
                settingsTemplates.forEach { (k, v) -> put(k, v.toJson()) }
            })
            put("disabledHooks", JSONArray().apply {
                disabledHooks.forEach { put(it.toJson()) }
            })
            put("scope", JSONObject().apply {
                scope.forEach { (k, v) -> put(k, v.toJson()) }
            })
        }
        return if (pretty) root.toString(2) else root.toString()
    }

    companion object {
        fun parse(json: String): AppHideConfigModel {
            val root = JSONObject(json)
            val templates = LinkedHashMap<String, AppHideTemplateModel>()
            root.optJSONObject("templates")?.let { obj ->
                val it = obj.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    obj.optJSONObject(k)?.let { templates[k] = AppHideTemplateModel.fromJson(it) }
                }
            }
            val settingsTemplates = LinkedHashMap<String, AppHideSettingsTemplateModel>()
            root.optJSONObject("settingsTemplates")?.let { obj ->
                val it = obj.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    obj.optJSONObject(k)?.let {
                        settingsTemplates[k] = AppHideSettingsTemplateModel.fromJson(it)
                    }
                }
            }
            val disabledHooks = mutableListOf<AppHideHookItem>()
            root.optJSONArray("disabledHooks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { disabledHooks.add(AppHideHookItem.fromJson(it)) }
                }
            }
            val scope = LinkedHashMap<String, AppHideAppConfigModel>()
            root.optJSONObject("scope")?.let { obj ->
                val it = obj.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    obj.optJSONObject(k)?.let { scope[k] = AppHideAppConfigModel.fromJson(it) }
                }
            }
            val defCfg = if (root.isNull("defaultConfig")) {
                null
            } else {
                root.optJSONObject("defaultConfig")?.let { AppHideAppConfigModel.fromJson(it) }
            }
            return AppHideConfigModel(
                configVersion = root.optInt("configVersion", 95),
                detailLog = root.optBoolean("detailLog", false),
                errorOnlyLog = root.optBoolean("errorOnlyLog", false),
                maxLogSize = root.optInt("maxLogSize", 512),
                forceMountData = root.optBoolean("forceMountData", true),
                disableActivityLaunchProtection =
                    root.optBoolean("disableActivityLaunchProtection", false),
                altAppDataIsolation = root.optBoolean("altAppDataIsolation", false),
                altVoldAppDataIsolation = root.optBoolean("altVoldAppDataIsolation", false),
                skipSystemAppDataIsolation = root.optBoolean("skipSystemAppDataIsolation", true),
                defaultConfig = defCfg,
                ignoredPackagesForPresets =
                    readStringSet(root.optJSONArray("ignoredPackagesForPresets")),
                unrestrictedCallers =
                    readStringSet(root.optJSONArray("unrestrictedCallers")),
                templates = templates,
                settingsTemplates = settingsTemplates,
                disabledHooks = disabledHooks,
                scope = scope,
            )
        }
    }
}

private fun readStringSet(arr: JSONArray?): Set<String> {
    if (arr == null) return emptySet()
    val out = LinkedHashSet<String>()
    for (i in 0 until arr.length()) {
        if (!arr.isNull(i)) {
            val s = arr.optString(i, "")
            if (s.isNotEmpty()) out.add(s)
        }
    }
    return out
}

data class AppHideStatusModel(
    val enabled: Boolean = true,
    val configVersion: Int = 95,
    val scopedCount: Int = 0,
    val templateCount: Int = 0,
    val settingsTemplateCount: Int = 0,
    val totalFilterCount: Int = 0,
    val appDataIsolationProp: Boolean = true,
    val voldAppDataIsolationProp: Boolean = false,
    val fuseEnabled: Boolean = true,
)

data class AppHideFilterStatEntry(
    val packageName: String,
    val total: Int,
    val breakdown: Map<String, Int>,
)

data class PresetMeta(
    val id: String,
    val label: String,
    val description: String,
)

data class GidMeta(
    val gid: Int,
    val name: String,
    val description: String,
)

object AppHideClient {
    private const val TAG = "AppHideClient"
    const val MASTER_ENABLED_KEY = "spoof_apphide_enabled"

    val APP_PRESETS = listOf(
        PresetMeta("root_apps", "Root Apps", "Root managers, kernel managers, Superuser APKs & native root libs"),
        PresetMeta("xposed", "Xposed / LSPosed Modules", "APKs containing xposed_init or META-INF/xposed/module.prop"),
        PresetMeta("sus_apps", "Suspicious Tools", "MT Manager, Termux, ZArchiver, MiXplorer, APK editors, remote desktop"),
        PresetMeta("detector_apps", "Detector Apps", "Native Detector, Applist Detector, Duck Detector, Integrity checkers"),
        PresetMeta("shizuku_dhizuku", "Shizuku / Dhizuku", "Shizuku & Dhizuku managers and manifest providers"),
        PresetMeta("custom_rom", "Custom ROM Packages", "LineageOS, Lunaris, Axion, Evolution, OmniROM & ROM overlays"),
        PresetMeta("accessibility_apps", "Accessibility Apps", "Non-system apps declaring BIND_ACCESSIBILITY_SERVICE"),
    )

    val SETTINGS_PRESETS = listOf(
        PresetMeta("dev_options", "Developer Options & ADB", "adb_enabled=0, adb_wifi_enabled=0, development_settings_enabled=0, hidden_api_policy=null, allow_mock_location=0"),
        PresetMeta("accessibility", "Accessibility Services", "Hides enabled/installed accessibility services & reports accessibility disabled"),
        PresetMeta("input_method", "Input Method (IME)", "Spoofs active/enabled keyboard to Gboard (or custom default_input_method) & clears subtypes"),
    )

    val RESTRICTED_GIDS = listOf(
        GidMeta(1032, "PACKAGE_INFO (1032)", "Blocks direct reads of /data/system/packages.list"),
        GidMeta(3009, "APP_ZYGOTE / READPROC (3009)", "Strips READPROC & promotes isolated services to App Zygote"),
        GidMeta(1015, "SDCARD_RW (1015)", "Removes legacy external storage write GID"),
        GidMeta(1023, "MEDIA_RW (1023)", "Removes internal media storage write GID"),
        GidMeta(1077, "EXTERNAL_STORAGE (1077)", "Removes external/OTG storage GID"),
        GidMeta(1078, "EXT_DATA_RW (1078)", "Removes app-private external data GID"),
        GidMeta(1079, "EXT_OBB_RW (1079)", "Removes app-private OBB GID"),
        GidMeta(3003, "INET (3003)", "Removes network socket creation GID"),
        GidMeta(9997, "SHARED_USER (9997)", "Removes shared profile GID"),
    )

    /**
     * Returns human-readable names of presets and blacklist templates that hide [targetPkg]
     * from other scoped apps (independent of whether [targetPkg] itself has HMA enabled).
     */
    fun hidingSourcesForTarget(
        targetPkg: String,
        config: AppHideConfigModel,
        presetPackages: Map<String, List<String>>,
    ): List<String> {
        val sources = ArrayList<String>()
        if (!config.ignoredPackagesForPresets.contains(targetPkg)) {
            for (preset in APP_PRESETS) {
                val pkgs = presetPackages[preset.id]
                if (pkgs != null && pkgs.contains(targetPkg)) {
                    sources.add(preset.label)
                }
            }
        }
        for ((name, tpl) in config.templates) {
            if (!tpl.isWhitelist && tpl.appList.contains(targetPkg)) {
                sources.add(name)
            }
        }
        return sources
    }

    suspend fun readConfig(): AppHideConfigModel = withContext(Dispatchers.IO) {
        try {
            val pfd = ActivityManager.getService().readAppHideConfigFd()
                ?: return@withContext AppHideConfigModel()
            ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
                val bos = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var n: Int
                while (input.read(buf).also { n = it } >= 0) {
                    bos.write(buf, 0, n)
                }
                val json = bos.toString(StandardCharsets.UTF_8.name())
                if (json.isBlank()) AppHideConfigModel() else AppHideConfigModel.parse(json)
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed reading AppHide config", t)
            AppHideConfigModel()
        }
    }

    suspend fun writeConfig(config: AppHideConfigModel): Boolean =
        writeRawConfigJson(config.toJsonString())

    suspend fun writeRawConfigJson(json: String): Boolean = withContext(Dispatchers.IO) {
        try {
            // Validate JSON before sending to system_server
            AppHideConfigModel.parse(json)
            val pipe = ParcelFileDescriptor.createPipe()
            val readEnd = pipe[0]
            val writeEnd = pipe[1]
            val bytes = json.toByteArray(StandardCharsets.UTF_8)
            val writerThread = Thread {
                try {
                    ParcelFileDescriptor.AutoCloseOutputStream(writeEnd).use { os ->
                        os.write(bytes)
                        os.flush()
                    }
                } catch (e: Throwable) {
                    Log.w(TAG, "Error writing config pipe", e)
                }
            }
            writerThread.start()
            val ok = try {
                ActivityManager.getService().writeAppHideConfigFd(readEnd)
            } finally {
                try { readEnd.close() } catch (_: Throwable) {}
            }
            writerThread.join(5000)
            ok
        } catch (t: Throwable) {
            Log.e(TAG, "Failed writing AppHide config", t)
            false
        }
    }

    suspend fun getStatus(): AppHideStatusModel = withContext(Dispatchers.IO) {
        try {
            val b = ActivityManager.getService().appHideStatus ?: return@withContext AppHideStatusModel()
            AppHideStatusModel(
                enabled = b.getBoolean("enabled", true),
                configVersion = b.getInt("configVersion", 95),
                scopedCount = b.getInt("scopedCount", 0),
                templateCount = b.getInt("templateCount", 0),
                settingsTemplateCount = b.getInt("settingsTemplateCount", 0),
                totalFilterCount = b.getInt("totalFilterCount", 0),
                appDataIsolationProp = b.getBoolean("appDataIsolationProp", true),
                voldAppDataIsolationProp = b.getBoolean("voldAppDataIsolationProp", false),
                fuseEnabled = b.getBoolean("fuseEnabled", true),
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Failed reading AppHide status", t)
            AppHideStatusModel()
        }
    }

    suspend fun getFilterStats(): Pair<Int, List<AppHideFilterStatEntry>> = withContext(Dispatchers.IO) {
        try {
            val raw = ActivityManager.getService().appHideFilterStats ?: "{}"
            val root = JSONObject(raw)
            val total = root.optInt("totalCount", 0)
            val fc = root.optJSONObject("filterCounts")
            val entries = mutableListOf<AppHideFilterStatEntry>()
            if (fc != null) {
                val it = fc.keys()
                while (it.hasNext()) {
                    val pkg = it.next()
                    val inner = fc.optJSONObject(pkg) ?: continue
                    val map = LinkedHashMap<String, Int>()
                    var pkgTotal = 0
                    val tit = inner.keys()
                    while (tit.hasNext()) {
                        val type = tit.next()
                        val c = inner.optInt(type, 0)
                        if (c > 0) {
                            map[type] = c
                            pkgTotal += c
                        }
                    }
                    if (pkgTotal > 0) {
                        entries.add(AppHideFilterStatEntry(pkg, pkgTotal, map))
                    }
                }
            }
            entries.sortByDescending { it.total }
            total to entries
        } catch (t: Throwable) {
            Log.e(TAG, "Failed reading filter stats", t)
            0 to emptyList()
        }
    }

    suspend fun clearFilterStats() = withContext(Dispatchers.IO) {
        try {
            ActivityManager.getService().clearAppHideFilterStats()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed clearing filter stats", t)
        }
    }

    suspend fun getPresetPackages(presetName: String): List<String> = withContext(Dispatchers.IO) {
        try {
            ActivityManager.getService().getAppHidePresetPackages(presetName) ?: emptyList()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed reading preset packages for $presetName", t)
            emptyList()
        }
    }

    suspend fun reloadPresets() = withContext(Dispatchers.IO) {
        try {
            ActivityManager.getService().reloadAppHidePresets()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed reloading presets", t)
        }
    }

    suspend fun loadBuiltInMeowPreset(context: Context): AppHideConfigModel =
        withContext(Dispatchers.IO) {
            val json = context.resources.openRawResource(R.raw.hma_meow_preset)
                .bufferedReader(StandardCharsets.UTF_8)
                .use { it.readText() }
            AppHideConfigModel.parse(json)
        }
}
