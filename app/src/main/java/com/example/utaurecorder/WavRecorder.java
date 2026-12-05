package com.example.utaurecorder;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Process;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;

public class WavRecorder {

    public interface Listener { void onError(String message); }

    private static final int SAMPLE_RATE = 44100;
    private static final int CHANNEL = AudioFormat.CHANNEL_IN_MONO;
    private static final int FORMAT = AudioFormat.ENCODING_PCM_16BIT;

    private final File cacheDir;
    private final Listener listener;
    private AudioRecord audioRecord;
    private Thread writerThread;
    private volatile boolean recording;
    private File rawFile;

    public WavRecorder(File cacheDir, Listener listener) {
        this.cacheDir = cacheDir;
        this.listener = listener;
    }

    public boolean isRecording() { return recording; }

    public void start() {
        int minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL, FORMAT);
        audioRecord = new AudioRecord(MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE, CHANNEL, FORMAT, minBuf * 2);
        rawFile = new File(cacheDir, "tmp_" + System.currentTimeMillis() + ".raw");
        recording = true;
        audioRecord.startRecording();
        writerThread = new Thread(() -> writeRawLoop(minBuf));
        writerThread.start();
    }

    private void writeRawLoop(int bufSize) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
        byte[] buf = new byte[bufSize];
        try (FileOutputStream fos = new FileOutputStream(rawFile)) {
            while (recording) {
                int n = audioRecord.read(buf, 0, buf.length);
                if (n > 0) fos.write(buf, 0, n);
            }
        } catch (IOException e) {
            notifyError("Write error: " + e.getMessage());
        }
    }

    public boolean stop(File outFile) {
        recording = false;
        try { if (writerThread != null) writerThread.join(2000); }
        catch (InterruptedException ignored) { }
        try { if (audioRecord != null) { audioRecord.stop(); audioRecord.release(); } }
        catch (Exception ignored) { }

        if (rawFile == null || !rawFile.exists()) return false;
        boolean ok = writeWavFile(rawFile, outFile);
        rawFile.delete();
        return ok;
    }

    private boolean writeWavFile(File raw, File out) {
        long rawSize = raw.length();
        long total = rawSize + 36;
        try (FileInputStream in = new FileInputStream(raw);
             FileOutputStream fos = new FileOutputStream(out)) {
            fos.write(new byte[]{'R','I','F','F'});
            fos.write(intLE((int) total));
            fos.write(new byte[]{'W','A','V','E','f','m','t',' '});
            fos.write(intLE(16));
            fos.write(shortLE(1));
            fos.write(shortLE(1));
            fos.write(intLE(SAMPLE_RATE));
            fos.write(intLE(SAMPLE_RATE * 2));
            fos.write(shortLE(2));
            fos.write(shortLE(16));
            fos.write(new byte[]{'d','a','t','a'});
            fos.write(intLE((int) rawSize));
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
            return true;
        } catch (IOException e) {
            notifyError("WAV error: " + e.getMessage());
            return false;
        }
    }

    private void notifyError(String m) {
        if (listener != null) listener.onError(m);
    }

    private static byte[] intLE(int v) {
        return new byte[]{(byte)v,(byte)(v>>8),(byte)(v>>16),(byte)(v>>24)};
    }
    private static byte[] shortLE(int v) {
        return new byte[]{(byte)v,(byte)(v>>8)};
    }
}
