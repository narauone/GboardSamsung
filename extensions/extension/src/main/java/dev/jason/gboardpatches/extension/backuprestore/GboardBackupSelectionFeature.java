package dev.jason.gboardpatches.extension.backuprestore;

import android.content.Context;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import dev.jason.gboardpatches.extension.R;
import dev.jason.gboardpatches.extension.backuprestore.GboardPatchesBackupManager.ChangeStatus;
import dev.jason.gboardpatches.extension.backuprestore.GboardPatchesBackupManager.RestoreMode;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsContract;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsContract.*;
import dev.jason.gboardpatches.extension.settings.GboardSettingsText;

/** Selection and review share item state, but each has its own filter and expansion state. */
class GboardBackupSelectionFeature implements LocalSearch {
    private static final class Item {
        final String key;
        final String title;
        String summary;
        ChangeStatus status;
        boolean checked = true;

        Item(Context context, String key, GboardPatchesBackupManager.KeyChange change) {
            this.key = key;
            title = GboardPatchesRestorePreviewFeature.formatKeyTitle(context, key);
            summary = change == null ? null
                    : GboardPatchesRestorePreviewFeature.changeSummary(context, change);
            status = change == null ? null : change.getStatus();
        }
    }

    private final Context context;
    private final String json;
    private final RestoreMode mode;
    private final boolean review;
    private final Map<String, List<Item>> groups = new LinkedHashMap<>();
    private final Map<String, String> titles;
    private final Object selectionLock;
    private final Set<String> expanded = new HashSet<>();
    private String query = "";

    GboardBackupSelectionFeature(Context context, String json) {
        this(context, json, null, false);
        for (var module : GboardPatchesBackupManager.inspectBackup(json).getModules()) {
            List<Item> items = new ArrayList<>();
            for (String key : module.getKeys()) items.add(new Item(context, key, null));
            addGroup(module.getModuleId(), module.getModuleName(), items);
        }
    }

    GboardBackupSelectionFeature(Context context, String json, RestoreMode mode, boolean review) {
        this.context = context;
        this.json = json;
        this.mode = mode;
        this.review = review;
        selectionLock = new Object();
        titles = new LinkedHashMap<>();
    }

    // Freeze review membership so that unticking an item doesn't make it disappear.
    GboardBackupSelectionFeature(GboardBackupSelectionFeature picker) {
        context = picker.context;
        json = picker.json;
        mode = picker.mode;
        review = true;
        selectionLock = picker.selectionLock;
        titles = picker.titles;
        synchronized (selectionLock) {
            picker.groups.forEach((id, group) -> {
                List<Item> selected = new ArrayList<>();
                for (Item item : group) if (item.checked) selected.add(item);
                if (!selected.isEmpty()) groups.put(id, selected);
            });
        }
    }

    static GboardBackupSelectionFeature restorePicker(Context context, String json, RestoreMode mode) {
        var picker = new GboardBackupSelectionFeature(context, json, mode, false);
        var plan = GboardPatchesBackupManager.inspectBackup(json);
        Map<String, Set<String>> source = new LinkedHashMap<>();
        for (var module : plan.getModules()) {
            source.put(module.getModuleId(), new HashSet<>(module.getKeys()));
        }
        var preview = GboardPatchesBackupManager.inspectRestore(context, json, plan.getModuleIds(), mode);
        picker.addChanges(preview, plan.getModuleIds(), source);
        return picker;
    }

    final void addChanges(GboardPatchesBackupManager.RestorePreview preview, Set<String> ids,
            Map<String, Set<String>> source) {
        for (var module : preview.getModules()) {
            String id = module.getModuleId();
            if (!ids.contains(id)) continue;
            List<Item> items = new ArrayList<>();
            for (var key : module.getKeys()) {
                // Merge retains local-only data. Full replace must offer every removal explicitly.
                if (mode == RestoreMode.MERGE && source != null
                        && !source.get(id).contains(key.getKey())) continue;
                items.add(new Item(context, key.getKey(), key));
            }
            addGroup(id, module.getModuleName(), items);
        }
    }

