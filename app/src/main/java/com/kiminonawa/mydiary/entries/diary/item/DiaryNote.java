package com.kiminonawa.mydiary.entries.diary.item;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;

import com.kiminonawa.mydiary.R;

import org.json.JSONObject;

/**
 * A post-it stuck on the page of the entry, like in a real notebook: a little square of pastel paper with a piece of
 * tape, a bit crooked, written by hand. It can be on the left, in the middle or on the right, and it can be moved
 * up or down holding the finger on it (like the photos).
 * <p>
 * Saved as JSON: {"t":"the text","c":0,"a":2} (c the color, a the side).
 */
public class DiaryNote implements IDairyRow {

    //Yellow, pink, green, blue, lilac
    public static final int[] COLORS = {0xFFFFF59D, 0xFFF8BBD0, 0xFFC5E1A5, 0xFFB3E5FC, 0xFFD1C4E9};
    public static final int INK = 0xFF3B2F20;
    private static final float[] TILTS = {-2.5f, 1.2f, 2.5f};

    private final Context context;
    private final FrameLayout root;
    private final LinearLayout note;
    private final EditText text;
    private final LinearLayout controls;
    private final ImageView IV_delete;
    private final View colorDot;
    //The keyboard input of the text (taken away while only reading, given back to write)
    private final android.text.method.KeyListener keyListener;
    private int color = 0;
    private int side = 2;
    private int position;
    private boolean editMode;

