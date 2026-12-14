package io.tutorialrecorder.prototype;

import android.app.*;
import android.graphics.*;
import android.media.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import org.json.*;

public class Editor extends Ui {
  Session session;
  LinearLayout list, tabs;
  VideoView video;
  SeekBar scrub;
  TextView position;
  MediaPlayer voice, game;
  int tab, at;
  boolean playing;
  final Handler handler = new Handler(Looper.getMainLooper());
  final Runnable tick =
      new Runnable() {
        public void run() {
          if (video.isPlaying()) {
            at = video.getCurrentPosition();
            scrub.setProgress(at);
            position.setText(getString(R.string.position, clock(at), clock(session.duration())));
          }
          handler.postDelayed(this, 180);
        }
      };

  public void onCreate(Bundle state) {
    super.onCreate(state);
    try {
      session = new Session(this, getIntent().getStringExtra("id"));
      LinearLayout page = box(false), head = box(true);
      head.setPadding(dp(14), dp(10), dp(14), 0);
      head.addView(button("Back", false, this::finish));
      TextView title = label(session.title(), 17, TEXT);
      title.setMaxLines(2);
      grow(head, title);
      Button help =
          button(
              "?",
              false,
              () -> {
                pause();
                new Tour(this).chapter(5);
              });
      help.setContentDescription("Editor tutorial");
      head.addView(help, dp(48), -2);
      head.addView(
          button(
              "Export",
              true,
              () -> {
                pause();
                Exports.choose(this, session);
              }));
      add(page, head);
      FrameLayout player = new FrameLayout(this);
      video = new VideoView(this);
      player.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
      player.setBackgroundColor(Color.BLACK);
      page.addView(
          player, -1, Math.min(dp(270), getResources().getDisplayMetrics().heightPixels / 3));
      video.setVideoPath(session.video.getPath());
      video.setOnPreparedListener(
          p -> {
            if (voice != null) voice.release();
            if (game != null) game.release();
            voice = audio("narration");
            game = audio("game");
            if (voice != null && session.data.optBoolean("embeddedMic")) p.setVolume(0, 0);
            seek(at);
          });
      video.setOnCompletionListener(
          p -> {
            pause();
            seek(0);
          });
      video.setOnErrorListener(
          (p, w, e) -> {
            toast("Video unavailable. Check the source file.");
            return true;
          });
      scrub = new SeekBar(this);
      scrub.setMinimumHeight(dp(44));
      scrub.setThumbTintList(android.content.res.ColorStateList.valueOf(GOLD));
      scrub.setProgressTintList(android.content.res.ColorStateList.valueOf(GOLD));
      scrub.setMax((int) session.duration());
      scrub.setOnSeekBarChangeListener(
          new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar b) {
              pause();
            }

            public void onStopTrackingTouch(SeekBar b) {
              seek(b.getProgress());
            }

            public void onProgressChanged(SeekBar b, int value, boolean user) {
              if (user) at = value;
            }
          });
      page.addView(scrub);
      LinearLayout transport = box(true);
      transport.setPadding(dp(14), 0, dp(14), 0);
      Button play = button("Play", false, () -> {});
      play.setOnClickListener(
          v -> {
            if (playing) pause();
            else {
              video.start();
              if (voice != null) voice.start();
              if (game != null) game.start();
              playing = true;
              play.setText(R.string.pause);
            }
          });
      play.setTag("play");
      transport.addView(play);
      position = label("", 14, SUB);
      position.setGravity(Gravity.CENTER);
      grow(transport, position);
      transport.addView(
          button(
              "+ Step",
              true,
              () -> {
                pause();
                try {
                  step(
                      new JSONObject()
                          .put("ms", at)
                          .put("title", "Step " + (session.steps.length() + 1)));
                } catch (Exception e) {
                  toast(e.getMessage());
                }
              }));
      add(page, transport);
      tabs = box(true);
      tabs.setPadding(dp(10), dp(6), dp(10), 0);
      page.addView(tabs);
      list = box(false);
      page.addView(scroll(list), new LinearLayout.LayoutParams(-1, 0, 1));
      root(page);
      show(0);
      handler.post(tick);
      if (getIntent().getBooleanExtra("export", false)) Exports.choose(this, session);
    } catch (Exception e) {
      toast("Unable to open session");
      finish();
    }
  }

  MediaPlayer audio(String name) {
    File f = session.audio(name);
    return f.exists() ? MediaPlayer.create(this, android.net.Uri.fromFile(f)) : null;
  }

  void pause() {
    if (!playing) return;
    playing = false;
    video.pause();
    if (voice != null) voice.pause();
    if (game != null) game.pause();
    Button b = getWindow().getDecorView().findViewWithTag("play");
    b.setText(R.string.play);
  }

  void seek(long ms) {
    pause();
    at = (int) Math.max(0, Math.min(session.duration(), ms));
    scrub.setProgress(at);
    video.seekTo(at);
    if (voice != null) voice.seekTo(at);
    if (game != null) game.seekTo(at);
    position.setText(getString(R.string.position, clock(at), clock(session.duration())));
  }

  protected void onPause() {
    pause();
    super.onPause();
  }

  protected void onDestroy() {
    handler.removeCallbacks(tick);
    if (voice != null) voice.release();
    if (game != null) game.release();
    super.onDestroy();
  }

  void save() {
    try {
      session.data.put("state", session.steps.length() > 0 ? "Ready" : "Needs review");
      session.save();
    } catch (Exception e) {
      toast("Unable to save edits");
    }
  }

  void show(int selected) {
    tab = selected;
    tabs.removeAllViews();
    list.removeAllViews();
    String[] labels = {"Steps", "Timeline", "Transcript"};
    for (int i = 0; i < 3; i++) {
      int target = i;
      grow(tabs, button(labels[i], i == tab, () -> show(target)));
    }
    if (tab == 2) {
      if (session.audio("narration").exists() || session.data.optBoolean("embeddedMic"))
        add(
            list,
            button(
                "Transcribe on device",
                true,
                () -> {
                  if (session.speech.length() == 0) transcribe();
                  else
                    new AlertDialog.Builder(this)
                        .setTitle("Replace existing captions?")
                        .setPositiveButton("Replace", (d, k) -> transcribe())
                        .setNegativeButton("Cancel", null)
                        .show();
                }));
      add(list, button("+ Caption here", false, () -> caption(null)));
      if (session.speech.length() == 0)
        add(list, label("Play your narration and add a caption at the current time.", 15, SUB));
      for (int i = 0; i < session.speech.length(); i++) {
        JSONObject line = session.speech.optJSONObject(i);
        add(
            list,
            button(
                clock(line.optLong("ms")) + "   " + line.optString("text"),
                false,
                () -> {
                  seek(line.optLong("ms"));
                  caption(line);
                }));
      }
      return;
    }
    if (tab == 0 && !session.data.optBoolean("analyzed"))
      add(
          list,
          button(
              "Find scene changes",
              false,
              () -> {
                pause();
                AlertDialog busy =
                    new AlertDialog.Builder(this)
                        .setTitle("Reviewing frames")
                        .setView(new ProgressBar(this))
                        .setCancelable(false)
                        .show();
                Session.worker.execute(
                    () -> {
                      try {
                        Analysis.analyze(session, false);
                      } catch (Exception e) {
                        runOnUiThread(() -> toast("Frame analysis unavailable"));
                      }
                      runOnUiThread(
                          () -> {
                            if (!isDestroyed()) {
                              busy.dismiss();
                              show(0);
                            }
                          });
                    });
              }));
    if (session.steps.length() == 0)
      add(
          list,
          label(
              "Scrub to an action and choose + Step. Tap the frame to place a highlight.",
              16,
              SUB));
    java.util.List<JSONObject> rows = new java.util.ArrayList<>();
    for (int i = 0; i < session.steps.length(); i++) rows.add(session.steps.optJSONObject(i));
    if (tab == 1) rows.sort(java.util.Comparator.comparingLong(s -> s.optLong("ms")));
    for (int i = 0; i < rows.size(); i++) {
      JSONObject s = rows.get(i);
      int n = i;
      LinearLayout card = panel();
      LinearLayout summary = box(true);
      if (tab == 0) {
        ImageView thumb = new ImageView(this);
        thumb.setScaleType(ImageView.ScaleType.FIT_CENTER);
        thumb.setBackgroundColor(Color.BLACK);
        summary.addView(thumb, dp(80), dp(62));
        thumb.post(
            () -> {
              if (!thumb.isAttachedToWindow()) return;
              Session.worker.execute(
                  () -> {
                    try {
                      if (isDestroyed() || !thumb.isAttachedToWindow()) return;
                      Bitmap b = session.frame(s, true);
                      float ratio = Math.min(240f / b.getWidth(), 186f / b.getHeight());
                      Bitmap small =
                          Bitmap.createScaledBitmap(
                              b,
                              Math.max(1, (int) (b.getWidth() * ratio)),
                              Math.max(1, (int) (b.getHeight() * ratio)),
                              true);
                      if (b != small) b.recycle();
                      runOnUiThread(
                          () -> {
                            if (thumb.isAttachedToWindow()) thumb.setImageBitmap(small);
                          });
                    } catch (Exception e) {
                      android.util.Log.w("TutorialUs", "Preview unavailable");
                    }
                  });
            });
      }
      LinearLayout copy = box(false);
      copy.setPadding(dp(8), 0, 0, 0);
      copy.addView(
          label(
              clock(s.optLong("ms"))
                  + (s.has("source") && !s.optBoolean("confirmed") ? "  ·  Review" : ""),
              13,
              GOLD));
      copy.addView(label(s.optString("title"), 17, TEXT));
      grow(summary, copy);
      add(card, summary);
      card.setOnClickListener(
          v -> {
            seek(s.optLong("ms"));
            if (tab == 0) step(s);
          });
      if (tab == 0) {
        LinearLayout row = box(true);
        grow(row, button("Edit", false, () -> step(s)));
        if (i > 0) grow(row, button("Up", false, () -> move(n, n - 1)));
        if (i + 1 < rows.size()) grow(row, button("Down", false, () -> move(n, n + 1)));
        grow(row, button("More", false, () -> more(n, s)));
        card.addView(row);
      }
      add(list, card);
    }
  }

  void transcribe() {
    pause();
    AlertDialog busy =
        new AlertDialog.Builder(this)
            .setTitle("Transcribing on device")
            .setMessage("Keep TutorialUs open while the local model reads your narration.")
            .setView(new ProgressBar(this))
            .setCancelable(false)
            .show();
    Session.worker.execute(
        () -> {
          String result;
          try {
            new Speech().transcribe(this, session);
            result = "Review the generated captions";
          } catch (Exception | LinkageError e) {
            result = "Transcription failed. " + e.getMessage();
          }
          String message = result;
          runOnUiThread(
              () -> {
                if (isDestroyed()) return;
                busy.dismiss();
                show(2);
                toast(message);
              });
        });
  }

  void move(int i, int j) {
    try {
      JSONArray a = session.steps;
      Object tmp = a.get(i);
      a.put(i, a.get(j));
      a.put(j, tmp);
      save();
      show(0);
    } catch (Exception e) {
      toast(e.getMessage());
    }
  }

  void more(int n, JSONObject s) {
    String[] options =
        n == 0 ? new String[] {"Delete step"} : new String[] {"Delete step", "Merge into previous"};
    new AlertDialog.Builder(this)
        .setItems(
            options,
            (d, k) -> {
              try {
                if (k == 1) {
                  JSONObject prev = session.steps.getJSONObject(n - 1);
                  prev.put("title", prev.getString("title") + " · " + s.getString("title"));
                }
                session.steps.remove(n);
                save();
                show(0);
              } catch (Exception e) {
                toast(e.getMessage());
              }
            })
        .show();
  }

  void caption(JSONObject old) {
    pause();
    EditText field = input("Spoken words", old == null ? "" : old.optString("text"));
    LinearLayout form = box(false);
    form.setPadding(dp(18), 0, dp(18), 0);
    EditText time = input("Start time in milliseconds", String.valueOf(at));
    time.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    form.addView(label("Start time in milliseconds", 14, SUB));
    form.addView(time);
    form.addView(field);
    new AlertDialog.Builder(this)
        .setTitle("Caption at " + clock(at))
        .setView(form)
        .setPositiveButton(
            "Save",
            (d, k) -> {
              try {
                long ms =
                    Math.min(
                        Math.max(0, session.duration() - 1),
                        Long.parseLong(time.getText().toString()));
                String text = field.getText().toString().trim();
                if (old == null && !text.isEmpty())
                  session.speech.put(new JSONObject().put("ms", ms).put("text", text));
                else if (old != null) {
                  if (text.isEmpty()) {
                    for (int i = 0; i < session.speech.length(); i++)
                      if (session.speech.opt(i) == old) session.speech.remove(i);
                  } else {
                    if (ms != old.optLong("ms")) old.remove("end");
                    old.put("ms", ms).put("text", text);
                  }
                }
                save();
                show(2);
              } catch (Exception e) {
                toast(e.getMessage());
              }
            })
        .setNegativeButton("Cancel", null)
        .show();
  }

  void step(JSONObject original) {
    pause();
    try {
      JSONObject draft = new JSONObject(original.toString());
      LinearLayout page = box(false);
      EditText title = input("Step title", draft.optString("title"));
      add(page, title);
      ImageView preview =
          new ImageView(this) {
            @Override
            public boolean performClick() {
              return super.performClick();
            }
          };
      preview.setFocusable(true);
      preview.setContentDescription("Step image. Activate to enter highlight coordinates.");
      preview.setAdjustViewBounds(true);
      preview.setMaxHeight(dp(290));
      preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
      page.addView(preview, -1, -2);
      TextView hint = label("Tap to highlight. Drag to cover private details.", 14, SUB);
      page.addView(hint);
      int[] version = {0};
      Runnable refresh =
          () -> {
            int expected = ++version[0];
            Session.worker.execute(
                () -> {
                  try {
                    Bitmap b = session.frame(draft, true);
                    runOnUiThread(
                        () -> {
                          if (expected == version[0]) preview.setImageBitmap(b);
                        });
                  } catch (Exception e) {
                    runOnUiThread(() -> toast("Frame unavailable"));
                  }
                });
          };
      refresh.run();
      boolean[] cropping = {false};
      boolean[] pointerClick = {false};
      preview.setOnClickListener(
          v -> {
            if (pointerClick[0]) return;
            LinearLayout fields = box(false);
            EditText horizontal =
                input(
                    "Horizontal percent",
                    String.valueOf(Math.round(draft.optDouble("x", .5) * 100)));
            EditText vertical =
                input(
                    "Vertical percent", String.valueOf(Math.round(draft.optDouble("y", .5) * 100)));
            fields.addView(label("From left (%)", 15, SUB));
            fields.addView(horizontal);
            fields.addView(label("From top (%)", 15, SUB));
            fields.addView(vertical);
            new AlertDialog.Builder(this)
                .setTitle("Highlight position")
                .setView(fields)
                .setNegativeButton("Cancel", null)
                .setPositiveButton(
                    "Apply",
                    (d, i) -> {
                      try {
                        int x = Integer.parseInt(horizontal.getText().toString()),
                            y = Integer.parseInt(vertical.getText().toString());
                        if (x < 0 || x > 100 || y < 0 || y > 100)
                          throw new IllegalArgumentException();
                        draft.put("x", x / 100.0).put("y", y / 100.0).put("confirmed", true);
                        refresh.run();
                      } catch (Exception error) {
                        toast("Use a percentage from 0 to 100");
                      }
                    })
                .show();
          });
      float[] start = new float[2];
      preview.setOnTouchListener(
          (v, e) -> {
            if (preview.getDrawable() == null) return true;
            if (draft.has("crop")) {
              if (e.getAction() == 0) toast("Reset crop before changing the image");
              return true;
            }
            Matrix inverse = new Matrix();
            preview.getImageMatrix().invert(inverse);
            float[] pt = {e.getX(), e.getY()};
            inverse.mapPoints(pt);
            float x =
                Math.max(0, Math.min(.999f, pt[0] / preview.getDrawable().getIntrinsicWidth()));
            float y =
                Math.max(0, Math.min(.999f, pt[1] / preview.getDrawable().getIntrinsicHeight()));
            if (e.getAction() == 0) {
              v.getParent().requestDisallowInterceptTouchEvent(true);
              start[0] = x;
              start[1] = y;
            }
            if (e.getAction() == 1)
              try {
                if (Math.abs(start[0] - x) < .015 || Math.abs(start[1] - y) < .015) {
                  draft.put("x", x).put("y", y).put("confirmed", true);
                  pointerClick[0] = true;
                  v.performClick();
                  pointerClick[0] = false;
                } else {
                  JSONArray rect =
                      new JSONArray()
                          .put(Math.min(start[0], x))
                          .put(Math.min(start[1], y))
                          .put(Math.max(start[0], x))
                          .put(Math.max(start[1], y));
                  if (cropping[0]) draft.put("crop", rect);
                  else {
                    if (!draft.has("masks")) draft.put("masks", new JSONArray());
                    draft.getJSONArray("masks").put(rect);
                  }
                }
                cropping[0] = false;
                refresh.run();
              } catch (Exception error) {
                toast(error.getMessage());
              }
            return true;
          });
      LinearLayout frames = box(true);
      for (int delta : new int[] {-350, 0, 350}) {
        grow(
            frames,
            button(
                delta < 0 ? "Before" : delta == 0 ? "During" : "After",
                false,
                () -> {
                  try {
                    draft.put(
                        "frame",
                        Math.max(0, Math.min(session.duration() - 1, draft.optLong("ms") + delta)));
                    refresh.run();
                  } catch (Exception e) {
                    toast(e.getMessage());
                  }
                }));
      }
      add(page, frames);
      add(
          page,
          button(
              "Read highlighted label",
              false,
              () -> {
                if (!draft.has("x")) {
                  toast("Tap a button on the frame first");
                  return;
                }
                hint.setText(R.string.reading);
                Session.worker.execute(
                    () -> {
                      try {
                        Bitmap raw = session.frame(draft, false);
                        String text = Labels.read(this, raw, draft);
                        raw.recycle();
                        runOnUiThread(
                            () -> {
                              if (text.isEmpty()) hint.setText(R.string.missing_label);
                              else {
                                hint.setText(R.string.review_label);
                                title.setText(getString(R.string.tap, text));
                              }
                            });
                      } catch (Exception | LinkageError error) {
                        runOnUiThread(() -> hint.setText(R.string.manual_label));
                      }
                    });
              }));
      add(
          page,
          button(
              "Use current playhead",
              false,
              () -> {
                try {
                  draft.put("ms", at).put("frame", at);
                  refresh.run();
                } catch (Exception e) {
                  toast(e.getMessage());
                }
              }));
      LinearLayout tools = box(true);
      grow(
          tools,
          button(
              "Crop",
              false,
              () -> {
                draft.remove("crop");
                cropping[0] = true;
                hint.setText(R.string.crop_hint);
                refresh.run();
              }));
      grow(
          tools,
          button(
              "Reset image",
              false,
              () -> {
                for (String k : new String[] {"crop", "masks", "x", "y", "confirmed"})
                  draft.remove(k);
                cropping[0] = false;
                refresh.run();
              }));
      add(page, tools);
      new AlertDialog.Builder(this)
          .setTitle("Review step")
          .setView(scroll(page))
          .setNegativeButton("Cancel", null)
          .setPositiveButton(
              "Save",
              (d, k) -> {
                try {
                  draft.put("title", title.getText().toString().trim());
                  int i = 0;
                  while (i < session.steps.length() && session.steps.opt(i) != original) i++;
                  session.steps.put(i, draft);
                  save();
                  show(0);
                } catch (Exception e) {
                  toast(e.getMessage());
                }
              })
          .show();
    } catch (Exception e) {
      toast(e.getMessage());
    }
  }
}
