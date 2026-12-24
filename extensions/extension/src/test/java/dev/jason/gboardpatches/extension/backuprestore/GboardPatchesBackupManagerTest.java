package dev.jason.gboardpatches.extension.backuprestore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@RunWith(RobolectricTestRunner.class)
public final class GboardPatchesBackupManagerTest {
    @Test
    public void roundTripPreservesEverySharedPreferencesTypeAndReplacesStores() {
        Map<String, SharedPreferences> stores = stores();
        SharedPreferences core = stores.get("gboard_patches_settings");
        core.edit()
                .putBoolean("boolean", true)
                .putInt("int", Integer.MIN_VALUE)
                .putLong("long", 9_007_199_254_740_993L)
                .putFloat("negative_zero", Float.intBitsToFloat(0x80000000))
                .putFloat("nan", Float.intBitsToFloat(0x7fc01234))
                .putString("string", "密碼\n\"token\"\\JavaScript")
                .putStringSet("set", Set.of("注音", "emoji"))
                .commit();

        String exported = GboardPatchesBackupManager.exportBackup(stores);
        core.edit().clear().putString("target_only", "remove me").commit();
        GboardPatchesBackupManager.RestoreResult result =
                GboardPatchesBackupManager.restoreBackup(stores, exported);

        assertTrue(result.isSuccess());
        assertEquals(GboardPatchesBackupManager.physicalStoreNames().size(),
                result.getRestoredStoreCount());
        assertEquals(7, result.getRestoredEntryCount());
        assertTrue(core.getBoolean("boolean", false));
        assertEquals(Integer.MIN_VALUE, core.getInt("int", 0));
        assertEquals(9_007_199_254_740_993L, core.getLong("long", 0L));
        assertEquals(0x80000000,
                Float.floatToRawIntBits(core.getFloat("negative_zero", 0f)));
        assertEquals(0x7fc01234, Float.floatToRawIntBits(core.getFloat("nan", 0f)));
        assertEquals("密碼\n\"token\"\\JavaScript", core.getString("string", null));
        assertEquals(Set.of("注音", "emoji"), core.getStringSet("set", Set.of()));
        assertFalse(core.contains("target_only"));
    }

    @Test
    public void selectedModulesCanBeRestoredWithoutTouchingUnselectedStores() {
        Map<String, SharedPreferences> stores = stores();
        SharedPreferences clipboard = stores.get("gboard_clipboard");
        SharedPreferences symbolFooter = stores.get("gboard_symbol_footer_order");
        clipboard.edit().putBoolean("pref_clipboard_show_sensitive_content", true).commit();
        symbolFooter.edit()
                .putString("pref_symbol_footer_order", "emoji,sticker,gif")
                .putInt("pref_symbol_footer_version", 2)
                .commit();
        String exported = GboardPatchesBackupManager.exportBackup(stores);

        clipboard.edit().clear().putString("current", "replace").commit();
        symbolFooter.edit().clear().putString("current", "replace").commit();
        SharedPreferences core = stores.get("gboard_patches_settings");
        core.edit().putString("current", "leave alone").commit();
        GboardPatchesBackupManager.RestoreResult result =
                GboardPatchesBackupManager.restoreBackup(stores, exported, Set.of(
                        "gboard-patches.clipboard",
                        "gboard-patches.symbol-footer"));

        assertTrue(result.isSuccess());
        assertTrue(clipboard.getBoolean("pref_clipboard_show_sensitive_content", false));
        assertEquals("emoji,sticker,gif",
                symbolFooter.getString("pref_symbol_footer_order", null));
        assertEquals(2, symbolFooter.getInt("pref_symbol_footer_version", 0));
        assertEquals(Map.of("current", "leave alone"), core.getAll());
    }

