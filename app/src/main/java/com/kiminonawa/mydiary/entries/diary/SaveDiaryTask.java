package com.kiminonawa.mydiary.entries.diary;

import android.app.ProgressDialog;
import android.content.Context;
import com.kiminonawa.mydiary.shared.BackgroundTask;
import android.util.Log;
import android.widget.Toast;

import com.kiminonawa.mydiary.R;
import com.kiminonawa.mydiary.db.DBManager;
import com.kiminonawa.mydiary.entries.diary.item.DiaryItemHelper;
import com.kiminonawa.mydiary.entries.diary.item.DiaryAudio;
import com.kiminonawa.mydiary.entries.diary.item.IDairyRow;
import com.kiminonawa.mydiary.shared.FileManager;

import java.io.File;

/**
 * Created by daxia on 2016/11/21.
 */

public class SaveDiaryTask extends BackgroundTask<Long, Integer> {

    public interface SaveDiaryCallBack {
        void onDiarySaved();
    }

    public final static String TAG = "SaveDiaryTask";
    public final static int RESULT_INSERT_SUCCESSFUL = 1;
    public final static int RESULT_INSERT_ERROR = 2;


    private Context mContext;
    private DBManager dbManager;
    private long time;
    private String title;
    private int moodPosition, weatherPosition;
    private boolean attachment;
    private String locationName;
    private String tags;
    private DiaryItemHelper diaryItemHelper;
    private FileManager tempFileManager, diaryFileManager;
    private ProgressDialog progressDialog;

    private SaveDiaryCallBack callBack;


    public SaveDiaryTask(Context context, long time, String title,
                         int moodPosition, int weatherPosition,
                         boolean attachment, String locationName, String tags,
                         DiaryItemHelper diaryItemHelper, long topicId, SaveDiaryCallBack callBack) {
        progressDialog = new ProgressDialog(context);
        progressDialog.setMessage(context.getString(R.string.process_dialog_saving));
        progressDialog.setCancelable(false);
        progressDialog.setProgressStyle(android.R.style.Widget_ProgressBar);

        this.dbManager = new DBManager(context);
        this.mContext = context;
        this.time = time;
        this.title = title;
        this.moodPosition = moodPosition;
        this.weatherPosition = weatherPosition;
        this.attachment = attachment;
        this.locationName = locationName;
        this.tags = tags;
        this.diaryItemHelper = diaryItemHelper;
        this.tempFileManager = new FileManager(context, topicId);
        this.callBack = callBack;

        progressDialog.show();
    }

    @Override
    protected Integer doInBackground(Long... params) {

        int saveResult = RESULT_INSERT_SUCCESSFUL;
        long topicId = params[0];
        try {
            dbManager.opeDB();
            dbManager.beginTransaction();
            //Save info
            long diaryId = dbManager.insertDiaryInfo(time,
                    title, moodPosition, weatherPosition,
                    attachment, topicId, locationName, tags, diaryItemHelper.getChosenThumbnail());
            //Save content
            diaryFileManager = new FileManager(mContext, topicId, diaryId);
            //Check no any garbage in this diary.
            diaryFileManager.clearDir();
            if (diaryId != -1) {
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
                    //Save data
                    dbManager.insertDiaryContent(diaryItemHelper.get(i).getType(), i
                            , diaryItemHelper.get(i).getContent(), diaryId, diaryItemHelper.getAreaTextAt(i));
                }
                //The free highlighter, after the rows
                String ink = diaryItemHelper.getInkContent();
                if (ink != null) {
                    dbManager.insertDiaryContent(IDairyRow.TYPE_INK, diaryItemHelper.getItemSize(), ink, diaryId, "");
                }
                dbManager.setTransactionSuccessful();
            } else {
                saveResult = RESULT_INSERT_ERROR;
            }
        } catch (Exception e) {
            Log.e(TAG, "save diary fail", e);
            //Revert the Data
            if (diaryFileManager != null) {
                diaryFileManager.clearDir();
            }
            saveResult = RESULT_INSERT_ERROR;
        } finally {
            dbManager.endTransaction();
            dbManager.closeDB();
        }
        return saveResult;
    }

    @Override
    protected void onPostExecute(Integer result) {
        super.onPostExecute(result);
        if (result == SaveDiaryTask.RESULT_INSERT_SUCCESSFUL) {
            com.kiminonawa.mydiary.shared.Haptics.saved(mContext);
            Toast.makeText(mContext, mContext.getString(R.string.toast_diary_insert_successful), Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(mContext, mContext.getString(R.string.toast_diary_insert_fail), Toast.LENGTH_LONG).show();
        }
        progressDialog.dismiss();
        callBack.onDiarySaved();
    }

    private void savePhoto(String filename) throws Exception {
        FileManager.copy(new File(tempFileManager.getDirAbsolutePath() + "/" + filename),
                new File(diaryFileManager.getDirAbsolutePath() + "/" + filename));
    }
}
