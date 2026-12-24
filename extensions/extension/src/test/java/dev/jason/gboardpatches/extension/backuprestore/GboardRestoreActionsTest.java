package dev.jason.gboardpatches.extension.backuprestore;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import dev.jason.gboardpatches.extension.settings.GboardPatchesSettings;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsContract;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsTestHost;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE, qualifiers = "en")
public final class GboardRestoreActionsTest {
    @Test
    public void longPreviewKeepsRestoreAndRestartOutsideTheScrollingRows() {
        Context context = RuntimeEnvironment.getApplication();
        AtomicInteger restarts = new AtomicInteger();
        GboardPatchesSettingsTestHost host = new GboardPatchesSettingsTestHost(context) {
            @Override
            public void requestTargetRestart() {
                restarts.incrementAndGet();
            }
        };
        SharedPreferences prefs = GboardPatchesSettings.preferences(context);
        SharedPreferences.Editor editor = prefs.edit().clear();
        for (int i = 0; i < 100; i++) {
            editor.putInt("pref_test_" + i, i);
        }
        editor.putBoolean("pref_liquid_glass_enabled", true).commit();
        String backup = GboardPatchesBackupManager.exportBackup(context);
        prefs.edit().clear().putBoolean("pref_liquid_glass_enabled", false).commit();
        Set<String> selected = Collections.singleton("gboard-patches.core");
        var mode = GboardPatchesBackupManager.RestoreMode.MERGE;
        var preview = new GboardPatchesRestorePreviewFeature(context, backup, selected,
                GboardPatchesBackupManager.inspectRestore(context, backup, selected, mode), mode);

        var collapsed = preview.buildScreen(host);
        assertEquals("Expand all", collapsed.getToolbarActions().get(0).getContentDescription());
        assertEquals(0, collapsed.getRows().stream().filter(
                row -> row instanceof GboardPatchesSettingsContract.CheckRow item
                        && item.expand == null).count());
        collapsed.getToolbarActions().get(0).getAction().run();
        var review = preview.buildScreen(host);
        assertEquals("Collapse all", review.getToolbarActions().get(0).getContentDescription());
        assertEquals(101, review.getRows().stream().filter(
                row -> row instanceof GboardPatchesSettingsContract.CheckRow item
                        && item.expand == null && item.checked).count());
        var restore = review.getPrimaryAction();
        assertNotNull(restore);
        assertEquals("Restore selected modules", restore.getTitle());
        assertTrue(restore.getSummary().startsWith("Merge"));
        assertTrue(restore.isEnabled());
        assertFalse(prefs.getBoolean("pref_liquid_glass_enabled", false));

        restore.getAction().run();
        assertTrue(prefs.getBoolean("pref_liquid_glass_enabled", false));
        assertEquals(99, prefs.getInt("pref_test_99", -1));
        assertFalse(preview.buildScreen(host).getPrimaryAction().isEnabled());
        var restart = host.getOpenedFeature().buildScreen(host).getPrimaryAction();
        assertNotNull(restart);
        assertEquals("Restart Gboard", restart.getTitle());
        assertEquals(0, restarts.get());
        restart.getAction().run();
        assertEquals(1, restarts.get());
    }

    @Test
    public void fullReplaceShowsModeAndDisablesRestoreWhenThereAreNoChanges() {
        Context context = RuntimeEnvironment.getApplication();
        var host = new GboardPatchesSettingsTestHost(context);
        var preview = new GboardPatchesBackupManager.RestorePreview(
                Collections.emptyList(), 0, 0, 0, 1);
        var action = new GboardPatchesRestorePreviewFeature(context, "{}",
                Collections.emptySet(), preview, GboardPatchesBackupManager.RestoreMode.REPLACE)
                .buildScreen(host).getPrimaryAction();
        assertTrue(action.getSummary().startsWith("Full replace"));
        assertFalse(action.isEnabled());
    }

    @Test
    public void onlyOfferRestartIfSomethingWasRestored() {
        Context context = RuntimeEnvironment.getApplication();
        var host = new GboardPatchesSettingsTestHost(context);
        for (boolean partial : new boolean[] {false, true}) {
            var result = new GboardPatchesBackupManager.RestoreResult(
                    false, partial, partial ? 1 : 0, 1, partial ? 3 : 0, false,
                    null, Collections.emptyList());
            var screen = new GboardPatchesRestoreResultFeature(context, result).buildScreen(host);
            if (partial) assertNotNull(screen.getPrimaryAction());
            else assertNull(screen.getPrimaryAction());
        }
    }
}
