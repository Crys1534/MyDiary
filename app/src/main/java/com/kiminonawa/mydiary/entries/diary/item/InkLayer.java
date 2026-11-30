package com.kiminonawa.mydiary.entries.diary.item;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.kiminonawa.mydiary.R;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * The free highlighter: pastel strokes made with the finger over the page of the entry, like a real highlighter
 * (they are not tied to the letters). While marking, a magnifying glass shows what is under the finger, and the page
 * can be made bigger pinching it with two fingers.
 * <p>
 * Each stroke belongs to a row of the entry (the one where it began): it moves with it when rows are added above.
 * Saved as one more item of the entry (type TYPE_INK, at the end), JSON:
 * {"s":[{"r":row,"c":color,"w":width dp,"p":[x,y,x,y...]}]}, x in thousandths of the width, y in tenths of dp from
 * the top of the row.
 */
public class InkLayer {

    private static class Stroke {
        IDairyRow anchor;
        int color;
        float width;
        final List<float[]> points = new ArrayList<>();
    }

    private final DiaryItemHelper helper;
    private final LinearLayout container;
    private final List<Stroke> strokes = new ArrayList<>();
    private final InkDrawable drawable = new InkDrawable();
    private boolean attached;
    private Session session;

    public InkLayer(DiaryItemHelper helper, LinearLayout container) {
        this.helper = helper;
        this.container = container;
    }

    private float density() {
        return container.getResources().getDisplayMetrics().density;
    }

