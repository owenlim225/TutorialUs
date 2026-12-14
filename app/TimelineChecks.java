package io.tutorialrecorder.prototype;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;

public class TimelineChecks {
  static Map<String, String> export(JSONObject project) throws Exception {
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
      Timeline.export(zip, project);
    }
    Map<String, String> files = new HashMap<>();
    try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
      ZipEntry entry;
      while ((entry = zip.getNextEntry()) != null) {
        files.put(entry.getName(), new String(zip.readAllBytes(), "UTF-8"));
        zip.closeEntry();
      }
    }
    return files;
  }

  public static void main(String[] args) throws Exception {
    JSONObject p =
        new JSONObject()
            .put("duration", 9000)
            .put("width", 1920)
            .put("height", 1080)
            .put("source", "private-ref")
            .put("speech", new JSONArray())
            .put("steps", new JSONArray());
    Map<String, String> empty = export(p);
    assert empty.size() == 1;
    assert !empty.get("timeline.json").contains("private-ref");
    p.getJSONArray("steps")
        .put(new JSONObject().put("ms", 1500).put("frame", 1150).put("x", 1).put("y", 0));
    p.getJSONArray("speech")
        .put(new JSONObject().put("ms", 3500).put("text", "Next"))
        .put(new JSONObject().put("ms", 1000).put("end", 2000).put("text", "Tap <Upgrade>"));
    Map<String, String> files = export(p);
    String srt = files.get("transcript/narration.srt");
    assert srt.startsWith("1\n00:00:01,000 --> 00:00:02,000\nTap <Upgrade>");
    assert srt.contains("00:00:03,500 --> 00:00:09,000");
    assert files.get("transcript/narration.md").contains("&lt;Upgrade&gt;");
    JSONObject result = new JSONObject(files.get("timeline.json"));
    assert result.getJSONArray("captionGaps").length() == 1;
    assert result.getDouble("portraitScale") > 1.77;
    assert result.getDouble("landscapeScale") == 1;
    JSONObject step = result.getJSONArray("steps").getJSONObject(0);
    assert step.getLong("freezeFrameMs") == 1150;
    assert step.getJSONObject("detailInsetPx").getInt("left") == 840;
    assert !p.getJSONArray("steps").getJSONObject(0).has("frameId");
    assert Timeline.stamp(3600001).equals("01:00:00,001");
    assert Timeline.html("<script>alert('x')</script>")
        .equals("&lt;script&gt;alert(&#39;x&#39;)&lt;/script&gt;");
    assert Timeline.md("[link](https://example.org)").startsWith("\\[link\\]");
    System.out.println(
        "PASS: ZIP round trip, timing, crop bounds, caption gaps, escaping and private source"
            + " isolation");
  }
}
