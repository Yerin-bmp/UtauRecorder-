package com.example.utaurecorder;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileWriter;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {

    private static final int REQ_MIC = 1001;

    private String[][] currentList = Reclist.STANDARD_CV;
    private int currentIndex = 0;
    private WavRecorder recorder;
    private boolean recording = false;
    private Handler handler;
    private Runnable blinker;
    private boolean blinkOn;
    private Button btnRecord, btnStop;
    private ListView listView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        handler = new Handler(Looper.getMainLooper());
        recorder = new WavRecorder(getCacheDir(), msg ->
                runOnUiThread(() -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()));

        Spinner spinner = findViewById(R.id.spinnerReclist);
        String[] names = {"Standard CV (~100 syllables)", "Minimum CV (46 syllables)"};
        spinner.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, names));
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> p, View v, int pos, long id) {
                currentList = (pos == 0) ? Reclist.STANDARD_CV : Reclist.MIN_CV;
                currentIndex = 0;
                refresh();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> p) { }
        });

        btnRecord = findViewById(R.id.btnRecord);
        btnStop = findViewById(R.id.btnStop);

        btnRecord.setOnClickListener(v -> startRec());
        btnStop.setOnClickListener(v -> stopRec());
        findViewById(R.id.btnPrev).setOnClickListener(v -> { if (currentIndex > 0) { currentIndex--; refresh(); } });
        findViewById(R.id.btnNext).setOnClickListener(v -> { if (currentIndex < currentList.length - 1) { currentIndex++; refresh(); } });
        findViewById(R.id.btnExportOto).setOnClickListener(v -> exportOto());
        findViewById(R.id.btnCharacter).setOnClickListener(v ->
                startActivity(new Intent(this, CharacterConfigActivity.class)));

        listView = findViewById(R.id.listView);
        listView.setOnItemClickListener((p, v, pos, id) -> { currentIndex = pos; refresh(); });
        listView.setOnItemLongClickListener((p, v, pos, id) -> { editOto(pos); return true; });

        requestMic();
        refresh();
    }

    private void requestMic() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
        }
    }

    private void startRec() {
        if (recording) return;
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestMic();
            return;
        }
        recording = true;
        recorder.start();
        btnRecord.setEnabled(false);
        btnStop.setEnabled(true);

        blinkOn = true;
        blinker = new Runnable() {
            @Override
            public void run() {
                if (!recording) return;
                btnRecord.setText(blinkOn ? "● REC" : "○ REC");
                blinkOn = !blinkOn;
                handler.postDelayed(this, 450);
            }
        };
        handler.post(blinker);
    }

    private void stopRec() {
        if (!recording) return;
        recording = false;
        handler.removeCallbacks(blinker);
        btnRecord.setText(R.string.record);
        btnRecord.setEnabled(true);
        btnStop.setEnabled(false);

        String romaji = currentList[currentIndex][0];
        File outFile = RecordingStore.wavFor(this, romaji);
        boolean ok = recorder.stop(outFile);
        if (ok) {
            RecordingStore.saveIndex(this, currentList);
            Toast.makeText(this, "Saved: " + romaji + ".wav", Toast.LENGTH_SHORT).show();
            if (currentIndex < currentList.length - 1) {
                currentIndex++;
            }
        } else {
            Toast.makeText(this, "Recording error", Toast.LENGTH_SHORT).show();
        }
        refresh();
    }

    private void refresh() {
        String[] item = currentList[currentIndex];
        TextView textCurrent = findViewById(R.id.textCurrent);
        textCurrent.setText(item[0] + "  ( " + item[1] + " )");

        int done = RecordingStore.countRecorded(this, currentList);
        TextView textProgress = findViewById(R.id.textProgress);
        textProgress.setText("Recorded: " + done + " / " + currentList.length
                + "\nFolder: " + RecordingStore.getVoiceDir(this).getAbsolutePath());

        listView.setAdapter(new ArrayAdapter<String[]>(this, R.layout.item_syllable, currentList) {
            @Override
            public View getView(int pos, View convertView, ViewGroup parent) {
                View v = convertView;
                if (v == null) {
                    v = LayoutInflater.from(getContext()).inflate(R.layout.item_syllable, parent, false);
                }
                String[] row = currentList[pos];
                ((TextView) v.findViewById(R.id.textRomaji)).setText(row[0]);
                ((TextView) v.findViewById(R.id.textKana)).setText(row[1]);
                boolean recorded = RecordingStore.isRecorded(MainActivity.this, row[0]);
                TextView status = v.findViewById(R.id.textStatus);
                status.setText(recorded ? "✔" : "○");
                status.setTextColor(ContextCompat.getColor(MainActivity.this,
                        recorded ? R.color.ok_green : android.R.color.darker_gray));
                v.setBackgroundColor(pos == currentIndex ? 0x220088FF : 0x00000000);
                return v;
            }
        });
        listView.setSelection(Math.max(0, currentIndex - 3));
    }

    private File getOverridesFile() {
        return new File(RecordingStore.getVoiceDir(this), "oto_overrides.json");
    }

    private JSONObject loadOverrides() {
        File f = getOverridesFile();
        if (!f.exists()) return new JSONObject();
        try (FileInputStream fis = new FileInputStream(f)) {
            byte[] data = new byte[(int) f.length()];
            int n = fis.read(data);
            return new JSONObject(new String(data, 0, n, StandardCharsets.UTF_8));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private void editOto(int pos) {
        String alias = currentList[pos][0];
        File wav = RecordingStore.wavFor(this, alias);
        if (!wav.exists()) {
            Toast.makeText(this, "Record this syllable first", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            JSONObject overrides = loadOverrides();
            String line = OtoGenerator.analyze(wav, alias, overrides);
            String[] parts = line.split("=")[1].split(",");

            LinearLayout layout = new LinearLayout(this);
            layout.setOrientation(LinearLayout.VERTICAL);
            layout.setPadding(40, 20, 40, 10);

            String[] labels = {"Offset (ms)", "Consonant (ms)", "Blank (ms)", "Preutterance (ms)", "Overlap (ms)"};
            EditText[] inputs = new EditText[5];
            for (int i = 0; i < 5; i++) {
                TextView tv = new TextView(this);
                tv.setText(labels[i]);
                layout.addView(tv);
                inputs[i] = new EditText(this);
                inputs[i].setText(parts[i + 1]);
                layout.addView(inputs[i]);
            }

            new AlertDialog.Builder(this)
                    .setTitle("Edit oto: " + alias)
                    .setView(layout)
                    .setPositiveButton("Save", (d, w) -> {
                        try {
                            JSONObject o = new JSONObject();
                            o.put("offset", Long.parseLong(inputs[0].getText().toString().trim()));
                            o.put("consonant", Long.parseLong(inputs[1].getText().toString().trim()));
                            o.put("blank", Long.parseLong(inputs[2].getText().toString().trim()));
                            o.put("preutterance", Long.parseLong(inputs[3].getText().toString().trim()));
                            o.put("overlap", Long.parseLong(inputs[4].getText().toString().trim()));
                            overrides.put(alias, o);
                            try (FileWriter fw = new FileWriter(getOverridesFile())) {
                                fw.write(overrides.toString(2));
                            }
                            Toast.makeText(this, "Saved for " + alias, Toast.LENGTH_SHORT).show();
} catch (Exception ex) {
Toast.makeText(this, "Invalid number format", Toast.LENGTH_SHORT).show();
}
})
.setNegativeButton("Cancel", null)
.show();
} catch (Exception e) {
Toast.makeText(this, "Analysis error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
}
}
private void exportOto() {
File dir = RecordingStore.getVoiceDir(this);
File otoFile = new File(dir, "oto.ini");
JSONObject overrides = loadOverrides();
int count = 0;
try (FileWriter fw = new FileWriter(otoFile)) {
for (String[] row : currentList) {
File wav = RecordingStore.wavFor(this, row[0]);
if (wav.exists()) {
fw.write(OtoGenerator.analyze(wav, row[0], overrides) + "\r\n");
count++;
}
}
} catch (Exception e) {
Toast.makeText(this, "Export error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
return;
}
if (count == 0) {
Toast.makeText(this, "No recorded samples!", Toast.LENGTH_SHORT).show();
return;
}
Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", otoFile);
Intent share = new Intent(Intent.ACTION_SEND);
share.setType("text/plain");
share.putExtra(Intent.EXTRA_STREAM, uri);
share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
startActivity(Intent.createChooser(share, "Export oto.ini (" + count + " samples)"));
}
@Override
protected void onDestroy() {
if (recording) {
recording = false;
recorder.stop(new File(getCacheDir(), "discard.wav"));
}
super.onDestroy();
}
}
