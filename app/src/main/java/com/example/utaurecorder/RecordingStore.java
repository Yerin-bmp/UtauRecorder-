package com.example.utaurecorder;

import android.content.Context;
import android.os.Environment;

import org.json.JSONArray;

import java.io.File;
import java.io.FileWriter;

public class RecordingStore {

    private static final String DIR_NAME = "UTAU_recordings";
    private static final String INDEX = "recordings.json";

    public static File getVoiceDir(Context ctx) {
        File base = ctx.getExternalFilesDir(Environment.DIRECTORY_MUSIC);
        File dir = new File(base, DIR_NAME);
        dir.mkdirs();
        return dir;
    }

    public static File wavFor(Context ctx, String romaji) {
        return new File(getVoiceDir(ctx), romaji + ".wav");
    }

    public static boolean isRecorded(Context ctx, String romaji) {
        return wavFor(ctx, romaji).exists();
    }

    public static void saveIndex(Context ctx, String[][] reclist) {
        JSONArray arr = new JSONArray();
        for (String[] row : reclist) {
            if (isRecorded(ctx, row[0])) arr.put(row[0]);
        }
        try (FileWriter fw = new FileWriter(new File(getVoiceDir(ctx), INDEX))) {
            fw.write(arr.toString());
        } catch (Exception ignored) { }
    }

    public static int countRecorded(Context ctx, String[][] reclist) {
        int c = 0;
        for (String[] row : reclist) if (isRecorded(ctx, row[0])) c++;
        return c;
    }
}
