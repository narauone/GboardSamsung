package dev.jason.gboardpatches.extension.settings;

import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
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
import java.util.Collections;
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
                    new String[] {"Browser", "Browser", "Removed"},
                    new String[] {"test.second", "test.first", "test.removed"},
                    "test.second", Collections.emptySet(), ignored -> true, ignored -> { });
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            ExecutorService executor = ReflectionHelpers.getField(activity, "backgroundStateExecutor");
            executor.submit(() -> { }).get(5, TimeUnit.SECONDS);
            Shadows.shadowOf(Looper.getMainLooper()).idle();

            Dialog dialog = ShadowDialog.getLatestDialog();
            List<ImageView> icons = new ArrayList<>();
            collectIcons(dialog.getWindow().getDecorView(), icons);
            Assert.assertEquals(3, icons.size());
            Assert.assertSame(second, icons.get(0).getDrawable());
            Assert.assertSame(first, icons.get(1).getDrawable());
            Assert.assertTrue(icons.get(2).getDrawable() instanceof GboardPatchesIcons.IconDrawable);
            Assert.assertTrue(((View) icons.get(0).getParent()).isSelected());
            Assert.assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO,
                    icons.get(0).getImportantForAccessibility());
            dialog.dismiss();
        }
    }

    @Test
    public void longPressRequiresConfirmationAndKeepsHiddenAppsRestorable() {
        try (var controller = Robolectric.buildActivity(GboardPatchesSettingsActivity.class).setup()) {
            List<String> removed = new ArrayList<>();
            List<String> selected = new ArrayList<>();
            GboardPatchesSettingsContract.showAppChoiceDialog(controller.get(), "Browser",
                    new String[] {"First", "Second"}, new String[] {"one", "two"}, "one",
                    Collections.singleton("two"), removed::add, selected::add);
            Dialog dialog = ShadowDialog.getLatestDialog();
            List<ImageView> icons = new ArrayList<>();
            collectIcons(dialog.getWindow().getDecorView(), icons);
            ViewGroup row = (ViewGroup) icons.get(0).getParent();
            ViewGroup options = (ViewGroup) row.getParent();
            Assert.assertFalse(row.getChildAt(row.getChildCount() - 1) instanceof ImageButton);
            Assert.assertTrue(row.performLongClick());
            AlertDialog confirm = (AlertDialog) ShadowDialog.getLatestDialog();
            for (int action : new int[] {AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE}) {
                TextView button = confirm.getButton(action);
                for (var drawable : button.getCompoundDrawablesRelative()) Assert.assertNull(drawable);
                Assert.assertTrue(button.getMinHeight() >= 48 * confirm.getContext().getResources().getDisplayMetrics().density);
            }
            confirm.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            Assert.assertTrue(removed.isEmpty());
            Assert.assertTrue(selected.isEmpty());
            Assert.assertTrue(row.isSelected());

            Assert.assertTrue(row.performLongClick());
            confirm = (AlertDialog) ShadowDialog.getLatestDialog();
            Assert.assertEquals("Hide", confirm.getButton(AlertDialog.BUTTON_POSITIVE).getText());
            confirm.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            Assert.assertFalse(row.isLongClickable());
            Assert.assertEquals(Collections.singletonList("one"), removed);
            Assert.assertTrue(selected.isEmpty());
            Assert.assertTrue(dialog.isShowing());
            Assert.assertFalse(row.isSelected());
            Assert.assertEquals(2, options.getChildCount());
            ViewGroup hidden = (ViewGroup) row.getParent();
            Assert.assertEquals(View.GONE, hidden.getVisibility());
            TextView restore = (TextView) options.getChildAt(0);
            Assert.assertEquals("Restore and select a hidden app", restore.getText().toString());
            restore.performClick();
            Assert.assertEquals(View.VISIBLE, hidden.getVisibility());
            Assert.assertEquals(2, hidden.getChildCount());
            row.performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            Assert.assertEquals(Collections.singletonList("one"), selected);
            Assert.assertFalse(dialog.isShowing());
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
        if (view instanceof ImageButton) return;
        if (view instanceof ImageView icon) {
            ViewGroup row = (ViewGroup) icon.getParent();
            Assert.assertTrue(row.getChildAt(row.indexOfChild(icon) + 1) instanceof TextView);
            icons.add(icon);
        } else if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) collectIcons(group.getChildAt(i), icons);
        }
    }
}
