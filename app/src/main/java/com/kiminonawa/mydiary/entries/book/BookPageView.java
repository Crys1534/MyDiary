package com.kiminonawa.mydiary.entries.book;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.Layout;
import android.text.TextUtils;
import android.view.View;

import com.kiminonawa.mydiary.R;
import com.kiminonawa.mydiary.shared.ColorTools;

/**
 * One sheet of the book: the paper with its lines, the red margin, the holes, and what is written on it.
 */
public class BookPageView extends View {

    public static final int SIDE_LEFT = 0, SIDE_RIGHT = 1;

    private BookGeometry geo;
    private BookImages images;
    private BookPage page;
    private int side = SIDE_LEFT;
    private boolean holes = true;
    private boolean curlNext, curlPrev;

    private final boolean night;
    private final Paint paper = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint rule = new Paint();
    private final Paint margin = new Paint();
    private final Paint hole = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shade = new Paint();
    private final Paint frame = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint frameShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tape = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint photo = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint empty = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint curl = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int ink, titleInk, soft;
    private final Matrix matrix = new Matrix();
    //Where the photos are on the page (as drawn the last time): a tap on one opens it big
    private final java.util.List<RectF> photoRects = new java.util.ArrayList<>();
    private final java.util.ArrayList<String> photoPaths = new java.util.ArrayList<>();
    private final RectF rect = new RectF();

