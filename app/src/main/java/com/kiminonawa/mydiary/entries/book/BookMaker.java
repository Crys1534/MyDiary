package com.kiminonawa.mydiary.entries.book;

import android.content.Context;
import android.database.Cursor;
import android.graphics.BitmapFactory;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.StaticLayout;
import android.text.TextUtils;

import com.kiminonawa.mydiary.R;
import com.kiminonawa.mydiary.db.DBManager;
import com.kiminonawa.mydiary.db.DBStructure;
import com.kiminonawa.mydiary.entries.diary.area.PhotoArea;
import com.kiminonawa.mydiary.entries.diary.item.DiaryGallery;
import com.kiminonawa.mydiary.entries.diary.item.IDairyRow;
import com.kiminonawa.mydiary.entries.diary.item.ListFormat;
import com.kiminonawa.mydiary.entries.diary.item.RichText;
import com.kiminonawa.mydiary.shared.FileManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Makes the pages of the book: the entries of a diary, oldest first, each one starting on a new page,
 * written on the lines of the sheet (a long text goes on in the next pages).
 */
public final class BookMaker {

    private final Context context;
    private final BookGeometry geo;
    private final List<BookPage> pages = new ArrayList<>();
    private BookPage page;
    private int slot;
    private long entryId;
    private int photoCount;

    private BookMaker(Context context, BookGeometry geo) {
        this.context = context;
        this.geo = geo;
    }

    private static class Entry {
        long id, time, homeTopic;
        String title;
    }

    public static List<BookPage> make(Context context, BookGeometry geo, long topicId) {
        BookMaker maker = new BookMaker(context, geo);
        DBManager dbManager = new DBManager(context);
        dbManager.opeDB();
        try {
            for (Entry entry : readEntries(dbManager, topicId)) {
                maker.addEntry(dbManager, entry);
            }
        } finally {
            dbManager.closeDB();
        }
        for (int i = 0; i < maker.pages.size(); i++) {
            maker.pages.get(i).number = i + 1;
        }
        return maker.pages;
    }