    public DiaryNote(Context context) {
        this.context = context;
        root = new FrameLayout(context);
        root.setClipChildren(false);
        root.setPadding(0, dp(10), 0, dp(10));
        root.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        //So it can be dragged up or down like a photo
        root.setTag(R.id.diary_movable_row, Boolean.TRUE);

        note = new LinearLayout(context);
        note.setOrientation(LinearLayout.VERTICAL);
        note.setPadding(dp(14), dp(16), dp(14), dp(10));
        note.setElevation(dp(4));
        note.setMinimumHeight(dp(110));

        text = new EditText(context);
        text.setBackground(null);
        text.setTextColor(INK);
        text.setHintTextColor(0x803B2F20);
        text.setHint(R.string.note_hint);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        text.setPadding(0, 0, 0, 0);
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        text.setGravity(Gravity.TOP | Gravity.START);
        try {
            text.setTypeface(Typeface.createFromAsset(context.getAssets(), "fonts/nb_caveat.ttf"));
        } catch (RuntimeException ignored) {
        }
        note.addView(text, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        //While writing: change the color, the side, move it, delete it
        controls = new LinearLayout(context);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        colorDot = new View(context);
        colorDot.setContentDescription(context.getString(R.string.note_color));
        colorDot.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                color = (color + 1) % COLORS.length;
                paint();
            }
        });
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(dp(30), dp(30));
        dotParams.rightMargin = dp(10);
        controls.addView(colorDot, dotParams);
        TextView sideButton = smallButton(R.string.note_side);
        sideButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                side = (side + 1) % 3;
                place();
            }
        });
        controls.addView(sideButton);
        TextView moveButton = smallButton(R.string.note_move);
        moveButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Toast.makeText(v.getContext(), R.string.note_move_hint, Toast.LENGTH_SHORT).show();
            }
        });
        controls.addView(moveButton);
        IV_delete = new ImageView(context);
        IV_delete.setId(R.id.IV_diary_note_delete);
        IV_delete.setImageResource(R.drawable.ic_delete_white_24dp);
        IV_delete.setBackgroundColor(ContextCompat.getColor(context, R.color.diary_photo_layout_delete_bg));
        IV_delete.setPadding(dp(4), dp(4), dp(4), dp(4));
        IV_delete.setContentDescription(context.getString(R.string.note_delete));
        LinearLayout.LayoutParams deleteParams = new LinearLayout.LayoutParams(dp(30), dp(30));
        deleteParams.leftMargin = dp(6);
        controls.addView(IV_delete, deleteParams);
        LinearLayout.LayoutParams controlsParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        controlsParams.topMargin = dp(8);
        note.addView(controls, controlsParams);

        root.addView(note);
        keyListener = text.getKeyListener();
        setEditMode(false);
        paint();
        place();
    }

    private TextView smallButton(int label) {
        TextView button = new TextView(context);
        button.setText(label);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        button.setTextColor(INK);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(30));
        button.setPadding(dp(8), 0, dp(8), 0);
        GradientDrawable border = new GradientDrawable();
        border.setColor(0x33FFFFFF);
        border.setStroke(Math.max(1, dp(1)), 0x663B2F20);
        border.setCornerRadius(dp(15));
        button.setBackground(border);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(30));
        params.rightMargin = dp(6);
        button.setLayoutParams(params);
        return button;
    }

    private int dp(float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    /**
     * The paper of its color, with the piece of tape on top.
     */
    private void paint() {
        GradientDrawable paper = new GradientDrawable();
        paper.setColor(COLORS[color]);
        paper.setCornerRadius(dp(2));
        if (android.os.Build.VERSION.SDK_INT >= 23) {
            GradientDrawable tape = new GradientDrawable();
            tape.setColor(0xB3FFFFFF);
            android.graphics.drawable.LayerDrawable layers =
                    new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{paper, tape});
            layers.setLayerGravity(1, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            layers.setLayerSize(1, dp(46), dp(12));
            note.setBackground(layers);
        } else {
            note.setBackground(paper);
        }
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(COLORS[(color + 1) % COLORS.length]);
        dot.setStroke(Math.max(1, dp(1.5f)), 0x993B2F20);
        colorDot.setBackground(dot);
    }

    /**
     * Its side of the page and how crooked it is.
     */
    private void place() {
        int width = Math.round(DiaryItemHelper.getVisibleWidth(context) * 0.62f);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(width, FrameLayout.LayoutParams.WRAP_CONTENT);
        params.gravity = side == 0 ? Gravity.START : (side == 1 ? Gravity.CENTER_HORIZONTAL : Gravity.END);
        params.leftMargin = dp(10);
        params.rightMargin = dp(10);
        note.setLayoutParams(params);
        note.setRotation(TILTS[side]);
    }

    public void setDeleteClickListener(View.OnClickListener listener) {
        IV_delete.setOnClickListener(listener);
    }

    /**
     * Holding the finger on the post-it (not on its text): it can be moved up or down.
     */
    public void setLongClickListener(View.OnLongClickListener listener) {
        note.setOnLongClickListener(listener);
        for (int i = 0; i < controls.getChildCount(); i++) {
            controls.getChildAt(i).setOnLongClickListener(listener);
        }
    }

    @Override
    public void setContent(String content) {
        String value = "";
        color = 0;
        side = 2;
        if (content != null && content.length() > 0) {
            try {
                JSONObject json = new JSONObject(content);
                value = json.optString("t", "");
                color = Math.max(0, Math.min(COLORS.length - 1, json.optInt("c", 0)));
                side = Math.max(0, Math.min(2, json.optInt("a", 2)));
            } catch (Exception e) {
                value = content;
            }
        }
        text.setText(value);
        paint();
        place();
    }

    @Override
    public String getContent() {
        try {
            JSONObject json = new JSONObject();
            json.put("t", text.getText().toString());
            json.put("c", color);
            json.put("a", side);
            return json.toString();
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * The text of a saved post-it (for the summaries, the search and the book).
     */
    public static String textOf(String content) {
        try {
            return new JSONObject(content).optString("t", "");
        } catch (Exception e) {
            return content == null ? "" : content;
        }
    }

    public static int colorOf(String content) {
        try {
            return Math.max(0, Math.min(COLORS.length - 1, new JSONObject(content).optInt("c", 0)));
        } catch (Exception e) {
            return 0;
        }
    }

    public static int sideOf(String content) {
        try {
            return Math.max(0, Math.min(2, new JSONObject(content).optInt("a", 2)));
        } catch (Exception e) {
            return 2;
        }
    }

    public EditText getEditText() {
        return text;
    }

    @Override
    public int getType() {
        return TYPE_NOTE;
    }

    @Override
    public View getView() {
        return root;
    }

    @Override
    public void setEditMode(boolean isEditMode) {
        editMode = isEditMode;
        controls.setVisibility(isEditMode ? View.VISIBLE : View.GONE);
        text.setFocusable(isEditMode);
        text.setFocusableInTouchMode(isEditMode);
        text.setCursorVisible(isEditMode);
        text.setLongClickable(isEditMode);
        if (isEditMode) {
            text.setKeyListener(keyListener);
            text.setHint(R.string.note_hint);
        } else {
            text.setKeyListener(null);
            text.setHint(null);
        }
    }

    @Override
    public void setPosition(int position) {
        this.position = position;
        IV_delete.setTag(position);
    }

    @Override
    public int getPosition() {
        return position;
    }
}