    private void attach() {
        if (attached) {
            return;
        }
        attached = true;
        container.getOverlay().add(drawable);
        drawable.setBounds(0, 0, Math.max(1, container.getWidth()), Math.max(1, container.getHeight()));
        container.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override
            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                drawable.setBounds(0, 0, Math.max(1, right - left), Math.max(1, bottom - top));
                drawable.invalidateSelf();
            }
        });
    }

    public boolean isEmpty() {
        return strokes.isEmpty();
    }

    public void clear() {
        strokes.clear();
        drawable.invalidateSelf();
    }

    /**
     * The saved strokes of the entry (the rows of the entry are already made).
     */
    public void load(String json) {
        strokes.clear();
        if (json != null && json.length() > 0) {
            try {
                JSONArray list = new JSONObject(json).optJSONArray("s");
                for (int i = 0; list != null && i < list.length(); i++) {
                    JSONObject item = list.getJSONObject(i);
                    int row = item.optInt("r", -1);
                    if (row < 0 || row >= helper.getItemSize()) {
                        continue;
                    }
                    Stroke stroke = new Stroke();
                    stroke.anchor = helper.get(row);
                    stroke.color = Math.max(0, Math.min(RichText.HIGHLIGHT_COLORS.length - 1, item.optInt("c", 0)));
                    stroke.width = (float) item.optDouble("w", 16);
                    JSONArray p = item.optJSONArray("p");
                    for (int k = 0; p != null && k + 1 < p.length(); k += 2) {
                        stroke.points.add(new float[]{p.getInt(k) / 1000f, p.getInt(k + 1) / 10f});
                    }
                    if (stroke.points.size() > 0) {
                        strokes.add(stroke);
                    }
                }
            } catch (Exception ignored) {
                //Strokes that can not be read are left out
            }
        }
        attach();
        drawable.invalidateSelf();
    }

    /**
     * What is saved (null when there is nothing marked).
     */
    public String toJson() {
        try {
            JSONArray list = new JSONArray();
            for (Stroke stroke : strokes) {
                int row = helper.indexOf(stroke.anchor);
                if (row < 0) {
                    continue;
                }
                JSONObject item = new JSONObject();
                item.put("r", row);
                item.put("c", stroke.color);
                item.put("w", stroke.width);
                JSONArray p = new JSONArray();
                for (float[] point : stroke.points) {
                    p.put(Math.round(point[0] * 1000));
                    p.put(Math.round(point[1] * 10));
                }
                item.put("p", p);
                list.put(item);
            }
            if (list.length() == 0) {
                return null;
            }
            return new JSONObject().put("s", list).toString();
        } catch (Exception e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ drawing the strokes

    private class InkDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        InkDrawable() {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.BUTT);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(Canvas canvas) {
            float width = container.getWidth();
            float d = density();
            for (Stroke stroke : strokes) {
                View row = stroke.anchor == null ? null : stroke.anchor.getView();
                if (row == null || row.getParent() != container || row.getVisibility() == View.GONE) {
                    continue;
                }
                float top = row.getTop();
                path.reset();
                for (int i = 0; i < stroke.points.size(); i++) {
                    float[] p = stroke.points.get(i);
                    float x = p[0] * width, y = top + p[1] * d;
                    if (i == 0) {
                        path.moveTo(x, y);
                    } else {
                        float[] before = stroke.points.get(i - 1);
                        float bx = before[0] * width, by = top + before[1] * d;
                        path.quadTo(bx, by, (bx + x) / 2f, (by + y) / 2f);
                    }
                }
                if (stroke.points.size() == 1) {
                    float[] p = stroke.points.get(0);
                    path.lineTo(p[0] * width + 1, top + p[1] * d);
                }
                paint.setColor(RichText.HIGHLIGHT_COLORS[stroke.color]);
                paint.setStrokeWidth(stroke.width * d);
                canvas.drawPath(path, paint);
            }
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    // ------------------------------------------------------------------ marking with the finger

    public boolean isDrawing() {
        return session != null;
    }

    /**
     * Begins to mark with the finger (the bar with the colors appears over the page).
     */
    public void startDrawing(Activity activity) {
        if (session != null) {
            return;
        }
        ScrollView scroll = null;
        ViewParent parent = container.getParent();
        while (parent != null && !(parent instanceof ScrollView)) {
            parent = parent.getParent();
        }
        if (parent == null) {
            return;
        }
        scroll = (ScrollView) parent;
        View root = scroll.getRootView();
        if (!(root instanceof FrameLayout)) {
            return;
        }
        attach();
        //The keyboard goes away: the finger marks now
        InputMethodManager keyboard = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (keyboard != null) {
            keyboard.hideSoftInputFromWindow(scroll.getWindowToken(), 0);
        }
        View focus = activity.getCurrentFocus();
        if (focus != null) {
            focus.clearFocus();
        }
        session = new Session(activity, scroll, (FrameLayout) root);
    }

    public void stopDrawing() {
        if (session != null) {
            session.end();
            session = null;
        }
    }

    private class Session {
        private final ScrollView scroll;
        private final FrameLayout root;
        private final View touch;
        private final LinearLayout bar;
        private final List<View> dots = new ArrayList<>();
        private final List<Stroke> made = new ArrayList<>();
        private final ScaleGestureDetector scaler;
        private Object magnifier;
        private int color = 0;
        private boolean erasing;
        private Stroke current;
        private float zoom = 1f, lastFocusX, lastFocusY;
        private boolean twoFingers;
        private ImageView eraserButton;

        Session(Activity activity, ScrollView scroll, FrameLayout root) {
            this.scroll = scroll;
            this.root = root;
            final float d = density();
            int[] at = new int[2];
            scroll.getLocationInWindow(at);
            int[] rootAt = new int[2];
            root.getLocationInWindow(rootAt);

            touch = new View(activity);
            FrameLayout.LayoutParams touchParams = new FrameLayout.LayoutParams(scroll.getWidth(), scroll.getHeight());
            touchParams.leftMargin = at[0] - rootAt[0];
            touchParams.topMargin = at[1] - rootAt[1];
            touchParams.gravity = Gravity.TOP | Gravity.START;
            root.addView(touch, touchParams);

            //The bar: the colors, undo, eraser, done
            bar = new LinearLayout(activity);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            int pad = Math.round(8 * d);
            bar.setPadding(pad, pad, pad, pad);
            GradientDrawable barBackground = new GradientDrawable();
            barBackground.setColor(0xE6262A33);
            barBackground.setCornerRadius(26 * d);
            bar.setBackground(barBackground);
            bar.setElevation(8 * d);
            for (int i = 0; i < RichText.HIGHLIGHT_COLORS.length; i++) {
                final int index = i;
                View dot = new View(activity);
                dot.setContentDescription(activity.getResources().getStringArray(R.array.marker_colors)[i]);
                dot.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        color = index;
                        erasing = false;
                        paintBar();
                    }
                });
                LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(Math.round(34 * d), Math.round(34 * d));
                dotParams.rightMargin = Math.round(6 * d);
                bar.addView(dot, dotParams);
                dots.add(dot);
            }
            ImageView undo = icon(activity, R.drawable.ic_undo_white_24dp, R.string.ink_undo);
            undo.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!made.isEmpty()) {
                        strokes.remove(made.remove(made.size() - 1));
                        drawable.invalidateSelf();
                    }
                }
            });
            bar.addView(undo);
            eraserButton = icon(activity, R.drawable.ic_eraser_white_24dp, R.string.ink_eraser);
            eraserButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    erasing = !erasing;
                    paintBar();
                }
            });
            bar.addView(eraserButton);
            TextView done = new TextView(activity);
            done.setText(R.string.ink_done);
            done.setTextColor(0xFFFFFFFF);
            done.setTextSize(15);
            done.setGravity(Gravity.CENTER);
            done.setPadding(Math.round(12 * d), 0, Math.round(10 * d), 0);
            done.setMinHeight(Math.round(40 * d));
            done.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    stopDrawing();
                }
            });
            bar.addView(done);
            FrameLayout.LayoutParams barParams = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            barParams.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            barParams.topMargin = Math.max(0, at[1] - rootAt[1] + scroll.getHeight() - Math.round(70 * d));
            root.addView(bar, barParams);
            paintBar();

            if (Build.VERSION.SDK_INT >= 29) {
                magnifier = new android.widget.Magnifier.Builder(root)
                        .setSize(Math.round(150 * d), Math.round(80 * d))
                        .setInitialZoom(1.8f)
                        .setCornerRadius(16 * d)
                        .setDefaultSourceToMagnifierOffset(0, -Math.round(80 * d))
                        .build();
            } else if (Build.VERSION.SDK_INT >= 28) {
                magnifier = new android.widget.Magnifier(root);
            }

            scaler = new ScaleGestureDetector(activity, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override
                public boolean onScale(ScaleGestureDetector detector) {
                    float newZoom = Math.max(1f, Math.min(4f, zoom * detector.getScaleFactor()));
                    float fx = detector.getFocusX(), fy = detector.getFocusY();
                    //The point under the fingers stays under them
                    float localX = (fx - Session.this.scroll.getTranslationX()) / zoom;
                    float localY = (fy - Session.this.scroll.getTranslationY()) / zoom;
                    zoom = newZoom;
                    place(fx - zoom * localX, fy - zoom * localY);
                    return true;
                }
            });
            scroll.setPivotX(0);
            scroll.setPivotY(0);
            touch.setOnTouchListener(new View.OnTouchListener() {
                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    return onTouchEvent(event);
                }
            });
        }

        private ImageView icon(Activity activity, int image, int description) {
            float d = density();
            ImageView icon = new ImageView(activity);
            icon.setImageResource(image);
            icon.setContentDescription(activity.getString(description));
            icon.setScaleType(ImageView.ScaleType.CENTER);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(Math.round(40 * d), Math.round(40 * d));
            params.leftMargin = Math.round(2 * d);
            icon.setLayoutParams(params);
            return icon;
        }

        private void paintBar() {
            float d = density();
            for (int i = 0; i < dots.size(); i++) {
                GradientDrawable dot = new GradientDrawable();
                dot.setShape(GradientDrawable.OVAL);
                dot.setColor(RichText.HIGHLIGHT_COLORS[i] | 0xFF000000);
                dot.setStroke(Math.round((i == color && !erasing ? 3 : 1) * d), i == color && !erasing ? 0xFFFFFFFF : 0x66FFFFFF);
                dots.get(i).setBackground(dot);
            }
            GradientDrawable eraserBackground = new GradientDrawable();
            eraserBackground.setShape(GradientDrawable.OVAL);
            eraserBackground.setColor(erasing ? 0x55FFFFFF : 0);
            eraserButton.setBackground(eraserBackground);
        }

        /**
         * Moves the bigger page (it never leaves empty space at its sides).
         */
        private void place(float tx, float ty) {
            float w = scroll.getWidth(), h = scroll.getHeight();
            tx = Math.min(0, Math.max(w - w * zoom, tx));
            ty = Math.min(0, Math.max(h - h * zoom, ty));
            scroll.setScaleX(zoom);
            scroll.setScaleY(zoom);
            scroll.setTranslationX(tx);
            scroll.setTranslationY(ty);
        }

        /**
         * A point of the touch view in the coordinates of the rows (the page may be bigger and scrolled).
         */
        private float[] toContent(float x, float y) {
            int[] t = new int[2];
            touch.getLocationInWindow(t);
            int[] c = new int[2];
            container.getLocationInWindow(c);
            return new float[]{(t[0] + x - c[0]) / zoom, (t[1] + y - c[1]) / zoom};
        }

        private IDairyRow rowAt(float y) {
            IDairyRow best = null;
            for (int i = 0; i < helper.getItemSize(); i++) {
                IDairyRow row = helper.get(i);
                View view = row.getView();
                if (view == null || view.getParent() != container || view.getVisibility() == View.GONE) {
                    continue;
                }
                if (best == null || view.getTop() <= y) {
                    best = row;
                }
                if (y < view.getBottom()) {
                    break;
                }
            }
            return best;
        }

        private void magnify(float x, float y) {
            if (magnifier == null || Build.VERSION.SDK_INT < 28) {
                return;
            }
            int[] t = new int[2];
            touch.getLocationInWindow(t);
            int[] r = new int[2];
            root.getLocationInWindow(r);
            ((android.widget.Magnifier) magnifier).show(t[0] - r[0] + x, t[1] - r[1] + y);
        }

        private void hideMagnifier() {
            if (magnifier != null && Build.VERSION.SDK_INT >= 28) {
                ((android.widget.Magnifier) magnifier).dismiss();
            }
        }

        boolean onTouchEvent(MotionEvent event) {
            scaler.onTouchEvent(event);
            int action = event.getActionMasked();
            if (event.getPointerCount() > 1) {
                //Two fingers: bigger or smaller, and move the page
                float fx = (event.getX(0) + event.getX(1)) / 2f, fy = (event.getY(0) + event.getY(1)) / 2f;
                if (!twoFingers || action == MotionEvent.ACTION_POINTER_DOWN) {
                    twoFingers = true;
                    cancelStroke();
                    hideMagnifier();
                } else if (action == MotionEvent.ACTION_MOVE && !scaler.isInProgress()) {
                    float dx = fx - lastFocusX, dy = fy - lastFocusY;
                    float before = scroll.getTranslationY();
                    place(scroll.getTranslationX() + dx, before + dy);
                    float left = dy - (scroll.getTranslationY() - before);
                    if (Math.abs(left) > 0.5f) {
                        scroll.scrollBy(0, Math.round(-left / zoom));
                    }
                }
                lastFocusX = fx;
                lastFocusY = fy;
                return true;
            }
            float x = event.getX(), y = event.getY();
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    twoFingers = false;
                    if (erasing) {
                        erase(x, y);
                    } else {
                        begin(x, y);
                    }
                    magnify(x, y);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (twoFingers) {
                        return true;
                    }
                    if (erasing) {
                        erase(x, y);
                    } else {
                        extend(x, y);
                    }
                    magnify(x, y);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    hideMagnifier();
                    if (current != null && !twoFingers) {
                        made.add(current);
                    }
                    current = null;
                    twoFingers = false;
                    return true;
                default:
                    return true;
            }
        }

        private void begin(float x, float y) {
            float[] p = toContent(x, y);
            IDairyRow row = rowAt(p[1]);
            if (row == null || container.getWidth() == 0) {
                current = null;
                return;
            }
            current = new Stroke();
            current.anchor = row;
            current.color = color;
            current.width = 16;
            current.points.add(point(p, row));
            strokes.add(current);
            drawable.invalidateSelf();
        }

        private float[] point(float[] p, IDairyRow row) {
            return new float[]{p[0] / container.getWidth(), (p[1] - row.getView().getTop()) / density()};
        }

        private void extend(float x, float y) {
            if (current == null) {
                begin(x, y);
                return;
            }
            float[] p = toContent(x, y);
            float[] last = current.points.get(current.points.size() - 1);
            float[] next = point(p, current.anchor);
            float dx = (next[0] - last[0]) * container.getWidth() / density(), dy = next[1] - last[1];
            if (dx * dx + dy * dy < 4f) {
                return;
            }
            current.points.add(next);
            drawable.invalidateSelf();
        }

        private void cancelStroke() {
            if (current != null) {
                strokes.remove(current);
                current = null;
                drawable.invalidateSelf();
            }
        }

        private void erase(float x, float y) {
            float[] p = toContent(x, y);
            float d = density();
            float width = container.getWidth();
            for (int i = strokes.size() - 1; i >= 0; i--) {
                Stroke stroke = strokes.get(i);
                View row = stroke.anchor.getView();
                if (row == null || row.getParent() != container) {
                    continue;
                }
                float reach = (stroke.width / 2f + 10) * d;
                for (float[] point : stroke.points) {
                    float px = point[0] * width, py = row.getTop() + point[1] * d;
                    if ((px - p[0]) * (px - p[0]) + (py - p[1]) * (py - p[1]) < reach * reach) {
                        strokes.remove(i);
                        made.remove(stroke);
                        drawable.invalidateSelf();
                        break;
                    }
                }
            }
        }

        void end() {
            hideMagnifier();
            root.removeView(touch);
            root.removeView(bar);
            //The page goes back to its size
            final float fromZoom = zoom, fromX = scroll.getTranslationX(), fromY = scroll.getTranslationY();
            ValueAnimator back = ValueAnimator.ofFloat(1f, 0f);
            back.setDuration(220);
            back.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animation) {
                    float f = (float) animation.getAnimatedValue();
                    float z = 1f + (fromZoom - 1f) * f;
                    scroll.setScaleX(z);
                    scroll.setScaleY(z);
                    scroll.setTranslationX(fromX * f);
                    scroll.setTranslationY(fromY * f);
                }
            });
            back.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(android.animation.Animator animation) {
                    scroll.setScaleX(1f);
                    scroll.setScaleY(1f);
                    scroll.setTranslationX(0);
                    scroll.setTranslationY(0);
                }
            });
            back.start();
            zoom = 1f;
        }
    }
}
