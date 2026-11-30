package com.kiminonawa.mydiary.entries.diary.editor;

import android.app.Activity;
import android.net.Uri;
import android.util.Log;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.kiminonawa.mydiary.R;
import com.kiminonawa.mydiary.entries.diary.AudioLinkDialog;
import com.kiminonawa.mydiary.entries.diary.LinkDialog;
import com.kiminonawa.mydiary.entries.diary.area.AreaPickerController;
import com.kiminonawa.mydiary.entries.diary.area.PhotoArea;
import com.kiminonawa.mydiary.entries.diary.item.DiaryAudio;
import com.kiminonawa.mydiary.entries.diary.item.DiaryItemHelper;
import com.kiminonawa.mydiary.entries.diary.item.DiaryPhoto;
import com.kiminonawa.mydiary.entries.diary.item.DiaryText;
import com.kiminonawa.mydiary.entries.diary.item.DiaryTextTag;
import com.kiminonawa.mydiary.entries.diary.item.IDairyRow;
import com.kiminonawa.mydiary.entries.diary.item.RichText;
import com.kiminonawa.mydiary.shared.FileManager;
import com.kiminonawa.mydiary.shared.Sfx;

import java.io.File;

/**
 * What the buttons do while an entry is written: the bar of the editor (bold, italic, lists, checklist, audio, link) and the
 * buttons of the rows (delete a photo or an audio, choose the cover, choose what part of a photo is seen).
 * The page that writes a new entry and the window that edits an old one share it.
 */
public class EditorActions implements View.OnClickListener {

    public interface Host {
        Activity getEditorActivity();

        /**
         * The view with the cursor (the text box that is being written).
         */
        View getFocusView();

        /**
         * The folder where the photo files of the entry that is being written are.
         */
        File getPhotoFolder();

        /**
         * The photos or the cover changed: the cover has to be drawn again.
         */
        void onCoverChanged();

        /**
         * Opens the window to choose an audio file of the phone (see AudioFileImporter).
         */
        void pickAudioFile();

        /**
         * Opens the gallery of the phone to fill the empty places of a gallery of photos (see GalleryPicker).
         */
        void addPhotosToGallery(com.kiminonawa.mydiary.entries.diary.item.DiaryGallery gallery);
    }

    private static final String TAG = "EditorActions";

    private final Host host;
    private final DiaryItemHelper diaryItemHelper;
    private final LinearLayout itemContainer;
    private final AreaPickerController areaPicker;
    private final PhotoDragController photoDrag;

    public EditorActions(Host host, DiaryItemHelper diaryItemHelper, LinearLayout itemContainer,
                         AreaPickerController areaPicker) {
        this.host = host;
        this.diaryItemHelper = diaryItemHelper;
        this.itemContainer = itemContainer;
        this.areaPicker = areaPicker;
        this.photoDrag = new PhotoDragController(itemContainer, diaryItemHelper, new PhotoDragController.Listener() {
            @Override
            public void onPhotoMoved() {
                Sfx.play(EditorActions.this.host.getEditorActivity(), Sfx.Sound.SLIDE);
                EditorActions.this.host.onCoverChanged();
            }
        });
    }

    /**
     * What a photo does when the finger stays pressed on it: it can be dragged to another place of the entry.
     */
    public View.OnLongClickListener getPhotoLongClickListener() {
        return photoDrag;
    }

