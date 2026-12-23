package dev.jason.gboardpatches.extension.spacebargesture;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.EditText;

import java.util.LinkedHashMap;
import java.util.Map;

import dev.jason.gboardpatches.extension.textshortcuts.GboardTextShortcutsRuntime;

final class GboardSpacebarWebSearch {
    static final String SYSTEM_DEFAULT = "system_default";

    private GboardSpacebarWebSearch() {
    }

    // A generic host excludes site-specific deep links, including the Google app.
    private static Intent browserIntent() {
        return new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.invalid/"))
                .addCategory(Intent.CATEGORY_BROWSABLE);
    }

    private static Map<String, ActivityInfo> browsers(PackageManager pm) {
        Map<String, ActivityInfo> result = new LinkedHashMap<>();
        for (ResolveInfo match : pm.queryIntentActivities(browserIntent(),
                PackageManager.MATCH_DEFAULT_ONLY | PackageManager.MATCH_ALL)) {
            ActivityInfo info = match.activityInfo;
            if (info != null && info.exported && info.enabled && info.applicationInfo != null
                    && info.applicationInfo.enabled
                    && (info.applicationInfo.flags & ApplicationInfo.FLAG_SUSPENDED) == 0) {
                result.putIfAbsent(info.packageName, info);
            }
        }
        return result;
    }

    static Map<String, String> browserLabels(Context context) {
        Map<String, String> labels = new LinkedHashMap<>();
        try {
            PackageManager pm = context.getPackageManager();
            for (ActivityInfo info : browsers(pm).values()) {
                labels.put(info.packageName, info.applicationInfo.loadLabel(pm).toString());
            }
        } catch (RuntimeException ignored) {
            // A package can disappear while the settings screen is open.
        }
        return labels;
    }

    static void search(Context context, EditorInfo editor, InputConnection connection,
            EditText internalEditor) {
        try {
            CharSequence selected;
            if (internalEditor != null) {
                EditorInfo internalInfo = new EditorInfo();
                internalInfo.inputType = internalEditor.getInputType();
                if (GboardTextShortcutsRuntime.isPasswordEditor(internalInfo)) return;
                int start = internalEditor.getSelectionStart();
                int end = internalEditor.getSelectionEnd();
                if (start < 0 || end < 0 || start == end) return;
                selected = internalEditor.getText().subSequence(
                        Math.min(start, end), Math.max(start, end));
            } else {
                if (connection == null || editor == null
                        || GboardTextShortcutsRuntime.isPasswordEditor(editor)) return;
                selected = connection.getSelectedText(0);
            }
            if (selected == null || selected.toString().codePoints().allMatch(
                    c -> Character.isWhitespace(c) || Character.isSpaceChar(c))) return;

            String preferred = GboardSpacebarGestureSettings.readSearchBrowser(context);
            PackageManager pm = context.getPackageManager();
            if (SYSTEM_DEFAULT.equals(preferred)) {
                ResolveInfo resolved = pm.resolveActivity(
                        browserIntent(), PackageManager.MATCH_DEFAULT_ONLY);
                if (resolved == null || resolved.activityInfo == null) return;
                preferred = resolved.activityInfo.packageName;
            }
            ActivityInfo target = browsers(pm).get(preferred);
            if (target == null) return;
            // Pin the component so neither a chooser nor another app can receive the selection.
            Uri url = Uri.parse("https://www.google.com/search").buildUpon()
                    .appendQueryParameter("q", selected.toString()).build();
            context.startActivity(browserIntent().setData(url)
                    .setComponent(new ComponentName(target.packageName, target.name))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException ignored) {
            // Editor disconnected or browser unavailable. Never retry with a different app.
        }
    }
}