    @Test
    public void restorePreviewReportsAddedChangedRemovedAndUnchangedKeys() {
        Map<String, SharedPreferences> stores = stores();
        SharedPreferences core = stores.get("gboard_patches_settings");
        core.edit()
                .putString("added", "from backup")
                .putString("changed", "backup value")
                .putString("same", "same value")
                .commit();
        String exported = GboardPatchesBackupManager.exportBackup(stores);
        core.edit().clear()
                .putString("changed", "current value")
                .putString("removed", "current only")
                .putString("same", "same value")
                .commit();

        GboardPatchesBackupManager.RestorePreview preview =
                GboardPatchesBackupManager.inspectRestore(stores, exported,
                        Set.of("gboard-patches.core"));
        Map<String, GboardPatchesBackupManager.ChangeStatus> changes = new HashMap<>();
        for (GboardPatchesBackupManager.KeyChange key : preview.getModules().get(0).getKeys()) {
            changes.put(key.getKey(), key.getStatus());
        }

        assertEquals(1, preview.getModules().size());
        assertEquals(GboardPatchesBackupManager.ChangeStatus.ADDED, changes.get("added"));
        assertEquals(GboardPatchesBackupManager.ChangeStatus.CHANGED, changes.get("changed"));
        assertEquals(GboardPatchesBackupManager.ChangeStatus.REMOVED, changes.get("removed"));
        assertEquals(GboardPatchesBackupManager.ChangeStatus.UNCHANGED, changes.get("same"));
        assertEquals(1, preview.getAddedCount());
        assertEquals(1, preview.getChangedCount());
        assertEquals(1, preview.getRemovedCount());
        assertEquals(1, preview.getUnchangedCount());
    }

    @Test
    public void failedCommitRestoresOnlyFailedModuleAndContinues() {
        Map<String, SharedPreferences> stores = stores();
        for (SharedPreferences preferences : stores.values()) {
            preferences.edit().putString("backup", "restore me").commit();
        }
        String exported = GboardPatchesBackupManager.exportBackup(stores);
        for (SharedPreferences preferences : stores.values()) {
            preferences.edit().clear().putString("current", "keep on failure").commit();
        }
        String failingName = GboardPatchesBackupManager.physicalStoreNames().get(2);
        ((MemoryPreferences) stores.get(failingName)).failNextCommit = true;

        GboardPatchesBackupManager.RestoreResult result =
                GboardPatchesBackupManager.restoreBackup(stores, exported);

        assertFalse(result.isSuccess());
        assertTrue(result.isPartialSuccess());
        assertEquals(stores.size() - 1, result.getRestoredStoreCount());
        assertEquals(1, result.getFailedModuleCount());
        for (Map.Entry<String, SharedPreferences> entry : stores.entrySet()) {
            assertEquals(entry.getKey().equals(failingName)
                            ? Map.of("current", "keep on failure")
                            : Map.of("backup", "restore me"),
                    entry.getValue().getAll());
        }
        assertEquals(GboardPatchesBackupManager.ModuleStatus.PREVIOUS_VALUES_RESTORED,
                result.getModules().get(2).getStatus());
    }

    @Test
    public void moduleCatalogUsesStableIdsAndEnglishDisplayNames() {
        GboardPatchesBackupManager.BackupPlan plan =
                GboardPatchesBackupManager.inspectBackup(
                        GboardPatchesBackupManager.exportBackup(stores()));
        Set<String> ids = new HashSet<>();

        assertEquals(16, plan.getModules().size());
        for (GboardPatchesBackupManager.ModulePlan module : plan.getModules()) {
            assertTrue(ids.add(module.getModuleId()));
            assertTrue(module.getModuleName().chars().allMatch(character -> character < 128));
        }
    }

    @Test
    public void partialFilesNeverDeleteOmittedKeysEvenWithFullReplace() {
        var stores = stores();
        var core = stores.get("gboard_patches_settings");
        core.edit().putBoolean("pref_liquid_glass_enabled", true)
                .putString("pref_spacebar_search_browser", "source.browser")
                .putStringSet("pref_spacebar_hidden_browsers", Set.of("one", "two")).commit();
        String snapshot = GboardPatchesBackupManager.exportBackup(stores);
        String id = "gboard-patches.core";
        String manual = GboardPatchesBackupManager.exportSelection(snapshot,
                Map.of(id, Set.of("pref_liquid_glass_enabled")));
        assertFalse(manual.contains("source.browser"));
        assertFalse(manual.contains("pref_spacebar_hidden_browsers"));
        assertEquals(Set.of(id), GboardPatchesBackupManager.inspectBackup(manual).getModuleIds());
        core.edit().putBoolean("pref_liquid_glass_enabled", false)
                .putString("pref_spacebar_search_browser", "other.browser").putInt("new", 2).commit();
        var mode = GboardPatchesBackupManager.RestoreMode.REPLACE;
        var preview = GboardPatchesBackupManager.inspectRestore(stores, manual, Set.of(id), mode);
        assertEquals(1, preview.getDifferenceCount());
        assertEquals(0, preview.getRemovedCount());
        var result = GboardPatchesBackupManager.restoreBackup(stores, manual, Set.of(id), mode);
        assertTrue(result.isSuccess());
        assertTrue(core.getBoolean("pref_liquid_glass_enabled", false));
        assertEquals("other.browser", core.getString("pref_spacebar_search_browser", null));
        assertEquals(2, core.getInt("new", 0));
    }

