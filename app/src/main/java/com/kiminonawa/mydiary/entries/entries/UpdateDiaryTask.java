package com.kiminonawa.mydiary.entries.entries;

import android.app.ProgressDialog;
import android.content.Context;
import com.kiminonawa.mydiary.shared.BackgroundTask;
import android.widget.Toast;

import com.kiminonawa.mydiary.R;
import com.kiminonawa.mydiary.db.DBManager;
import com.kiminonawa.mydiary.entries.diary.item.DiaryItemHelper;
import com.kiminonawa.mydiary.entries.diary.item.DiaryAudio;
import com.kiminonawa.mydiary.entries.diary.item.IDairyRow;
import com.kiminonawa.mydiary.shared.FileManager;

import org.apache.commons.io.FileUtils;

import java.io.File;

/**
 * Created by daxia on 2016/11/21.
 */

public class UpdateDiaryTask extends BackgroundTask<Long, Integer> {

    public interface UpdateDiaryCallBack {
        void onDiaryUpdated();
    }

    public final static int RESULT_UPDATE_SUCCESSFUL = 1;
    public final static int RESULT_UPDATE_ERROR = 2;


    private Context mContext;
    private DBManager dbManager;
    private long time;
    private String title;
    private int moodPosition, weatherPosition;
    private String location;
    private String tags;
    private boolean attachment;
    private DiaryItemHelper diaryItemHelper;
    private FileManager editCrashFileManager, diaryFileManager;
    private ProgressDialog progressDialog;

    private UpdateDiaryCallBack callBack;


    public UpdateDiaryTask(Context context, long time, String title,
                           int moodPosition, int weatherPosition, String location, String tags,
                           boolean attachment, DiaryItemHelper diaryItemHelper,
                           FileManager fileManager, UpdateDiaryCallBack callBack) {

        this.dbManager = new DBManager(context);
        this.mContext = context;
        this.time = time;
        this.title = title;
        this.moodPosition = moodPosition;
        this.location = location;
        this.tags = tags;
        this.weatherPosition = weatherPosition;
        this.attachment = attachment;
        this.diaryItemHelper = diaryItemHelper;
        this.editCrashFileManager = fileManager;
        this.callBack = callBack;

        progressDialog = new ProgressDialog(context);
        progressDialog.setMessage(context.getString(R.string.process_dialog_saving));
        progressDialog.setCancelable(false);
        progressDialog.setProgressStyle(android.R.style.Widget_ProgressBar);
        progressDialog.show();
    }

    @Override
    protected Integer doInBackground(Long... params) {

        int updateResult = RESULT_UPDATE_SUCCESSFUL;
        long topicId = params[0];
        long diaryId = params[1];
        //This don't use transaction because the file was deleted ,
        // so make it insert some update and show toast.
        try {
            dbManager.opeDB();
            //Delete all item first
            dbManager.delAllDiaryItemByDiaryId(diaryId);
            //Delete old photo
            diaryFileManager = new FileManager(mContext, topicId, diaryId);
            diaryFileManager.clearDir();
            //Update Diary
            dbManager.updateDiary(diaryId, time, title, moodPosition, weatherPosition, location, attachment, tags,
                    diaryItemHelper.getChosenThumbnail());
            for (int i = 0; i < diaryItemHelper.getItemSize(); i++) {
                //Copy photo from temp to diary dir
                if (diaryItemHelper.get(i).getType() == IDairyRow.TYPE_PHOTO) {
                    savePhoto(diaryItemHelper.get(i).getContent());
                } else if (diaryItemHelper.get(i).getType() == IDairyRow.TYPE_AUDIO
                        && DiaryAudio.localFileName(diaryItemHelper.get(i).getContent()) != null) {
                    //An audio of the phone: its file goes with the photos
                    savePhoto(DiaryAudio.localFileName(diaryItemHelper.get(i).getContent()));
                } else if (diaryItemHelper.get(i).getType() == IDairyRow.TYPE_GALLERY) {
                    //The photos of a gallery go with the other photos
                    for (String photo : com.kiminonawa.mydiary.entries.diary.item.DiaryGallery.photosOf(
                            diaryItemHelper.get(i).getContent())) {
                        savePhoto(photo);
                    }
                } else if (diaryItemHelper.get(i).getType() == IDairyRow.TYPE_VIDEO
                        && diaryItemHelper.get(i).getContent().length() > 0) {
                    //A video: its file goes with the photos
                    savePhoto(diaryItemHelper.get(i).getContent());
                }
                //Save new data item
                dbManager.insertDiaryContent(diaryItemHelper.get(i).getType(), i
                        , diaryItemHelper.get(i).getContent(), diaryId, diaryItemHelper.getAreaTextAt(i));
            }
            //The free highlighter, after the rows
            String ink = diaryItemHelper.getInkContent();
            if (ink != null) {
                dbManager.insertDiaryContent(IDairyRow.TYPE_INK, diaryItemHelper.getItemSize(), ink, diaryId, "");
            }
            //Delete all dir if it is no file.
            if (diaryFileManager.getDir().listFiles().length == 0) {
                FileUtils.deleteDirectory(diaryFileManager.getDir());
            }
        } catch (Exception e) {
            updateResult = RESULT_UPDATE_ERROR;
        } finally {
            dbManager.closeDB();
            editCrashFileManager.clearDir();
        }
        return updateResult;
    }

    @Override
    protected void onPostExecute(Integer result) {
        super.onPostExecute(result);
        progressDialog.dismiss();
        if (result == UpdateDiaryTask.RESULT_UPDATE_SUCCESSFUL) {
            com.kiminonawa.mydiary.shared.Haptics.saved(mContext);
            Toast.makeText(mContext, mContext.getString(R.string.toast_diary_update_successful), Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(mContext, mContext.getString(R.string.toast_diary_update_fail), Toast.LENGTH_LONG).show();
        }
        callBack.onDiaryUpdated();
    }

    private void savePhoto(String filename) throws Exception {
        FileManager.copy(new File(editCrashFileManager.getDirAbsolutePath() + "/" + filename),
                new File(diaryFileManager.getDirAbsolutePath() + "/" + filename));
    }
}
