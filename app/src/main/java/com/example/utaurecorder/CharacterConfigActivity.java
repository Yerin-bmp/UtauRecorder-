package com.example.utaurecorder;

import android.app.Activity;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;

public class CharacterConfigActivity extends Activity {

    private EditText editName, editAuthor, editWeb, editImage;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_character);

        editName = findViewById(R.id.editName);
        editAuthor = findViewById(R.id.editAuthor);
        editWeb = findViewById(R.id.editWeb);
        editImage = findViewById(R.id.editImage);

        loadCharacter();

        findViewById(R.id.btnSaveCharacter).setOnClickListener(v -> saveCharacter());
    }

    private File getCharacterFile() {
        return new File(RecordingStore.getVoiceDir(this), "character.txt");
    }

    private void loadCharacter() {
        File file = getCharacterFile();
        if (!file.exists()) return;
        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.startsWith("name=")) editName.setText(line.substring(5));
                else if (line.startsWith("author=")) editAuthor.setText(line.substring(7));
                else if (line.startsWith("web=")) editWeb.setText(line.substring(4));
                else if (line.startsWith("image=")) editImage.setText(line.substring(6));
            }
        } catch (Exception ignored) { }
    }

    private void saveCharacter() {
        try (FileWriter fw = new FileWriter(getCharacterFile())) {
            fw.write("name=" + editName.getText().toString().trim() + "\r\n");
            fw.write("author=" + editAuthor.getText().toString().trim() + "\r\n");
            fw.write("web=" + editWeb.getText().toString().trim() + "\r\n");
            fw.write("image=" + editImage.getText().toString().trim() + "\r\n");
            Toast.makeText(this, "character.txt сохранён!", Toast.LENGTH_SHORT).show();
            finish();
        } catch (Exception e) {
            Toast.makeText(this, "Ошибка сохранения: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }
}
