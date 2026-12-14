package io.tutorialrecorder.prototype;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.provider.MediaStore;
import android.text.*;
import android.widget.*;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;
import org.json.*;

final class Exports {
  static final String[] OPTIONS = {
    "Production ZIP",
    "PDF guide",
    "Markdown ZIP",
    "HTML ZIP",
    "Original video",
    "Audio track",
    "Reviewed screenshots",
    "Custom ZIP"
  };
  static final String[] PARTS = {
    "Original video",
    "Audio tracks",
    "Timeline and captions",
    "Clean frames",
    "Reviewed guide and images",
    "PDF",
    "HTML"
  };

  static void choose(Ui ui, Session s) {
    new AlertDialog.Builder(ui)
        .setTitle("Export tutorial")
        .setNeutralButton("Export help", (d, i) -> new Tour(ui).chapter(6))
        .setItems(
            OPTIONS,
            (d, n) -> {
              boolean[] parts = new boolean[7];
              if (n == 0 || n == 7) Arrays.fill(parts, true);
              if (n == 1) parts[5] = true;
              if (n == 2 || n == 3 || n == 6) parts[4] = true;
              if (n == 3) parts[6] = true;
              if (n == 4) parts[0] = true;
              if (n == 5) parts[1] = true;
              if (n == 7)
                new AlertDialog.Builder(ui)
                    .setTitle("Include in ZIP")
                    .setMultiChoiceItems(PARTS, parts, (a, i, b) -> parts[i] = b)
                    .setPositiveButton("Continue", (a, b) -> confirm(ui, s, n, parts))
                    .setNegativeButton("Cancel", null)
                    .show();
              else confirm(ui, s, n, parts);
            })
        .show();
  }

  static void confirm(Ui ui, Session s, int n, boolean[] p) {
    if ((n == 1 || n == 2 || n == 3 || n == 6) && s.steps.length() == 0) {
      ui.toast("Add a step to create a guide.");
      return;
    }
    if (n == 5 && s.audio("game").exists() && s.audio("narration").exists()) {
      new AlertDialog.Builder(ui)
          .setTitle("Audio source")
          .setItems(new String[] {"Narration", "Game"}, (d, i) -> publish(ui, s, n, p, i == 1))
          .show();
      return;
    }
    if (!s.audio("game").exists() && !s.audio("narration").exists()) {
      if (n == 5) {
        ui.toast("No separate audio track available");
        return;
      }
      p[1] = false;
    }
    if (s.steps.length() == 0) {
      p[3] = false;
      p[5] = false;
      p[6] = false;
    }
    StringBuilder summary = new StringBuilder();
    for (int i = 0; i < p.length; i++)
      if (p[i]) summary.append("•  ").append(PARTS[i]).append("\n");
    if (summary.length() == 0) {
      ui.toast("Select at least one item.");
      return;
    }
    if (p[0] || p[1] || p[2] || p[3])
      summary.append(
          "\n"
              + "Includes source material. Image edits do not redact original video, audio, clean"
              + " frames or transcript.\n");
    long estimate = p[0] ? s.video.length() : 0;
    if (p[1]) estimate += s.audio("narration").length() + s.audio("game").length();
    int sets = (p[3] ? 1 : 0) + (p[4] || p[6] ? 1 : 0) + (p[5] ? 1 : 0);
    estimate += (long) sets * s.steps.length() * s.data.optInt("width") * s.data.optInt("height");
    summary
        .append("\nEstimated size · ")
        .append(android.text.format.Formatter.formatFileSize(ui, Math.max(4096, estimate)));
    if (p[0] && !s.data.optBoolean("embeddedMic"))
      summary.append("\nAudio is stored in separate tracks.");
    summary.append("\nSave to Downloads / TutorialUs");
    new AlertDialog.Builder(ui)
        .setTitle(OPTIONS[n])
        .setMessage(summary)
        .setPositiveButton(
            "Save",
            (d, i) ->
                publish(ui, s, n, p, !s.audio("narration").exists() && s.audio("game").exists()))
        .setNegativeButton("Cancel", null)
        .show();
  }

