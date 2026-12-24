package dev.jason.gboardpatches.extension.backuprestore;

import android.content.Context;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import dev.jason.gboardpatches.extension.R;
import dev.jason.gboardpatches.extension.backuprestore.flagstore.GboardFlagStoreSettingsFeature;
import dev.jason.gboardpatches.extension.settings.GboardPatchesIcons;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsContract;
import dev.jason.gboardpatches.extension.settings.GboardPatchesFeatureAvailability;
import dev.jason.gboardpatches.extension.settings.GboardSettingsText;

public final class GboardBackupRestoreSettingsFeature
        implements GboardPatchesSettingsContract.Feature {
    private static final String EXPORT_FILE_NAME = "gboard-patches-backup.json";
    private static final String JSON_MIME_TYPE = "application/json";

    private final String entryTitle;
    private final String entrySummary;
    private final Context context;

    public GboardBackupRestoreSettingsFeature(Context context) {
        this.context = context;
        entryTitle = text(context, R.string.gboard_patches_backup_restore_title);
        entrySummary = text(context, R.string.gboard_patches_backup_restore_summary);
    }

    @Override
    public boolean supportsSearch() {
        return false;
    }

    @Override
    public String getEntryTitle() {
        return entryTitle;
    }

    @Override
    public String getEntrySummary() {
        return entrySummary;
    }

    @Override
    public int getEntryIcon() {
        return GboardPatchesIcons.BACKUP;
    }

    @Override
    public String getEntryTone() {
        return "slate";
    }

    @Override
    public boolean isAvailable(Context context) {
        return GboardPatchesFeatureAvailability.hasFeature(
                context,
                GboardPatchesFeatureAvailability.FEATURE_BACKUP_RESTORE);
    }

    @Override
    public List<GboardPatchesSettingsContract.Feature> getNavigationChildren() {
        return Collections.singletonList(
                new GboardFlagStoreSettingsFeature(context));
    }

    @Override
    public GboardPatchesSettingsContract.Screen buildScreen(
            GboardPatchesSettingsContract.FeatureHost host) {
        Context context = host.getContext();
        List<GboardPatchesSettingsContract.Row> patchesRows =
                new ArrayList<GboardPatchesSettingsContract.Row>();
        patchesRows.add(new GboardPatchesSettingsContract.CommandRow(
                text(context, R.string.gboard_patches_backup_export_title),
                text(context, R.string.gboard_patches_backup_private),
                true,
                () -> exportPatches(host)));
        patchesRows.add(new GboardPatchesSettingsContract.CommandRow(
                text(context, R.string.gboard_patches_backup_restore_action_title),
                null,
                true,
                () -> importPatches(host)));

        List<GboardPatchesSettingsContract.Row> flagRows = Collections.singletonList(
                new GboardPatchesSettingsContract.CommandRow(
                        text(context, R.string.gboard_flag_store_replacement_title),
                        null,
                        true,
                        () -> GboardPatchesSettingsContract.openFeature(host,
                                new GboardFlagStoreSettingsFeature(context))));

        List<GboardPatchesSettingsContract.Section> sections =
                new ArrayList<GboardPatchesSettingsContract.Section>();
        sections.add(new GboardPatchesSettingsContract.Section(
                text(context, R.string.gboard_patches_backup_section_patches),
                null,
                GboardPatchesSettingsContract.SectionStyle.DEFAULT,
                patchesRows));
        sections.add(new GboardPatchesSettingsContract.Section(
                text(context, R.string.gboard_patches_backup_section_flags),
                null,
                GboardPatchesSettingsContract.SectionStyle.ADVANCED,
                flagRows));
        return new GboardPatchesSettingsContract.Screen(
                entryTitle,
                "Gboard",
                entryTitle,
                null,
                Collections.emptyList(),
                sections);
    }

    private static void exportPatches(GboardPatchesSettingsContract.FeatureHost host) {
        Context ctx = host.getContext();
        GboardPatchesSettingsContract.showChoiceDialog(host,
                text(ctx, R.string.gboard_patches_backup_export_title),
                new String[] {text(ctx, R.string.gboard_patches_backup_full),
                        text(ctx, R.string.gboard_patches_backup_manual)},
                new String[] {"full", "manual"}, "full", null, null,
                choice -> host.submit(ui -> ui.runDocumentTask(() -> {
                    String json = GboardPatchesBackupManager.exportBackup(ctx);
                    if ("manual".equals(choice)) {
                        var picker = new GboardBackupSelectionFeature(ctx, json);
                        return () -> ui.openFeature(picker);
                    }
                    return () -> save(host, json);
                }, text(ctx, R.string.gboard_patches_backup_export_failed))));
    }

    static void save(GboardPatchesSettingsContract.FeatureHost host, String json) {
        GboardPatchesSettingsContract.createTextDocument(host,
                EXPORT_FILE_NAME, JSON_MIME_TYPE, json,
                () -> GboardPatchesSettingsContract.showMessage(host, text(
                        host.getContext(), R.string.gboard_patches_backup_export_done)));
    }

    private static void importPatches(GboardPatchesSettingsContract.FeatureHost host) {
        GboardPatchesSettingsContract.openTextDocument(host,
                new String[] {JSON_MIME_TYPE, "text/plain"},
                json -> showRestoreModeSelection(host, json));
    }

    private static void showRestoreModeSelection(
            GboardPatchesSettingsContract.FeatureHost host, String json) {
        Context ctx = host.getContext();
        String[] labels = new String[] {
                text(ctx, R.string.gboard_patches_backup_mode_merge),
                text(ctx, R.string.gboard_patches_backup_mode_replace)
        };
        String[] values = new String[] {"merge", "replace"};
        GboardPatchesSettingsContract.showChoiceDialog(
                host,
                text(ctx, R.string.gboard_patches_backup_mode_title),
                labels,
                values,
                "merge",
                null,
                null,
                modeValue -> host.submit(ui -> ui.runDocumentTask(() -> {
                    var mode = "replace".equals(modeValue)
                            ? GboardPatchesBackupManager.RestoreMode.REPLACE
                            : GboardPatchesBackupManager.RestoreMode.MERGE;
                    var picker = GboardBackupSelectionFeature.restorePicker(ctx, json, mode);
                    return () -> ui.openFeature(picker);
                }, text(ctx, R.string.gboard_patches_backup_restore_failed))));
    }

    private static String text(Context context, int resourceId) {
        return GboardSettingsText.get(context, resourceId);
    }
}
