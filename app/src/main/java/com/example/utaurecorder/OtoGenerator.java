package com.example.utaurecorder;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;

public final class OtoGenerator {

    private static final int WINDOW_MS = 10;
    private static final double THRESHOLD = 0.08;

    public static String analyze(File wav, String alias, JSONObject overrides) throws IOException {
        short[] pcm = readPcm(wav);
        int win = 44100 * WINDOW_MS / 1000;
        int frames = pcm.length / win;
        double[] energy = new double[frames];
        double max = 0;
        for (int f = 0; f < frames; f++) {
            double sum = 0;
            for (int i = 0; i < win; i++) {
                double v = pcm[f * win + i] / 32768.0;
                sum += v * v;
            }
            energy[f] = sum / win;
            if (energy[f] > max) max = energy[f];
        }

        double thr = max * THRESHOLD;
        int first = -1, last = -1;
        for (int f = 0; f < frames; f++) {
            if (energy[f] > thr) { if (first < 0) first = f; last = f; }
        }
        if (first < 0) { first = 0; last = frames - 1; }

        long offsetMs = first * WINDOW_MS;
        long endSilenceMs = Math.max(0, (frames - 1 - last) * WINDOW_MS);

        long consonant = 0;
        long preUtterance = offsetMs;
        long overlap = offsetMs / 2;
        long blank = -endSilenceMs;

        if (overrides != null && overrides.has(alias)) {
            JSONObject o = overrides.getJSONObject(alias);
            offsetMs      = o.optLong("offset", offsetMs);
            consonant     = o.optLong("consonant", consonant);
            blank         = o.optLong("blank", blank);
            preUtterance  = o.optLong("preutterance", preUtterance);
            overlap       = o.optLong("overlap", overlap);
        }

        return wav.getName() + "=" + alias + ","
                + offsetMs + "," + consonant + "," + blank + ","
                + preUtterance + "," + overlap;
    }

    private static short[] readPcm(File wav) throws IOException {
        byte[] bytes;
        try (FileInputStream in = new FileInputStream(wav)) {
            byte[] hdr = new byte[44];
            if (in.read(hdr) < 44) throw new IOException("Not a WAV");
            bytes = new byte[in.available()];
            int off = 0, n;
            while ((n = in.read(bytes, off, bytes.length - off)) > 0) off += n;
        }
        short[] pcm = new short[bytes.length / 2];
        for (int i = 0; i < pcm.length; i++) {
            int lo = bytes[i * 2] & 0xFF, hi = bytes[i * 2 + 1];
            pcm[i] = (short) ((hi << 8) | lo);
        }
        return pcm;
    }

    private OtoGenerator() {}
}
