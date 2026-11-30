package com.kiminonawa.mydiary.entries.book;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.kiminonawa.mydiary.R;
import com.kiminonawa.mydiary.shared.BackgroundTask;
import com.kiminonawa.mydiary.shared.ColorTools;
import com.kiminonawa.mydiary.shared.Sfx;

import java.util.List;

/**
 * Read the entries of a diary like a notebook, only to read them: with the phone on its side two pages are seen
 * (and a page turns like a real one); with the phone standing, one page and the edge of the next one.
 */
//AppCompat: so the book is light or dark like the app (its own setting, not only the one of the phone)
public class BookReaderActivity extends androidx.appcompat.app.AppCompatActivity {

    public static final String EXTRA_TOPIC_ID = "topicId";
    public static final String EXTRA_TITLE = "diaryTitle";
    public static final String EXTRA_DIARY_ID = "diaryId";

    public static void open(Context context, long topicId, String title, long diaryId) {
        Intent intent = new Intent(context, BookReaderActivity.class);
        intent.putExtra(EXTRA_TOPIC_ID, topicId);
        intent.putExtra(EXTRA_TITLE, title);
        intent.putExtra(EXTRA_DIARY_ID, diaryId);
        context.startActivity(intent);
    }

    private long topicId;
    private boolean landscape;
    private float density;
    private int desk;

    private FrameLayout area;
    private TextView counter, loading;
    private RecyclerView map;
    private BookGeometry geo;
    private BookImages images;
    private List<BookPage> pages;
    //Landscape: the page on the left (always even). Standing: the page that is seen
    private int index;
    private long anchorEntry = -1;
    private boolean animating;
    private int pageWidth, pageHeight;

    private BookPageView leftView, rightView, flipA, flipB;
    private BookPageView pageView, underView, flipView, peekView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        density = getResources().getDisplayMetrics().density;
        landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        topicId = getIntent().getLongExtra(EXTRA_TOPIC_ID, -1);
        anchorEntry = savedInstanceState != null ? savedInstanceState.getLong("anchorEntry", -1)
                : getIntent().getLongExtra(EXTRA_DIARY_ID, -1);
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        desk = ColorTools.isNight(this) ? 0xFF121318 : 0xFF2B2420;
        images = new BookImages();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(desk);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        root.addView(column, new FrameLayout.LayoutParams(-1, -1));

        column.addView(topBar(title), new LinearLayout.LayoutParams(-1, dp(landscape ? 38 : 56)));
        area = new FrameLayout(this);
        area.setClipChildren(false);
        column.addView(area, new LinearLayout.LayoutParams(-1, 0, 1f));
        if (!landscape) {
            map = new RecyclerView(this);
            map.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
            map.setPadding(dp(10), dp(6), dp(10), dp(6));
            map.setClipToPadding(false);
            column.addView(map, new LinearLayout.LayoutParams(-1, dp(84)));
        }
        loading = new TextView(this);
        loading.setText(R.string.book_loading);
        loading.setTextColor(0xFFEDE3D3);
        loading.setGravity(Gravity.CENTER);
        area.addView(loading, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        area.post(new Runnable() {
            @Override
            public void run() {
                build(area.getWidth(), area.getHeight());
            }
        });
    }

