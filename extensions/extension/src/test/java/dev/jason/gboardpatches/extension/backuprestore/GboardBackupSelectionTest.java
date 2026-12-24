package dev.jason.gboardpatches.extension.backuprestore;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.SharedPreferences;
import android.widget.EditText;
import android.widget.ImageView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Collections;

import dev.jason.gboardpatches.extension.settings.GboardPatchesSettings;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsContract.*;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsTestHost;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsActivity;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE, qualifiers = "en")
public class GboardBackupSelectionTest {
    private static final String GLASS = "pref_liquid_glass_enabled";
    private Context context;
    private SharedPreferences prefs;
    private TestHost host;
    private Screen root;

    private static final class TestHost extends GboardPatchesSettingsTestHost {
        String json;
        StringValueConsumer choice;
        String defaultChoice;

        TestHost(Context context) { super(context); }

        @Override public void showChoiceDialog(String title, String[] labels, String[] values,
                String current, String custom, Runnable action, StringValueConsumer consumer) {
            choice = consumer;
            defaultChoice = current;
        }

        @Override public void createTextDocument(String name, String type, String text, Runnable done) {
            json = text;
        }

        @Override public void openTextDocument(String[] types, StringValueConsumer reader) {
            reader.accept(json);
        }
    }

    @Before public void setUp() {
        context = RuntimeEnvironment.getApplication();
        host = new TestHost(context);
        prefs = GboardPatchesSettings.preferences(context);
        prefs.edit().clear().putBoolean(GLASS, true).putInt("pref_sample_a", 10)
                .putInt("pref_sample_b", 11).commit();
        root = new GboardBackupRestoreSettingsFeature(context).buildScreen(host);
    }

    private CommandRow row(Screen screen, String title) {
        return (CommandRow) screen.getRows().stream().filter(r -> title.equals(r.getTitle()))
                .findFirst().orElseThrow(() -> new AssertionError(title));
    }

    private void click(Screen screen, String title) { row(screen, title).getAction().run(); }

    @Test public void manualExportUsesEntireSelectionEvenWithAnActiveFilter() {
        click(root, "Backup");
        assertEquals("full", host.defaultChoice);
        host.choice.accept("manual");
        var picker = (LocalSearch) host.getOpenedFeature();
        click(picker.buildScreen(host), "Deselect all");
        assertFalse(picker.buildScreen(host).getPrimaryAction().isEnabled());
        picker.setQuery("SAMPLE");
        click(picker.buildScreen(host), "Select matches");
        picker.setQuery("liquid glass");
        click(picker.buildScreen(host), "Select matches");
        picker.setQuery("");
        ((CheckRow) row(picker.buildScreen(host), "Core Patches settings")).expand.run();
        assertTrue(((CheckRow) row(picker.buildScreen(host), "Sample a")).checked);
        picker.buildScreen(host).getPrimaryAction().getAction().run();
        var review = (LocalSearch) host.getOpenedFeature();
        review.setQuery("sample");
        click(review.buildScreen(host), "Clear matches");
        assertFalse(((CheckRow) row(picker.buildScreen(host), "Sample b")).checked);
        assertTrue(((CheckRow) row(picker.buildScreen(host), "Enable Liquid Glass Keys")).checked);
        review.buildScreen(host).getPrimaryAction().getAction().run();
        var modules = GboardPatchesBackupManager.inspectBackup(host.json).getModules();
        assertEquals(1, modules.size());
        assertEquals(Collections.singletonList(GLASS), modules.get(0).getKeys());
    }