    private void addGroup(String id, String name, List<Item> items) {
        if (items.isEmpty()) return;
        titles.put(id, GboardPatchesBackupManager.localizedModuleName(context, id, name));
        groups.put(id, items);
    }

    @Override
    public String getEntryTitle() {
        if (mode == null) return text(review ? R.string.gboard_patches_backup_review
                : R.string.gboard_patches_backup_choose);
        return text(review ? R.string.gboard_patches_backup_restore_modules_action
                : R.string.gboard_patches_backup_restore_modules_title);
    }

    @Override
    public String getEntrySummary() { return null; }

    @Override
    public void setQuery(String value) {
        synchronized (selectionLock) {
            query = value.trim().toLowerCase(Locale.ROOT);
        }
    }

    private void toggle(FeatureHost host, List<Item> items, boolean select) {
        synchronized (selectionLock) {
            for (Item item : items) item.checked = select;
        }
        GboardPatchesSettingsContract.refresh(host);
    }

    @Override
    public Screen buildScreen(FeatureHost host) {
        synchronized (selectionLock) {
            return render(host);
        }
    }

    private Screen render(FeatureHost host) {
        boolean filtering = !query.isEmpty();
        List<Section> sections = new ArrayList<>();
        List<Item> matches = new ArrayList<>();
        EnumMap<ChangeStatus, Integer> counts = new EnumMap<>(ChangeStatus.class);
        int selected = 0, total = 0, selectedMatches = 0;
        for (var entry : groups.entrySet()) {
            String id = entry.getKey();
            String name = titles.get(id);
            boolean wholeGroup = name.toLowerCase(Locale.ROOT).contains(query);
            List<Item> visible = new ArrayList<>();
            int checked = 0;
            for (Item item : entry.getValue()) {
                total++;
                if (item.checked) {
                    selected++;
                    if (item.status != null) counts.merge(item.status, 1, Integer::sum);
                }
                if (wholeGroup || item.title.toLowerCase(Locale.ROOT).contains(query)
                        || item.key.toLowerCase(Locale.ROOT).replace('_', ' ').contains(query)) {
                    visible.add(item);
                    if (item.checked) checked++;
                }
            }
            if (visible.isEmpty()) continue;
            selectedMatches += checked;
            matches.addAll(visible);
            boolean all = checked == visible.size();
            boolean open = filtering || expanded.contains(id);
            List<Row> rows = new ArrayList<>();
            rows.add(new CheckRow(name, checked + " / " + visible.size(), all,
                    () -> toggle(host, visible, !all), open, filtering ? null : () -> {
                        synchronized (selectionLock) {
                            if (!expanded.remove(id)) expanded.add(id);
                        }
                        GboardPatchesSettingsContract.refresh(host);
                    }));
            if (open) {
                for (Item item : visible) {
                    rows.add(new CheckRow(item.title, item.summary, item.checked,
                            () -> toggle(host, Collections.singletonList(item), !item.checked),
                            false, null));
                }
            }
            sections.add(new Section(null, rows));
        }
        List<Row> bulk = new ArrayList<>();
        if (!matches.isEmpty()) {
            // Keep both rows in place. Checking one item must not shift the list under a finger.
            bulk.add(new CommandRow(text(filtering ? R.string.gboard_patches_backup_matches
                    : R.string.gboard_patches_custom_theme_select_all), null,
                    selectedMatches < matches.size(), () -> toggle(host, matches, true)));
            bulk.add(new CommandRow(text(filtering ? R.string.gboard_patches_backup_clear_matches
                    : R.string.gboard_patches_backup_deselect), null,
                    selectedMatches > 0, () -> toggle(host, matches, false)));
        } else {
            bulk.add(new InfoRow(text(filtering ? R.string.gboard_patches_search_no_results_title
                    : R.string.gboard_patches_backup_restore_preview_no_changes), null, false));
        }
        sections.add(0, new Section(null, bulk));
        String count = selected + " / " + total;
        String summary = mode == null ? text(R.string.gboard_patches_backup_private)
                : GboardSettingsText.format(context, R.string.gboard_patches_backup_restore_preview_summary,
                        counts.getOrDefault(ChangeStatus.ADDED, 0),
                        counts.getOrDefault(ChangeStatus.CHANGED, 0),
                        counts.getOrDefault(ChangeStatus.REMOVED, 0),
                        counts.getOrDefault(ChangeStatus.UNCHANGED, 0));
        String label = mode == null ? text(R.string.gboard_patches_backup_export_title)
                : text(R.string.gboard_patches_backup_restore_preview_overall);
        String subtitle = mode == null ? count : text(mode == RestoreMode.MERGE
                ? R.string.gboard_patches_backup_mode_merge : R.string.gboard_patches_backup_mode_replace);
        int action = mode == null
                ? (review ? R.string.gboard_patches_backup_create : R.string.gboard_patches_backup_review)
                : (review ? R.string.gboard_patches_backup_restore_preview_action
                          : R.string.gboard_patches_backup_restore_modules_action);
        boolean enabled = selected > 0 && (!review || selected > counts.getOrDefault(ChangeStatus.UNCHANGED, 0));
        return new Screen(getEntryTitle(), "Gboard", getEntryTitle(), null,
                Collections.singletonList(new StatusBlock(label + " · " + count, summary, StatusTone.INFO)),
                sections, RefreshPolicy.none(), PanelStyle.FLAT,
                GboardBackupActionCardFactory.primaryAction(text(action), subtitle, enabled,
                        () -> advance(host)), expansionActions(host), false);
    }

