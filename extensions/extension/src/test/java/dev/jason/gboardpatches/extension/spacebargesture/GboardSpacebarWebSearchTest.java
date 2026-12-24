package dev.jason.gboardpatches.extension.spacebargesture;

import android.app.Application;
import android.app.SearchManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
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
        GboardSpacebarWebSearch.search(app, editor, connection, null);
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
                    GboardPatchesSettingsContract.StringValueConsumer consumer, String[] iconPackages) {
                Assert.assertArrayEquals(new String[] {"Google"}, labels);
                Assert.assertArrayEquals(new String[] {google}, iconPackages);
                Assert.assertArrayEquals(iconPackages, values);
                Assert.assertEquals("", current);
                consumer.accept(values[0]);
            }
        };
        GboardLanguageSettingsFeature feature = new GboardLanguageSettingsFeature(app);
        GboardPatchesSettingsContract.SelectorRow picker = (GboardPatchesSettingsContract.SelectorRow)
                feature.buildScreen(host).getSections().get(1).getItems().get(1);
        Assert.assertTrue(picker.isEnabled());
        Assert.assertNull(picker.getCurrentValue());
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
        installSearchApp("test.search", "Search");
        install("test.browser", null);
        Assert.assertTrue(GboardSpacebarWebSearch.browserLabels(app).containsKey("test.search"));
        GboardSpacebarGestureSettings.writeSearchBrowser(app, "test.search");
        search("   ");
        Shadows.shadowOf(app.getPackageManager()).removeActivity(
                new ComponentName("test.search", "test.search.Search"));
        search("do not redirect");
        Assert.assertNull(Shadows.shadowOf(app).getNextStartedActivity());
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
    public void unsetAndLegacySystemDefaultNeverLaunchEvenWithOneBrowser() {
        install("test.browser", null);
        search("fresh install");
        GboardSpacebarGestureSettings.writeSearchBrowser(app, "system_default");
        Assert.assertEquals("", GboardSpacebarGestureSettings.readSearchBrowser(app));
        search("upgraded install");
        Assert.assertNull(Shadows.shadowOf(app).getNextStartedActivity());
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
        GboardSpacebarWebSearch.search(app, editor, null, internal);
        Assert.assertNull(Shadows.shadowOf(app).getNextStartedActivity());
    }

    @Test
    public void internalEditorUsesReversedSelectionAndChosenBrowser() {
        install("test.chosen", null);
        GboardSpacebarGestureSettings.writeSearchBrowser(app, "test.chosen");
        EditText internal = new EditText(app);
        internal.setText("one two three");
        internal.setSelection(7, 4);
        GboardSpacebarWebSearch.search(app, editor, null, internal);
        Intent launched = Shadows.shadowOf(app).getNextStartedActivity();
        Assert.assertNotNull(launched);
        Assert.assertEquals("test.chosen", launched.getComponent().getPackageName());
        Assert.assertEquals("two", launched.getData().getQueryParameter("q"));
    }
}
