package com.kiminonawa.mydiary.entries.book;

import android.graphics.RectF;
import android.text.Layout;

import java.util.ArrayList;
import java.util.List;

/**
 * One page of the book: what is written on it and in which line.
 */
public class BookPage {

    public final List<Piece> pieces = new ArrayList<>();
    public int number;
    //The entry this page belongs to (the one that started on it, or the one that continues on it)
    public long entryId = -1;

    public abstract static class Piece {
        //The first line of the page where it is, and how many lines it takes
        public int slot, slots;
    }

    /**
     * The date and the title of an entry, at the top of its first page.
     */
    public static class Header extends Piece {
        public String date, title;
        //The title cut in lines that fit the page (a long title is never cut with "...")
        public java.util.List<String> titleLines = new java.util.ArrayList<>();
    }

    /**
     * Some lines of a text (a text can go on in the next page).
     */
    public static class Lines extends Piece {
        public Layout layout;
        public int fromLine, toLine;
    }

    /**
     * A photo stuck on the page.
     */
    public static class Photo extends Piece {
        public String path;
        public RectF area;
        public float width, height, tilt, offsetX;
        //Stuck with a frame and crooked like in the entry (or the book's own way when the entry did not choose)
        public boolean framed = true;
    }

    /**
     * A post-it stuck on the page.
     */
    public static class Note extends Piece {
        public Layout layout;
        public int color, side;
        public float width, height;
    }

    /**
     * The photos of a gallery, small, in a grid.
     */
    public static class Gallery extends Piece {
        public List<String> paths = new ArrayList<>();
        public int columns;
        public float cell;

        //The space between the photos
        public static float gap(float density) {
            return 10 * density;
        }
    }
}
