package io.tutorialrecorder.prototype;

import android.content.*;
import android.graphics.*;
import android.media.*;
import android.util.AtomicFile;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

final class Session {
  static final ExecutorService worker = Executors.newSingleThreadExecutor();
  final File dir, video;
  final JSONObject data;
  final JSONArray steps, speech;
  final String id;

  Session(Context c, String id) throws Exception {
    if (id == null || !id.matches("session-[0-9]+")) throw new IOException("Invalid session");
    this.id = id;
    dir = new File(c.getFilesDir(), id);
    AtomicFile file = new AtomicFile(new File(dir, "project.json"));
    data =
        file.getBaseFile().exists()
            ? new JSONObject(new String(file.readFully(), "UTF-8"))
            : new JSONObject();
    String source = data.optString("source", id);
    if (!source.matches("session-[0-9]+")) throw new IOException("Invalid media reference");
    video = new File(new File(c.getFilesDir(), source), "gameplay.mp4");
    steps = data.has("steps") ? data.getJSONArray("steps") : new JSONArray();
    speech = data.has("speech") ? data.getJSONArray("speech") : new JSONArray();
    File marks = new File(dir, "markers.json");
    if (!data.has("steps") && marks.exists()) {
      JSONArray old = new JSONArray(new String(Files.readAllBytes(marks.toPath()), "UTF-8"));
      for (int i = 0; i < old.length(); i++) mark(old.getLong(i), "Marked action");
    }
    data.put("steps", steps).put("speech", speech);
    if (!data.has("title"))
      data.put(
          "title",
          "Tutorial · "
              + new java.text.SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
                  .format(new Date(Long.parseLong(id.substring(8)))));
  }

  String title() {
    return data.optString("title");
  }

  String state() {
    return data.optString("state", "Recoverable");
  }

  long duration() {
    return data.optLong("duration");
  }

  File audio(String name) {
    return new File(video.getParentFile(), name + ".m4a");
  }

  JSONObject mark(long ms, String name) throws JSONException {
    JSONObject s = new JSONObject().put("ms", ms).put("title", name);
    steps.put(s);
    return s;
  }

  synchronized void save() throws IOException {
    if (!dir.isDirectory() && !dir.mkdir()) throw new IOException("Cannot save recording");
    AtomicFile file = new AtomicFile(new File(dir, "project.json"));
    FileOutputStream stream = file.startWrite();
    try {
      stream.write(data.toString().getBytes("UTF-8"));
      file.finishWrite(stream);
    } catch (Exception e) {
      file.failWrite(stream);
      throw new IOException(e);
    }
  }

  void inspect() throws Exception {
    MediaMetadataRetriever r = new MediaMetadataRetriever();
    try {
      r.setDataSource(video.getPath());
      long duration = Long.parseLong(r.extractMetadata(9));
      data.put("duration", duration)
          .put("width", Integer.parseInt(r.extractMetadata(18)))
          .put("height", Integer.parseInt(r.extractMetadata(19)));
      data.put("embeddedMic", "yes".equals(r.extractMetadata(16)));
      Bitmap b =
          r.getScaledFrameAtTime(
              Math.min(duration * 500, 3000000L),
              MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
              320,
              240);
      if (b != null) {
        try (OutputStream out =
            new FileOutputStream(new File(video.getParentFile(), "cover.jpg"))) {
          b.compress(Bitmap.CompressFormat.JPEG, 86, out);
        }
        b.recycle();
      }
      data.put("state", steps.length() == 0 ? "Needs review" : "Ready");
      save();
    } finally {
      r.release();
    }
  }

