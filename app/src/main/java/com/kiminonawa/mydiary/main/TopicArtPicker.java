package com.kiminonawa.mydiary.main;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import com.kiminonawa.mydiary.R;
import com.kiminonawa.mydiary.shared.FileManager;
import com.kiminonawa.mydiary.shared.ThemeManager;
import com.kiminonawa.mydiary.shared.TopicArt;
import com.yalantis.ucrop.UCrop;

import org.apache.commons.io.FileUtils;

import java.io.File;

/**
 * Choose a photo of the gallery for the cover or the banner of a category from any screen (the screen gives its
 * results to {@link #handle}). The main screen has its own copy of this.
 */
public final class TopicArtPicker {

    public static final int REQUEST = 7412;

    private static long topicId = -1;
    private static int topicType;
    private static String kind;

    private TopicArtPicker() {
    }

    public static void start(Activity activity, long id, int type, String artKind) {
        topicId = id;
        topicType = type;
        kind = artKind;
        FileManager.startBrowseImageFile(activity, REQUEST);
    }

    public static void remove(Activity activity, long id, int type, String artKind) {
        File file = TopicArt.file(activity, type, id, artKind);
        if (file.exists()) {
            file.delete();
        }
        evict(file);
    }

    private static void evict(File file) {
        try {
            com.facebook.drawee.backends.pipeline.Fresco.getImagePipeline()
                    .evictFromCache(Uri.parse(FileManager.FILE_HEADER + file.getAbsolutePath()));
        } catch (RuntimeException ignored) {
        }
    }

    /**
     * @return true when a cover or a banner was saved (the screen draws it again)
     */
    public static boolean handle(Activity activity, int requestCode, int resultCode, Intent data) {
        if (topicId == -1 || kind == null) {
            return false;
        }
        if (requestCode == REQUEST) {
            if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
                return false;
            }
            FileManager temp = new FileManager(activity, FileManager.TEMP_DIR);
            temp.clearDir();
            Uri local = FileManager.copyUriToTempFile(activity, data.getData(), new File(temp.getDirAbsolutePath()));
            if (local == null) {
                Toast.makeText(activity, activity.getString(R.string.toast_photo_intent_error), Toast.LENGTH_LONG).show();
                return false;
            }
            UCrop.Options options = new UCrop.Options();
            options.setToolbarColor(ThemeManager.getInstance().getThemeMainColor(activity));
            options.setStatusBarColor(ThemeManager.getInstance().getThemeDarkColor(activity));
            boolean banner = TopicArt.BANNER.equals(kind);
            UCrop.of(local, Uri.fromFile(new File(temp.getDir() + "/" + FileManager.createRandomFileName())))
                    .withAspectRatio(banner ? 3 : 6, banner ? 1 : 5)
                    .withMaxResultSize(banner ? 1500 : 720, banner ? 500 : 600)
                    .withOptions(options)
                    .start(activity);
            return false;
        }
        if (requestCode == UCrop.REQUEST_CROP && resultCode == Activity.RESULT_OK && data != null) {
            Uri result = UCrop.getOutput(data);
            File target = TopicArt.file(activity, topicType, topicId, kind);
            try {
                if (result == null || result.getPath() == null) {
                    return false;
                }
                if (target.exists()) {
                    target.delete();
                }
                FileUtils.moveFile(new File(result.getPath()), target);
                evict(target);
                Toast.makeText(activity, TopicArt.BANNER.equals(kind)
                        ? R.string.topic_banner_saved : R.string.topic_cover_saved, Toast.LENGTH_SHORT).show();
                return true;
            } catch (Exception e) {
                Toast.makeText(activity, activity.getString(R.string.topic_topic_bg_fail), Toast.LENGTH_LONG).show();
                return false;
            } finally {
                topicId = -1;
            }
        }
        return false;
    }
}
