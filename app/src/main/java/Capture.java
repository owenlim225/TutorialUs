package io.tutorialrecorder.prototype;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;

public class Capture extends Service {
  static volatile String current;
  static volatile boolean processing;
  static volatile int analysisPercent = -1;
  final Handler handler = new Handler(Looper.getMainLooper());
  WindowManager wm;
  MediaProjection projection;
  VirtualDisplay display;
  MediaRecorder recorder;
  Session project;
  LinearLayout overlay, actions;
  TimerView timer;

  private static final class TimerView extends TextView {
    TimerView(android.content.Context context) {
      super(context);
    }

    @Override
    public boolean performClick() {
      return super.performClick();
    }
  }
  Button pause;
  SharedPreferences settings;
  boolean recording, paused, ending;
  long elapsed, start;
  Sound mic, game;

  long time() {
    return elapsed + (paused ? 0 : SystemClock.elapsedRealtime() - start);
  }

  public IBinder onBind(Intent i) {
    return null;
  }

  PendingIntent control(String action) {
    return PendingIntent.getService(
        this, 0, new Intent(this, Capture.class).setAction(action), PendingIntent.FLAG_IMMUTABLE);
  }

  Notification notification() {
    return new Notification.Builder(this, "capture")
        .setContentTitle(paused ? "TutorialUs paused" : "TutorialUs recording")
        .setSmallIcon(android.R.drawable.presence_video_online)
        .setOngoing(true)
        .addAction(
            new Notification.Action.Builder(null, paused ? "Resume" : "Pause", control("pause"))
                .build())
        .addAction(new Notification.Action.Builder(null, "Stop", control("stop")).build())
        .build();
  }

  public int onStartCommand(Intent intent, int flags, int id) {
    if (intent == null) return START_NOT_STICKY;
    if (intent.getAction() != null) {
      if (recording && "pause".equals(intent.getAction())) toggle();
      else if (recording) finish();
      else if (current == null) stopSelf();
      return START_NOT_STICKY;
    }
    if (current != null) return START_NOT_STICKY;
    try {
      settings = getSharedPreferences("settings", 0);
      int audio = settings.getInt("mode", 0) == 1 ? 3 : settings.getInt("audio", 0);
      boolean voice = audio == 0 || audio == 2;
      getSystemService(NotificationManager.class)
          .createNotificationChannel(new NotificationChannel("capture", "Recording", 2));
      int type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
      if (voice && Build.VERSION.SDK_INT >= 30)
        type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
      startForeground(1, notification(), type);
      wm = getSystemService(WindowManager.class);
      current = "session-" + System.currentTimeMillis();
      project = new Session(this, current);
      project
          .data
          .put("state", "Recording")
          .put("mode", settings.getInt("mode", 0))
          .put("audio", audio);
      project.save();
      projection =
          getSystemService(MediaProjectionManager.class)
              .getMediaProjection(Activity.RESULT_OK, intent.getParcelableExtra("grant"));
      projection.registerCallback(
          new MediaProjection.Callback() {
            public void onStop() {
              finish();
            }
          },
          handler);
      android.util.DisplayMetrics metrics = new android.util.DisplayMetrics();
      wm.getDefaultDisplay().getRealMetrics(metrics);
      int small = Math.min(metrics.widthPixels, metrics.heightPixels),
          large = Math.max(metrics.widthPixels, metrics.heightPixels);
      int preset = settings.getInt("quality", 2);
      int size = preset == 4 ? settings.getInt("size", 2) : Math.min(2, preset);
      int fps = preset == 4 ? (settings.getInt("fps", 0) == 0 ? 30 : 60) : (preset < 2 ? 30 : 60);
      int rate = new int[] {6, 12, 30, 50}[preset == 4 ? settings.getInt("rate", 2) : preset];
      boolean landscape = settings.getInt("orientation", 0) == 0;
      int w = 0, h = 0;
      for (int attempt = 0; attempt < 3; attempt++) {
        int a = Math.min(small, new int[] {720, 1080, small}[size]) / 2 * 2;
        int b = Math.round(large * (float) a / small / 2) * 2;
        w = landscape ? b : a;
        h = landscape ? a : b;
        recorder = new MediaRecorder();
        try {
          recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
          recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
          recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
          recorder.setVideoSize(w, h);
          recorder.setVideoFrameRate(fps);
          recorder.setVideoEncodingBitRate(rate * 1000000);
          recorder.setOutputFile(project.video.getPath());
          recorder.prepare();
          break;
        } catch (Exception failure) {
          recorder.release();
          recorder = null;
          if (attempt == 2) throw failure;
          fps = 30;
          size = 1 - attempt;
          rate = attempt == 0 ? 12 : 6;
          message("Trying compatible quality at 30 fps");
        }
      }
      project.data.put("fpsTarget", fps).put("mbpsTarget", rate);
      display =
          projection.createVirtualDisplay(
              "TutorialUs",
              w,
              h,
              metrics.densityDpi,
              DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
              recorder.getSurface(),
              null,
              handler);
      if (display == null) throw new IOException("Screen unavailable");
      if (voice) mic = new Sound(project.audio("narration"), null);
      if (audio == 1 || audio == 2) {
        try {
          game = new Sound(project.audio("game"), projection);
        } catch (Exception e) {
          message("Game audio unavailable. Screen capture continues.");
        }
      }
      recorder.setOnErrorListener((r, what, extra) -> finish());
      recorder.setOnInfoListener(
          (r, what, extra) -> {
            if (what == 801) finish();
          });
      recorder.start();
      start = SystemClock.elapsedRealtime();
      recording = true;
      if (mic != null) mic.start();
      if (game != null) game.start();
      showControls();
    } catch (Exception e) {
      message("Could not start capture. " + e.getMessage());
      finish();
    }
    return START_NOT_STICKY;
  }

