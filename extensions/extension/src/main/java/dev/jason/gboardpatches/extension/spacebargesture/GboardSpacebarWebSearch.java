package dev.jason.gboardpatches.extension.spacebargesture;

import android.app.SearchManager;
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

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import dev.jason.gboardpatches.extension.textshortcuts.GboardTextShortcutsRuntime;

final class GboardSpacebarWebSearch {
    static final String SYSTEM_DEFAULT = "system_default";

    private GboardSpacebarWebSearch() {
    }

    // Use a neutral host to keep site-specific deep links out of browser discovery.
    private static Intent browserIntent() {
        return new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.invalid/"))
                .addCategory(Intent.CATEGORY_BROWSABLE);
    }

    private static Map<String, ActivityInfo> handlers(PackageManager pm, Intent intent) {
        Map<String, ActivityInfo> result = new LinkedHashMap<>();
        for (ResolveInfo match : pm.queryIntentActivities(intent,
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

    private static Map<String, ActivityInfo> browsers(PackageManager pm) {
        // Download managers and link dispatchers can also claim every HTTPS link.
        Set<String> packages = new HashSet<>();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER);
        for (ResolveInfo match : pm.queryIntentActivities(launcher, PackageManager.MATCH_ALL)) {
            if (match.activityInfo != null) packages.add(match.activityInfo.packageName);
        }
        Intent tabs = new Intent("android.support.customtabs.action.CustomTabsService");
        for (ResolveInfo match : pm.queryIntentServices(tabs, PackageManager.MATCH_ALL)) {
            if (match.serviceInfo != null) packages.add(match.serviceInfo.packageName);
        }
        Map<String, ActivityInfo> result = handlers(pm, browserIntent());
        result.keySet().retainAll(packages);
        return result;
    }

    static Map<String, String> browserLabels(Context context) {
        Map<String, String> labels = new LinkedHashMap<>();
        try {
            PackageManager pm = context.getPackageManager();
            Map<String, ActivityInfo> choices = handlers(pm, new Intent(Intent.ACTION_WEB_SEARCH));
            choices.putAll(browsers(pm));
            for (ActivityInfo info : choices.values()) {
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
            boolean systemDefault = SYSTEM_DEFAULT.equals(preferred);
            if (systemDefault) {
                ResolveInfo resolved = pm.resolveActivity(
                        browserIntent(), PackageManager.MATCH_DEFAULT_ONLY);
                if (resolved == null || resolved.activityInfo == null) return;
                preferred = resolved.activityInfo.packageName;
            }
            ActivityInfo target = browsers(pm).get(preferred);
            Intent launch;
            if (target != null) {
                Uri url = Uri.parse("https://www.google.com/search").buildUpon()
                        .appendQueryParameter("q", selected.toString()).build();
                launch = browserIntent().setData(url);
            } else {
                // The Google app accepts native searches without being a general browser.
                if (systemDefault) return;
                launch = new Intent(Intent.ACTION_WEB_SEARCH);
                target = handlers(pm, launch).get(preferred);
                if (target == null) return;
                launch.putExtra(SearchManager.QUERY, selected.toString());
            }
            // Pin the component so neither a chooser nor another app can receive the selection.
            context.startActivity(launch
                    .setComponent(new ComponentName(target.packageName, target.name))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException ignored) {
            // Editor disconnected or browser unavailable. Never retry with a different app.
        }
    }
}
