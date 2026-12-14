package io.tutorialrecorder.prototype;

import android.content.Context;
import android.media.*;
import java.io.*;
import java.nio.*;
import java.nio.file.Files;
import org.json.*;

final class Speech {
  private static native long open(String path);

  private static native void close(long id);

  private native void decode(long id, float[] samples, int length, long offset);

  final JSONArray lines = new JSONArray();

  void segment(long start, long end, byte[] bytes) throws Exception {
    String text = new String(bytes, "UTF-8").trim();
    if (!text.isEmpty())
      lines.put(new JSONObject().put("ms", start).put("end", end).put("text", text));
  }

  static synchronized File model(Context context) throws Exception {
    File model = new File(context.getFilesDir(), "tiny-v1.bin");
    if (model.length() != 77691713L) {
      File tmp = new File(context.getCacheDir(), "tiny.tmp");
      try (InputStream in = context.getAssets().open("tiny.bin")) {
        Files.copy(in, tmp.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
      }
      if (tmp.length() != 77691713L || !tmp.renameTo(model))
        throw new IOException("Unable to prepare local speech model");
    }
    return model;
  }

  void transcribe(Context context, Session session) throws Exception {
    System.loadLibrary("tutorialus");
    long id = open(model(context).getPath());
    if (id == 0) throw new IOException("Model unavailable");
    MediaExtractor source = new MediaExtractor();
    MediaCodec codec = null;
    try {
      File audio = session.audio("narration");
      source.setDataSource((audio.exists() ? audio : session.video).getPath());
      int track = 0;
      while (track < source.getTrackCount()
          && !source.getTrackFormat(track).getString(MediaFormat.KEY_MIME).startsWith("audio/"))
        track++;
      if (track == source.getTrackCount()) throw new IOException("No microphone recording");
      source.selectTrack(track);
      MediaFormat format = source.getTrackFormat(track);
      codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
      codec.configure(format, null, null, 0);
      codec.start();
      boolean eof = false;
      MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
      float[] window = new float[480000];
      int n = 0, phase = 0;
      long offset = 0;
      while (true) {
        if (!eof) {
          int index = codec.dequeueInputBuffer(5000);
          if (index >= 0) {
            int size = source.readSampleData(codec.getInputBuffer(index), 0);
            eof = size < 0;
            codec.queueInputBuffer(
                index, 0, Math.max(size, 0), eof ? 0 : source.getSampleTime(), eof ? 4 : 0);
            if (!eof) source.advance();
          }
        }
        int out = codec.dequeueOutputBuffer(info, 10000);
        if (out < 0) continue;
        MediaFormat decoded = codec.getOutputFormat();
        int rate = decoded.getInteger(MediaFormat.KEY_SAMPLE_RATE);
        int channels = decoded.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        ByteBuffer data = codec.getOutputBuffer(out).order(ByteOrder.LITTLE_ENDIAN);
        while (data.remaining() >= 2 * channels) {
          float sample = 0;
          for (int c = 0; c < channels; c++) sample += data.getShort() / 32768f / channels;
          phase += 16000;
          while (phase >= rate) {
            phase -= rate;
            window[n++] = sample;
            if (n == window.length) {
              decode(id, window, n, offset);
              offset += 30000;
              n = 0;
            }
          }
        }
        codec.releaseOutputBuffer(out, false);
        if ((info.flags & 4) != 0) break;
      }
      if (n > 1600) decode(id, window, n, offset);
      if (lines.length() == 0) throw new IOException("No speech recognized");
      while (session.speech.length() > 0) session.speech.remove(session.speech.length() - 1);
      for (int i = 0; i < lines.length(); i++) session.speech.put(lines.get(i));
      session.save();
    } finally {
      if (codec != null) codec.release();
      source.release();
      close(id);
    }
  }
}