  static List<Session> library(Context c) {
    List<Session> list = new ArrayList<>();
    File[] dirs = c.getFilesDir().listFiles();
    if (dirs == null) return list;
    Arrays.sort(dirs, Collections.reverseOrder());
    for (File d : dirs) {
      if (!d.getName().matches("session-[0-9]+")) continue;
      try {
        Session s = new Session(c, d.getName());
        if (s.data.optBoolean("deleted") || s.id.equals(Capture.current)) continue;
        if (!s.video.exists() && !new File(d, "project.json").exists()) continue;
        if (s.video.length() == 0) s.data.put("state", "Interrupted · no playable video");
        if (s.state().equals("Processing")) s.data.put("state", "Needs review");
        if (s.video.length() > 0 && s.duration() == 0) {
          try {
            s.inspect();
          } catch (Exception e) {
            s.data.put("state", "Recoverable");
          }
        }
        list.add(s);
      } catch (Exception e) {
        android.util.Log.w("TutorialUs", "Cannot read saved project");
      }
    }
    return list;
  }

  void duplicate(Context c) throws Exception {
    Session copy = new Session(c, "session-" + System.currentTimeMillis());
    for (Iterator<String> i = data.keys(); i.hasNext(); ) {
      String k = i.next();
      copy.data.put(k, data.get(k));
    }
    copy.data.put("title", title() + " copy").put("source", video.getParentFile().getName());
    copy.save();
  }

  void remove(Context c) throws Exception {
    JSONObject previous = new JSONObject(data.toString());
    data.put("deleted", true);
    data.remove("speech");
    data.remove("steps");
    data.remove("title");
    try {
      save();
    } catch (IOException e) {
      for (Iterator<String> keys = previous.keys(); keys.hasNext(); ) {
        String key = keys.next();
        data.put(key, previous.get(key));
      }
      data.remove("deleted");
      throw e;
    }
    for (Session other : library(c)) if (other.video.equals(video)) return;
    File parent = video.getParentFile();
    for (String n :
        new String[] {"gameplay.mp4", "game.m4a", "narration.m4a", "cover.jpg", "markers.json"})
      Files.deleteIfExists(new File(parent, n).toPath());
  }

  Bitmap frame(JSONObject step, boolean reviewed) throws Exception {
    MediaMetadataRetriever r = new MediaMetadataRetriever();
    Bitmap raw;
    try {
      r.setDataSource(video.getPath());
      raw =
          r.getFrameAtTime(
              step.optLong("frame", step.optLong("ms")) * 1000,
              MediaMetadataRetriever.OPTION_CLOSEST);
    } finally {
      r.release();
    }
    if (raw == null) throw new IOException("Choose another frame");
    if (!reviewed) return raw;
    Bitmap out = raw.copy(Bitmap.Config.ARGB_8888, true);
    raw.recycle();
    Canvas canvas = new Canvas(out);
    Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    int w = out.getWidth(), h = out.getHeight();
    if (step.has("x")) {
      paint.setStyle(Paint.Style.STROKE);
      paint.setColor(Ui.GOLD);
      paint.setStrokeWidth(Math.max(4, w / 180f));
      canvas.drawCircle(
          (float) step.getDouble("x") * w,
          (float) step.getDouble("y") * h,
          Math.min(w, h) * .055f,
          paint);
    }
    JSONArray masks = step.optJSONArray("masks");
    paint.setStyle(Paint.Style.FILL);
    paint.setColor(Color.BLACK);
    if (masks != null)
      for (int i = 0; i < masks.length(); i++) {
        JSONArray a = masks.getJSONArray(i);
        canvas.drawRect(
            (float) a.getDouble(0) * w,
            (float) a.getDouble(1) * h,
            (float) a.getDouble(2) * w,
            (float) a.getDouble(3) * h,
            paint);
      }
    JSONArray crop = step.optJSONArray("crop");
    if (crop == null) return out;
    int x = (int) (crop.getDouble(0) * w), y = (int) (crop.getDouble(1) * h);
    return Bitmap.createBitmap(
        out,
        x,
        y,
        Math.max(1, (int) (crop.getDouble(2) * w) - x),
        Math.max(1, (int) (crop.getDouble(3) * h) - y));
  }
}
