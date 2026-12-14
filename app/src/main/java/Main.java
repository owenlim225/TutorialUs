package io.tutorialrecorder.prototype;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.media.projection.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

public class Main extends Ui {
  LinearLayout items;
  EditText search;
  SharedPreferences prefs;
  List<Session> sessions = new ArrayList<>();
  static final String[] MODES = {"Full tutorial", "Guide only", "Screen recording"};
  static final String[] AUDIO = {"Microphone", "Game audio", "Microphone + game", "Silent"};
  static final String[] QUALITY = {
    "Storage saver · 720p / 30",
    "Standard · 1080p / 30",
    "High · Native / 60",
    "Production · Native / 60",
    "Custom"
  };
  int generation;
  FrameLayout library;
  Button record;
  Tour tour;

  public void onCreate(Bundle b) {
    super.onCreate(b);
    prefs = getSharedPreferences("settings", 0);
    LinearLayout body = box(false), page = box(false), brand = box(true);
    ImageView icon = new ImageView(this);
    icon.setImageResource(R.drawable.launcher);
    brand.addView(icon, dp(44), dp(44));
    grow(brand, label(" TutorialUs", 24, TEXT));
    brand.addView(button("Settings", false, this::settings));
    add(page, brand);
    tour = new Tour(this);
    LinearLayout heading = box(true);
    grow(heading, label("Recordings", 26, TEXT));
    heading.addView(button("Tutorial", false, tour::menu));
    add(page, heading);
    search = input("Search recordings", "");
    search.setBackground(shape(CARD, 14));
    search.setPadding(dp(16), dp(12), dp(16), dp(12));
    add(page, search);
    search.addTextChangedListener(
        new android.text.TextWatcher() {
          public void onTextChanged(CharSequence s, int a, int b, int c) {
            render();
          }

          public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

          public void afterTextChanged(android.text.Editable e) {}
        });
    items = box(false);
    page.addView(items);
    library = new FrameLayout(this);
    library.addView(scroll(page));
    body.addView(library, new LinearLayout.LayoutParams(-1, 0, 1));
    LinearLayout dock = box(false);
    dock.setPadding(dp(18), dp(8), dp(18), dp(10));
    record = button("●    New recording", true, this::setup);
    add(dock, record);
    body.addView(dock);
    root(body);
    if (Capture.current == null && !Capture.processing && !prefs.contains("editor")) tour.welcome();
  }

  protected void onDestroy() {
    tour.close();
    super.onDestroy();
  }

  protected void onResume() {
    super.onResume();
    reload();
  }

  public void onWindowFocusChanged(boolean focus) {
    super.onWindowFocusChanged(focus);
    if (focus && prefs != null && prefs.contains("editor")) reload();
  }

  void reload() {
    int version = ++generation;
    if (Capture.processing) {
      render();
      items.postDelayed(
          () -> {
            if (version == generation && !isDestroyed() && hasWindowFocus()) reload();
          },
          1000);
      return;
    }
    Session.worker.execute(
        () -> {
          List<Session> all = Session.library(this);
          runOnUiThread(
              () -> {
                if (version != generation || isDestroyed()) return;
                sessions = all;
                render();
                String id = prefs.getString("editor", null);
                if (id != null && hasWindowFocus()) {
                  prefs.edit().remove("editor").apply();
                  edit(id, false);
                }
              });
        });
  }

  void render() {
    items.removeAllViews();
    String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
    if (Capture.processing) {
      int percent = Capture.analysisPercent;
      if (percent < 0) {
        add(items, label("Preparing your tutorial on this device…", 16, GOLD));
        items.addView(new ProgressBar(this));
      } else {
        add(items, label("Finding steps in your recording · " + percent + "%", 16, GOLD));
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setProgress(percent);
        add(items, bar);
      }
    } else if (Capture.current != null)
      add(
          items,
          button(
              "Stop current recording",
              true,
              () -> startService(new Intent(this, Capture.class).setAction("stop"))));
    for (Session s : sessions) {
      if (!s.title().toLowerCase(Locale.ROOT).contains(query)) continue;
      LinearLayout card = panel(), row = box(true), details = box(false);
      ImageView cover = new ImageView(this);
      cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
      cover.setImageBitmap(
          BitmapFactory.decodeFile(new File(s.video.getParentFile(), "cover.jpg").getPath()));
      row.addView(cover, dp(85), dp(66));
      details.setPadding(dp(8), 0, 0, 0);
      details.addView(label(s.title(), 17, TEXT));
      details.addView(label(clock(s.duration()) + "  ·  " + s.steps.length() + " steps", 13, SUB));
      grow(row, details);
      Button more = button("⋮", false, () -> menu(s));
      more.setContentDescription("Options for " + s.title());
      row.addView(more, dp(48), dp(48));
      card.addView(row);
      card.addView(
          label(
              s.state()
                  + "   ·   "
                  + android.text.format.Formatter.formatFileSize(this, s.video.length())
                  + "   ·   "
                  + android.text.format.DateUtils.getRelativeTimeSpanString(
                      new File(s.dir, "project.json").lastModified()),
              13,
              GOLD));
      if (s.data.optBoolean("micWarning"))
        card.addView(label("No clear microphone signal detected", 14, RED));
      if (s.data.optBoolean("gameWarning")) card.addView(label("No game sound detected", 14, RED));
      if (getSharedPreferences("exportStatus", 0).getBoolean(s.id, false))
        card.addView(button("Export failed · Retry", false, () -> edit(s.id, true)));
      card.setOnClickListener(v -> edit(s.id, false));
      add(items, card);
    }
    if (items.getChildCount() == 0) {
      items.addView(
          label(query.isEmpty() ? "Your first walkthrough" : "No matching recordings", 21, TEXT));
      items.addView(
          label(
              query.isEmpty()
                  ? "Start a recording, open your game and mark moments with the floating timer."
                  : "Try a different title.",
              16,
              SUB));
    }
  }