    private View topBar(String title) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(4), 0, dp(12), 0);
        ImageButton close = new ImageButton(this);
        close.setImageResource(R.drawable.ic_close_reader_24dp);
        close.setBackgroundColor(0);
        close.setContentDescription(getString(R.string.book_close));
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        bar.addView(close, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView name = text(title == null ? "" : title, 14, 0xFFEDE3D3, true);
        counter = text("", landscape ? 12 : 11, 0xFFB9AC98, false);
        if (landscape) {
            bar.addView(name);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
            params.leftMargin = dp(8);
            bar.addView(counter, params);
        } else {
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.addView(name);
            texts.addView(counter);
            bar.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
            //Turn the phone to see two pages
            TextView turn = text(getString(R.string.book_rotate), 11, 0xFFEDE3D3, false);
            turn.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_screen_rotation_24dp, 0, 0, 0);
            turn.setCompoundDrawablePadding(dp(6));
            turn.setPadding(dp(10), dp(5), dp(12), dp(5));
            GradientDrawable chip = new GradientDrawable();
            chip.setColor(0x1FEDE3D3);
            chip.setCornerRadius(dp(16));
            turn.setBackground(chip);
            bar.addView(turn);
        }
        return bar;
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        view.setMaxLines(1);
        if (bold) {
            view.setTypeface(view.getTypeface(), android.graphics.Typeface.BOLD);
        }
        return view;
    }

    private int dp(float value) {
        return Math.round(value * density);
    }

    private void build(int width, int height) {
        if (width <= 0 || height <= 0 || isFinishing()) {
            return;
        }
        if (landscape) {
            pageWidth = (width - dp(28) - dp(2)) / 2;
            pageHeight = height - dp(12);
        } else {
            pageWidth = width - dp(14) - dp(26);
            pageHeight = height - dp(8);
        }
        geo = new BookGeometry(this, pageWidth, pageHeight, !landscape);
        final Context context = getApplicationContext();
        final BookGeometry bookGeo = geo;
        new BackgroundTask<Void, List<BookPage>>() {
            @Override
            protected List<BookPage> doInBackground(Void... params) {
                return BookMaker.make(context, bookGeo, topicId);
            }

            @Override
            protected void onPostExecute(List<BookPage> made) {
                if (isFinishing()) {
                    return;
                }
                pages = made;
                show();
            }
        }.execute();
    }

    private BookPageView newPage(int left, int top, int width) {
        BookPageView view = new BookPageView(this, desk);
        view.setup(geo, images);
        view.setCameraDistance(9000 * density);
        view.setElevation(dp(3));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(width, pageHeight);
        params.leftMargin = left;
        params.topMargin = top;
        area.addView(view, params);
        return view;
    }

    private void show() {
        area.removeAllViews();
        if (pages.isEmpty()) {
            loading.setText(R.string.book_empty);
            area.addView(loading, new FrameLayout.LayoutParams(-1, -1));
            return;
        }
        //Where to open the book: the entry that was being read, else the newest
        int start = pages.size() - 1;
        for (int i = 0; i < pages.size(); i++) {
            if (pages.get(i).entryId == anchorEntry) {
                start = i;
                break;
            }
        }
        if (landscape) {
            index = start - start % 2;
            leftView = newPage(dp(14), 0, pageWidth);
            View spine = new View(this);
            spine.setBackgroundColor(0xFFB8A98F);
            FrameLayout.LayoutParams spineParams = new FrameLayout.LayoutParams(dp(2), pageHeight);
            spineParams.leftMargin = dp(14) + pageWidth;
            area.addView(spine, spineParams);
            rightView = newPage(dp(14) + pageWidth + dp(2), 0, pageWidth);
            flipB = newPage(dp(14), 0, pageWidth);
            flipA = newPage(dp(14) + pageWidth + dp(2), 0, pageWidth);
            flipA.setElevation(dp(8));
            flipB.setElevation(dp(8));
            flipA.setVisibility(View.GONE);
            flipB.setVisibility(View.GONE);
        } else {
            index = start;
            peekView = newPage(dp(14) + pageWidth - dp(4), dp(6), dp(30));
            peekView.setHoles(false);
            underView = newPage(dp(14), dp(4), pageWidth);
            underView.setVisibility(View.GONE);
            pageView = newPage(dp(14), dp(4), pageWidth);
            flipView = newPage(dp(14), dp(4), pageWidth);
            flipView.setElevation(dp(8));
            flipView.setVisibility(View.GONE);
            map.setAdapter(new MapAdapter());
        }
        final GestureDetector gestures = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                if (e.getX() > area.getWidth() / 2f) {
                    next();
                } else {
                    previous();
                }
                return true;
            }

            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
                if (Math.abs(velocityX) < Math.abs(velocityY) || Math.abs(velocityX) < 600) {
                    return false;
                }
                if (velocityX < 0) {
                    next();
                } else {
                    previous();
                }
                return true;
            }
        });
        area.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                return gestures.onTouchEvent(event);
            }
        });
        refresh();
    }

    private BookPage page(int i) {
        return pages != null && i >= 0 && i < pages.size() ? pages.get(i) : null;
    }

    /**
     * The pages that are seen now, the folded corners and the number of the pages.
     */
    private void refresh() {
        int total = pages.size();
        if (landscape) {
            leftView.setPage(page(index), BookPageView.SIDE_LEFT);
            rightView.setPage(page(index + 1), BookPageView.SIDE_RIGHT);
            leftView.setCurls(false, index > 0);
            rightView.setCurls(index + 2 < total, false);
            counter.setText(index + 1 < total
                    ? getString(R.string.book_pages_two, index + 1, index + 2, total)
                    : getString(R.string.book_page_one, index + 1, total));
        } else {
            pageView.setPage(page(index), BookPageView.SIDE_LEFT);
            pageView.setCurls(index + 1 < total, index > 0);
            peekView.setPage(null, BookPageView.SIDE_RIGHT);
            peekView.setVisibility(index + 1 < total ? View.VISIBLE : View.INVISIBLE);
            counter.setText(getString(R.string.book_page_one, index + 1, total));
            if (map.getAdapter() != null) {
                map.getAdapter().notifyDataSetChanged();
                map.smoothScrollToPosition(index);
            }
        }
        BookPage current = page(index);
        if (current != null) {
            anchorEntry = current.entryId;
        }
    }

    private void next() {
        if (animating || pages == null) {
            return;
        }
        if (landscape) {
            if (index + 2 >= pages.size()) {
                return;
            }
            animating = true;
            Sfx.play(this, Sfx.Sound.PAGE_FLIP);
            final int to = index + 2;
            flipA.setPage(page(index + 1), BookPageView.SIDE_RIGHT);
            flipA.setCurls(false, false);
            flipA.setPivotX(0);
            flipA.setPivotY(pageHeight / 2f);
            flipA.setRotationY(0);
            flipA.setVisibility(View.VISIBLE);
            flipB.setPage(page(to), BookPageView.SIDE_LEFT);
            flipB.setCurls(false, false);
            flipB.setPivotX(pageWidth);
            flipB.setPivotY(pageHeight / 2f);
            flipB.setRotationY(90);
            flipB.setVisibility(View.VISIBLE);
            rightView.setPage(page(to + 1), BookPageView.SIDE_RIGHT);
            rightView.setCurls(false, false);
            flipA.animate().rotationY(-90).setDuration(380).setInterpolator(new AccelerateInterpolator(1.4f))
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            flipA.setVisibility(View.GONE);
                            flipB.animate().rotationY(0).setDuration(380).setInterpolator(new DecelerateInterpolator(1.4f))
                                    .withEndAction(new Runnable() {
                                        @Override
                                        public void run() {
                                            index = to;
                                            flipB.setVisibility(View.GONE);
                                            animating = false;
                                            refresh();
                                        }
                                    }).start();
                        }
                    }).start();
        } else {
            if (index + 1 >= pages.size()) {
                return;
            }
            animating = true;
            Sfx.play(this, Sfx.Sound.PAGE_SOFT);
            final int to = index + 1;
            underView.setPage(page(to), BookPageView.SIDE_LEFT);
            underView.setCurls(to + 1 < pages.size(), true);
            underView.setVisibility(View.VISIBLE);
            pageView.setPivotX(0);
            pageView.setPivotY(pageHeight / 2f);
            pageView.animate().rotationY(-90).setDuration(460).setInterpolator(new AccelerateInterpolator(1.2f))
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            index = to;
                            pageView.setRotationY(0);
                            refresh();
                            underView.setVisibility(View.GONE);
                            animating = false;
                        }
                    }).start();
        }
    }

    private void previous() {
        if (animating || pages == null || index <= 0) {
            return;
        }
        animating = true;
        if (landscape) {
            Sfx.play(this, Sfx.Sound.PAGE_FLIP);
            final int to = index - 2;
            flipB.setPage(page(index), BookPageView.SIDE_LEFT);
            flipB.setCurls(false, false);
            flipB.setPivotX(pageWidth);
            flipB.setPivotY(pageHeight / 2f);
            flipB.setRotationY(0);
            flipB.setVisibility(View.VISIBLE);
            flipA.setPage(page(index - 1), BookPageView.SIDE_RIGHT);
            flipA.setCurls(false, false);
            flipA.setPivotX(0);
            flipA.setPivotY(pageHeight / 2f);
            flipA.setRotationY(-90);
            flipA.setVisibility(View.VISIBLE);
            leftView.setPage(page(to), BookPageView.SIDE_LEFT);
            leftView.setCurls(false, false);
            flipB.animate().rotationY(90).setDuration(380).setInterpolator(new AccelerateInterpolator(1.4f))
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            flipB.setVisibility(View.GONE);
                            flipA.animate().rotationY(0).setDuration(380).setInterpolator(new DecelerateInterpolator(1.4f))
                                    .withEndAction(new Runnable() {
                                        @Override
                                        public void run() {
                                            index = to;
                                            flipA.setVisibility(View.GONE);
                                            animating = false;
                                            refresh();
                                        }
                                    }).start();
                        }
                    }).start();
        } else {
            Sfx.play(this, Sfx.Sound.PAGE_SOFT);
            final int to = index - 1;
            flipView.setPage(page(to), BookPageView.SIDE_LEFT);
            flipView.setCurls(true, to > 0);
            flipView.setPivotX(0);
            flipView.setPivotY(pageHeight / 2f);
            flipView.setRotationY(-90);
            flipView.setVisibility(View.VISIBLE);
            flipView.animate().rotationY(0).setDuration(460).setInterpolator(new DecelerateInterpolator(1.2f))
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            index = to;
                            refresh();
                            flipView.setVisibility(View.GONE);
                            animating = false;
                        }
                    }).start();
        }
    }

    private void jumpTo(int page) {
        if (animating || pages == null) {
            return;
        }
        index = landscape ? page - page % 2 : page;
        refresh();
    }

    /**
     * Standing phone: the small pages at the bottom, to jump to any of them.
     */
    private class MapAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            LinearLayout item = new LinearLayout(parent.getContext());
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(dp(5), dp(4), dp(5), dp(2));
            View sheet = new View(parent.getContext());
            item.addView(sheet, new LinearLayout.LayoutParams(dp(30), dp(42)));
            TextView number = new TextView(parent.getContext());
            number.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            number.setGravity(Gravity.CENTER);
            item.addView(number, new LinearLayout.LayoutParams(-2, -2));
            item.setLayoutParams(new RecyclerView.LayoutParams(-2, -1));
            return new RecyclerView.ViewHolder(item) {
            };
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, final int position) {
            LinearLayout item = (LinearLayout) holder.itemView;
            boolean current = position == index;
            GradientDrawable sheet = new GradientDrawable();
            sheet.setColor(current ? 0xFFFBF7EE : 0xFFC9BEAB);
            sheet.setCornerRadius(dp(2));
            item.getChildAt(0).setBackground(sheet);
            TextView number = (TextView) item.getChildAt(1);
            number.setText(String.valueOf(position + 1));
            number.setTextColor(current ? 0xFFFFFFFF : 0xFFB9AC98);
            GradientDrawable mark = new GradientDrawable();
            mark.setColor(current ? 0x24EDE3D3 : 0);
            mark.setCornerRadius(dp(6));
            item.setBackground(mark);
            item.setContentDescription(getString(R.string.book_page_one, position + 1, getItemCount()));
            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    jumpTo(position);
                }
            });
        }

        @Override
        public int getItemCount() {
            return pages == null ? 0 : pages.size();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putLong("anchorEntry", anchorEntry);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        images.close();
    }
}
