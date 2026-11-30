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
    //Taps that came while a page was turning: + forward, - back
    private int pending;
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
                //A tap on a photo opens it big
                if (!animating && openPhotoAt(e.getX(), e.getY())) {
                    return true;
                }
                if (e.getX() > area.getWidth() / 2f) {
                    next();
                } else {
                    previous();
                }
                return true;
            }

            //Quick taps: the second one of two is a "double tap", it turns a page too
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                return onSingleTapUp(e);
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

    /**
     * Opens the photo under this point (of the pages that are seen), with the other photos of that page.
     */
    private boolean openPhotoAt(float x, float y) {
        BookPageView[] seen = landscape ? new BookPageView[]{leftView, rightView} : new BookPageView[]{pageView};
        for (BookPageView view : seen) {
            if (view == null || view.getVisibility() != View.VISIBLE) {
                continue;
            }
            if (x < view.getLeft() || x > view.getRight() || y < view.getTop() || y > view.getBottom()) {
                continue;
            }
            int hit = view.photoAt(x - view.getLeft(), y - view.getTop());
            if (hit < 0) {
                return false;
            }
            java.util.ArrayList<android.net.Uri> uris = new java.util.ArrayList<>();
            for (String path : view.getPhotoPaths()) {
                uris.add(android.net.Uri.fromFile(new java.io.File(path)));
            }
            Sfx.play(this, Sfx.Sound.PHOTO);
            Intent intent = new Intent(this, com.kiminonawa.mydiary.entries.photo.PhotoDetailViewerActivity.class);
            intent.putParcelableArrayListExtra(
                    com.kiminonawa.mydiary.entries.photo.PhotoDetailViewerActivity.DIARY_PHOTO_FILE_LIST, uris);
            intent.putExtra(com.kiminonawa.mydiary.entries.photo.PhotoDetailViewerActivity.SELECT_POSITION, hit);
            startActivity(intent);
            return true;
        }
        return false;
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
        turn(1);
    }

    private void previous() {
        turn(-1);
    }

    /**
     * Taps while a page is turning are kept: the pages go on turning, one after the other (faster).
     */
    private void turn(int direction) {
        if (pages == null) {
            return;
        }
        if (animating) {
            pending = Math.max(-12, Math.min(12, pending + direction));
            return;
        }
        startTurn(direction);
    }

    private long entryOf(int i) {
        BookPage p = page(i);
        return p == null ? -1 : p.entryId;
    }

    /**
     * The sheets that pass: a normal turn is one sheet; going to another entry, a few blank sheets pass
     * fast before the last one (like going through a notebook with the thumb).
     */
    private static class Sheet {
        BookPage front, back;
        long half;
    }

    private Sheet[] sheets(BookPage front, BookPage back, boolean otherEntry, boolean fast) {
        int extra = otherEntry ? (fast ? 1 : 3) : 0;
        Sheet[] list = new Sheet[extra + 1];
        long last = fast ? 170 : (otherEntry ? 430 : 380);
        for (int k = 0; k <= extra; k++) {
            Sheet sheet = new Sheet();
            sheet.front = k == 0 ? front : null;
            sheet.back = k == extra ? back : null;
            sheet.half = k == extra ? last : 80;
            list[k] = sheet;
        }
        return list;
    }

    private void startTurn(int direction) {
        int total = pages.size();
        boolean fast = pending != 0;
        if (landscape) {
            if (direction > 0 ? index + 2 >= total : index <= 0) {
                pending = 0;
                return;
            }
            final int to = index + 2 * direction;
            boolean otherEntry;
            Sheet[] list;
            if (direction > 0) {
                otherEntry = page(index + 1) != null && entryOf(index + 2) != entryOf(index + 1);
                list = sheets(page(index + 1), page(to), otherEntry, fast);
                rightView.setPage(page(to + 1), BookPageView.SIDE_RIGHT);
                rightView.setCurls(false, false);
            } else {
                otherEntry = entryOf(index - 1) != entryOf(index);
                list = sheets(page(index), page(index - 1), otherEntry, fast);
                leftView.setPage(page(to), BookPageView.SIDE_LEFT);
                leftView.setCurls(false, false);
            }
            animating = true;
            Sfx.play(this, otherEntry && !fast ? Sfx.Sound.RUSTLE : Sfx.Sound.PAGE_FLIP);
            turnLandscape(list, 0, direction, new Runnable() {
                @Override
                public void run() {
                    finishTurn(to);
                }
            });
        } else {
            if (direction > 0 ? index + 1 >= total : index <= 0) {
                pending = 0;
                return;
            }
            final int to = index + direction;
            boolean otherEntry = entryOf(to) != entryOf(index);
            animating = true;
            Sfx.play(this, otherEntry && !fast ? Sfx.Sound.RUSTLE : Sfx.Sound.PAGE_SOFT);
            if (direction > 0) {
                underView.setPage(page(to), BookPageView.SIDE_LEFT);
                underView.setCurls(to + 1 < total, true);
                underView.setVisibility(View.VISIBLE);
                turnAway(otherEntry ? (fast ? 2 : 4) : 1, fast ? 200 : 460, new Runnable() {
                    @Override
                    public void run() {
                        underView.setVisibility(View.GONE);
                        finishTurn(to);
                    }
                });
            } else {
                turnBack(otherEntry ? (fast ? 2 : 4) : 1, page(to), fast ? 200 : 460, new Runnable() {
                    @Override
                    public void run() {
                        flipView.setVisibility(View.GONE);
                        finishTurn(to);
                    }
                });
            }
        }
    }

    private void finishTurn(int to) {
        index = to;
        animating = false;
        refresh();
        if (pending > 0) {
            pending--;
            startTurn(1);
        } else if (pending < 0) {
            pending++;
            startTurn(-1);
        }
    }

    /**
     * Phone on its side: each sheet goes up from one page and comes down on the other one.
     */
    private void turnLandscape(final Sheet[] list, final int k, final int direction, final Runnable done) {
        if (k >= list.length) {
            done.run();
            return;
        }
        final Sheet sheet = list[k];
        //Forward: it goes up from the right page and comes down on the left; back: the other way
        final BookPageView up = direction > 0 ? flipA : flipB;
        final BookPageView down = direction > 0 ? flipB : flipA;
        final BookPageView landing = direction > 0 ? leftView : rightView;
        up.setPage(sheet.front, direction > 0 ? BookPageView.SIDE_RIGHT : BookPageView.SIDE_LEFT);
        up.setCurls(false, false);
        up.setPivotX(direction > 0 ? 0 : pageWidth);
        up.setPivotY(pageHeight / 2f);
        up.setRotationY(0);
        up.setVisibility(View.VISIBLE);
        down.setPage(sheet.back, direction > 0 ? BookPageView.SIDE_LEFT : BookPageView.SIDE_RIGHT);
        down.setCurls(false, false);
        down.setPivotX(direction > 0 ? pageWidth : 0);
        down.setPivotY(pageHeight / 2f);
        down.setRotationY(direction > 0 ? 90 : -90);
        down.setVisibility(View.VISIBLE);
        if (k > 0) {
            //The sheet that passed before is now the page under it
            landing.setPage(list[k - 1].back, direction > 0 ? BookPageView.SIDE_LEFT : BookPageView.SIDE_RIGHT);
        }
        up.animate().rotationY(direction > 0 ? -90 : 90).setDuration(sheet.half)
                .setInterpolator(new AccelerateInterpolator(1.4f))
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        up.setVisibility(View.GONE);
                        down.animate().rotationY(0).setDuration(sheet.half)
                                .setInterpolator(new DecelerateInterpolator(1.4f))
                                .withEndAction(new Runnable() {
                                    @Override
                                    public void run() {
                                        landing.setPage(sheet.back, direction > 0
                                                ? BookPageView.SIDE_LEFT : BookPageView.SIDE_RIGHT);
                                        down.setVisibility(View.GONE);
                                        turnLandscape(list, k + 1, direction, done);
                                    }
                                }).start();
                    }
                }).start();
    }

    /**
     * Phone standing, forward: the page goes away around its left edge (and some blank sheets after it
     * when the next page is another entry).
     */
    private void turnAway(final int sheets, final long duration, final Runnable done) {
        if (sheets <= 0) {
            done.run();
            return;
        }
        pageView.setPivotX(0);
        pageView.setPivotY(pageHeight / 2f);
        pageView.setRotationY(0);
        long time = sheets == 1 ? duration : 150;
        pageView.animate().rotationY(-90).setDuration(time).setInterpolator(new AccelerateInterpolator(1.2f))
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        pageView.setRotationY(0);
                        if (sheets > 1) {
                            pageView.setPage(null, BookPageView.SIDE_LEFT);
                            pageView.setCurls(false, false);
                        }
                        turnAway(sheets - 1, duration, done);
                    }
                }).start();
    }

    /**
     * Phone standing, back: the page before comes back (with some blank sheets first when it is another entry).
     */
    private void turnBack(final int sheets, final BookPage target, final long duration, final Runnable done) {
        if (sheets <= 0) {
            done.run();
            return;
        }
        boolean last = sheets == 1;
        flipView.setPage(last ? target : null, BookPageView.SIDE_LEFT);
        flipView.setCurls(false, false);
        flipView.setPivotX(0);
        flipView.setPivotY(pageHeight / 2f);
        flipView.setRotationY(-90);
        flipView.setVisibility(View.VISIBLE);
        flipView.animate().rotationY(0).setDuration(last ? duration : 150)
                .setInterpolator(new DecelerateInterpolator(1.2f))
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (sheets > 1) {
                            pageView.setPage(null, BookPageView.SIDE_LEFT);
                            pageView.setCurls(false, false);
                        }
                        turnBack(sheets - 1, target, duration, done);
                    }
                }).start();
    }

    private void jumpTo(int page) {
        if (animating || pages == null) {
            return;
        }
        pending = 0;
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
