package com.kiminonawa.mydiary.entries.diary.item;

import android.view.View;

/**
 * Created by daxia on 2016/10/17.
 */

public interface IDairyRow {

    int TYPE_TEXT = 0;
    int TYPE_PHOTO = 1;
    int TYPE_WEB_BLOCK = 2;
    //A line of a checklist: "1" (done) or "0" (not done) followed by the text
    int TYPE_CHECKLIST = 3;
    //An audio that is played from a link (for example of Google Drive); the content is the link
    int TYPE_AUDIO = 4;
    //A link to a web page, shown as a card with the title, the description and the picture of the page; the content is the link
    int TYPE_LINK = 5;
    //A video of the phone; the content is the name of the video file, in the folder of the entry (with the photos)
    int TYPE_VIDEO = 6;
    //A table; the content is a JSON text with the widths of the columns and the text of every cell (see DiaryTable)
    int TYPE_TABLE = 7;
    //Several photos together in a design (2x2, 3x2, one big and two small); the content is JSON (see DiaryGallery)
    int TYPE_GALLERY = 8;
    //A post-it stuck on the page: JSON {"t":"the text","c":color 0..4,"a":0 left / 1 center / 2 right} (see DiaryNote)
    int TYPE_NOTE = 9;
    //The free highlighter: the strokes over the page (one item at the end, never a row; see InkLayer)
    int TYPE_INK = 10;

    void setContent(String content);

    String getContent();

    int getType();

    View getView();

    void setEditMode(boolean isEditMode);

    /**
     * For resort after add new item
     *
     * @param position
     */
    void setPosition(int position);

    /**
     * get position for auto save
     * @return
     */
    int getPosition();

}