    @Test
    public void partialRestoreFromFullBackupOnlyAppliesReviewedKeys() {
        var stores = stores();
        var core = stores.get("gboard_patches_settings");
        core.edit().putInt("selected", 5).putInt("unchecked", 9)
                .putString("api_key", "private-value").commit();
        String full = GboardPatchesBackupManager.exportBackup(stores);
        assertFalse(full.contains("private-value"));
        core.edit().putInt("selected", 4).putInt("unchecked", 3)
                .putInt("keep", 2).putInt("remove", 1).commit();
        String id = "gboard-patches.core";
        var scope = Map.of(id, Set.of("selected", "remove"));
        var mode = GboardPatchesBackupManager.RestoreMode.REPLACE;
        var result = GboardPatchesBackupManager.restoreBackup(stores, full, Set.of(id), mode, scope);
        assertTrue(result.isSuccess());
        assertEquals(5, core.getInt("selected", 0));
        assertEquals(3, core.getInt("unchecked", 0));
        assertEquals(2, core.getInt("keep", 0));
        assertFalse(core.contains("remove"));
        assertEquals("private-value", core.getString("api_key", null));
    }

    @Test
    public void fullBackupIncludesDedicatedStoresAndExcludesCredentials() {
        var stores = stores();
        stores.get("gboard_text_shortcuts").edit().putString("pref_text_shortcuts_entries", "[]").commit();
        stores.get("gboard_manual_incognito").edit().putBoolean("enabled", true).commit();
        stores.get("gboard_ocr_settings").edit().putString("pref_ocr_engine", "latin").commit();
        stores.get("gboard_typing_stats").edit().putBoolean("pref_typing_stats_enabled", true).commit();
        var core = stores.get("gboard_patches_settings");
        core.edit().putString("access_token", "sensitive").putString("password", "sensitive")
                .putString("pref_spacebar_search_browser", "browser")
                .putStringSet("pref_spacebar_hidden_browsers", Set.of("hidden")).commit();
        String full = GboardPatchesBackupManager.exportBackup(stores);
        assertFalse(full.contains("sensitive"));
        assertTrue(full.contains("pref_text_shortcuts_entries"));
        assertTrue(full.contains("pref_ocr_engine"));
        assertTrue(full.contains("pref_typing_stats_enabled"));
        assertTrue(full.contains("pref_spacebar_search_browser"));
        assertTrue(full.contains("pref_spacebar_hidden_browsers"));
        assertTrue(full.contains("gboard-patches.manual-incognito"));
    }

    @Test
    public void earlierCompleteBackupWithOnlyCoreEffectsRemainsReadable() throws Exception {
        var stores = stores();
        var source = new org.json.JSONObject(GboardPatchesBackupManager.exportBackup(stores));
        var section = source.getJSONObject("sections").getJSONObject("gboardPatches");
        var core = section.getJSONArray("modules").getJSONObject(0);
        core.getJSONObject("entries").put("pref_key_effects_palette",
                new org.json.JSONObject().put("type", "int").put("value", "4"));
        section.put("modules", new org.json.JSONArray().put(core));
        var ids = GboardPatchesBackupManager.inspectBackup(source.toString()).getModuleIds();
        assertTrue(ids.contains("gboard-patches.key-effects"));
        var result = GboardPatchesBackupManager.restoreBackup(stores, source.toString(), ids);
        assertTrue(result.isSuccess());
        assertEquals(4, stores.get(GboardKeyEffectsBackupBridge.MIRROR_PREF_FILE)
                .getInt("pref_key_effects_palette", 0));
    }