  static void publish(Ui ui, Session s, int n, boolean[] p, boolean game) {
    ProgressBar spinner = new ProgressBar(ui);
    AlertDialog progress =
        new AlertDialog.Builder(ui)
            .setTitle("Saving " + OPTIONS[n])
            .setView(spinner)
            .setCancelable(false)
            .show();
    String ext = n == 4 ? "mp4" : n == 5 ? "m4a" : n == 1 ? "pdf" : "zip";
    String type =
        n == 4
            ? "video/mp4"
            : n == 5 ? "audio/mp4" : n == 1 ? "application/pdf" : "application/zip";
    ContentResolver resolver = ui.getContentResolver();
    Session.worker.execute(
        () -> {
          Uri pending = null;
          try {
            ContentValues values = new ContentValues();
            String name = s.title().replaceAll("[^a-zA-Z0-9 _-]", "_");
            name =
                name.substring(0, Math.min(name.length(), 65))
                    + "-"
                    + System.currentTimeMillis()
                    + "."
                    + ext;
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/TutorialUs/");
            values.put(MediaStore.MediaColumns.MIME_TYPE, type);
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            pending = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (pending == null) throw new IOException("Storage unavailable");
            try (OutputStream out = new BufferedOutputStream(resolver.openOutputStream(pending))) {
              if (n == 4) Files.copy(s.video.toPath(), out);
              else if (n == 5) Files.copy(s.audio(game ? "game" : "narration").toPath(), out);
              else if (n == 1) pdf(s, out);
              else archive(s, n, p, out);
            }
            values.clear();
            values.put(MediaStore.MediaColumns.IS_PENDING, 0);
            if (resolver.update(pending, values, null, null) != 1)
              throw new IOException("Publication failed");
            Uri uri = pending;
            pending = null;
            ui.getSharedPreferences("exportStatus", 0).edit().remove(s.id).apply();
            String filename = name;
            ui.runOnUiThread(
                () -> {
                  if (ui.isDestroyed()) return;
                  progress.dismiss();
                  new AlertDialog.Builder(ui)
                      .setTitle("Export saved")
                      .setMessage("Downloads / TutorialUs\n" + filename)
                      .setPositiveButton(
                          "Share",
                          (d, i) ->
                              ui.startActivity(
                                  Intent.createChooser(
                                      new Intent(Intent.ACTION_SEND)
                                          .setType(type)
                                          .putExtra(Intent.EXTRA_STREAM, uri)
                                          .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                                      "Share tutorial")))
                      .setNegativeButton("Done", null)
                      .show();
                });
          } catch (Exception e) {
            if (pending != null)
              try {
                resolver.delete(pending, null, null);
              } catch (Exception ignored) {
              }
            ui.getSharedPreferences("exportStatus", 0).edit().putBoolean(s.id, true).apply();
            ui.runOnUiThread(
                () -> {
                  if (ui.isDestroyed()) return;
                  progress.dismiss();
                  new AlertDialog.Builder(ui)
                      .setTitle("Export failed")
                      .setMessage("Your session is saved. " + e.getMessage())
                      .setPositiveButton("Retry", (d, i) -> choose(ui, s))
                      .setNegativeButton("Close", null)
                      .show();
                });
          }
        });
  }

  static void text(ZipOutputStream z, String path, String value) throws Exception {
    z.putNextEntry(new ZipEntry(path));
    z.write(value.getBytes("UTF-8"));
    z.closeEntry();
  }

  static void file(ZipOutputStream z, String path, File source) throws Exception {
    z.putNextEntry(new ZipEntry(path));
    Files.copy(source.toPath(), z);
    z.closeEntry();
  }

  static void image(ZipOutputStream z, String path, Bitmap b) throws Exception {
    try {
      z.putNextEntry(new ZipEntry(path));
      if (!b.compress(Bitmap.CompressFormat.PNG, 100, z))
        throw new IOException("Image export failed");
      z.closeEntry();
    } finally {
      b.recycle();
    }
  }

