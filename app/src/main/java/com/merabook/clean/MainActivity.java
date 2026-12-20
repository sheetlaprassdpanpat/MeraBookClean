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

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;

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
    private File pdfFile;
    private boolean speaking = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        PDFBoxResourceLoader.init(getApplicationContext());
        prefs = getSharedPreferences("book", MODE_PRIVATE);
        pageIndex = prefs.getInt("page", 0);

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
            pdfFile = new File(getCacheDir(), "book.pdf");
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
        speakBtn.setText("⏳ रुको...");
        new Thread(() -> {
            String text = "";
            try {
                PDDocument doc = PDDocument.load(pdfFile);
                PDFTextStripper stripper = new PDFTextStripper();
                stripper.setStartPage(pageIndex + 1);
                stripper.setEndPage(pageIndex + 1);
                text = stripper.getText(doc);
                doc.close();
            } catch (Exception e) {
                text = "";
            }
            final String finalText = text == null ? "" : text.trim();
            runOnUiThread(() -> {
                if (finalText.isEmpty()) {
                    Toast.makeText(this, "इस page में पढ़ने वाला text नहीं मिला", Toast.LENGTH_LONG).show();
                    speakBtn.setText("🔊 सुनो");
                    return;
                }
                speaking = true;
                speakBtn.setText("⏹ बंद करो");
                int max = 3000;
                for (int i = 0; i < finalText.length(); i += max) {
                    String part = finalText.substring(i, Math.min(finalText.length(), i + max));
                    tts.speak(part, i == 0 ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, null, "p" + i);
                }
            });
        }).start();
    }

    private void stopSpeak() {
        if (tts != null) tts.stop();
        speaking = false;
        if (speakBtn != null) speakBtn.setText("🔊 सुनो");
    }

    private void showPage() {
        if (renderer == null) return;
        if (currentPage != null) currentPage.close();
        currentPage = renderer.openPage(pageIndex);
        int w = currentPage.getWidth() * 2;
        int h = currentPage.getHeight() * 2;
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.WHITE);
        currentPage.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
        imageView.setImageBitmap(bitmap);
        pageText.setText("Page " + (pageIndex + 1) + " / " + renderer.getPageCount());
        prefs.edit().putInt("page", pageIndex).apply();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            stopSpeak();
            if (tts != null) tts.shutdown();
            if (currentPage != null) currentPage.close();
            if (renderer != null) renderer.close();
        } catch (Exception ignored) {}
    }
}
