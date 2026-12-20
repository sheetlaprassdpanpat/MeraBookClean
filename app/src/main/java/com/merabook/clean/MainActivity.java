package com.merabook.clean;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.view.Gravity;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

public class MainActivity extends Activity {

    private PdfRenderer renderer;
    private PdfRenderer.Page currentPage;
    private ImageView imageView;
    private TextView pageText;
    private int pageIndex = 0;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("book", MODE_PRIVATE);
        pageIndex = prefs.getInt("page", 0);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);

        imageView = new ImageView(this);
        imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(imageView, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(16, 16, 16, 16);

        Button prev = new Button(this);
        prev.setText("◀ पिछला");
        pageText = new TextView(this);
        pageText.setTextSize(18);
        pageText.setPadding(30, 0, 30, 0);
        Button next = new Button(this);
        next.setText("अगला ▶");

        bar.addView(prev);
        bar.addView(pageText);
        bar.addView(next);
        root.addView(bar);
        setContentView(root);

        prev.setOnClickListener(v -> {
            if (pageIndex > 0) { pageIndex--; showPage(); }
        });
        next.setOnClickListener(v -> {
            if (renderer != null && pageIndex < renderer.getPageCount() - 1) {
                pageIndex++; showPage();
            }
        });

        try {
            File file = new File(getCacheDir(), "book.pdf");
            if (!file.exists()) {
                InputStream in = getAssets().open("book.pdf");
                FileOutputStream out = new FileOutputStream(file);
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                in.close(); out.close();
            }
            ParcelFileDescriptor fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
            renderer = new PdfRenderer(fd);
            if (pageIndex >= renderer.getPageCount()) pageIndex = 0;
            showPage();
        } catch (Exception e) {
            Toast.makeText(this, "PDF नहीं खुली: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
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
        pageText.setText((pageIndex + 1) + " / " + renderer.getPageCount());
        prefs.edit().putInt("page", pageIndex).apply();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            if (currentPage != null) currentPage.close();
            if (renderer != null) renderer.close();
        } catch (Exception ignored) {}
    }
}
