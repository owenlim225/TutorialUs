package io.tutorialrecorder.prototype;

import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import java.util.*;
import org.json.*;

// Suggest scene changes, never report them as confirmed taps.
final class Analysis {
  static boolean changedColor(int before, int after) {
    return Math.abs((before & 255) - (after & 255)) > 42
        || Math.abs(((before >> 8) & 255) - ((after >> 8) & 255)) > 42
        || Math.abs(((before >> 16) & 255) - ((after >> 16) & 255)) > 42;
  }

  static int analyze(Session session, boolean dots) throws Exception {
    return analyze(session, dots, ignored -> {});
  }

  static int analyze(Session session, boolean dots, java.util.function.IntConsumer progress)
      throws Exception {
    MediaMetadataRetriever reader = new MediaMetadataRetriever();
    JSONArray suggestions = new JSONArray();
    try {
      reader.setDataSource(session.video.getPath());
      int width = 256;
      int height =
          Math.max(64, width * session.data.getInt("height") / session.data.getInt("width"));
      long duration = session.duration(), last = -2000;
      int[] old = null;
      int interval = (int) Math.max(dots ? 125 : 500, duration / 1000);
      for (long ms = 0; ms < duration && suggestions.length() < 80; ms += interval) {
        progress.accept((int) (ms * 100 / duration));
        Bitmap frame =
            reader.getScaledFrameAtTime(
                ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST, width, height);
        if (frame == null) continue;
        int w = frame.getWidth(), h = frame.getHeight();
        int[] pixels = new int[w * h];
        frame.getPixels(pixels, 0, w, 0, 0, w, h);
        frame.recycle();
        if (old != null && old.length == pixels.length) {
          int changed = 0;
          for (int k = 0; k < pixels.length; k += 4)
            if (changedColor(old[k], pixels[k])) changed++;
          double fraction = 4.0 * changed / pixels.length;
          int point = dots ? dot(old, pixels, w, h) : -1;
          if ((point >= 0 && ms - last > 380) || (fraction > .42 && ms - last > 1900)) {
            long t = Math.max(0, ms - interval);
            JSONObject step =
                new JSONObject()
                    .put("ms", ms)
                    .put("frame", t)
                    .put("confirmed", false)
                    .put("title", point >= 0 ? "Possible tap" : "Scene change")
                    .put("source", point >= 0 ? "touch indicator candidate" : "frame difference");
            if (point >= 0) step.put("x", (point % w + .5) / w).put("y", (point / w + .5) / h);
            suggestions.put(step);
            last = ms;
          }
        }
        old = pixels;
      }
    } finally {
      reader.release();
    }
    for (int i = 0; i < suggestions.length(); i++) session.steps.put(suggestions.get(i));
    // Only sort fresh captures. A later manual analysis must respect editor ordering.
    if ("Processing".equals(session.state())) {
      List<JSONObject> ordered = new ArrayList<>();
      for (int i = 0; i < session.steps.length(); i++) ordered.add(session.steps.getJSONObject(i));
      ordered.sort(Comparator.comparingLong(step -> step.optLong("ms")));
      for (int i = 0; i < ordered.size(); i++) session.steps.put(i, ordered.get(i));
    }
    session.data.put("analyzed", true).put("state", "Needs review");
    session.save();
    progress.accept(100);
    return suggestions.length();
  }

  private static int dot(int[] prev, int[] pixels, int w, int h) {
    int r = Math.max(2, Math.min(w, h) / 70);
    for (int y = r * 2; y < h - r * 2; y += 2)
      for (int x = r * 2; x < w - r * 2; x += 2) {
        int k = y * w + x;
        if (!bright(prev[k], pixels[k])) continue;
        int inner = 0, outer = 0;
        for (int dy = -r * 2; dy <= r * 2; dy++)
          for (int dx = -r * 2; dx <= r * 2; dx++) {
            int at = k + dy * w + dx;
            if (bright(prev[at], pixels[at])) {
              if (dx * dx + dy * dy <= r * r) inner++;
              else outer++;
            }
          }
        if (inner > 2 * r * r && outer < 2 * r * r) return k;
      }
    return -1;
  }

  private static boolean bright(int before, int now) {
    int r = (now >> 16) & 255, g = (now >> 8) & 255, b = now & 255;
    return Math.min(r, Math.min(g, b)) > 165
        && Math.abs(r - g) < 32
        && Math.abs(g - b) < 32
        && g - ((before >> 8) & 255) > 48;
  }
}
