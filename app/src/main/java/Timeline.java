package io.tutorialrecorder.prototype;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;

final class Timeline {
  static String html(String s) {
    return s.replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;");
  }

  static String clock(long ms) {
    return String.format(Locale.US, "%02d:%02d", ms / 60000, (ms / 1000) % 60);
  }

  static void write(ZipOutputStream z, String path, String value) throws IOException {
    z.putNextEntry(new ZipEntry(path));
    z.write(value.getBytes("UTF-8"));
    z.closeEntry();
  }

  static String stamp(long ms) {
    return String.format(
        Locale.US,
        "%02d:%02d:%02d,%03d",
        ms / 3600000,
        (ms / 60000) % 60,
        (ms / 1000) % 60,
        ms % 1000);
  }

  static String md(String text) {
    return html(text).replace("[", "\\[").replace("]", "\\]").replace("\n", " ");
  }

  static void export(ZipOutputStream z, JSONObject data) throws Exception {
    JSONArray speech = data.getJSONArray("speech");
    long duration = data.optLong("duration");
    JSONObject timeline = new JSONObject(data.toString());
    timeline.remove("source");
    timeline.put("timeUnit", "ms").put("coordinates", "normalized from top left");
    int width = Math.max(1, data.optInt("width")), height = Math.max(1, data.optInt("height"));
    double portrait = Math.max(1080.0 / width, 1920.0 / height);
    double landscape = Math.max(1920.0 / width, 1080.0 / height);
    timeline.put("portraitScale", portrait).put("landscapeScale", landscape);
    timeline.put("portraitMaxZoomAtNativeResolution", 1 / portrait);
    timeline.put("landscapeMaxZoomAtNativeResolution", 1 / landscape);
    JSONArray events = timeline.getJSONArray("steps");
    for (int i = 0; i < events.length(); i++) {
      JSONObject item = events.getJSONObject(i);
      long ms = item.optLong("ms");
      item.put("frameId", String.format(Locale.US, "step-%03d", i + 1));
      item.put("freezeFrameMs", item.optLong("frame", ms));
      int w = Math.min(width, 1080), h = Math.min(height, 1920);
      int x = (int) (item.optDouble("x", .5) * width);
      int y = (int) (item.optDouble("y", .5) * height);
      item.put(
          "detailInsetPx",
          new JSONObject()
              .put("left", Math.max(0, Math.min(width - w, x - w / 2)))
              .put("top", Math.max(0, Math.min(height - h, y - h / 2)))
              .put("width", w)
              .put("height", h));
    }
    timeline.put("framing", "Prefer a 1:1 detail inset if the source crop would be enlarged.");
    JSONArray gaps = new JSONArray();
    ArrayList<JSONObject> captions = new ArrayList<>();
    for (int i = 0; i < speech.length(); i++) captions.add(speech.getJSONObject(i));
    captions.sort(Comparator.comparingLong(a -> a.optLong("ms")));
    StringBuilder script = new StringBuilder(), srt = new StringBuilder();
    for (int i = 0; i < captions.size(); i++) {
      JSONObject line = captions.get(i);
      long ms = line.getLong("ms"),
          end = i + 1 < captions.size() ? captions.get(i + 1).getLong("ms") : duration;
      long spokenEnd = Math.min(end, line.optLong("end", end));
      if (end - spokenEnd > 500)
        gaps.put(new JSONObject().put("startMs", spokenEnd).put("endMs", end));
      end = spokenEnd;
      script.append(clock(ms)).append("  ").append(md(line.getString("text"))).append("\n\n");
      srt.append(i + 1)
          .append("\n")
          .append(stamp(ms))
          .append(" --> ")
          .append(stamp(Math.max(ms + 1, end)))
          .append("\n")
          .append(line.getString("text"))
          .append("\n\n");
    }
    timeline.put("captionGaps", gaps);
    write(z, "timeline.json", timeline.toString(2));
    if (!captions.isEmpty()) {
      write(z, "transcript/narration.md", script.toString());
      write(z, "transcript/narration.srt", srt.toString());
    }
  }
}