    private static List<Entry> readEntries(DBManager dbManager, long topicId) {
        List<Entry> entries = new ArrayList<>();
        //The entries of the diary that can be seen now (and the ones shown here by a shortcut)
        Cursor c = dbManager.selectDiaryList(topicId);
        try {
            int titleColumn = c.getColumnIndex(DBStructure.DiaryEntry_V2.COLUMN_TITLE);
            int topicColumn = c.getColumnIndex(DBStructure.DiaryEntry_V2.COLUMN_REF_TOPIC__ID);
            for (int i = 0; i < c.getCount(); i++) {
                c.moveToPosition(i);
                Entry entry = new Entry();
                entry.id = c.getLong(0);
                entry.time = c.getLong(1);
                entry.title = titleColumn >= 0 ? c.getString(titleColumn) : "";
                entry.homeTopic = topicColumn >= 0 ? c.getLong(topicColumn) : topicId;
                entries.add(entry);
            }
        } finally {
            c.close();
        }
        //Like a book: the oldest first
        Collections.sort(entries, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                return a.time == b.time ? 0 : (a.time < b.time ? -1 : 1);
            }
        });
        return entries;
    }

    private void newPage() {
        page = new BookPage();
        page.entryId = entryId;
        pages.add(page);
        slot = 0;
    }

    private int free() {
        return geo.slotsPerPage - slot;
    }

    //How many lines of the sheet one more line of the title takes
    public static final float TITLE_LINE_SLOTS = 1.5f;

    /**
     * Cuts the title in lines that fit in the page (by words; a very long word is cut where it ends the line).
     */
    private java.util.List<String> wrapTitle(String title) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        if (title.length() == 0) {
            return lines;
        }
        android.text.TextPaint paint = geo.titlePaint;
        float max = geo.pageWidth - Math.max(geo.textLeftOfLeftPage, geo.textLeftOfRightPage) - 20 * geo.density;
        //A title that would fill the page is kept to the lines that leave room for some text
        int most = Math.max(1, (int) ((geo.slotsPerPage - 5) / TITLE_LINE_SLOTS));
        String line = "";
        for (String word : title.split("\\s+")) {
            String tried = line.length() == 0 ? word : line + " " + word;
            if (paint.measureText(tried) <= max) {
                line = tried;
                continue;
            }
            if (line.length() > 0) {
                lines.add(line);
            }
            line = word;
            while (paint.measureText(line) > max && line.length() > 1) {
                int fit = Math.max(1, paint.breakText(line, true, max, null));
                lines.add(line.substring(0, fit));
                line = line.substring(fit);
            }
        }
        if (line.length() > 0) {
            lines.add(line);
        }
        if (lines.size() > most) {
            java.util.List<String> kept = new java.util.ArrayList<>(lines.subList(0, most));
            StringBuilder rest = new StringBuilder(kept.get(most - 1));
            for (int i = most; i < lines.size(); i++) {
                rest.append(' ').append(lines.get(i));
            }
            kept.set(most - 1, android.text.TextUtils.ellipsize(rest.toString(), paint, max, android.text.TextUtils.TruncateAt.END).toString());
            lines = kept;
        }
        return lines;
    }

    private void addEntry(DBManager dbManager, Entry entry) {
        entryId = entry.id;
        //Every entry starts on a new page
        newPage();
        BookPage.Header header = new BookPage.Header();
        header.date = DateFormat.getDateInstance(DateFormat.FULL, Locale.getDefault())
                .format(new Date(entry.time)).toUpperCase(Locale.getDefault());
        header.title = entry.title == null ? "" : entry.title.trim();
        header.slot = 0;
        header.titleLines = wrapTitle(header.title);
        int extra = header.titleLines.size() - 1;
        header.slots = header.title.length() > 0 ? 3 + (int) Math.ceil(extra * TITLE_LINE_SLOTS) : 1;
        page.pieces.add(header);
        slot = header.slots;

        String folder = new FileManager(context, entry.homeTopic, entry.id).getDirAbsolutePath() + "/";
        Cursor content = dbManager.selectDiaryContentByDiaryId(entry.id);
        if (content == null) {
            return;
        }
        try {
            int areaColumn = content.getColumnIndex(DBStructure.DiaryItemEntry_V2.COLUMN_AREA);
            for (int i = 0; i < content.getCount(); i++) {
                content.moveToPosition(i);
                int type = content.getInt(1);
                String text = content.getString(3);
                if (text == null) {
                    text = "";
                }
                switch (type) {
                    case IDairyRow.TYPE_TEXT:
                        if (RichText.strip(text).trim().length() > 0) {
                            //Bold / italic, and the lists and quotes drawn (their marks are not letters)
                            SpannableStringBuilder written = new SpannableStringBuilder(RichText.toSpannable(text));
                            try {
                                ListFormat.refresh(written, geo.density);
                            } catch (RuntimeException e) {
                                //Without the bullets the text is still read
                            }
                            addText(written);
                        }
                        break;
                    case IDairyRow.TYPE_CHECKLIST:
                        if (text.length() > 0) {
                            SpannableStringBuilder line = new SpannableStringBuilder(text.charAt(0) == '1' ? "☑ " : "☐ ");
                            line.append(RichText.toSpannable(text.substring(1)));
                            addText(line);
                        }
                        break;
                    case IDairyRow.TYPE_PHOTO:
                        PhotoArea area = areaColumn >= 0 ? PhotoArea.parse(content.getString(areaColumn)) : PhotoArea.NONE;
                        //A photo that is only the cover of the entry is not part of what is written
                        if (!area.coverOnly && text.length() > 0) {
                            addPhoto(folder + text, area.body, area.place);
                        }
                        break;
                    case IDairyRow.TYPE_NOTE:
                        addNote(text);
                        break;
                    case IDairyRow.TYPE_GALLERY:
                        List<String> inGallery = DiaryGallery.photosOf(text);
                        if (!inGallery.isEmpty()) {
                            addGallery(folder, inGallery);
                        }
                        break;
                    case IDairyRow.TYPE_VIDEO:
                        addText("🎬 " + context.getString(R.string.book_video));
                        break;
                    case IDairyRow.TYPE_AUDIO:
                        addText("🎵 " + context.getString(R.string.book_audio));
                        break;
                    case IDairyRow.TYPE_LINK:
                        if (text.length() > 0) {
                            addText("🔗 " + text);
                        }
                        break;
                    case IDairyRow.TYPE_TABLE:
                        addTable(text);
                        break;
                    default:
                        break;
                }
            }
        } finally {
            content.close();
        }
    }

    private void addText(CharSequence text) {
        StaticLayout layout = new StaticLayout(text, geo.bodyPaint, (int) geo.textWidth,
                Layout.Alignment.ALIGN_NORMAL, 1f, 0f, false);
        BookPage.Lines piece = null;
        for (int line = 0; line < layout.getLineCount(); line++) {
            if (free() <= 0) {
                newPage();
                piece = null;
            }
            if (piece == null) {
                piece = new BookPage.Lines();
                piece.layout = layout;
                piece.fromLine = line;
                piece.toLine = line;
                piece.slot = slot;
                piece.slots = 0;
                page.pieces.add(piece);
            }
            piece.toLine = line + 1;
            piece.slots++;
            slot++;
        }
    }

    /**
     * How many lines a picture of this height takes (with some air around it).
     */
    private int slotsFor(float height) {
        return (int) Math.ceil((height + 16 * geo.density) / geo.lineHeight);
    }

    private void addNote(String content) {
        String value = com.kiminonawa.mydiary.entries.diary.item.DiaryNote.textOf(content).trim();
        if (value.length() == 0) {
            return;
        }
        float pad = 12 * geo.density;
        float width = geo.textWidth * 0.62f;
        android.text.TextPaint paint = new android.text.TextPaint(geo.titlePaint);
        paint.setTextSize(geo.titlePaint.getTextSize() * 0.72f);
        paint.setColor(com.kiminonawa.mydiary.entries.diary.item.DiaryNote.INK);
        StaticLayout layout = new StaticLayout(value, paint, (int) (width - pad * 2),
                Layout.Alignment.ALIGN_NORMAL, 1f, 0f, false);
        float height = Math.max(width * 0.6f, layout.getHeight() + pad * 2 + 6 * geo.density);
        int slots = slotsFor(height);
        if (slots > geo.slotsPerPage) {
            slots = geo.slotsPerPage;
            height = slots * geo.lineHeight - 16 * geo.density;
        }
        if (slots > free()) {
            newPage();
        }
        BookPage.Note note = new BookPage.Note();
        note.layout = layout;
        note.color = com.kiminonawa.mydiary.entries.diary.item.DiaryNote.colorOf(content);
        note.side = com.kiminonawa.mydiary.entries.diary.item.DiaryNote.sideOf(content);
        note.width = width;
        note.height = height;
        note.slot = slot;
        note.slots = slots;
        page.pieces.add(note);
        slot += slots;
    }

    private void addPhoto(String path, android.graphics.RectF area, PhotoArea.Placement place) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return;
        }
        float w = bounds.outWidth, h = bounds.outHeight;
        if (area != null) {
            w *= area.width();
            h *= area.height();
        }
        float aspect = Math.max(0.6f, Math.min(1.8f, w / Math.max(1f, h)));
        float frame = 7 * geo.density;
        float air = 16 * geo.density;
        float width = Math.min(geo.textWidth * 0.66f, 230 * geo.density);
        if (place != null) {
            //As it was stuck in the entry: its size
            width = geo.textWidth * Math.min(0.92f, place.widthFraction()) - frame * 2;
        }
        float height = width / aspect;
        int slots = slotsFor(height + frame * 2);
        //Not bigger than one page
        if (slots > geo.slotsPerPage) {
            slots = geo.slotsPerPage;
            height = slots * geo.lineHeight - air - frame * 2;
            width = height * aspect;
        }
        if (slots > free()) {
            //A bit smaller so it fits in what is left of the page (instead of leaving the page almost empty)
            float fitHeight = free() * geo.lineHeight - air - frame * 2;
            if (fitHeight >= height * 0.6f && free() >= 4) {
                height = fitHeight;
                width = height * aspect;
                slots = free();
            } else {
                newPage();
            }
        }
        BookPage.Photo photo = new BookPage.Photo();
        photo.path = path;
        photo.area = area;
        photo.width = width;
        photo.height = height;
        photo.tilt = (photoCount % 2 == 0) ? -2.5f : 2f;
        photo.offsetX = (photoCount % 2 == 0) ? 10 * geo.density : geo.textWidth - width - frame * 2 - 10 * geo.density;
        if (place != null) {
            //Its side and how crooked it is, as in the entry
            photo.tilt = place.degrees();
            photo.offsetX = Math.max(0, (geo.textWidth - width - frame * 2) * place.side / 2f);
        }
        photoCount++;
        photo.slot = slot;
        photo.slots = slots;
        page.pieces.add(photo);
        slot += slots;
    }

    private void addGallery(String folder, List<String> files) {
        List<String> paths = new ArrayList<>();
        for (String file : files) {
            paths.add(folder + file);
            if (paths.size() == 9) {
                break;
            }
        }
        int columns = paths.size() <= 4 ? 2 : 3;
        int rows = (paths.size() + columns - 1) / columns;
        float gap = BookPage.Gallery.gap(geo.density);
        float air = 14 * geo.density;
        float cell = Math.min((geo.textWidth * 0.97f - gap * (columns - 1)) / columns, 140 * geo.density);
        int slots = slotsFor(rows * cell + (rows - 1) * gap);
        if (slots > geo.slotsPerPage) {
            slots = geo.slotsPerPage;
            cell = (slots * geo.lineHeight - air - (rows - 1) * gap) / rows;
        }
        if (slots > free()) {
            //Smaller photos so the gallery fits under the title, if they are not too small
            float fitCell = (free() * geo.lineHeight - air - (rows - 1) * gap) / rows;
            if (fitCell >= cell * 0.7f && free() >= 4) {
                cell = fitCell;
                slots = free();
            } else {
                newPage();
            }
        }
        BookPage.Gallery gallery = new BookPage.Gallery();
        gallery.paths = paths;
        gallery.columns = columns;
        gallery.cell = cell;
        gallery.slot = slot;
        gallery.slots = slots;
        page.pieces.add(gallery);
        slot += slots;
    }

    private void addTable(String json) {
        try {
            JSONArray rows = new JSONObject(json).optJSONArray("c");
            if (rows == null) {
                return;
            }
            for (int r = 0; r < rows.length(); r++) {
                JSONArray row = rows.optJSONArray(r);
                if (row == null) {
                    continue;
                }
                List<String> cells = new ArrayList<>();
                for (int c = 0; c < row.length(); c++) {
                    cells.add(row.optString(c, ""));
                }
                String line = TextUtils.join("  │  ", cells).trim();
                if (line.replace("│", "").trim().length() > 0) {
                    addText(line);
                }
            }
        } catch (Exception e) {
            //A table that can not be read is left out of the book
        }
    }
}