  static void archive(Session s, int n, boolean[] p, OutputStream out) throws Exception {
    try (ZipOutputStream z = new ZipOutputStream(out)) {
      z.setLevel(0);
      if (p[0]) file(z, "media/gameplay.mp4", s.video);
      if (p[1])
        for (String track : new String[] {"narration", "game"})
          if (s.audio(track).exists()) file(z, "media/" + track + ".m4a", s.audio(track));
      if (p[2]) {
        Timeline.export(z, s.data);
      }
      StringBuilder markdown = new StringBuilder("# " + Timeline.md(s.title()) + "\n\n");
      if (p[0]) markdown.append("[Gameplay](media/gameplay.mp4)\n\n");
      if (p[2] && s.speech.length() > 0)
        markdown.append("[Narration transcript](transcript/narration.md)\n\n");
      if (p[1])
        for (String track : new String[] {"narration", "game"})
          if (s.audio(track).exists())
            markdown.append("[" + track + "](media/" + track + ".m4a)\n\n");
      StringBuilder html =
          new StringBuilder(
              "<!doctype html><meta charset=utf-8><meta name=viewport"
                  + " content='width=device-width,initial-scale=1'><style>body{margin:32px"
                  + " auto;padding:12px;max-width:780px;font:18px"
                  + " system-ui}img{max-width:100%}</style><h1>"
                  + Timeline.html(s.title())
                  + "</h1>");
      for (int i = 0; i < s.steps.length(); i++) {
        JSONObject step = s.steps.getJSONObject(i);
        String name = String.format(Locale.US, "step-%03d.png", i + 1);
        String path = (n == 0 || n == 7 ? "annotated/" : "images/") + name;
        if (p[3]) image(z, "screenshots/" + name, s.frame(step, false));
        if (p[4] || p[6]) image(z, path, s.frame(step, true));
        String title =
            (i + 1) + ". " + step.optString("title") + " (" + Ui.clock(step.optLong("ms")) + ")";
        markdown.append(
            "## " + Timeline.md(title) + "\n\n![Step " + (i + 1) + "](" + path + ")\n\n");
        if (p[2]) {
          long t = step.optLong("ms");
          markdown.append("Source time ").append(t).append(" ms. ");
          if (step.has("x"))
            markdown.append(
                String.format(
                    Locale.US,
                    "Target %.1f%%, %.1f%% (%s). ",
                    100 * step.optDouble("x"),
                    100 * step.optDouble("y"),
                    step.optBoolean("confirmed") ? "confirmed" : "estimated"));
          for (int j = 0; j < s.speech.length(); j++) {
            JSONObject line = s.speech.getJSONObject(j);
            if (line.optLong("ms") <= t && t < line.optLong("end", line.optLong("ms") + 4000))
              markdown.append("\n\n> ").append(Timeline.md(line.optString("text")));
          }
          markdown.append("\n\n");
        }
        html.append(
            "<h2>"
                + Timeline.html(title)
                + "</h2><img alt='Step "
                + (i + 1)
                + "' src='"
                + (n == 3 ? "" : "../")
                + path
                + "'>");
      }
      if (p[4] && n != 6 && n != 3) text(z, "tutorial.md", markdown.toString());
      if (p[6]) text(z, n == 3 ? "tutorial.html" : "guide/tutorial.html", html.toString());
      if (p[5]) {
        z.putNextEntry(new ZipEntry("guide/tutorial.pdf"));
        pdf(s, z);
        z.closeEntry();
      }
      if (n == 0 || n == 7)
        text(
            z,
            "manifest.json",
            new JSONObject()
                .put("app", "TutorialUs")
                .put("version", 1)
                .put("durationMs", s.duration())
                .put("stepCount", s.steps.length())
                .put("embeddedMic", s.data.optBoolean("embeddedMic"))
                .put("captionCount", s.speech.length())
                .toString(2));
      z.finish();
    }
  }

  static void pdf(Session s, OutputStream out) throws Exception {
    PdfDocument doc = new PdfDocument();
    try {
      for (int i = 0; i < Math.max(1, s.steps.length()); i++) {
        PdfDocument.Page page =
            doc.startPage(new PdfDocument.PageInfo.Builder(595, 842, i + 1).create());
        Canvas c = page.getCanvas();
        TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextSize(19);
        c.drawText(
            TextUtils.ellipsize(s.title(), paint, 520, TextUtils.TruncateAt.END).toString(),
            32,
            48,
            paint);
        if (s.steps.length() > 0) {
          JSONObject step = s.steps.getJSONObject(i);
          Bitmap b = s.frame(step, true);
          float scale = Math.min(530f / b.getWidth(), 600f / b.getHeight());
          c.drawBitmap(
              b,
              null,
              new RectF(32, 76, 32 + b.getWidth() * scale, 76 + b.getHeight() * scale),
              paint);
          paint.setTextSize(15);
          c.translate(32, 700);
          String title =
              (i + 1) + ". " + step.optString("title") + "  " + Ui.clock(step.optLong("ms"));
          StaticLayout.Builder.obtain(title, 0, title.length(), paint, 530)
              .setMaxLines(6)
              .setEllipsize(TextUtils.TruncateAt.END)
              .build()
              .draw(c);
        }
        doc.finishPage(page);
      }
      doc.writeTo(out);
    } finally {
      doc.close();
    }
  }
}
