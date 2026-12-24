package dev.jason.gboardpatches.extension.settings;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.util.ReflectionHelpers;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE)
public final class GboardPatchesAppChoiceDialogTest {
    @Test
    public void iconsFollowPackagesEvenWhenLabelsMatchAndMissingAppsKeepTheGlobe() throws Exception {
        try (var controller = Robolectric.buildActivity(GboardPatchesSettingsActivity.class).setup()) {
            GboardPatchesSettingsActivity activity = controller.get();
            ColorDrawable first = new ColorDrawable(Color.RED);
            ColorDrawable second = new ColorDrawable(Color.BLUE);
            var pm = Shadows.shadowOf(activity.getPackageManager());
            pm.setApplicationIcon("test.first", first);
            pm.setApplicationIcon("test.second", second);
            GboardPatchesSettingsContract.showAppChoiceDialog(activity, "Browser",
                    new String[] {"System default", "Browser", "Browser", "Removed"},
                    new String[] {"default", "test.second", "test.first", "test.removed"},
                    "test.second", "default", ignored -> { });
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            ExecutorService executor = ReflectionHelpers.getField(activity, "backgroundStateExecutor");
            executor.submit(() -> { }).get(5, TimeUnit.SECONDS);
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            Dialog dialog = ShadowDialog.getLatestDialog();
            List<ImageView> icons = new ArrayList<>();
            collectIcons(dialog.getWindow().getDecorView(), icons);
            Assert.assertEquals(4, icons.size());
            Assert.assertTrue(icons.get(0).getDrawable() instanceof GboardPatchesIcons.IconDrawable);
            Assert.assertSame(second, icons.get(1).getDrawable());
            Assert.assertSame(first, icons.get(2).getDrawable());
            Assert.assertNotNull(icons.get(3).getDrawable());
            Assert.assertTrue(((View) icons.get(1).getParent()).isSelected());
            Assert.assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO,
                    icons.get(1).getImportantForAccessibility());
            dialog.dismiss();
        }
    }

    @Test
    public void ordinaryChoiceRowsStayTextOnly() {
        try (var controller = Robolectric.buildActivity(GboardPatchesSettingsActivity.class).setup()) {
            controller.get().showChoiceDialog("Action", new String[] {"Cursor Control", "Web Search"},
                    new String[] {"cursor", "web"}, "cursor", null, null, ignored -> { });
            Dialog dialog = ShadowDialog.getLatestDialog();
            List<ImageView> icons = new ArrayList<>();
            collectIcons(dialog.getWindow().getDecorView(), icons);
            Assert.assertTrue(icons.isEmpty());
            dialog.dismiss();
        }
    }

    private static void collectIcons(View view, List<ImageView> icons) {
        if (view instanceof ImageView icon) {
            ViewGroup row = (ViewGroup) icon.getParent();
            Assert.assertTrue(row.getChildAt(row.indexOfChild(icon) + 1) instanceof TextView);
            icons.add(icon);
        } else if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) collectIcons(group.getChildAt(i), icons);
        }
    }
}
