package dev.jason.gboardpatches.extension.spacebargesture;

import android.app.Application;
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

    private void search(String selection) {
        BaseInputConnection connection = new BaseInputConnection(new EditText(app), false) {
            @Override public CharSequence getSelectedText(int flags) {
                return selection;
            }
        };
        GboardSpacebarWebSearch.search(app, editor, connection, null);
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
    public void internalEditorUsesReversedSelectionAndDefaultBrowser() {
        install("test.default", null);
        EditText internal = new EditText(app);
        internal.setText("one two three");
        internal.setSelection(7, 4);
        GboardSpacebarWebSearch.search(app, editor, null, internal);
        Intent launched = Shadows.shadowOf(app).getNextStartedActivity();
        Assert.assertNotNull(launched);
        Assert.assertEquals("test.default", launched.getComponent().getPackageName());
        Assert.assertEquals("two", launched.getData().getQueryParameter("q"));
    }
}
