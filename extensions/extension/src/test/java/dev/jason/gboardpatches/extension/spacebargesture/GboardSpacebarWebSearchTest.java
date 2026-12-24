package dev.jason.gboardpatches.extension.spacebargesture;

import android.app.Application;
import android.app.SearchManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.text.InputType;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.shadows.ShadowPackageManager;

import java.util.Set;
import java.util.function.Predicate;

import dev.jason.gboardpatches.extension.settings.GboardPatchesSettings;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsContract;
import dev.jason.gboardpatches.extension.settings.GboardPatchesSettingsTestHost;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
@ConscryptMode(ConscryptMode.Mode.OFF)
public final class GboardSpacebarWebSearchTest {
    private Application app;
    private final EditorInfo editor = new EditorInfo();

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        GboardPatchesSettings.preferences(app).edit().clear().commit();
        editor.inputType = InputType.TYPE_CLASS_TEXT;
    }

    private void install(String pkg, String host) {
        installLinkHandler(pkg, host);
        IntentFilter browser = new IntentFilter(Intent.ACTION_MAIN);
        browser.addCategory(Intent.CATEGORY_APP_BROWSER);
        Shadows.shadowOf(app.getPackageManager()).addIntentFilterForActivity(
                new ComponentName(pkg, pkg + ".Browser"), browser);
    }

    private void installLinkHandler(String pkg, String host) {
        ShadowPackageManager pm = Shadows.shadowOf(app.getPackageManager());
        ComponentName component = new ComponentName(pkg, pkg + ".Browser");
        ActivityInfo info = pm.addActivityIfNotPresent(component);
        info.exported = true;
        IntentFilter filter = new IntentFilter(Intent.ACTION_VIEW);
        filter.addCategory(Intent.CATEGORY_DEFAULT);
        filter.addCategory(Intent.CATEGORY_BROWSABLE);
        filter.addDataScheme("http");
        filter.addDataScheme("https");
        if (host != null) filter.addDataAuthority(host, null);
        pm.addIntentFilterForActivity(component, filter);
    }

    private void installSearchApp(String pkg, String label) {
        ShadowPackageManager pm = Shadows.shadowOf(app.getPackageManager());
        ComponentName component = new ComponentName(pkg, pkg + ".Search");
        ActivityInfo info = pm.addActivityIfNotPresent(component);
        info.exported = true;
        info.applicationInfo.nonLocalizedLabel = label;
        IntentFilter filter = new IntentFilter(Intent.ACTION_WEB_SEARCH);
        filter.addCategory(Intent.CATEGORY_DEFAULT);
        pm.addIntentFilterForActivity(component, filter);
    }

    private void search(String selection) {
        BaseInputConnection connection = new BaseInputConnection(new EditText(app), false) {
            @Override public CharSequence getSelectedText(int flags) {
                return selection;
            }
        };
        GboardSpacebarWebSearch.search(app, GboardSpacebarWebSearch.selectedText(editor, connection, null));
    }

    @Test
    public void googleAppearsInPickerAndReceivesNativeQueryWithoutBrowserOrChooser() {
        String google = "com.google.android.googlequicksearchbox";
        installSearchApp(google, "Google");
        installLinkHandler("test.link.dispatcher", null);
        GboardSpacebarGestureSettings.writeLongPressAction(app, GboardSpacebarGestureSettings.WEB_SEARCH);
        GboardPatchesSettingsTestHost host = new GboardPatchesSettingsTestHost(app) {
            @Override
            public void showChoiceDialog(String title, String[] labels, String[] values,
                    String current, String custom, Runnable action,
                    GboardPatchesSettingsContract.StringValueConsumer consumer,
                    Set<String> hidden, Predicate<String> hide) {
                Assert.assertArrayEquals(new String[] {"Google"}, labels);
                Assert.assertArrayEquals(new String[] {google}, values);
                Assert.assertTrue(hidden.isEmpty());
                Assert.assertEquals(google, current);
                consumer.accept(values[0]);
            }
        };
        GboardLanguageSettingsFeature feature = new GboardLanguageSettingsFeature(app);
        GboardPatchesSettingsContract.SelectorRow picker = (GboardPatchesSettingsContract.SelectorRow)
                feature.buildScreen(host).getSections().get(1).getItems().get(1);
        Assert.assertTrue(picker.isEnabled());
        Assert.assertEquals("Google", picker.getCurrentValue());
        picker.getAction().run();
        picker = (GboardPatchesSettingsContract.SelectorRow)
                feature.buildScreen(host).getSections().get(1).getItems().get(1);
        Assert.assertEquals("Google", picker.getCurrentValue());
        Assert.assertEquals(google, GboardSpacebarGestureSettings.readSearchBrowser(app));
        String text = "తెలుగు & C++ #1";
        search(text);
        Intent launch = Shadows.shadowOf(app).getNextStartedActivity();
        Assert.assertNotNull(launch);
        Assert.assertEquals(Intent.ACTION_WEB_SEARCH, launch.getAction());
        Assert.assertEquals(google, launch.getComponent().getPackageName());
        Assert.assertEquals(text, launch.getStringExtra(SearchManager.QUERY));
        Assert.assertNull(launch.getData());
        Assert.assertNull(Shadows.shadowOf(app).getNextStartedActivity());
    }

    @Test
    public void nativeSearchIsDynamicAndNeverFallsBackToAnotherPackage() {
        String google = "com.google.android.googlequicksearchbox";
        installSearchApp(google, "Google");
        install("test.browser", null);
        Assert.assertTrue(GboardSpacebarWebSearch.browserLabels(app).containsKey(google));
        GboardSpacebarGestureSettings.writeSearchBrowser(app, google);
        search("   ");
        Shadows.shadowOf(app.getPackageManager()).removeActivity(
                new ComponentName(google, google + ".Search"));
        Assert.assertFalse(GboardSpacebarWebSearch.browserLabels(app).containsKey(google));
        search("do not redirect");
        Assert.assertNull(Shadows.shadowOf(app).getNextStartedActivity());
    }

    @Test
    public void webSearchAndLinkHandlingAloneCannotReceiveSelections() {
        installSearchApp("test.manager", "App Manager");
        installLinkHandler("test.manager", null);
        Assert.assertFalse(GboardSpacebarWebSearch.browserLabels(app).containsKey("test.manager"));
        GboardSpacebarGestureSettings.writeSearchBrowser(app, "test.manager");
        search("old preference");
        Assert.assertNull(Shadows.shadowOf(app).getNextStartedActivity());
    }

    @Test
    public void hidingClearsOnlyTheSelectedBrowserAndReopeningDiscoversNewInstalls() {
        install("test.first", null);
        GboardSpacebarGestureSettings.writeLongPressAction(app, GboardSpacebarGestureSettings.WEB_SEARCH);
        GboardSpacebarGestureSettings.writeSearchBrowser(app, "test.first");
        class PickerHost extends GboardPatchesSettingsTestHost {
            int opens;

            PickerHost(Application context) {
                super(context);
            }

            @Override
            public void showChoiceDialog(String title, String[] labels, String[] values,
                    String current, String custom, Runnable action,
                    GboardPatchesSettingsContract.StringValueConsumer consumer,
                    Set<String> hidden, Predicate<String> hide) {
                if (opens++ == 0) {
                    Assert.assertArrayEquals(new String[] {"test.first"}, values);
                    Assert.assertTrue(hide.test(current));
                } else {
                    Assert.assertEquals("test.new", current);
                    Assert.assertTrue(hidden.contains("test.first"));
                    Assert.assertTrue(java.util.Arrays.asList(values).contains("test.new"));
                    consumer.accept("test.first");
                    Assert.assertTrue(hide.test("test.new"));
                }
            }
        }
        PickerHost host = new PickerHost(app);
        GboardLanguageSettingsFeature feature = new GboardLanguageSettingsFeature(app);
        GboardPatchesSettingsContract.SelectorRow picker = (GboardPatchesSettingsContract.SelectorRow)
                feature.buildScreen(host).getSections().get(1).getItems().get(1);
        picker.getAction().run();
        search("nothing selected");
        Assert.assertNull(Shadows.shadowOf(app).getNextStartedActivity());
        install("test.new", null);
        picker.getAction().run();
        Assert.assertEquals(2, host.opens);
        Assert.assertEquals(java.util.Collections.singleton("test.new"),
                GboardSpacebarGestureSettings.hiddenBrowsers(app));
        search("restored");
        Assert.assertEquals("test.first",
                Shadows.shadowOf(app).getNextStartedActivity().getComponent().getPackageName());
    }

    @Test
    public void customTabsBrowserKeepsUrlSearchAndAppearsOnlyOnce() {
        String pkg = "test.tabs";
        installSearchApp(pkg, "Tabs");
        installLinkHandler(pkg, null);
        ShadowPackageManager pm = Shadows.shadowOf(app.getPackageManager());
        ComponentName service = new ComponentName(pkg, pkg + ".TabsService");
        pm.addServiceIfNotPresent(service).exported = true;
        pm.addIntentFilterForService(service,
                new IntentFilter("android.support.customtabs.action.CustomTabsService"));
        Assert.assertEquals(1, GboardSpacebarWebSearch.browserLabels(app).size());
        GboardSpacebarGestureSettings.writeSearchBrowser(app, pkg);
        search("a+b");
        Intent launch = Shadows.shadowOf(app).getNextStartedActivity();
        Assert.assertNotNull(launch);
        Assert.assertEquals(Intent.ACTION_VIEW, launch.getAction());
        Assert.assertEquals(pkg, launch.getComponent().getPackageName());
        Assert.assertEquals("a+b", launch.getData().getQueryParameter("q"));
    }

    @Test
    public void resolvesInstalledBrowserAndEncodesOnlySelectedText() {
        install("test.first", null);
        install("test.second", null);
        install("test.site", "www.google.com");
        Assert.assertFalse(GboardSpacebarWebSearch.browserLabels(app).containsKey("test.site"));
        GboardSpacebarGestureSettings.writeSearchBrowser(app, "test.second");
        String text = "తెలుగు & C++ #1?x=y";
        search(text);
        Intent launched = Shadows.shadowOf(app).getNextStartedActivity();
        Assert.assertNotNull(launched);
        Assert.assertEquals(Intent.ACTION_VIEW, launched.getAction());
        Assert.assertEquals("test.second", launched.getComponent().getPackageName());
        Assert.assertEquals("https", launched.getData().getScheme());
        Assert.assertEquals("www.google.com", launched.getData().getHost());
        Assert.assertEquals(text, launched.getData().getQueryParameter("q"));
        Assert.assertEquals(1, launched.getData().getQueryParameterNames().size());
        Assert.assertNull(Shadows.shadowOf(app).getNextStartedActivity());
    }

    @Test
    public void automaticSelectionWorksWithoutOpeningSettingsAndRespectsHiddenApps() {
        String google = "com.google.android.googlequicksearchbox";
        install("test.browser", null);
        installSearchApp(google, "Google");
        search("fresh install");
        Assert.assertEquals(google, nextPackage());
        Assert.assertEquals("", GboardSpacebarGestureSettings.readSearchBrowser(app));
        app.getPackageManager().setApplicationEnabledSetting(google,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED, 0);
        search("disabled Google");
        Assert.assertEquals("test.browser", nextPackage());
        app.getPackageManager().setApplicationEnabledSetting(google,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED, 0);
        GboardSpacebarGestureSettings.hideSearchBrowser(app, google);
        search("hidden Google");
        Assert.assertEquals("test.browser", nextPackage());
        GboardSpacebarGestureSettings.hideSearchBrowser(app, "test.browser");
        search("all hidden");
        Assert.assertNull(Shadows.shadowOf(app).getNextStartedActivity());
    }

    private String nextPackage() {
        Intent launch = Shadows.shadowOf(app).getNextStartedActivity();
        Assert.assertNotNull(launch);
        Assert.assertNotNull(launch.getComponent());
        return launch.getComponent().getPackageName();
    }

    @Test
    public void preferredHandlerBeatsOtherBrowsersButNeverOverridesManualChoice() {
        install("test.zdefault", null);
        install("test.alternate", null);
        IntentFilter filter = new IntentFilter(Intent.ACTION_VIEW);
        filter.addCategory(Intent.CATEGORY_DEFAULT);
        filter.addCategory(Intent.CATEGORY_BROWSABLE);
        filter.addDataScheme("https");
        ComponentName preferred = new ComponentName("test.zdefault", "test.zdefault.Browser");
        app.getPackageManager().addPreferredActivity(filter, IntentFilter.MATCH_CATEGORY_SCHEME,
                new ComponentName[] {preferred, new ComponentName("test.alternate", "test.alternate.Browser")},
                preferred);
        GboardSpacebarGestureSettings.writeSearchBrowser(app, "system_default");
        search("upgraded install");
        Assert.assertEquals("test.zdefault", nextPackage());
        GboardSpacebarGestureSettings.hideSearchBrowser(app, "test.zdefault");
        search("other compatible browser");
        Assert.assertEquals("test.alternate", nextPackage());
        GboardSpacebarGestureSettings.writeSearchBrowser(app, "test.alternate");
        installSearchApp("com.google.android.googlequicksearchbox", "Google");
        search("manual override");
        Assert.assertEquals("test.alternate", nextPackage());
    }

    @Test
    public void combinedModeRoutesExactlyOneGestureAndIgnoresSensitiveSelections() {
        EditText internal = new EditText(app);
        internal.setText("one two");
        internal.setSelection(7, 4);
        String selected = GboardSpacebarWebSearch.selectedText(editor, null, internal);
        Assert.assertEquals("two", selected);
        String combined = GboardSpacebarGestureSettings.SEARCH_AND_CURSOR;
        Assert.assertFalse(GboardSpacebarGestureSettings.useSearchGesture(
                GboardSpacebarGestureSettings.CURSOR_CONTROL, selected));
        Assert.assertTrue(GboardSpacebarGestureSettings.useSearchGesture(
                GboardSpacebarGestureSettings.WEB_SEARCH, null));
        GboardSpacebarGestureState state = new GboardSpacebarGestureState();
        state.beginSpaceTracking(0, 0, 0, 0);
        state.onLongPressTimeout(GboardSpacebarGestureSettings.useSearchGesture(combined, selected));
        Assert.assertEquals(GboardSpacebarGestureState.State.CONSUMED_DRAIN, state.getState());
        state.onUpOrCancel();
        internal.setSelection(2);
        selected = GboardSpacebarWebSearch.selectedText(editor, null, internal);
        Assert.assertNull(selected);
        state.beginSpaceTracking(0, 0, 0, 0);
        state.onLongPressTimeout(GboardSpacebarGestureSettings.useSearchGesture(combined, selected));
        Assert.assertEquals(GboardSpacebarGestureState.State.CURSOR_MODE, state.getState());
        internal.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        internal.setSelection(0, 3);
        Assert.assertNull(GboardSpacebarWebSearch.selectedText(editor, null, internal));
    }

    @Test
    public void noCompatibleAppsDisablesPickerAndHidesStaleSelection() {
        GboardSpacebarGestureSettings.writeLongPressAction(app, GboardSpacebarGestureSettings.WEB_SEARCH);
        GboardSpacebarGestureSettings.writeSearchBrowser(app, "test.removed");
        GboardLanguageSettingsFeature feature = new GboardLanguageSettingsFeature(app);
        GboardPatchesSettingsTestHost host = new GboardPatchesSettingsTestHost(app);
        GboardPatchesSettingsContract.SelectorRow picker = (GboardPatchesSettingsContract.SelectorRow)
                feature.buildScreen(host).getSections().get(1).getItems().get(1);
        Assert.assertFalse(picker.isEnabled());
        Assert.assertNull(picker.getCurrentValue());
    }

    @Test
    public void missingBrowserDoesNotFallBackToAnotherInstalledBrowser() {
        search("no browser");
        install("test.remaining", null);
        GboardSpacebarGestureSettings.writeSearchBrowser(app, "test.removed");
        search("do not redirect");
        Assert.assertNull(Shadows.shadowOf(app).getNextStartedActivity());
    }

    @Test
    public void blankPasswordAndEmptyInternalEditorNeverLaunch() {
        install("test.browser", null);
        GboardSpacebarGestureSettings.writeSearchBrowser(app, "test.browser");
        search(null);
        search("");
        search("\u00a0\u2003");
        search(" \t\n");
        editor.inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
        search("private");
        EditText internal = new EditText(app);
        internal.setText("unselected");
        internal.setSelection(3);
        GboardSpacebarWebSearch.search(app, GboardSpacebarWebSearch.selectedText(editor, null, internal));
        Assert.assertNull(Shadows.shadowOf(app).getNextStartedActivity());
    }

    @Test
    public void internalEditorUsesReversedSelectionAndChosenBrowser() {
        install("test.chosen", null);
        GboardSpacebarGestureSettings.writeSearchBrowser(app, "test.chosen");
        EditText internal = new EditText(app);
        internal.setText("one two three");
        internal.setSelection(7, 4);
        GboardSpacebarWebSearch.search(app, GboardSpacebarWebSearch.selectedText(editor, null, internal));
        Intent launched = Shadows.shadowOf(app).getNextStartedActivity();
        Assert.assertNotNull(launched);
        Assert.assertEquals("test.chosen", launched.getComponent().getPackageName());
        Assert.assertEquals("two", launched.getData().getQueryParameter("q"));
    }
}