  void message(String text) {
    handler.post(() -> Toast.makeText(this, text, Toast.LENGTH_LONG).show());
  }

  void toggle() {
    try {
      if (paused) {
        recorder.resume();
        start = SystemClock.elapsedRealtime();
      } else {
        recorder.pause();
        elapsed = time();
      }
      paused = !paused;
      if (mic != null) mic.paused = paused;
      if (game != null) game.paused = paused;
      pause.setText(paused ? "Resume" : "Pause");
      getSystemService(NotificationManager.class).notify(1, notification());
    } catch (Exception e) {
      finish();
    }
  }

  void mark(String title) {
    if (paused) return;
    try {
      project.mark(time(), title);
      project.save();
      actions.setVisibility(View.GONE);
    } catch (Exception e) {
      message("Unable to save step");
    }
  }

  Button controlButton(String title, Runnable task) {
    Button b = new Button(this);
    b.setAllCaps(false);
    b.setText(title);
    b.setTextColor(Ui.TEXT);
    b.setBackgroundColor(Ui.CARD);
    b.setOnClickListener(v -> task.run());
    actions.addView(b);
    return b;
  }

  void showControls() {
    overlay = new LinearLayout(this);
    overlay.setOrientation(1);
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(Ui.CARD);
    bg.setCornerRadius(36);
    overlay.setBackground(bg);
    timer = new TimerView(this);
    timer.setFocusable(true);
    timer.setMinimumHeight(Math.round(48 * getResources().getDisplayMetrics().density));
    timer.setTextSize(16);
    timer.setTextColor(Ui.GOLD);
    timer.setGravity(Gravity.CENTER);
    timer.setPadding(28, 20, 28, 20);
    overlay.addView(timer);
    actions = new LinearLayout(this);
    actions.setOrientation(1);
    actions.setVisibility(View.GONE);
    overlay.addView(actions);
    pause = controlButton("Pause", this::toggle);
    controlButton("Mark step", () -> mark("Marked action"));
    controlButton("Screenshot", () -> mark("Screenshot"));
    if (mic != null) {
      Button mute = controlButton("Mute mic", () -> {});
      mute.setOnClickListener(
          v -> {
            mic.muted = !mic.muted;
            mute.setText(mic.muted ? "Enable mic" : "Mute mic");
          });
    }
    controlButton("Stop", this::finish).setTextColor(Ui.RED);
    WindowManager.LayoutParams p =
        new WindowManager.LayoutParams(
            -2,
            -2,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT);
    p.alpha = 1 - settings.getInt("opacity", 1) * .2f;
    p.gravity = Gravity.TOP | Gravity.START;
    p.y = 120;
    timer.setOnClickListener(
        v -> actions.setVisibility(actions.getVisibility() == 0 ? View.GONE : View.VISIBLE));
    timer.setOnTouchListener(
        new View.OnTouchListener() {
          float x, y;
          int left, top;
          boolean drag;

          public boolean onTouch(View v, MotionEvent e) {
            if (e.getAction() == 0) {
              x = e.getRawX();
              y = e.getRawY();
              left = p.x;
              top = p.y;
              drag = false;
            }
            int dx = (int) (e.getRawX() - x), dy = (int) (e.getRawY() - y);
            int width = getResources().getDisplayMetrics().widthPixels;
            if (e.getAction() == 2 && Math.abs(dx) + Math.abs(dy) > 12) {
              drag = true;
              p.x = Math.max(0, Math.min(width - overlay.getWidth(), left + dx));
              p.y =
                  Math.max(
                      0,
                      Math.min(
                          getResources().getDisplayMetrics().heightPixels - overlay.getHeight(),
                          top + dy));
              wm.updateViewLayout(overlay, p);
            }
            if (e.getAction() == 1) {
              if (!drag) v.performClick();
              else {
                p.x = e.getRawX() > width / 2 ? width - overlay.getWidth() : 0;
                wm.updateViewLayout(overlay, p);
              }
            }
            return true;
          }
        });
    wm.addView(overlay, p);
    handler.post(
        new Runnable() {
          public void run() {
            if (ending) return;
            timer.setText(
                getString(
                    R.string.timer, paused ? "Ⅱ" : "●", Ui.clock(time()), project.steps.length()));
            handler.postDelayed(this, 300);
          }
        });
  }

