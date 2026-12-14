package io.tutorialrecorder.prototype;

import android.content.Context;
import android.graphics.Bitmap;
import com.googlecode.tesseract.android.TessBaseAPI;
import java.io.*;
import java.nio.file.*;
import org.json.*;

final class Labels {
  static String read(Context context, Bitmap frame, JSONObject step) throws Exception {
    File base = new File(context.getFilesDir(), "ocr");
    File dir = new File(base, "tessdata");
    if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cannot prepare OCR");
    File model = new File(dir, "eng.traineddata");
    if (!model.exists()) {
      File temp = new File(dir, "english.tmp");
      try (InputStream asset = context.getAssets().open("eng.traineddata")) {
        Files.copy(asset, temp.toPath(), StandardCopyOption.REPLACE_EXISTING);
      }
      if (!temp.renameTo(model)) throw new IOException("Could not install OCR");
    }
    TessBaseAPI api = new TessBaseAPI();
    try {
      if (!api.init(base.getPath(), "eng")) throw new IOException("English OCR unavailable");
      int w = frame.getWidth(), h = frame.getHeight();
      int x = (int) (step.optDouble("x", .5) * w), y = (int) (step.optDouble("y", .5) * h);
      int dx = Math.min(w / 2, Math.max(120, w / 6)), dy = Math.min(h / 2, Math.max(40, h / 20));
      int left = Math.max(0, x - dx), top = Math.max(0, y - dy);
      Bitmap region =
          Bitmap.createBitmap(
              frame, left, top, Math.min(w - left, dx * 2), Math.min(h - top, dy * 2));
      api.setPageSegMode(11);
      api.setImage(region);
      String raw = api.getUTF8Text();
      if (raw == null || raw.trim().isEmpty()) return "";
      step.put("ocrConfidence", api.meanConfidence());
      String text = raw.trim().replaceAll("\\s+", " ");
      return text.substring(0, Math.min(72, text.length()));
    } finally {
      api.recycle();
    }
  }
}