  void edit(String id, boolean export) {
    startActivity(new Intent(this, Editor.class).putExtra("id", id).putExtra("export", export));
  }

  interface Job {
    void run() throws Exception;
  }

  void change(Job job) {
    try {
      job.run();
      reload();
    } catch (Exception e) {
      toast("Unable to update recording. " + e.getMessage());
    }
  }

  void menu(Session s) {
    new AlertDialog.Builder(this)
        .setTitle(s.title())
        .setItems(
            new String[] {"Edit", "Export", "Rename", "Duplicate", "Delete"},
            (d, n) -> {
              if (n < 2) edit(s.id, n == 1);
              if (n == 2) {
                EditText name = input("Recording title", s.title());
                new AlertDialog.Builder(this)
                    .setTitle("Rename")
                    .setView(name)
                    .setPositiveButton(
                        "Save",
                        (a, b) ->
                            change(
                                () -> {
                                  String value = name.getText().toString().trim();
                                  if (!value.isEmpty()) {
                                    s.data.put("title", value);
                                    s.save();
                                  }
                                }))
                    .setNegativeButton("Cancel", null)
                    .show();
              }
              if (n == 3) change(() -> s.duplicate(this));
              if (n == 4)
                new AlertDialog.Builder(this)
                    .setTitle("Delete this recording?")
                    .setMessage(
                        "Removes the local project and unshared source media. Saved exports stay in"
                            + " Downloads.")
                    .setPositiveButton("Delete", (a, b) -> change(() -> s.remove(this)))
                    .setNegativeButton("Cancel", null)
                    .show();
            })
        .show();
  }

  void choice(LinearLayout page, String title, String key, String[] options, int initial) {
    page.addView(label(title, 14, SUB));
    Button b = button(options[prefs.getInt(key, initial)], false, () -> {});
    b.setOnClickListener(
        v ->
            new AlertDialog.Builder(this)
                .setTitle(title)
                .setSingleChoiceItems(
                    options,
                    prefs.getInt(key, initial),
                    (d, i) -> {
                      prefs.edit().putInt(key, i).apply();
                      b.setText(options[i]);
                      d.dismiss();
                    })
                .show());
    add(page, b);
  }

  void settings() {
    LinearLayout page = box(false);
    Button tutorials = button("Help & Tutorials", false, tour::menu);
    add(page, tutorials);
    long total = 0;
    Set<File> counted = new HashSet<>();
    for (Session session : sessions) {
      if (counted.add(session.video))
        total +=
            session.video.length()
                + session.audio("narration").length()
                + session.audio("game").length();
    }
    page.addView(label("Recording storage", 19, TEXT));
    add(
        page,
        label(
            android.text.format.Formatter.formatFileSize(this, total)
                + " in local media · "
                + android.text.format.Formatter.formatFileSize(
                    this, new StatFs(getFilesDir().getPath()).getAvailableBytes())
                + " available",
            15,
            SUB));
    add(
        page,
        label(
            "Manage each tutorial from its recording menu. Duplicates share media. Deleting the"
                + " last copy removes the local media. Exported copies remain in Downloads /"
                + " TutorialUs.",
            15,
            SUB));
    page.addView(label("Privacy", 19, TEXT));
    add(
        page,
        label(
            "Recording starts after Android asks what to share. The floating timer and notification"
                + " can stop it. Screen content, optional sound, transcripts and edits stay in app"
                + " storage until export. Speech and text recognition run on this device."
                + " TutorialUs has no network permission.",
            15,
            SUB));
    add(
        page,
        label(
            "Production ZIPs can include unedited source material. Review the contents before"
                + " sharing. Other apps receive files only when you share or open a saved copy.",
            15,
            SUB));
    page.addView(label("Offline engines", 19, TEXT));
    add(page, label("Whisper Tiny · whisper.cpp · Tesseract4Android", 14, SUB));
    for (String asset :
        new String[] {"whisper-LICENSE.txt", "whisper-cpp-LICENSE.txt", "ocr-license.txt"}) {
      add(
          page,
          button(
              asset.replace("-LICENSE.txt", "").replace("-license.txt", "") + " license",
              false,
              () -> {
                try (java.io.BufferedReader input =
                    new java.io.BufferedReader(new InputStreamReader(getAssets().open(asset)))) {
                  StringBuilder text = new StringBuilder();
                  for (String line; (line = input.readLine()) != null; )
                    text.append(line).append('\n');
                  new AlertDialog.Builder(this)
                      .setMessage(text.toString())
                      .setPositiveButton("Close", null)
                      .show();
                } catch (IOException failure) {
                  toast("Could not open license");
                }
              }));
    }
    AlertDialog settings =
        new AlertDialog.Builder(this)
            .setTitle("TutorialUs settings")
            .setView(scroll(page))
            .setPositiveButton("Recording options", (d, i) -> setup())
            .setNegativeButton("Done", null)
            .show();
    tutorials.setOnClickListener(
        v -> {
          settings.dismiss();
          tour.menu();
        });
  }