  void finish() {
    if (ending) return;
    ending = true;
    analysisPercent = -1;
    processing = true;
    if (overlay != null && overlay.isAttachedToWindow()) wm.removeView(overlay);
    if (recording) {
      getSystemService(NotificationManager.class)
          .notify(
              1,
              new Notification.Builder(this, "capture")
                  .setSmallIcon(android.R.drawable.presence_video_online)
                  .setContentTitle("Preparing your tutorial")
                  .setOngoing(true)
                  .build());
    }
    boolean saved = recording;
    recording = false;
    if (mic != null) mic.done = true;
    if (game != null) game.done = true;
    if (saved)
      try {
        recorder.stop();
      } catch (Exception e) {
        saved = false;
      }
    if (recorder != null) recorder.release();
    if (display != null) display.release();
    if (projection != null) projection.stop();
    boolean complete = saved;
    Session.worker.execute(
        () -> {
          try {
            if (mic != null) mic.closeTrack();
            if (game != null) game.closeTrack();
            if (!complete) {
              if (project != null) {
                project.data.put("state", "Recoverable");
                project.save();
              }
              throw new IOException("Capture interrupted");
            }
            if (mic != null && !mic.audible) project.data.put("micWarning", true);
            if (game != null && !game.audible) project.data.put("gameWarning", true);
            project.inspect();
            project.data.put("state", "Processing");
            project.save();
            if (mic != null && mic.audible && settings.getInt("mode", 0) == 0) {
              try {
                new Speech().transcribe(this, project);
              } catch (Exception | LinkageError error) {
                message("Review the audio in the Transcript tab");
              }
            }
            int detect = settings.getInt("detect", 0);
            if (settings.getInt("mode", 0) != 2 && detect != 2) {
              try {
                Analysis.analyze(project, detect == 1, value -> analysisPercent = value);
              } catch (Exception error) {
                message("Automatic steps unavailable. Review your marks.");
              }
            }
            project.data.put(
                "state",
                project.steps.length() == 0 || project.data.optBoolean("analyzed")
                    ? "Needs review"
                    : "Ready");
            project.save();
            settings.edit().putString("editor", project.id).apply();
            handler.post(
                () -> {
                  try {
                    startActivity(
                        new Intent(this, Main.class)
                            .addFlags(
                                Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
                  } catch (Exception e) {
                    message("Open TutorialUs to review your recording");
                  }
                });
            message("Recording saved in TutorialUs");
          } catch (Exception e) {
            message("Check the recording in your library");
          } finally {
            handler.post(
                () -> {
                  current = null;
                  processing = false;
                  stopForeground(STOP_FOREGROUND_REMOVE);
                  stopSelf();
                });
          }
        });
  }

  public void onDestroy() {
    if (!ending) finish();
    super.onDestroy();
  }
}
