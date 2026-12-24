package dev.jason.gboardpatches.extension.backuprestore;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;
import java.util.Locale;
import java.util.Set;

import dev.jason.gboardpatches.extension.R;
import dev.jason.gboardpatches.extension.settings.GboardSettingsText;

/** Difference review for the selected backup modules. */
final class GboardPatchesRestorePreviewFeature
        extends GboardBackupSelectionFeature {
    private static final int MAX_VALUE_CHARS = 72;
    private static final Map<String, Integer> KEY_TITLE_RES = new HashMap<>();
    static {
        KEY_TITLE_RES.put("pref_liquid_glass_enabled", R.string.gboard_patches_liquid_glass_enabled_title);
        KEY_TITLE_RES.put("pref_key_effects_master_enabled", R.string.gboard_patches_key_effects_enable_title);
        KEY_TITLE_RES.put("pref_spacebar_search_browser", R.string.gboard_patches_spacebar_browser_title);
        KEY_TITLE_RES.put("pref_spacebar_long_press_action", R.string.gboard_patches_spacebar_long_press_title);
        KEY_TITLE_RES.put("pref_editing_access_points_select_all_when_unselected", R.string.gboard_patches_long_press_quick_actions_select_all_title);
        KEY_TITLE_RES.put("pref_force_split_keyboard_enabled", R.string.gboard_patches_split_keyboard_toggle_title);
        KEY_TITLE_RES.put("pref_frosted_glass_enabled", R.string.gboard_patches_frosted_glass_enabled_title);
        KEY_TITLE_RES.put("pref_frosted_glass_body_alpha", R.string.gboard_patches_frosted_glass_transparency_title);
        KEY_TITLE_RES.put("pref_frosted_glass_custom_opacity", R.string.gboard_patches_frosted_glass_opacity_title);
        KEY_TITLE_RES.put("pref_frosted_glass_header_alpha", R.string.gboard_patches_frosted_glass_transparency_title);
        KEY_TITLE_RES.put("pref_frosted_glass_key_custom_opacity", R.string.gboard_patches_frosted_glass_key_opacity_title);
        KEY_TITLE_RES.put("pref_frosted_glass_keytop_alpha", R.string.gboard_patches_frosted_glass_key_transparency_title);
        KEY_TITLE_RES.put("pref_frosted_glass_seamless_nav_bar", R.string.gboard_patches_frosted_glass_seamless_nav_bar_title);
        KEY_TITLE_RES.put("pref_highlight_new_settings_days", R.string.gboard_patches_highlight_new_settings_title);
        KEY_TITLE_RES.put("pref_key_effects_enabled", R.string.gboard_patches_key_effects_enable_title);
        KEY_TITLE_RES.put("pref_key_effects_mode", R.string.gboard_patches_key_effects_mode_title);
        KEY_TITLE_RES.put("pref_key_effects_palette", R.string.gboard_patches_key_effects_palette_title);
        KEY_TITLE_RES.put("pref_key_effects_intensity", R.string.gboard_patches_key_effects_intensity_title);
        KEY_TITLE_RES.put("pref_key_effects_key_color_mode", R.string.gboard_patches_key_effects_keycolor_title);
        KEY_TITLE_RES.put("pref_key_effects_key_motion", R.string.gboard_patches_key_effects_motion_title);
        KEY_TITLE_RES.put("pref_key_effects_suggestion_motion", R.string.gboard_patches_key_effects_motion_suggestions_title);
        KEY_TITLE_RES.put("pref_long_press_quick_actions_enabled", R.string.gboard_patches_long_press_quick_actions_enabled_title);
        KEY_TITLE_RES.put("pref_long_press_quick_actions_disable_enter_one_handed", R.string.gboard_patches_long_press_quick_actions_disable_enter_one_handed_title);
        KEY_TITLE_RES.put("pref_long_press_quick_actions_select_all_when_unselected", R.string.gboard_patches_long_press_quick_actions_select_all_title);
        KEY_TITLE_RES.put("pref_rounded_keyboard_enabled", R.string.gboard_patches_rounded_keyboard_enabled_title);
        KEY_TITLE_RES.put("pref_rounded_keyboard_mode", R.string.gboard_patches_rounded_keyboard_mode_title);
        KEY_TITLE_RES.put("pref_rounded_keyboard_panel_top_radius_dp", R.string.gboard_patches_rounded_keyboard_top_radius_title);
        KEY_TITLE_RES.put("pref_rounded_keyboard_panel_bottom_radius_dp", R.string.gboard_patches_rounded_keyboard_bottom_radius_title);
        KEY_TITLE_RES.put("pref_clipboard_backspace_button", R.string.gboard_patches_clipboard_backspace_button_title);
        KEY_TITLE_RES.put("pref_text_shortcuts_entries", R.string.gboard_text_shortcuts_title);
        KEY_TITLE_RES.put("pref_text_shortcuts_mode", R.string.gboard_text_shortcuts_mode_title);
        KEY_TITLE_RES.put("pref_typing_stats_enabled", R.string.gboard_patches_typing_stats_enable_title);
        KEY_TITLE_RES.put("pref_autofill_toolbar_enabled", R.string.gboard_patches_autofill_title);
        KEY_TITLE_RES.put("access_points_showing_order", R.string.gboard_backup_key_access_points_order);
        KEY_TITLE_RES.put("enabled_ime_language_tags", R.string.gboard_backup_key_enabled_languages);
        KEY_TITLE_RES.put("enabled_input_method_entries", R.string.gboard_backup_key_enabled_layouts);
        KEY_TITLE_RES.put("enable_auto_capitalization", R.string.gboard_backup_key_auto_cap);
        KEY_TITLE_RES.put("pref_key_auto_correction", R.string.gboard_backup_key_auto_correction);
        KEY_TITLE_RES.put("enable_gesture_input", R.string.gboard_backup_key_gesture_input);
        KEY_TITLE_RES.put("pref_gesture_preview_trail", R.string.gboard_backup_key_gesture_trail);
        KEY_TITLE_RES.put("enable_vibrate_on_keypress", R.string.gboard_backup_key_vibrate_keypress);
        KEY_TITLE_RES.put("vibration_duration", R.string.gboard_backup_key_vibration_duration);
        KEY_TITLE_RES.put("sound_volume", R.string.gboard_backup_key_sound_volume);
        KEY_TITLE_RES.put("key_long_press_delay", R.string.gboard_backup_key_long_press_delay);
        KEY_TITLE_RES.put("keyboard_emoji_scale_setting", R.string.gboard_backup_key_emoji_scale);
        KEY_TITLE_RES.put("next_word_prediction", R.string.gboard_backup_key_next_word);
        KEY_TITLE_RES.put("show_suggestions", R.string.gboard_backup_key_show_suggestions);
        KEY_TITLE_RES.put("show_suggestion_strip", R.string.gboard_backup_key_show_suggestion_strip);
        KEY_TITLE_RES.put("use_system_font", R.string.gboard_backup_key_use_system_font);
        KEY_TITLE_RES.put("normal_keyboard_mode_data", R.string.gboard_backup_key_normal_mode_layout);
        KEY_TITLE_RES.put("one_handed_keyboard_mode_data", R.string.gboard_backup_key_one_handed_layout);
        KEY_TITLE_RES.put("recent_theme_spec_json_array", R.string.gboard_backup_key_recent_themes);
        KEY_TITLE_RES.put("previously_enabled_entries", R.string.gboard_backup_key_previous_layouts);
    }

    GboardPatchesRestorePreviewFeature(Context context, String json,
            Set<String> selectedModuleIds, GboardPatchesBackupManager.RestorePreview preview) {
        this(context, json, selectedModuleIds, preview, GboardPatchesBackupManager.RestoreMode.REPLACE);
    }

    GboardPatchesRestorePreviewFeature(Context context, String json,
            Set<String> selectedModuleIds, GboardPatchesBackupManager.RestorePreview preview,
            GboardPatchesBackupManager.RestoreMode mode) {
        super(context, json, mode, true);
        addChanges(preview, selectedModuleIds, null);
    }

    GboardPatchesRestorePreviewFeature(GboardBackupSelectionFeature picker) {
        super(picker);
    }

    static String formatKeyTitle(Context context, String rawKey) {
        if (rawKey != null && context != null) {
            Integer resId = KEY_TITLE_RES.get(rawKey);
            if (resId != null) {
                String localized = GboardSettingsText.get(context, resId);
                if (localized != null && !localized.isEmpty()) {
                    return localized;
                }
            }
        }
        if (rawKey == null || rawKey.isEmpty()) {
            return "";
        }
        if (rawKey.startsWith("pack_file:")) {
            return rawKey.substring("pack_file:".length());
        }
        // Keep dictionary ("ru / word"), pinned ("#1 ..."), and locale ("en-US") keys as-is.
        if (rawKey.contains(" / ") || rawKey.startsWith("#") || !rawKey.contains("_")) {
            return rawKey;
        }
        String stripped = rawKey;
        if (stripped.startsWith("pref_key_")) {
            stripped = stripped.substring("pref_key_".length());
        } else if (stripped.startsWith("pref_")) {
            stripped = stripped.substring("pref_".length());
        }
        if (stripped.isEmpty()) {
            return rawKey;
        }
        String spaced = stripped.replace('_', ' ').trim();
        if (spaced.isEmpty()) {
            return rawKey;
        }
        return Character.toUpperCase(spaced.charAt(0)) + spaced.substring(1);
    }

    static String changeSummary(Context context, GboardPatchesBackupManager.KeyChange key) {
        String rawKey = key.getKey();
        String current = key.getCurrentValue() == null
                ? GboardSettingsText.get(context, R.string.gboard_patches_backup_restore_preview_absent)
                : formatValueDisplay(rawKey, key.getCurrentValue());
        String backup = key.getBackupValue() == null
                ? GboardSettingsText.get(context, R.string.gboard_patches_backup_restore_preview_absent)
                : formatValueDisplay(rawKey, key.getBackupValue());
        return switch (key.getStatus()) {
            case ADDED -> changeStatus(context, key.getStatus()) + " · " + backup;
            case REMOVED -> changeStatus(context, key.getStatus()) + " · " + current;
            case UNCHANGED -> changeStatus(context, key.getStatus());
            case CHANGED -> {
                if (current.length() <= 24 && backup.length() <= 24) {
                    yield changeStatus(context, key.getStatus()) + " · " + current + " → " + backup;
                }
                yield changeStatus(context, key.getStatus())
                        + "\n" + GboardSettingsText.format(context,
                                R.string.gboard_patches_backup_restore_preview_current, current)
                        + "\n" + GboardSettingsText.format(context,
                                R.string.gboard_patches_backup_restore_preview_backup, backup);
            }
        };
    }

    private static String formatValueDisplay(String key, String raw) {
        if (raw == null) {
            return "";
        }
        String val = stripTypePrefix(raw).trim();
        if (key != null && key.startsWith("pack_file:")) {
            int approxBytes = Math.max(1, (val.length() * 3) / 4);
            if (approxBytes >= 1024) {
                return String.format(Locale.US, "%.1f KB", approxBytes / 1024.0);
            }
            return approxBytes + " B";
        }
        // Strip float hex representation like "0.03 (0x3cf5c28f)"
        int hexIdx = val.indexOf(" (0x");
        if (hexIdx > 0 && val.endsWith(")")) {
            val = val.substring(0, hexIdx);
        }
        // Extract readable text from pinned clipboard JSON {"t":"...","ts":...,"ty":1}
        if (val.startsWith("{") && val.endsWith("}")) {
            try {
                JSONObject obj = new JSONObject(val);
                if (obj.has("t")) {
                    String clipText = obj.optString("t", "").replace('\n', ' ').trim();
                    if (!clipText.isEmpty()) {
                        return truncate(clipText, MAX_VALUE_CHARS);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        // Summarize JSON arrays (text shortcuts, recent themes)
        if (val.startsWith("[") && val.endsWith("]")) {
            try {
                JSONArray arr = new JSONArray(val);
                if (arr.length() > 0 && arr.optJSONObject(0) != null) {
                    JSONObject first = arr.optJSONObject(0);
                    if (first.has("s") && first.has("p")) {
                        String sample = first.optString("s") + " → " + first.optString("p").trim();
                        if (arr.length() > 1) {
                            return "(" + arr.length() + ") " + truncate(sample, MAX_VALUE_CHARS - 8);
                        }
                        return truncate(sample, MAX_VALUE_CHARS);
                    }
                    return arr.length() + " items";
                }
            } catch (Throwable ignored) {
            }
        }
        return truncate(val.replace('\n', ' '), MAX_VALUE_CHARS);
    }

    private static String stripTypePrefix(String raw) {
        String[] prefixes = {
                "boolean · ", "int · ", "long · ", "float · ", "string · ", "string_set · "
        };
        for (String prefix : prefixes) {
            if (raw.startsWith(prefix)) {
                return raw.substring(prefix.length());
            }
        }
        return raw;
    }

    private static String truncate(String value, int maxLen) {
        if (value == null || value.length() <= maxLen) {
            return value == null ? "" : value;
        }
        return value.substring(0, Math.max(1, maxLen - 1)).trim() + "…";
    }

    private static String changeStatus(Context context, GboardPatchesBackupManager.ChangeStatus status) {
        return switch (status) {
            case ADDED -> GboardSettingsText.get(context, R.string.gboard_patches_backup_restore_preview_added);
            case CHANGED -> GboardSettingsText.get(context, R.string.gboard_patches_backup_restore_preview_changed);
            case REMOVED -> GboardSettingsText.get(context, R.string.gboard_patches_backup_restore_preview_removed);
            case UNCHANGED -> GboardSettingsText.get(context, R.string.gboard_patches_backup_restore_preview_unchanged);
        };
    }

}
