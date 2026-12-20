package com.merabook.clean;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Locale;

public class MainActivity extends Activity {

    private PdfRenderer renderer;
    private PdfRenderer.Page currentPage;
    private ImageView imageView;
    private TextView pageText;
    private Button speakBtn;
    private int pageIndex = 0;
    private SharedPreferences prefs;
    private TextToSpeech tts;
    private boolean speaking = false;
    private Bitmap currentBitmap;
    private TextRecognizer recognizer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("book", MODE_PRIVATE);
        pageIndex = prefs.getInt("page", 0);

        recognizer = TextRecognition.getClient(
            new DevanagariTextRecognizerOptions.Builder().build());

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                int r = tts.setLanguage(new Locale("hi", "IN"));
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Toast.makeText(this, "Phone में Hindi आवाज़ नहीं है", Toast.LENGTH_LONG).show();
                }
                tts.setSpeechRate(0.9f);
            }
        });

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);

        imageView = new ImageView(this);
        imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(imageView, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(8, 12, 8, 12);

        Button prev = new Button(this);
        prev.setText("◀ पिछला");
        speakBtn = new Button(this);
        speakBtn.setText("🔊 सुनो");
        Button next = new Button(this);
        next.setText("अगला ▶");

        bar.addView(prev);
        bar.addView(speakBtn);
        bar.addView(next);
        root.addView(bar);

        pageText = new TextView(this);
        pageText.setTextSize(16);
        pageText.setGravity(Gravity.CENTER);
        pageText.setPadding(0, 0, 0, 12);
        root.addView(pageText);
        setContentView(root);

        prev.setOnClickListener(v -> {
            stopSpeak();
            if (pageIndex > 0) { pageIndex--; showPage(); }
        });
        next.setOnClickListener(v -> {
            stopSpeak();
            if (renderer != null && pageIndex < renderer.getPageCount() - 1) {
                pageIndex++; showPage();
            }
        });
        speakBtn.setOnClickListener(v -> {
            if (speaking) stopSpeak();
            else speakPage();
        });

        try {
            File pdfFile = new File(getCacheDir(), "book.pdf");
            if (!pdfFile.exists()) {
                InputStream in = getAssets().open("book.pdf");
                FileOutputStream out = new FileOutputStream(pdfFile);
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                in.close(); out.close();
            }
            ParcelFileDescriptor fd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY);
            renderer = new PdfRenderer(fd);
            if (pageIndex >= renderer.getPageCount()) pageIndex = 0;
            showPage();
        } catch (Exception e) {
            Toast.makeText(this, "PDF नहीं खुली: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void speakPage() {
        if (currentBitmap == null) return;
        speakBtn.setText("⏳ पढ़ रहा है...");
        InputImage image = InputImage.fromBitmap(currentBitmap, 0);
        recognizer.process(image)
            .addOnSuccessListener(result -> {
                String text = result.getText().trim();
                if (text.isEmpty()) {
                    Toast.makeText(this, "इस page में अक्षर नहीं मिले", Toast.LENGTH_LONG).show();
                    speakBtn.setText("🔊 सुनो");
                    return;
                }
                speaking = true;
                speakBtn.setText("⏹ बंद करो");
                int max = 3000;
                for (int i = 0; i < text.length(); i += max) {
                    String part = text.substring(i, Math.min(text.length(), i + max));
                    tts.speak(part, i == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, null, "p" + i);
                }
            })
            .addOnFailureListener(e -> {
                Toast.makeText