    /**
     * Shows the buttons of the editor bar (they are hidden when only reading) and listens to them.
     */
    public void bindBar(View rootView) {
        barRoot = rootView;
        //Checklist, audio, link and table are in the "+" button (the bar was too full)
        int[] ids = {R.id.IV_diary_bold, R.id.IV_diary_italic, R.id.IV_diary_marker, R.id.IV_diary_list,
                R.id.IV_diary_plus};
        for (int id : ids) {
            View button = rootView.findViewById(id);
            button.setVisibility(View.VISIBLE);
            button.setOnClickListener(this);
        }
        //Holding the highlighter: the selected text gets a color (the old way)
        rootView.findViewById(R.id.IV_diary_marker).setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                showMarkerMenu(v);
                return true;
            }
        });
        int[] inPlus = {R.id.IV_diary_checklist, R.id.IV_diary_audio, R.id.IV_diary_link, R.id.IV_diary_table};
        for (int id : inPlus) {
            rootView.findViewById(id).setVisibility(View.GONE);
        }
    }

    private View barRoot;

    /**
     * The "+" button: the things that are added less often.
     */
    private void showPlusMenu(View anchor) {
        final Activity activity = host.getEditorActivity();
        android.widget.PopupMenu menu = new android.widget.PopupMenu(activity, anchor);
        menu.getMenu().add(0, R.id.IV_diary_checklist, 0, R.string.plus_checklist);
        menu.getMenu().add(0, R.id.IV_diary_note_delete, 1, R.string.plus_note);
        menu.getMenu().add(0, R.id.IV_diary_table, 2, R.string.plus_table);
        menu.getMenu().add(0, R.id.IV_diary_link, 3, R.string.plus_link);
        menu.getMenu().add(0, R.id.IV_diary_audio, 4, R.string.plus_audio);
        menu.setOnMenuItemClickListener(new android.widget.PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(android.view.MenuItem item) {
                if (item.getItemId() == R.id.IV_diary_note_delete) {
                    Sfx.play(activity, Sfx.Sound.POP);
                    diaryItemHelper.insertNoteAtFocus(host.getFocusView(), EditorActions.this, photoDrag);
                    return true;
                }
                View hidden = barRoot == null ? null : barRoot.findViewById(item.getItemId());
                if (hidden != null) {
                    onClick(hidden);
                }
                return true;
            }
        });
        menu.show();
    }

    /**
     * The highlighter: pastel colors for the selected text.
     */
    private void showMarkerMenu(View anchor) {
        final Activity activity = host.getEditorActivity();
        android.widget.PopupMenu menu = new android.widget.PopupMenu(activity, anchor);
        String[] names = activity.getResources().getStringArray(R.array.marker_colors);
        for (int i = 0; i < names.length && i < RichText.HIGHLIGHT_COLORS.length; i++) {
            android.text.SpannableString title = new android.text.SpannableString("\u2588\u2588  " + names[i]);
            title.setSpan(new android.text.style.ForegroundColorSpan(RichText.HIGHLIGHT_COLORS[i] | 0xFF000000), 0, 2,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            menu.getMenu().add(0, i, i, title);
        }
        menu.getMenu().add(0, -1, names.length, R.string.marker_remove);
        menu.setOnMenuItemClickListener(new android.widget.PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(android.view.MenuItem item) {
                Sfx.play(activity, Sfx.Sound.PEN_TICK);
                if (!diaryItemHelper.highlightAtFocus(host.getFocusView(), item.getItemId())) {
                    Toast.makeText(activity, activity.getString(R.string.toast_format_select_text), Toast.LENGTH_SHORT).show();
                }
                return true;
            }
        });
        menu.show();
    }

    @Override
    public void onClick(View v) {
        Activity activity = host.getEditorActivity();
        if (v.getId() != R.id.IV_diary_marker && diaryItemHelper.getInk().isDrawing()) {
            //Another button: the marking with the finger ends
            diaryItemHelper.getInk().stopDrawing();
        }
        switch (v.getId()) {
            case R.id.IV_diary_bold:
                Sfx.play(activity, Sfx.Sound.PEN_TICK);
                if (!diaryItemHelper.toggleBoldAtFocus(host.getFocusView())) {
                    Toast.makeText(activity, activity.getString(R.string.toast_format_select_text), Toast.LENGTH_SHORT).show();
                }
                break;
            case R.id.IV_diary_italic:
                Sfx.play(activity, Sfx.Sound.PEN_TICK);
                if (!diaryItemHelper.toggleItalicAtFocus(host.getFocusView())) {
                    Toast.makeText(activity, activity.getString(R.string.toast_format_select_text), Toast.LENGTH_SHORT).show();
                }
                break;
            case R.id.IV_diary_list:
                Sfx.play(activity, Sfx.Sound.PEN_TICK);
                diaryItemHelper.showListMenu(activity, v, host.getFocusView());
                break;
            case R.id.IV_diary_marker:
                //The free highlighter: mark with the finger (holding the button: mark the selected text)
                Sfx.play(activity, Sfx.Sound.PEN_TICK);
                if (diaryItemHelper.getInk().isDrawing()) {
                    diaryItemHelper.getInk().stopDrawing();
                } else {
                    diaryItemHelper.getInk().startDrawing(activity);
                    Toast.makeText(activity, R.string.ink_hint, Toast.LENGTH_SHORT).show();
                }
                break;
            case R.id.IV_diary_plus:
                Sfx.play(activity, Sfx.Sound.PEN_TICK);
                showPlusMenu(v);
                break;
            case R.id.IV_diary_note_delete:
                Sfx.play(activity, Sfx.Sound.CRUMPLE);
                removeRow((int) v.getTag());
                break;
            case R.id.IV_diary_photo_place:
                IDairyRow placed = diaryItemHelper.get((int) v.getTag());
                if (placed instanceof DiaryPhoto) {
                    PhotoPlaceDialog.show(activity, (DiaryPhoto) placed);
                }
                break;
            case R.id.IV_diary_checklist:
                Sfx.play(activity, Sfx.Sound.CHECK);
                diaryItemHelper.insertChecklistAtFocus(host.getFocusView());
                break;
            case R.id.IV_diary_audio:
                Sfx.play(activity, Sfx.Sound.PEN_TICK);
                AudioLinkDialog.show(activity, new AudioLinkDialog.Callback() {
                    @Override
                    public void onAudioLink(String link) {
                        diaryItemHelper.insertAudioAtFocus(host.getFocusView(), link, null, EditorActions.this);
                    }
                }, new Runnable() {
                    @Override
                    public void run() {
                        host.pickAudioFile();
                    }
                });
                break;
            case R.id.IV_diary_link:
                Sfx.play(activity, Sfx.Sound.PEN_TICK);
                LinkDialog.show(activity, new LinkDialog.Callback() {
                    @Override
                    public void onLink(String link) {
                        diaryItemHelper.insertLinkAtFocus(host.getFocusView(), link, EditorActions.this);
                    }
                });
                break;
            case R.id.IV_diary_table:
                Sfx.play(activity, Sfx.Sound.PEN_TICK);
                diaryItemHelper.insertTableAtFocus(host.getFocusView(), EditorActions.this);
                break;
            case R.id.IV_diary_gallery_delete:
                Sfx.play(activity, Sfx.Sound.CRUMPLE);
                removeRow((int) v.getTag());
                host.onCoverChanged();
                break;
            case R.id.IV_diary_video_delete:
            case R.id.IV_diary_table_delete:
            case R.id.IV_diary_link_delete:
                Sfx.play(activity, Sfx.Sound.RUSTLE);
                removeRow((int) v.getTag());
                break;
            case R.id.IV_diary_audio_delete:
                Sfx.play(activity, Sfx.Sound.RUSTLE);
                int audioPosition = (int) v.getTag();
                if (diaryItemHelper.get(audioPosition) instanceof DiaryAudio) {
                    ((DiaryAudio) diaryItemHelper.get(audioPosition)).release();
                }
                removeRow(audioPosition);
                break;
            case R.id.IV_diary_photo_delete:
                Sfx.play(activity, Sfx.Sound.CRUMPLE);
                removeRow((int) v.getTag());
                host.onCoverChanged();
                break;
            case R.id.IV_diary_photo_crop:
                Sfx.play(activity, Sfx.Sound.SLIDE);
                IDairyRow row = diaryItemHelper.get((int) v.getTag());
                if (row instanceof DiaryPhoto) {
                    areaPicker.pickForBody((DiaryPhoto) row, host.getPhotoFolder());
                }
                break;
            case R.id.IV_diary_photo_thumbnail:
                Sfx.play(activity, Sfx.Sound.STAR);
                diaryItemHelper.chooseThumbnailAt((int) v.getTag());
                host.onCoverChanged();
                Toast.makeText(activity, activity.getString(R.string.cover_thumbnail_chosen), Toast.LENGTH_SHORT).show();
                break;
            default:
                break;
        }
    }

    private void removeRow(int position) {
        diaryItemHelper.remove(position);
        itemContainer.removeViewAt(position);
        diaryItemHelper.mergerAdjacentText(position);
        diaryItemHelper.resortPosition();
    }

    /**
     * Adds a photo to the entry: at the cursor (the text is split in two) or at the end.
     *
     * @param fileName       the photo file (it is already in the folder)
     * @param folderAbsolute complete path of that folder
     */
    public void insertPhoto(String fileName, String folderAbsolute) {
        Activity activity = host.getEditorActivity();
        Sfx.play(activity, Sfx.Sound.PHOTO);
        try {
            DiaryPhoto diaryPhoto = new DiaryPhoto(activity);
            diaryPhoto.setPhoto(Uri.parse(FileManager.FILE_HEADER + folderAbsolute + "/" + fileName), fileName);
            diaryPhoto.setDeleteClickListener(this);
            diaryPhoto.setThumbnailClickListener(this);
            diaryPhoto.setCropClickListener(this);
            diaryPhoto.setLongClickListener(photoDrag);
            DiaryTextTag tag = cutTextAtCursor();
            //Check edittext is focused
            if (tag != null) {
                //The text after the cursor goes to a new text box under the photo
                DiaryText diaryText = new DiaryText(activity);
                diaryText.setPosition(tag.getPositionTag());
                diaryText.setContent(tag.getNextEditTextStr());
                diaryItemHelper.createItem(diaryText, tag.getPositionTag() + 1);
                diaryText.getView().requestFocus();
                diaryPhoto.setPosition(tag.getPositionTag() + 1);
                diaryItemHelper.createItem(diaryPhoto, tag.getPositionTag() + 1);
            } else {
                diaryPhoto.setPosition(diaryItemHelper.getItemSize());
                diaryItemHelper.createItem(diaryPhoto);
                //A new text box under the photo
                DiaryText diaryText = new DiaryText(activity);
                diaryText.setPosition(diaryItemHelper.getItemSize());
                diaryItemHelper.createItem(diaryText);
                diaryText.getView().requestFocus();
            }
        } catch (Exception e) {
            Log.e(TAG, e.toString());
            Toast.makeText(activity, activity.getString(R.string.toast_photo_path_error), Toast.LENGTH_LONG).show();
        } finally {
            diaryItemHelper.resortPosition();
            host.onCoverChanged();
        }
    }

    /**
     * The button "choose a photo for the cover" was pressed. When the cover already has a photo that was chosen this
     * way, a small menu asks what to do (change it or take it away); else the picker is opened right away.
     *
     * @param anchor     the button
     * @param openPicker opens the gallery / camera for the cover
     */
    public void showCoverPhotoMenu(View anchor, final Runnable openPicker) {
        if (diaryItemHelper.getCoverOnlyPhoto() == null) {
            openPicker.run();
            return;
        }
        android.widget.PopupMenu menu = new android.widget.PopupMenu(host.getEditorActivity(), anchor);
        menu.getMenu().add(0, 1, 0, R.string.cover_photo_menu_change);
        menu.getMenu().add(0, 2, 1, R.string.cover_photo_menu_remove);
        menu.setOnMenuItemClickListener(new android.widget.PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(android.view.MenuItem item) {
                if (item.getItemId() == 1) {
                    openPicker.run();
                } else {
                    Activity activity = host.getEditorActivity();
                    Sfx.play(activity, Sfx.Sound.CRUMPLE);
                    diaryItemHelper.removeCoverOnlyPhoto();
                    host.onCoverChanged();
                    Toast.makeText(activity, R.string.cover_photo_removed, Toast.LENGTH_SHORT).show();
                }
                return true;
            }
        });
        menu.show();
    }

    /**
     * Galleries of photos where the cursor is, one after the other: the photos are split in groups that fit the design.
     */
    public void insertGalleries(String layout, java.util.List<String> fileNames) {
        if (fileNames.isEmpty()) {
            host.onCoverChanged();
            return;
        }
        Activity activity = host.getEditorActivity();
        Sfx.play(activity, Sfx.Sound.PHOTO);
        int capacity = com.kiminonawa.mydiary.entries.diary.item.DiaryGallery.capacity(layout);
        View focus = host.getFocusView();
        for (int start = 0; start < fileNames.size(); start += capacity) {
            com.kiminonawa.mydiary.entries.diary.item.DiaryGallery gallery = newGallery(activity, layout);
            gallery.addPhotos(fileNames.subList(start, Math.min(fileNames.size(), start + capacity)));
            diaryItemHelper.insertBlockAtFocus(focus, gallery);
            //The next gallery goes after this one (in the text box that is under it)
            int next = gallery.getPosition() + 1;
            focus = next < diaryItemHelper.getItemSize() ? diaryItemHelper.get(next).getView() : null;
            if (focus != null) {
                focus.requestFocus();
            }
        }
        host.onCoverChanged();
    }

    /**
     * A gallery ready to be written in (its buttons work).
     */
    public com.kiminonawa.mydiary.entries.diary.item.DiaryGallery newGallery(Activity activity, String layout) {
        final com.kiminonawa.mydiary.entries.diary.item.DiaryGallery gallery =
                new com.kiminonawa.mydiary.entries.diary.item.DiaryGallery(activity);
        gallery.setFolder(host.getPhotoFolder());
        gallery.setLayout(layout);
        gallery.setEditMode(true);
        setupGallery(gallery);
        return gallery;
    }

    /**
     * The buttons of a gallery while writing.
     */
    public void setupGallery(com.kiminonawa.mydiary.entries.diary.item.DiaryGallery gallery) {
        gallery.setDeleteClickListener(this);
        gallery.setEditor(new com.kiminonawa.mydiary.entries.diary.item.DiaryGallery.Editor() {
            @Override
            public void addPhotosToGallery(com.kiminonawa.mydiary.entries.diary.item.DiaryGallery g) {
                host.addPhotosToGallery(g);
            }

            @Override
            public void onGalleryChanged() {
                host.onCoverChanged();
            }
        });
    }

    /**
     * A video of the phone is ready in the folder of the entry: it goes where the cursor is.
     */
    public void insertVideo(String fileName) {
        Activity activity = host.getEditorActivity();
        Sfx.play(activity, Sfx.Sound.PHOTO);
        diaryItemHelper.insertVideoAtFocus(host.getFocusView(), fileName, host.getPhotoFolder(), this);
    }

    /**
     * An audio file of the phone is ready in the folder of the entry: it goes where the cursor is.
     */
    public void insertLocalAudio(String fileName, String displayName) {
        Activity activity = host.getEditorActivity();
        Sfx.play(activity, Sfx.Sound.PEN_TICK);
        diaryItemHelper.insertAudioAtFocus(host.getFocusView(), DiaryAudio.makeLocalContent(fileName, displayName),
                host.getPhotoFolder(), this);
    }

    /**
     * The photo chosen from the cover is ready in the folder of the entry: it becomes the cover. It is saved with the
     * entry like any photo, but it is not shown between the paragraphs.
     *
     * @param fileName       the photo file (it is already in the folder)
     * @param folderAbsolute complete path of that folder
     */
    public void setCoverOnlyPhoto(String fileName, String folderAbsolute) {
        Activity activity = host.getEditorActivity();
        Sfx.play(activity, Sfx.Sound.PHOTO);
        try {
            DiaryPhoto photo = new DiaryPhoto(activity);
            photo.setArea(PhotoArea.NONE.withCoverOnly(true));
            photo.setPhoto(Uri.parse(FileManager.FILE_HEADER + folderAbsolute + "/" + fileName), fileName);
            photo.setDeleteClickListener(this);
            photo.setThumbnailClickListener(this);
            photo.setCropClickListener(this);
            diaryItemHelper.setCoverOnlyPhoto(photo);
            Toast.makeText(activity, R.string.cover_photo_chosen, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Log.e(TAG, e.toString());
            Toast.makeText(activity, activity.getString(R.string.toast_photo_path_error), Toast.LENGTH_LONG).show();
        } finally {
            host.onCoverChanged();
        }
    }

    /**
     * Takes the text after the cursor out of the text box that has the cursor (it will go below the new photo).
     *
     * @return the tag of that text box (with the cut text), or null when no text box has the cursor
     */
    private DiaryTextTag cutTextAtCursor() {
        View focusView = host.getFocusView();
        DiaryTextTag tag = null;
        if (focusView instanceof EditText && focusView.getTag() != null
                && focusView.getTag() instanceof DiaryTextTag) {
            EditText currentEditText = (EditText) focusView;
            tag = (DiaryTextTag) focusView.getTag();
            //Forget the text of a previous photo, or it would be added again
            tag.setNextEditTextStr(null);
            if (currentEditText.getText().toString().length() > 0) {
                int index = currentEditText.getSelectionStart();
                //Keep the bold of the text that goes to the next text box
                String nextEditTextStr = RichText.toMarkup(currentEditText.getText()
                        .subSequence(index, currentEditText.getText().length()));
                currentEditText.getText().delete(index, currentEditText.getText().length());
                tag.setNextEditTextStr(nextEditTextStr);
            }
        }
        return tag;
    }
}