    @Test public void expansionIsIndependentOfSelectionAndStartsClosedOnBothBackupScreens() {
        click(root, "Backup");
        host.choice.accept("manual");
        var picker = (LocalSearch) host.getOpenedFeature();
        var initial = picker.buildScreen(host);
        assertEquals(ToolbarIcon.EXPAND_ALL, initial.getToolbarActions().get(0).getIcon());
        initial.getToolbarActions().get(0).getAction().run();
        click(picker.buildScreen(host), "Sample b");
        var opened = picker.buildScreen(host);
        assertEquals(ToolbarIcon.COLLAPSE_ALL, opened.getToolbarActions().get(0).getIcon());
        opened.getPrimaryAction().getAction().run();
        var review = (LocalSearch) host.getOpenedFeature();
        var closed = review.buildScreen(host);
        assertEquals(ToolbarIcon.EXPAND_ALL, closed.getToolbarActions().get(0).getIcon());
        assertTrue(closed.getRows().stream().noneMatch(row -> row instanceof CheckRow item
                && (item.expanded || item.expand == null)));
        closed.getToolbarActions().get(0).getAction().run();
        var expanded = review.buildScreen(host);
        assertTrue(((CheckRow) row(expanded, "Sample a")).checked);
        assertTrue(expanded.getRows().stream().noneMatch(row -> "Sample b".equals(row.getTitle())));
        expanded.getToolbarActions().get(0).getAction().run();
        review.setQuery("Sample");
        assertTrue(review.buildScreen(host).getToolbarActions().isEmpty());
        review.setQuery("");
        assertEquals(ToolbarIcon.EXPAND_ALL,
                review.buildScreen(host).getToolbarActions().get(0).getIcon());
        assertFalse(((CheckRow) row(picker.buildScreen(host), "Sample b")).checked);
    }

    @Test public void fullReplaceOnlyAppliesReviewedChangesEvenIfNewKeysArrive() {
        click(root, "Backup");
        host.choice.accept("full");
        assertEquals(16, GboardPatchesBackupManager.inspectBackup(host.json).getModules().size());
        prefs.edit().clear().putInt("pref_sample_a", 20).putInt("pref_keep", 8)
                .putInt("pref_delete", 42).commit();
        click(root, "Restore");
        assertEquals("merge", host.defaultChoice);
        host.choice.accept("replace");
        var picker = (LocalSearch) host.getOpenedFeature();
        click(picker.buildScreen(host), "Deselect all");
        picker.setQuery("Core Patches");
        click(picker.buildScreen(host), "Select matches");
        click(picker.buildScreen(host), "Sample a");
        picker.setQuery("");
        picker.buildScreen(host).getPrimaryAction().getAction().run();
        var review = (LocalSearch) host.getOpenedFeature();
        assertTrue(review.buildScreen(host).getStatusBlocks().get(0).getSummary().contains("Removed 2"));
        review.setQuery("Keep");
        click(review.buildScreen(host), "Keep");
        review.setQuery("");
        assertTrue(review.buildScreen(host).getStatusBlocks().get(0).getSummary().contains("Removed 1"));
        review.setQuery("unmatched query");
        assertEquals(1, review.buildScreen(host).getRows().size());
        prefs.edit().putInt("pref_created_after_review", 7).commit();
        review.buildScreen(host).getPrimaryAction().getAction().run();
        assertEquals(20, prefs.getInt("pref_sample_a", -1));
        assertEquals(11, prefs.getInt("pref_sample_b", -1));
        assertEquals(8, prefs.getInt("pref_keep", -1));
        assertEquals(7, prefs.getInt("pref_created_after_review", -1));
        assertFalse(prefs.contains("pref_delete"));
        assertTrue(prefs.getBoolean(GLASS, false));
    }

    @Test
    @Config(qualifiers = "en-ldrtl-land-night")
    public void toolbarFiltersThisOperationAndBackClearsOnlyTheFilter() {
        try (var controller = Robolectric.buildActivity(GboardPatchesSettingsActivity.class).setup()) {
            var activity = controller.get();
            var picker = new GboardBackupSelectionFeature(context,
                    GboardPatchesBackupManager.exportBackup(context));
            activity.openFeature(picker);
            ImageView button = ReflectionHelpers.getField(activity, "searchToggleButton");
            EditText field = ReflectionHelpers.getField(activity, "searchField");
            button.performClick();
            assertSame(picker, ReflectionHelpers.getField(activity, "localSearch"));
            field.setText("sample");
            click(picker.buildScreen(activity), "Clear matches");
            assertFalse(((CheckRow) row(picker.buildScreen(activity), "Sample a")).checked);
            activity.onBackPressed();
            assertNull(ReflectionHelpers.getField(activity, "localSearch"));
            button.performClick();
            field.setText("sample");
            assertFalse(((CheckRow) row(picker.buildScreen(activity), "Sample a")).checked);
            assertEquals(10, prefs.getInt("pref_sample_a", -1));
        }
    }
}