  void setup() {
    if (Capture.current != null) {
      toast("Finish the current recording first.");
      return;
    }
    LinearLayout page = box(false);
    add(page, button("?   Recording help", false, () -> tour.chapter(2)));
    choice(page, "Capture", "mode", MODES, 0);
    choice(page, "Audio", "audio", AUDIO, 0);
    choice(page, "Quality", "quality", QUALITY, 2);
    choice(page, "Orientation", "orientation", new String[] {"Landscape", "Portrait"}, 0);
    choice(
        page,
        "Step recognition",
        "detect",
        new String[] {
          "Clean capture · scene changes", "Enhanced · look for touch dots", "Manual marks only"
        },
        0);
    add(
        page,
        label(
            "Enhanced mode looks for visible dots. Enable Show taps in Android developer options"
                + " yourself. The dots can appear permanently in your recording.",
            14,
            SUB));
    choice(page, "Timer opacity", "opacity", new String[] {"100%", "80%", "60%"}, 1);
    choice(page, "Custom frame rate", "fps", new String[] {"30 fps", "60 fps"}, 0);
    choice(
        page,
        "Custom bitrate",
        "rate",
        new String[] {"6 Mbps", "12 Mbps", "30 Mbps", "50 Mbps"},
        2);
    choice(page, "Custom size", "size", new String[] {"720p", "1080p", "Native"}, 2);
    add(
        page,
        label(
            "Choose a single game in Android’s sharing dialog to keep other apps out of the"
                + " recording. Full-screen capture can include notifications and controls."
                + " Microphone mode records your surroundings. Game sound depends on the game’s"
                + " permissions.",
            14,
            SUB));
    add(
        page,
        label(
            "Full tutorial transcribes narration after capture. Guide only keeps a silent local"
                + " video for frame selection. Screen recording skips automatic steps. Custom"
                + " options apply to the Custom preset.",
            14,
            SUB));
    new AlertDialog.Builder(this)
        .setTitle("Recording settings")
        .setView(scroll(page))
        .setPositiveButton("Start recording", (d, n) -> tour.beforeRecording())
        .setNegativeButton("Close", null)
        .show();
  }

  void begin() {
    if (!Settings.canDrawOverlays(this)) {
      toast("Allow TutorialUs to appear on top for timer controls.");
      startActivityForResult(
          new Intent(
              Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())),
          1);
    } else if (prefs.getInt("mode", 0) != 1
        && prefs.getInt("audio", 0) != 3
        && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != 0) {
      requestPermissions(new String[] {android.Manifest.permission.RECORD_AUDIO}, 2);
    } else if (Build.VERSION.SDK_INT >= 33
        && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != 0
        && !prefs.getBoolean("asked", false)) {
      prefs.edit().putBoolean("asked", true).apply();
      requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 4);
    } else
      startActivityForResult(
          getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(), 3);
  }

  public void onRequestPermissionsResult(int code, String[] names, int[] results) {
    super.onRequestPermissionsResult(code, names, results);
    if (code == 4 || (code == 2 && results.length > 0 && results[0] == 0)) begin();
    else toast("Audio permission declined. Choose Silent to record without audio.");
  }

  protected void onActivityResult(int code, int result, Intent grant) {
    super.onActivityResult(code, result, grant);
    if (code == 1 && Settings.canDrawOverlays(this)) begin();
    if (code != 3) return;
    if (result != RESULT_OK || grant == null) {
      new AlertDialog.Builder(this)
          .setTitle("Recording didn’t start")
          .setMessage(
              "Screen sharing was canceled. If you choose a single app, select it directly"
                  + " in Android’s picker. Pressing Home closes the picker. Wait for the"
                  + " floating timer before you begin.")
          .setPositiveButton("Try again", (dialog, which) -> begin())
          .setNegativeButton("Close", null)
          .show();
      return;
    }
    startForegroundService(new Intent(this, Capture.class).putExtra("grant", grant));
  }
}
