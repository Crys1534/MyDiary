package com.kiminonawa.mydiary.entries.book;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextPaint;

/**
 * The measures of one page of the book (all in pixels): where the lines are and how big the letters are.
 * The text is always written on the lines, like in a notebook.
 */
public class BookGeometry {

    public final float density;
    public final int pageWidth, pageHeight;
    //The space between two lines of the sheet
    public final float lineHeight;
    //From the top of the page to the top of the first line where something is written
    public final float topPadding;
    //Space at the bottom for the number of the page
    public final float bottomPadding;
    public final int slotsPerPage;
    //Where the writing starts (left page / right page) and how wide it is (the same in both)
    public final float textLeftOfLeftPage, textLeftOfRightPage, textWidth;
    public final float marginOfLeftPage, marginOfRightPage;
    public final TextPaint bodyPaint, titlePaint, smallPaint;

    public BookGeometry(Context context, int pageWidth, int pageHeight, boolean big) {
        this.density = context.getResources().getDisplayMetrics().density;
        this.pageWidth = pageWidth;
        this.pageHeight = pageHeight;
        lineHeight = Math.round((big ? 26 : 22) * density);
        topPadding = Math.round(12 * density);
        bottomPadding = Math.round(24 * density);
        slotsPerPage = Math.max(4, (int) ((pageHeight - topPadding - bottomPadding) / lineHeight));
        marginOfLeftPage = 46 * density;
        marginOfRightPage = 40 * density;
        textLeftOfLeftPage = 58 * density;
        textLeftOfRightPage = 52 * density;
        textWidth = Math.max(80 * density, pageWidth - 84 * density);

        //The letter chosen in the settings; with the normal one, the book is written by hand anyway
        Typeface chosen = com.kiminonawa.mydiary.shared.EntryFont.get(context);
        Typeface body = chosen != null ? chosen : font(context, "fonts/book_kalam.ttf", Typeface.DEFAULT);
        float bodyScale = chosen != null ? com.kiminonawa.mydiary.shared.EntryFont.scale(context) : 1f;
        Typeface title = font(context, "fonts/nb_caveat.ttf", Typeface.DEFAULT_BOLD);
        bodyPaint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        bodyPaint.setTypeface(body);
        bodyPaint.setTextSize((big ? 16.5f : 14.5f) * density * bodyScale);
        titlePaint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        titlePaint.setTypeface(title);
        titlePaint.setTextSize((big ? 32 : 28) * density);
        smallPaint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        smallPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        smallPaint.setTextSize(11 * density);
        smallPaint.setLetterSpacing(0.04f);
    }

    private static Typeface font(Context context, String asset, Typeface fallback) {
        try {
            return Typeface.createFromAsset(context.getAssets(), asset);
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    /**
     * The top of the line number "slot" of the page.
     */
    public float slotTop(int slot) {
        return topPadding + slot * lineHeight;
    }

    /**
     * Where the bottom of the letters goes in that line (a little above the ruled line).
     */
    public float baseline(int slot) {
        return slotTop(slot) + lineHeight * 0.74f;
    }
}
