package io.tutorialrecorder.prototype;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.media.*;
import android.os.*;
import java.io.*;
import java.nio.*;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;
import org.json.*;

public class Checks extends Instrumentation {
  boolean previews;

  public void onCreate(Bundle b) {
    super.onCreate(b);
    previews = b != null && "yes".equals(b.getString("previews"));
    start();
  }

  static void check(boolean ok, String why) {
    if (!ok) throw new AssertionError(why);
  }

  public void onStart() {
    Bundle report = new Bundle();
    try {
      Context c = getTargetContext();
      check(c.getPackageName().endsWith(".checks"), "Test must run in isolated package");
      tourChecks(c);
      report.putString("tour", "first launch, resume, practice, replay, skip and isolation");
      Session s = new Session(c, "session-" + System.currentTimeMillis());
      s.save();
      try (InputStream sample = c.getAssets().open("sample.wav")) {
        Files.copy(
            sample,
            s.audio("narration").toPath(),
            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
      }
      new Speech().transcribe(c, s);
      check(
          s.speech.toString().toLowerCase(Locale.US).contains("country"),
          "Speech sample: " + s.speech);
      report.putString("speech", s.speech.toString());
      Bitmap label = Bitmap.createBitmap(900, 240, Bitmap.Config.ARGB_8888);
      Canvas canvas = new Canvas(label);
      canvas.drawColor(Color.WHITE);
      Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
      ink.setTextSize(44);
      canvas.drawText("Upgrade", 352, 137, ink);
      String detected = Labels.read(c, label, new JSONObject());
      check(detected.contains("Upgrade"), "Unexpected label: " + detected);
      report.putString("ocr", detected);
      movie(s.video);
      s.inspect();
      check(s.duration() > 500, "duration");
      for (int color : new int[] {Color.RED, Color.GREEN, Color.BLUE})
        check(Analysis.changedColor(Color.BLACK, color), "Missing color channel");
      check(!Analysis.changedColor(Color.BLACK, Color.rgb(6, 6, 6)), "Compression noise");
      s.data.put("state", "Processing");
      s.mark(1100, "Late manual mark");
      List<Integer> progress = new ArrayList<>();
      check(Analysis.analyze(s, false, progress::add) > 0, "Scene change missed");
      check(progress.get(0) == 0 && progress.get(progress.size() - 1) == 100, "Progress bounds");
      for (int i = 1; i < progress.size(); i++)
        check(progress.get(i) >= progress.get(i - 1), "Progress went backwards");
      check(s.steps.getJSONObject(0).getLong("ms") < 1100, "Out-of-order scene");
      report.putString("scene", "detected");
      while (s.steps.length() > 0) s.steps.remove(0);
      s.mark(250, "Show <script> & [details]").put("masks", new JSONArray("[[0.1,0.1,0.9,0.9]]"));
      s.save();
      StringBuilder summary = new StringBuilder();
      for (int n : new int[] {0, 2, 3, 6, 7}) {
        boolean[] p = new boolean[7];
        if (n == 0) Arrays.fill(p, true);
        if (n == 7) p[2] = true;
        if (n == 2 || n == 3 || n == 6) p[4] = true;
        if (n == 3) p[6] = true;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Exports.archive(s, n, p, out);
        Set<String> entries = new HashSet<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(out.toByteArray()))) {
          ZipEntry entry;
          while ((entry = in.getNextEntry()) != null) {
            String name = entry.getName();
            entries.add(name);
            if (name.equals("media/gameplay.mp4")) {
              ByteArrayOutputStream original = new ByteArrayOutputStream();
              byte[] buf = new byte[8192];
              for (int len; (len = in.read(buf)) != -1; ) original.write(buf, 0, len);
              check(
                  Arrays.equals(original.toByteArray(), Files.readAllBytes(s.video.toPath())),
                  "Re-encoded source");
              report.putString("video", "byte identical");
            }
            if (name.startsWith("annotated/") || name.startsWith("images/")) {
              Bitmap image = BitmapFactory.decodeStream(in);
              check(image.getPixel(80, 80) == Color.BLACK, "mask");
            }
            if (n == 2 || n == 3 || n == 6)
              check(
                  !name.startsWith("media/") && !name.startsWith("screenshots/"),
                  "raw media in guide");
            in.closeEntry();
          }
        }
        if (n == 0)
          check(
              entries.containsAll(
                  Arrays.asList(
                      "media/gameplay.mp4",
                      "media/narration.m4a",
                      "guide/tutorial.pdf",
                      "guide/tutorial.html",
                      "tutorial.md",
                      "timeline.json",
                      "transcript/narration.srt")),
              "missing file");
        summary.append(n + "=" + entries.size() + " ");
      }
      report.putString("archives", summary.toString());
      ByteArrayOutputStream pdf = new ByteArrayOutputStream();
      Exports.pdf(s, pdf);
      check(new String(pdf.toByteArray(), 0, 4, "US-ASCII").equals("%PDF"), "Invalid PDF");
      report.putString("pdf", "valid header");
      int before = Session.library(c).size();
      s.duplicate(c);
      check(Session.library(c).size() == before + 1, "duplicate");
      report.putString("result", "PASS");
      finish(Activity.RESULT_OK, report);
    } catch (Throwable e) {
      report.putString("failure", android.util.Log.getStackTraceString(e));
      finish(Activity.RESULT_CANCELED, report);
    }
  }

  // Render only the isolated test activity's own views, without screen capture.
  void preview(Main activity, String name) {
    if (!previews) return;
    waitForIdleSync();
    SystemClock.sleep(500);
    runOnMainSync(
        () -> {
          Tour t = activity.tour;
          android.view.View view =
              (t.dialog == null ? activity.getWindow() : t.dialog.getWindow()).getDecorView();
          check(view.getWidth() > 0 && view.getHeight() > 0, "Empty preview " + name);
          // A background activity may defer layout after the dialog closes.
          if (t.dialog == null) {
            android.view.View stage = activity.library;
            int exact = android.view.View.MeasureSpec.EXACTLY;
            stage.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(stage.getWidth(), exact),
                android.view.View.MeasureSpec.makeMeasureSpec(stage.getHeight(), exact));
            stage.layout(stage.getLeft(), stage.getTop(), stage.getRight(), stage.getBottom());
            check(t.page.getHeight() > 0, "Library overlay missing");
          }
          float scale = 360f / view.getWidth();
          Bitmap bitmap =
              Bitmap.createBitmap(
                  360, Math.round(view.getHeight() * scale), Bitmap.Config.ARGB_8888);
          Canvas canvas = new Canvas(bitmap);
          canvas.scale(scale, scale);
          view.draw(canvas);
          ByteArrayOutputStream stream = new ByteArrayOutputStream();
          bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
          bitmap.recycle();
          Bundle result = new Bundle();
          result.putString(
              name,
              android.util.Base64.encodeToString(
                  stream.toByteArray(), android.util.Base64.NO_WRAP));
          sendStatus(1, result);
        });
  }

  void tourChecks(Context c) {
    SharedPreferences progress = c.getSharedPreferences("tutorial", 0);
    progress.edit().clear().apply();
    Map<String, ?> settings = c.getSharedPreferences("settings", 0).getAll();
    int count = Session.library(c).size();
    Intent launch = new Intent(c, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    Main first = (Main) startActivitySync(launch);
    preview(first, "welcome");
    runOnMainSync(
        () -> {
          Tour t = first.tour;
          check(t.automatic && t.step == 0 && t.dialog.isShowing(), "First launch");
          t.next();
          check(t.target == first.record, "Live library target");
        });
    preview(first, "library");
    runOnMainSync(
        () -> {
          Tour t = first.tour;
          first.record.performClick();
          check(t.step == 2 && Capture.current == null, "Practice started capture");
          first.finish();
        });
    waitForIdleSync();
    Main resumed = (Main) startActivitySync(launch);
    preview(resumed, "recording");
    runOnMainSync(
        () -> {
          Tour t = resumed.tour;
          check(t.step == 2 && t.automatic, "Resume");
          t.target.performClick();
          t.next();
          t.target.performClick();
          t.target.performClick();
          check(t.step == 4, "Mock picker");
          t.target.performClick();
          t.target.performClick();
        });
    preview(resumed, "timer");
    runOnMainSync(
        () -> {
          Tour t = resumed.tour;
          t.next();
          t.target.performClick();
        });
    preview(resumed, "sample");
    runOnMainSync(
        () -> {
          Tour t = resumed.tour;
          t.next();
          check(t.step == 6, "Sample editor");
          t.target.performClick();
          t.target.performClick();
          t.next();
          check(t.step == 7 && Capture.current == null, "Practice export");
          t.done();
          t.welcome();
          check(t.dialog == null, "Repeated onboarding");
          t.menu();
          check(t.dialog.isShowing(), "Help menu");
          t.filipino = true;
          t.menu();
        });
    preview(resumed, "filipino");
    runOnMainSync(
        () -> {
          Tour t = resumed.tour;
          t.close();
          progress.edit().remove("dismissed").apply();
          t.welcome();
          t.done();
          t.welcome();
          check(t.dialog == null, "Skip did not persist");
          resumed.finish();
        });
    waitForIdleSync();
    check(settings.equals(c.getSharedPreferences("settings", 0).getAll()), "Settings changed");
    check(count == Session.library(c).size(), "Practice left a project");
  }

  static void movie(File f) throws Exception {
    MediaCodec codec = MediaCodec.createEncoderByType("video/avc");
    MediaFormat format = MediaFormat.createVideoFormat("video/avc", 320, 240);
    format.setInteger("color-format", MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
    format.setInteger("bitrate", 400000);
    format.setInteger("frame-rate", 10);
    format.setInteger("i-frame-interval", 1);
    codec.configure(format, null, null, 1);
    codec.start();
    MediaMuxer mux = new MediaMuxer(f.getPath(), 0);
    int sent = 0, track = -1;
    byte[] frame = new byte[320 * 240 * 3 / 2];
    Arrays.fill(frame, (byte) 128);
    MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
    for (int attempt = 0; attempt < 500; attempt++) {
      if (sent <= 12) {
        int idx = codec.dequeueInputBuffer(5000);
        if (idx >= 0) {
          if (sent == 5) Arrays.fill(frame, 0, 320 * 240, (byte) 210);
          codec.getInputBuffer(idx).put(frame);
          codec.queueInputBuffer(
              idx, 0, sent == 12 ? 0 : frame.length, sent * 100000L, sent == 12 ? 4 : 0);
          sent++;
        }
      }
      int idx = codec.dequeueOutputBuffer(info, 10000);
      if (idx == -2) {
        track = mux.addTrack(codec.getOutputFormat());
        mux.start();
      }
      if (idx >= 0) {
        if ((info.flags & 2) == 0 && info.size > 0)
          mux.writeSampleData(track, codec.getOutputBuffer(idx), info);
        codec.releaseOutputBuffer(idx, false);
        if ((info.flags & 4) != 0) break;
      }
    }
    mux.stop();
    mux.release();
    codec.release();
  }
}