    @Test
    public void partialEffectRestoreDoesNotReplaceSiblingPreferences() {
        var context = org.robolectric.RuntimeEnvironment.getApplication();
        var core = dev.jason.gboardpatches.extension.settings.GboardPatchesSettings.preferences(context);
        core.edit().clear().putInt("pref_key_effects_palette", 1)
                .putInt("pref_custom_key_sounds_volume", 40).commit();
        String id = "gboard-patches.key-effects";
        String manual = GboardPatchesBackupManager.exportSelection(
                GboardPatchesBackupManager.exportBackup(context),
                Map.of(id, Set.of("pref_key_effects_palette")));
        core.edit().putInt("pref_key_effects_palette", 9)
                .putInt("pref_custom_key_sounds_volume", 95).commit();
        var result = GboardPatchesBackupManager.restoreBackup(context, manual, Set.of(id),
                GboardPatchesBackupManager.RestoreMode.REPLACE);
        assertTrue(result.areMirrorsSynchronized());
        assertEquals(1, core.getInt("pref_key_effects_palette", 0));
        assertEquals(95, core.getInt("pref_custom_key_sounds_volume", 0));
    }

    private static Map<String, SharedPreferences> stores() {
        Map<String, SharedPreferences> stores = new LinkedHashMap<>();
        for (String name : GboardPatchesBackupManager.physicalStoreNames()) {
            stores.put(name, new MemoryPreferences());
        }
        return stores;
    }

    private static final class MemoryPreferences implements SharedPreferences {
        private final Map<String, Object> values = new HashMap<>();
        private boolean failNextCommit;

        @Override
        public Map<String, ?> getAll() {
            return new HashMap<>(values);
        }

        @Override
        public String getString(String key, String defaultValue) {
            Object value = values.get(key);
            return value instanceof String stringValue ? stringValue : defaultValue;
        }

        @Override
        @SuppressWarnings("unchecked")
        public Set<String> getStringSet(String key, Set<String> defaultValues) {
            Object value = values.get(key);
            return value instanceof Set<?> ? new HashSet<>((Set<String>) value) : defaultValues;
        }

        @Override
        public int getInt(String key, int defaultValue) {
            Object value = values.get(key);
            return value instanceof Integer intValue ? intValue : defaultValue;
        }

        @Override
        public long getLong(String key, long defaultValue) {
            Object value = values.get(key);
            return value instanceof Long longValue ? longValue : defaultValue;
        }

        @Override
        public float getFloat(String key, float defaultValue) {
            Object value = values.get(key);
            return value instanceof Float floatValue ? floatValue : defaultValue;
        }

        @Override
        public boolean getBoolean(String key, boolean defaultValue) {
            Object value = values.get(key);
            return value instanceof Boolean booleanValue ? booleanValue : defaultValue;
        }

        @Override
        public boolean contains(String key) {
            return values.containsKey(key);
        }

        @Override
        public Editor edit() {
            return new MemoryEditor();
        }

        @Override
        public void registerOnSharedPreferenceChangeListener(
                OnSharedPreferenceChangeListener listener) {
        }

        @Override
        public void unregisterOnSharedPreferenceChangeListener(
                OnSharedPreferenceChangeListener listener) {
        }

        private final class MemoryEditor implements Editor {
            private final Map<String, Object> pending = new HashMap<>();
            private final Set<String> removals = new HashSet<>();
            private boolean clear;

            @Override
            public Editor putString(String key, String value) {
                pending.put(key, value);
                return this;
            }

            @Override
            public Editor putStringSet(String key, Set<String> value) {
                pending.put(key, new HashSet<>(value));
                return this;
            }

            @Override
            public Editor putInt(String key, int value) {
                pending.put(key, value);
                return this;
            }

            @Override
            public Editor putLong(String key, long value) {
                pending.put(key, value);
                return this;
            }

            @Override
            public Editor putFloat(String key, float value) {
                pending.put(key, value);
                return this;
            }

            @Override
            public Editor putBoolean(String key, boolean value) {
                pending.put(key, value);
                return this;
            }

            @Override
            public Editor remove(String key) {
                removals.add(key);
                return this;
            }

            @Override
            public Editor clear() {
                clear = true;
                return this;
            }

            @Override
            public boolean commit() {
                if (failNextCommit) {
                    failNextCommit = false;
                    return false;
                }
                applyChanges();
                return true;
            }

            @Override
            public void apply() {
                applyChanges();
            }

            private void applyChanges() {
                if (clear) {
                    values.clear();
                }
                for (String key : removals) {
                    values.remove(key);
                }
                values.putAll(pending);
            }
        }
    }
}