    public BookPageView(Context context, int holeColor) {
        super(context);
        night = ColorTools.isNight(context);
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inScaled = false;
            Bitmap tile = BitmapFactory.decodeResource(getResources(), R.drawable.paper_tile, options);
            if (tile != null) {
                paper.setShader(new BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
            }
        } catch (Throwable ignored) {
        }
        paper.setColor(night ? 0xFF23262F : 0xFFFBF7EE);
        float density = getResources().getDisplayMetrics().density;
        rule.setColor(night ? 0x66B4C3DC : 0x80789BCB);
        rule.setStrokeWidth(Math.max(1f, density * 0.8f));
        margin.setColor(night ? 0x99C96B6B : 0x99D9534F);
        margin.setStrokeWidth(Math.max(1f, density));
        hole.setColor(holeColor);
        frame.setColor(night ? 0xFFE9E4DA : 0xFFFFFDF8);
        frameShadow.setColor(0x40000000);
        tape.setColor(0xCCFFF0BE);
        empty.setColor(night ? 0xFF3A3F4B : 0xFFE9E1D2);
        ink = night ? 0xFFDAD5CC : 0xFF2F2A33;
        titleInk = night ? 0xFFF2EDE4 : 0xFF2B1D12;
        soft = night ? 0xFF9AA3B5 : 0xFF8A6E55;
        curl.setColor(night ? 0xFF3A3F4B : 0xFFE2D6BF);
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    public void setup(BookGeometry geo, BookImages images) {
        this.geo = geo;
        this.images = images;
        images.watch(this);
    }

    public void setPage(BookPage page, int side) {
        this.page = page;
        this.side = side;
        invalidate();
    }

    public void setHoles(boolean holes) {
        this.holes = holes;
    }

    /**
     * The folded corners: tap them to turn the page.
     */
    public void setCurls(boolean next, boolean prev) {
        curlNext = next;
        curlPrev = prev;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        float d = getResources().getDisplayMetrics().density;
        canvas.drawRect(0, 0, w, h, paper);
        if (geo == null) {
            return;
        }
        boolean left = side == SIDE_LEFT;
        //The ruled lines
        for (float y = geo.topPadding + geo.lineHeight - rule.getStrokeWidth(); y < h - 4 * d; y += geo.lineHeight) {
            canvas.drawLine(0, y, w, y, rule);
        }
        float marginX = left ? geo.marginOfLeftPage : geo.marginOfRightPage;
        canvas.drawLine(marginX, 0, marginX, h, margin);
        if (left && holes) {
            float r = 6 * d;
            canvas.drawCircle(20 * d, h * 0.2f, r, hole);
            canvas.drawCircle(20 * d, h * 0.72f, r, hole);
        }
        //The shadow near the spine
        float shadeWidth = 34 * d;
        if (left) {
            shade.setShader(new LinearGradient(w, 0, w - shadeWidth, 0, night ? 0x66000000 : 0x38000000, 0, Shader.TileMode.CLAMP));
            canvas.drawRect(w - shadeWidth, 0, w, h, shade);
        } else {
            shade.setShader(new LinearGradient(0, 0, shadeWidth, 0, night ? 0x66000000 : 0x38000000, 0, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, shadeWidth, h, shade);
        }
        photoRects.clear();
        photoPaths.clear();
        if (page != null) {
            float x = left ? geo.textLeftOfLeftPage : geo.textLeftOfRightPage;
            for (BookPage.Piece piece : page.pieces) {
                if (piece instanceof BookPage.Header) {
                    drawHeader(canvas, (BookPage.Header) piece, x, w);
                } else if (piece instanceof BookPage.Lines) {
                    drawLines(canvas, (BookPage.Lines) piece, x);
                } else if (piece instanceof BookPage.Photo) {
                    drawPhoto(canvas, (BookPage.Photo) piece, x, d);
                } else if (piece instanceof BookPage.Note) {
                    drawNote(canvas, (BookPage.Note) piece, x, d);
                } else if (piece instanceof BookPage.Gallery) {
                    drawGallery(canvas, (BookPage.Gallery) piece, x, d);
                }
            }
            //The number of the page
            geo.smallPaint.setColor(soft);
            String number = String.valueOf(page.number);
            canvas.drawText(number, (w - geo.smallPaint.measureText(number)) / 2f, h - 8 * d, geo.smallPaint);
        }
        float c = 30 * d;
        if (curlNext) {
            Path p = new Path();
            p.moveTo(w, h - c);
            p.lineTo(w - c, h);
            p.lineTo(w, h);
            p.close();
            canvas.drawPath(p, curl);
        }
        if (curlPrev) {
            Path p = new Path();
            p.moveTo(0, h - c);
            p.lineTo(c, h);
            p.lineTo(0, h);
            p.close();
            canvas.drawPath(p, curl);
        }
    }

    /**
     * The photo under this point of the page (its place in {@link #getPhotoPaths()}), or -1.
     */
    public int photoAt(float x, float y) {
        float slack = 6 * getResources().getDisplayMetrics().density;
        for (int i = 0; i < photoRects.size(); i++) {
            RectF r = photoRects.get(i);
            if (x >= r.left - slack && x <= r.right + slack && y >= r.top - slack && y <= r.bottom + slack) {
                return i;
            }
        }
        return -1;
    }

    public java.util.ArrayList<String> getPhotoPaths() {
        return new java.util.ArrayList<>(photoPaths);
    }

    private void drawHeader(Canvas canvas, BookPage.Header header, float x, int w) {
        geo.smallPaint.setColor(soft);
        float max = w - x - 20 * geo.density;
        canvas.drawText(TextUtils.ellipsize(header.date, geo.smallPaint, max, TextUtils.TruncateAt.END).toString(),
                x, geo.baseline(header.slot), geo.smallPaint);
        if (header.title.length() > 0) {
            geo.titlePaint.setColor(titleInk);
            float first = geo.slotTop(header.slot + 1) + geo.lineHeight * 1.62f;
            for (int i = 0; i < header.titleLines.size(); i++) {
                canvas.drawText(header.titleLines.get(i), x,
                        first + i * geo.lineHeight * BookMaker.TITLE_LINE_SLOTS, geo.titlePaint);
            }
        }
    }

    private void drawLines(Canvas canvas, BookPage.Lines lines, float x) {
        Layout layout = lines.layout;
        layout.getPaint().setColor(ink);
        for (int line = lines.fromLine; line < lines.toLine; line++) {
            int slot = lines.slot + (line - lines.fromLine);
            float top = geo.slotTop(slot);
            canvas.save();
            canvas.clipRect(x - 4 * geo.density, top - geo.lineHeight * 0.25f, x + geo.textWidth + 8 * geo.density,
                    top + geo.lineHeight + 2 * geo.density);
            canvas.translate(x, geo.baseline(slot) - layout.getLineBaseline(line));
            layout.draw(canvas);
            canvas.restore();
        }
    }

    private void drawPhoto(Canvas canvas, BookPage.Photo piece, float x, float d) {
        float border = 7 * d;
        float left = x + piece.offsetX;
        float top = geo.slotTop(piece.slot) + 8 * d;
        float fw = piece.width + border * 2, fh = piece.height + border * 2;
        canvas.save();
        canvas.rotate(piece.tilt, left + fw / 2, top + fh / 2);
        rect.set(left + 2 * d, top + 3 * d, left + fw + 2 * d, top + fh + 3 * d);
        canvas.drawRect(rect, frameShadow);
        rect.set(left, top, left + fw, top + fh);
        canvas.drawRect(rect, frame);
        photoRects.add(new RectF(left, top, left + fw, top + fh));
        photoPaths.add(piece.path);
        rect.set(left + border, top + border, left + border + piece.width, top + border + piece.height);
        Bitmap bitmap = images.get(piece.path, (int) piece.width, (int) piece.height);
        if (bitmap != null) {
            drawCropped(canvas, bitmap, piece.area, rect);
        } else {
            canvas.drawRect(rect, empty);
        }
        //The tape that holds it
        canvas.rotate(4, left + fw / 2, top);
        canvas.drawRect(left + fw / 2 - 22 * d, top - 7 * d, left + fw / 2 + 22 * d, top + 7 * d, tape);
        canvas.restore();
    }

    private void drawNote(Canvas canvas, BookPage.Note note, float x, float d) {
        float pad = 12 * d;
        float left = x + Math.max(0, (geo.textWidth - note.width) * note.side / 2f);
        float top = geo.slotTop(note.slot) + 8 * d;
        float tilt = note.side == 0 ? -2.5f : (note.side == 1 ? 1.2f : 2.5f);
        canvas.save();
        canvas.rotate(tilt, left + note.width / 2, top + note.height / 2);
        rect.set(left + 2 * d, top + 3 * d, left + note.width + 2 * d, top + note.height + 3 * d);
        canvas.drawRect(rect, frameShadow);
        Paint paperPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paperPaint.setColor(com.kiminonawa.mydiary.entries.diary.item.DiaryNote.COLORS[note.color]);
        rect.set(left, top, left + note.width, top + note.height);
        canvas.drawRect(rect, paperPaint);
        canvas.drawRect(left + note.width / 2 - 22 * d, top - 6 * d, left + note.width / 2 + 22 * d, top + 6 * d, tape);
        canvas.translate(left + pad, top + pad + 4 * d);
        note.layout.draw(canvas);
        canvas.restore();
    }

    private void drawGallery(Canvas canvas, BookPage.Gallery gallery, float x, float d) {
        float gap = BookPage.Gallery.gap(d);
        float border = 4 * d;
        float top = geo.slotTop(gallery.slot) + 7 * d;
        for (int i = 0; i < gallery.paths.size(); i++) {
            int col = i % gallery.columns, row = i / gallery.columns;
            float left = x + 4 * d + col * (gallery.cell + gap);
            float y = top + row * (gallery.cell + gap);
            rect.set(left + d, y + 2 * d, left + gallery.cell + d, y + gallery.cell + 2 * d);
            canvas.drawRect(rect, frameShadow);
            rect.set(left, y, left + gallery.cell, y + gallery.cell);
            canvas.drawRect(rect, frame);
            photoRects.add(new RectF(rect));
            photoPaths.add(gallery.paths.get(i));
            rect.set(left + border, y + border, left + gallery.cell - border, y + gallery.cell - border);
            Bitmap bitmap = images.get(gallery.paths.get(i), (int) gallery.cell, (int) gallery.cell);
            if (bitmap != null) {
                drawCropped(canvas, bitmap, null, rect);
            } else {
                canvas.drawRect(rect, empty);
            }
        }
    }

    /**
     * The photo filling the place (the part chosen in the entry, cut in the middle if it does not fit).
     */
    private void drawCropped(Canvas canvas, Bitmap bitmap, RectF area, RectF target) {
        float bw = bitmap.getWidth(), bh = bitmap.getHeight();
        float sx = 0, sy = 0, sw = bw, sh = bh;
        if (area != null) {
            sx = area.left * bw;
            sy = area.top * bh;
            sw = area.width() * bw;
            sh = area.height() * bh;
        }
        float scale = Math.max(target.width() / sw, target.height() / sh);
        float cx = sx + sw / 2f, cy = sy + sh / 2f;
        matrix.reset();
        matrix.postTranslate(-cx, -cy);
        matrix.postScale(scale, scale);
        matrix.postTranslate(target.centerX(), target.centerY());
        photo.setShader(new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        photo.getShader().setLocalMatrix(matrix);
        canvas.drawRect(target, photo);
        photo.setShader(null);
    }
}
