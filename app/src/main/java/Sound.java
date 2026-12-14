package io.tutorialrecorder.prototype;

import android.media.*;
import android.media.projection.MediaProjection;
import java.io.*;
import java.nio.*;
import java.util.Arrays;

final class Sound extends Thread {
  private final AudioRecord input;
  private final MediaCodec encoder;
  private final MediaMuxer mux;
  private final File file;
  volatile boolean muted, paused, done;
  private int track = -1;
  boolean audible;

  Sound(File target, MediaProjection projection) throws Exception {
    file = target;
    AudioFormat format =
        new AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(48000)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build();
    AudioRecord.Builder builder =
        new AudioRecord.Builder().setAudioFormat(format).setBufferSizeInBytes(32768);
    if (projection == null) builder.setAudioSource(MediaRecorder.AudioSource.MIC);
    else
      builder.setAudioPlaybackCaptureConfig(
          new AudioPlaybackCaptureConfiguration.Builder(projection)
              .addMatchingUsage(AudioAttributes.USAGE_GAME)
              .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
              .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
              .build());
    input = builder.build();
    MediaFormat audio = MediaFormat.createAudioFormat("audio/mp4a-latm", 48000, 1);
    audio.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
    audio.setInteger(MediaFormat.KEY_BIT_RATE, 128000);
    encoder = MediaCodec.createEncoderByType("audio/mp4a-latm");
    encoder.configure(audio, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
    mux = new MediaMuxer(target.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
  }

  public void run() {
    try {
      encoder.start();
      input.startRecording();
      byte[] pcm = new byte[2048];
      long samples = 0;
      while (!done) {
        int n = input.read(pcm, 0, pcm.length);
        if (n < 0) break;
        if (paused || n == 0) continue;
        if (muted) Arrays.fill(pcm, (byte) 0);
        if (!audible)
          for (int i = 1; i < n; i += 2)
            if (Math.abs(pcm[i]) > 1) {
              audible = true;
              break;
            }
        feed(pcm, n, samples);
        samples += n / 2;
      }
      feed(pcm, 0, samples);
      drain(true);
    } catch (Exception e) {
      audible = false;
    } finally {
      release();
    }
  }

  private void feed(byte[] pcm, int length, long samples) {
    drain(false);
    int index = encoder.dequeueInputBuffer(500000);
    if (index < 0) throw new IllegalStateException("Audio encoder busy");
    ByteBuffer in = encoder.getInputBuffer(index);
    in.clear();
    in.put(pcm, 0, length);
    encoder.queueInputBuffer(
        index,
        0,
        length,
        samples * 1000000 / 48000,
        length == 0 ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
  }

  private void drain(boolean eos) {
    MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
    while (true) {
      int index = encoder.dequeueOutputBuffer(info, eos ? 500000 : 0);
      if (index == MediaCodec.INFO_TRY_AGAIN_LATER) return;
      if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
        track = mux.addTrack(encoder.getOutputFormat());
        mux.start();
      } else if (index >= 0) {
        if (info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0)
          mux.writeSampleData(track, encoder.getOutputBuffer(index), info);
        encoder.releaseOutputBuffer(index, false);
        if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return;
      }
    }
  }

  private void release() {
    input.release();
    encoder.release();
    try {
      if (track >= 0) mux.stop();
    } catch (Exception e) {
      audible = false;
    }
    mux.release();
    if (track < 0) file.delete();
  }

  void closeTrack() throws InterruptedException {
    if (getState() == State.NEW) release();
    else join();
  }
}
