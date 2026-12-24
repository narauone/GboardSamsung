package dev.jason.gboardpatches.extension.settings;

import static org.junit.Assert.*;
import static org.robolectric.util.ReflectionHelpers.*;

import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE, qualifiers = "en-xhdpi")
public final class GboardPrimaryActionLayoutTest {
    @Test public void portrait() { checkLayout(720, 1520, 85); }
    @Test public void landscape() { checkLayout(1520, 720, 60); }
    @Test public void shortList() { checkLayout(720, 1520, 1); }

    private void checkLayout(int width, int height, int count) {
        try (var controller = Robolectric.buildActivity(GboardPatchesSettingsActivity.class).setup()) {
            var activity = controller.get();
            var presses = new AtomicInteger();
            var action = new GboardPatchesSettingsContract.CommandRow("Restore selected modules",
                    "Full replace (exact backup state)", true, presses::incrementAndGet);
            var section = new GboardPatchesSettingsContract.Section(null,
                    Collections.nCopies(count, new GboardPatchesSettingsContract.InfoRow(
                            "Color palette", "Added", true)));
            var screen = new GboardPatchesSettingsContract.Screen("Review", "", "Review", null,
                    Collections.emptyList(), Collections.singletonList(section),
                    GboardPatchesSettingsContract.RefreshPolicy.none(),
                    GboardPatchesSettingsContract.PanelStyle.FLAT, action);
            callInstanceMethod(activity, "applyScreen",
                    ClassParameter.from(GboardPatchesSettingsContract.Screen.class, screen));
            ScrollView list = getField(activity, "contentScrollView");
            LinearLayout footer = getField(activity, "screenActionContainer");
            View panel = getField(activity, "panelContainer");
            View shell = (View) footer.getParent();
            shell.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
            shell.layout(0, 0, width, height);
            LinearLayout card = (LinearLayout) footer.getChildAt(0);
            ImageButton keyboard = (ImageButton) card.getChildAt(card.getChildCount() - 1);
            assertTrue(card.getElevation() > 0);
            assertEquals(96, keyboard.getMeasuredWidth());
            assertTrue(keyboard.getRight() <= card.getWidth());
            assertTrue(keyboard.getLeft() >= card.getChildAt(card.getChildCount() - 2).getRight());
            assertTrue(footer.getY() + card.getBottom() <= height);
            if (count > 1) assertTrue(footer.getY() >= list.getBottom());
            list.scrollTo(0, panel.getBottom());
            callInstanceMethod(activity, "positionScreenAction", ClassParameter.from(boolean.class, false));
            int offset = getField(activity, "actionOffset");
            assertEquals(list.getTop() + panel.getBottom() - list.getScrollY(),
                    footer.getTop() + offset);
            assertTrue(keyboard.performClick());
            assertEquals(0, presses.get());
        }
    }
}