    private List<ToolbarAction> expansionActions(FeatureHost host) {
        // Search temporarily unfolds matches without altering the user's previous expansion state.
        if (!query.isEmpty() || groups.isEmpty()) return Collections.emptyList();
        boolean collapse = expanded.containsAll(groups.keySet());
        return Collections.singletonList(new ToolbarAction(
                text(collapse ? R.string.gboard_patches_backup_collapse_all
                        : R.string.gboard_patches_backup_expand_all),
                collapse ? ToolbarIcon.COLLAPSE_ALL : ToolbarIcon.EXPAND_ALL, () -> {
                    synchronized (selectionLock) {
                        if (collapse) expanded.clear();
                        else expanded.addAll(groups.keySet());
                    }
                    GboardPatchesSettingsContract.refresh(host);
                }));
    }

    private void advance(FeatureHost host) {
        if (!review) {
            GboardPatchesSettingsContract.openFeature(host, mode == null
                    ? new GboardBackupSelectionFeature(this)
                    : new GboardPatchesRestorePreviewFeature(this));
            return;
        }
        // Snapshot all checked keys, independent of the current search results.
        Map<String, Set<String>> scope = new LinkedHashMap<>();
        synchronized (selectionLock) {
            groups.forEach((id, items) -> {
                Set<String> keys = new LinkedHashSet<>();
                for (Item item : items) {
                    if (item.checked && item.status != ChangeStatus.UNCHANGED) keys.add(item.key);
                }
                if (!keys.isEmpty()) scope.put(id, keys);
            });
        }
        if (scope.isEmpty()) return;
        host.submit(ui -> ui.runDocumentTask(() -> {
            if (mode == null) {
                String export = GboardPatchesBackupManager.exportSelection(json, scope);
                return () -> GboardBackupRestoreSettingsFeature.save(host, export);
            }
            var result = GboardPatchesBackupManager.restoreSelection(
                    context, json, scope.keySet(), mode, scope);
            return () -> {
                synchronized (selectionLock) {
                    if (result.areMirrorsSynchronized()) {
                        for (var module : result.getModules()) {
                            if (module.getStatus() != GboardPatchesBackupManager.ModuleStatus.SUCCESS) continue;
                            for (Item item : groups.get(module.getModuleId())) {
                                if (!scope.get(module.getModuleId()).contains(item.key)) continue;
                                item.status = ChangeStatus.UNCHANGED;
                                item.summary = text(R.string.gboard_patches_backup_restore_preview_unchanged);
                            }
                        }
                    }
                }
                ui.openFeature(new GboardPatchesRestoreResultFeature(context, result));
            };
        }, text(mode == null ? R.string.gboard_patches_backup_export_failed
                : R.string.gboard_patches_backup_restore_failed)));
    }

    private String text(int resourceId) {
        return GboardSettingsText.get(context, resourceId);
    }
}
