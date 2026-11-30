package com.kiminonawa.mydiary.entries.diary.editor;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.kiminonawa.mydiary.R;
import com.kiminonawa.mydiary.entries.diary.area.PhotoArea;
import com.kiminonawa.mydiary.entries.diary.item.DiaryPhoto;
import com.kiminonawa.mydiary.shared.ThemeManager;

/**
 * How a photo is stuck on the page, like in a real notebook: small, medium or big; on the left, in the middle or on
 * the right; straight or a bit crooked. The photo changes while the buttons are touched.
 */
public final class PhotoPlaceDialog {

    private PhotoPlaceDialog() {
    }

    public static void show(final Activity activity, final DiaryPhoto photo) {
        PhotoArea.Placement now = photo.getArea().place;
        final int[] values = {now == null ? 2 : now.size, now == null ? 1 : now.side, now != null && now.tilt ? 1 : 0};
        final float density = activity.getResources().getDisplayMetrics().density;
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * density);
        content.setPadding(pad, Math.round(8 * density), pad, 0);
        int[][] labels = {
                {R.string.photo_place_size, R.string.photo_place_small, R.string.photo_place_medium, R.string.photo_place_big},
                {R.string.photo_place_side, R.string.photo_place_left, R.string.photo_place_middle, R.string.photo_place_right},
                {R.string.photo_place_tilt, R.string.photo_place_straight, R.string.photo_place_crooked, 0}};
        for (int r = 0; r < labels.length; r++) {
            final int row = r;
            TextView title = new TextView(activity);
            title.setText(labels[r][0]);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            title.setPadding(0, Math.round(12 * density), 0, Math.round(6 * density));
            content.addView(title);
            final LinearLayout buttons = new LinearLayout(activity);
            buttons.setOrientation(LinearLayout.HORIZONTAL);
            content.addView(buttons);
            for (int b = 1; b < labels[r].length; b++) {
                if (labels[r][b] == 0) {
                    continue;
                }
                final int value = b - 1;
                TextView button = new TextView(activity);
                button.setText(labels[r][b]);
                button.setGravity(Gravity.CENTER);
                button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                button.setMinHeight(Math.round(42 * density));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, Math.round(42 * density), 1f);
                params.rightMargin = Math.round(6 * density);
                buttons.addView(button, params);
                button.setOnClickListener(new android.view.View.OnClickListener() {
                    @Override
                    public void onClick(android.view.View v) {
                        values[row] = value;
                        paint(activity, buttons, value, density);
                        photo.setArea(photo.getArea().withPlace(
                                new PhotoArea.Placement(values[0], values[1], values[2] == 1)));
                    }
                });
            }
            paint(activity, buttons, values[r], density);
        }
        new AlertDialog.Builder(activity)
                .setTitle(R.string.photo_place)
                .setView(content)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private static void paint(Activity activity, LinearLayout buttons, int selected, float density) {
        int main = ThemeManager.getInstance().getThemeMainColor(activity);
        for (int i = 0; i < buttons.getChildCount(); i++) {
            TextView button = (TextView) buttons.getChildAt(i);
            GradientDrawable background = new GradientDrawable();
            background.setCornerRadius(21 * density);
            background.setStroke(Math.max(1, Math.round(density)), main);
            background.setColor(i == selected ? main : 0);
            button.setBackground(background);
            button.setTextColor(i == selected ? 0xFFFFFFFF : main);
        }
    }
}
