package com.kiminonawa.mydiary.shared;

import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

/**
 * The letter the entries are written with (chosen in the settings): the normal one of the phone, several written by
 * hand, a book one, a typewriter one and a round one. The titles and the post-its keep their own letter.
 */
public final class EntryFont {

    public static final String[] KEYS = {"default", "kalam", "caveat", "patrick", "indie", "shadows", "gloria",
            "dancing", "architects", "lora", "typewriter", "nunito"};
    private static final String[] FILES = {null, "book_kalam.ttf", "ef_caveat.ttf", "ef_patrick.ttf", "ef_indie.ttf",
            "ef_shadows.ttf", "ef_gloria.ttf", "ef_dancing.ttf", "ef_architects.ttf", "ef_lora.ttf",
            "ef_typewriter.ttf", "ef_nunito.ttf"};
    //Some letters are smaller or bigger than others: this makes them look about the same size
    private static final float[] SCALES = {1f, 1f, 1.2f, 1.05f, 1.05f, 1.12f, 0.95f, 1.12f, 1f, 1f, 0.98f, 1f};

    private static final String PREFS = "entry_font";
    private static final Map<String, Typeface> CACHE = new HashMap<>();

    private EntryFont() {
    }

    public static int index(Context context) {
        String key = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("key", "default");
        for (int i = 0; i < KEYS.length; i++) {
            if (KEYS[i].equals(key)) {
                return i;
            }
        }
        return 0;
    }

    public static void choose(Context context, int index) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("key", KEYS[Math.max(0, Math.min(KEYS.length - 1, index))]).apply();
    }

    /**
     * The letter number i (null for the normal one of the phone).
     */
    public static synchronized Typeface typeface(Context context, int i) {
        if (i <= 0 || i >= FILES.length) {
            return null;
        }
        Typeface typeface = CACHE.get(FILES[i]);
        if (typeface == null) {
            try {
                typeface = Typeface.createFromAsset(context.getAssets(), "fonts/" + FILES[i]);
                CACHE.put(FILES[i], typeface);
            } catch (RuntimeException e) {
                return null;
            }
        }
        return typeface;
    }

    /**
     * The chosen letter, or null for the normal one of the phone.
     */
    public static Typeface get(Context context) {
        return typeface(context, index(context));
    }

    public static float scale(Context context) {
        return SCALES[index(context)];
    }

    /**
     * Writes this text box with the chosen letter (and a size that looks like the others).
     */
    public static void apply(Context context, TextView text) {
        int i = index(context);
        Typeface typeface = typeface(context, i);
        if (typeface == null) {
            return;
        }
        text.setTypeface(typeface);
        if (SCALES[i] != 1f) {
            text.setTextSize(TypedValue.COMPLEX_UNIT_PX, text.getTextSize() * SCALES[i]);
        }
    }
}
