package io.tutorialrecorder.prototype;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.view.*;
import android.widget.*;
import java.util.*;

final class Tour {
  final Ui u;
  final SharedPreferences prefs;
  final Main main;
  Dialog dialog;
  LinearLayout page;
  int step;
  boolean full, automatic, filipino, fromMenu;
  int generation;
  Runnable demo;
  Button target;
  static final int RELEASE = 1;
  static final String[] TITLES = {
    "Welcome to TutorialUs",
    "Your library",
    "Set up a recording",
    "Share the right screen",
    "Use the timer",
    "Review your steps",
    "Save and share",
    "Ready to record"
  };
  static final String[] FIL = {
    "Tuloy sa TutorialUs",
    "Mga recording mo",
    "Ihanda ang recording",
    "Piliin ang screen",
    "Gamitin ang timer",
    "Suriin ang mga hakbang",
    "I-save at ibahagi",
    "Handa ka na"
  };

  Tour(Ui ui) {
    u = ui;
    main = ui instanceof Main ? (Main) ui : null;
    prefs = u.getSharedPreferences("tutorial", 0);
    filipino = prefs.getBoolean("filipino", false);
  }

  String t(String en, String ph) {
    return filipino ? ph : en;
  }

  String title(int n) {
    return (filipino ? FIL : TITLES)[n];
  }

  void welcome() {
    if (!prefs.getBoolean("dismissed", false)) {
      automatic = true;
      full = true;
      show(Math.max(0, Math.min(7, prefs.getInt("chapter", 0))));
    } else if (prefs.getInt("release", 0) < RELEASE) news();
  }

  void done() {
    if (automatic)
      prefs
          .edit()
          .putBoolean("dismissed", true)
          .putInt("release", RELEASE)
          .remove("chapter")
          .apply();
    automatic = false;
    close();
  }

  void close() {
    generation++;
    if (dialog != null) {
      dialog.dismiss();
      dialog = null;
    }
    if (main != null && main.library.getChildCount() > 1) {
      main.library.removeViewAt(1);
      main.library
          .getChildAt(0)
          .setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
      main.record.setOnClickListener(v -> main.setup());
    }
    target = null;
    demo = null;
    page = null;
  }

  void chapter(int n) {
    full = false;
    automatic = false;
    fromMenu = false;
    show(n);
  }

  void open(String heading) {
    close();
    dialog = new Dialog(u);
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
    page = u.box(false);
    ScrollView scroll = u.scroll(page);
    scroll.setBackground(u.shape(Ui.CARD, 22));
    scroll.setAccessibilityPaneTitle(heading);
    dialog.setContentView(scroll);
    dialog.setCanceledOnTouchOutside(false);
    dialog.setOnCancelListener(
        d -> {
          if (dialog == d) close();
        });
    Window w = dialog.getWindow();
    w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
    w.setDimAmount(.79f);
    dialog.show();
    w.setLayout(
        Math.min(u.dp(460), u.getResources().getDisplayMetrics().widthPixels - u.dp(28)), -2);
    scroll.setTranslationY(u.dp(12));
    scroll.animate().translationY(0).setDuration(200).start();
  }

  void text(String s) {
    u.add(page, u.label(s, 16, Ui.TEXT));
  }

  void sub(String s) {
    u.add(page, u.label(s, 14, Ui.SUB));
  }

  void button(String name, boolean primary, Runnable r) {
    u.add(page, u.button(name, primary, r));
  }

  void language(Runnable redraw) {
    button(
        t("Filipino", "English"),
        false,
        () -> {
          filipino = !filipino;
          prefs.edit().putBoolean("filipino", filipino).apply();
          redraw.run();
        });
  }

  void menu() {
    fromMenu = true;
    open("Help & Tutorials");
    u.add(page, u.label(t("Help & Tutorials", "Tulong at tutorial"), 24, Ui.TEXT));
    language(this::menu);
    button(
        t("Replay full tutorial", "Ulitin ang buong tutorial"),
        true,
        () -> {
          full = true;
          automatic = false;
          show(0);
        });
    button(t("Explore sample project", "Subukan ang sample"), false, () -> sample(true));
    button(t("Troubleshooting & FAQs", "Mga tanong at solusyon"), false, this::faq);
    button(t("What’s new", "Mga bago"), false, this::news);
    u.add(page, u.label(t("Choose a chapter", "Pumili ng kabanata"), 18, Ui.GOLD));
    for (int i = 0; i < 8; i++) {
      int n = i;
      button(
          (n + 1) + "   " + title(n),
          false,
          () -> {
            full = false;
            show(n);
          });
    }
    button(t("Close", "Isara"), false, this::close);
  }

  void news() {
    open("What’s new");
    u.add(page, u.label(t("What’s new", "Mga bago"), 24, Ui.TEXT));
    text(
        t(
            "Learn at your own pace. Tap Tutorial beside Recordings to replay any chapter or try"
                + " the practice project.",
            "Pindutin ang Tutorial sa tabi ng Recordings para ulitin ang isang kabanata o magsanay"
                + " sa sample."));
    button(
        t("Try the sample", "Subukan ang sample"),
        true,
        () -> {
          seen();
          sample(true);
        });
    button(
        t("Got it", "Naintindihan ko"),
        false,
        () -> {
          seen();
          close();
        });
  }

  void seen() {
    prefs.edit().putInt("release", RELEASE).apply();
  }

  void beforeRecording() {
    if (prefs.getBoolean("reminded", false)) {
      main.begin();
      return;
    }
    new AlertDialog.Builder(u)
        .setTitle(t("Before you record", "Bago mag-record"))
        .setMessage(
            t(
                "Select the game inside Android’s picker. Wait for the timer, then tap it to pause,"
                    + " mark a step or stop. Drag it away from game buttons. Full-screen sharing"
                    + " can include controls and alerts.",
                "Piliin ang laro sa listahan ng Android. Hintayin ang timer. Pindutin ito para"
                    + " mag-pause, magmarka o huminto. Ilipat ito palayo sa mga button. Maaaring"
                    + " makunan ang mga kontrol at abiso sa buong screen."))
        .setPositiveButton(
            t("Continue", "Magpatuloy"),
            (d, i) -> {
              prefs.edit().putBoolean("reminded", true).apply();
              main.begin();
            })
        .setNegativeButton(t("Cancel", "Kanselahin"), null)
        .show();
  }

  void action(String name, Runnable click) {
    target = u.button(name, true, click);
    u.add(page, target);
    point(target);
    demo = () -> target.performClick();
  }

  void point(View v) {
    v.setScaleX(.93f);
    v.setScaleY(.93f);
    v.animate().scaleX(1).scaleY(1).setDuration(420).start();
    if (v instanceof Button) v.post(() -> pulse(v));
  }

  void pulse(View v) {
    if (!v.isAttachedToWindow() || v != target) return;
    android.graphics.drawable.GradientDrawable ring = u.shape(0x55303540, 40);
    ring.setStroke(u.dp(2), Ui.BG);
    int x = v.getWidth() - u.dp(22), y = v.getHeight() / 2;
    v.getOverlay().add(ring);
    android.animation.ValueAnimator ripple = android.animation.ValueAnimator.ofFloat(0, 1);
    ripple.setDuration(850);
    ripple.setRepeatCount(1);
    ripple.addListener(
        new android.animation.AnimatorListenerAdapter() {
          public void onAnimationEnd(android.animation.Animator animation) {
            v.getOverlay().remove(ring);
          }
        });
    ripple.addUpdateListener(
        a -> {
          float fraction = (float) a.getAnimatedValue();
          int r = u.dp(5) + (int) (fraction * u.dp(14));
          ring.setBounds(x - r, y - r, x + r, y + r);
          ring.setAlpha((int) (255 * (1 - fraction)));
        });
    ripple.start();
  }

  void showMe() {
    if (target == null || demo == null) return;
    int id = generation;
    Button b = target;
    pulse(b);
    Runnable run = demo;
    b.requestRectangleOnScreen(new Rect(0, 0, b.getWidth(), b.getHeight()));
    b.setPressed(true);
    b.animate()
        .scaleX(.94f)
        .scaleY(.94f)
        .setDuration(350)
        .withEndAction(
            () -> {
              b.setPressed(false);
              b.setScaleX(1);
              b.setScaleY(1);
              if (id == generation && b.isAttachedToWindow()) run.run();
            })
        .start();
  }

  void next() {
    if (full && step < 7) show(step + 1);
    else if (fromMenu) menu();
    else done();
  }

  void library() {
    close();
    page = u.box(false);
    FrameLayout shade = new FrameLayout(u);
    shade.setBackgroundColor(0xc9101216);
    shade.setClickable(true);
    ScrollView card = u.scroll(page);
    card.setBackground(u.shape(Ui.CARD, 22));
    card.setAccessibilityPaneTitle(title(1));
    FrameLayout.LayoutParams layout = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
    layout.setMargins(u.dp(14), u.dp(8), u.dp(14), u.dp(8));
    shade.addView(card, layout);
    main.library
        .getChildAt(0)
        .setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    main.library.addView(shade);
    target = main.record;
    main.record.setOnClickListener(v -> next());
    point(target);
    demo = () -> main.record.performClick();
  }

  void show(int n) {
    step = n;
    if (automatic) prefs.edit().putInt("chapter", n).apply();
    if (n == 1 && main != null) library();
    else open(title(n));
    LinearLayout top = u.box(true);
    u.grow(top, u.label(t("STEP ", "HAKBANG ") + (n + 1) + " / 8", 14, Ui.GOLD));
    top.addView(u.button(full ? t("Skip", "Laktawan") : t("Close", "Isara"), false, this::done));
    u.add(page, top);
    LinearLayout bars = u.box(true);
    for (int i = 0; i < 8; i++) {
      View line = new View(u);
      line.setMinimumHeight(u.dp(4));
      line.setBackground(u.shape(i <= n ? Ui.GOLD : 0xff414854, 2));
      u.grow(bars, line);
    }
    u.add(page, bars);
    if (n == 0 || n == 7) {
      ImageView logo = new ImageView(u);
      logo.setImageResource(R.drawable.launcher);
      page.addView(logo, u.dp(72), u.dp(72));
      point(logo);
    }
    u.add(page, u.label(title(n), 25, Ui.TEXT));
    switch (n) {
      case 0:
        text(
            t(
                "Turn a screen recording into a step-by-step guide. Try the yellow controls with a"
                    + " sample game.",
                "Gawing gabay ang recording ng screen. Subukan ang mga dilaw na kontrol sa"
                    + " halimbawang laro."));
        sub(
            t(
                "Practice stays offline. No screen or microphone access needed.",
                "Offline ang pagsasanay. Hindi kailangan ng access sa screen o mikropono."));
        language(() -> show(0));
        break;
      case 1:
        text(
            t(
                "Search by title. Tap a recording to edit it, or use ⋮ to export, rename, duplicate"
                    + " or delete it. Settings shows storage and privacy.",
                "Hanapin ayon sa pamagat. Pindutin ang recording para i-edit o ang ⋮ para i-export,"
                    + " palitan ang pangalan, kopyahin o burahin. Tingnan ang storage at privacy sa"
                    + " Settings."));
        text(
            t(
                "Tap New recording below to practice. Nothing will be recorded.",
                "Pindutin ang New recording sa ibaba para magsanay. Walang ire-record."));
        break;
      case 2:
        text(
            t(
                "Full tutorial adds steps and narration captions. Guide only keeps silent footage"
                    + " for stills. Screen recording skips automatic steps.",
                "May mga hakbang at caption ang Full tutorial. Tahimik na video para sa mga larawan"
                    + " ang Guide only. Walang awtomatikong hakbang sa Screen recording."));
        sub(
            t(
                "Choose mic, game sound, both or silent. Match the game’s orientation. High targets"
                    + " native size at 60 fps. Custom lets you adjust size, rate and bitrate.",
                "Pumili ng mic, tunog ng laro, pareho o tahimik. Itugma ang oryentasyon sa laro."
                    + " Target ng High ang native na laki sa 60 fps. Sa Custom, baguhin ang laki,"
                    + " fps at bitrate."));
        practice();
        action(
            "Audio   ·   Microphone",
            () -> {
              target.setText(R.string.practice_sound);
              sub(
                  t(
                      "Game audio selected. Your microphone stays off.",
                      "Tunog ng laro ang pinili. Naka-off ang mic."));
              target.setOnClickListener(v -> next());
              demo = this::next;
            });
        break;
      case 3:
        text(
            t(
                "Allow the floating timer. Notifications give you backup controls. Android may ask"
                    + " for audio permission even for game sound.",
                "Payagan ang lumulutang na timer. May mga kontrol din sa mga abiso. Maaaring"
                    + " humingi ang Android ng pahintulot sa audio kahit tunog lang ng laro."));
        sub(
            t(
                "Entire screen can show messages and controls. For one app, select the game in"
                    + " Android’s picker. Home cancels it.",
                "Sa Entire screen, puwedeng makita ang mga mensahe at kontrol. Para sa iisang app,"
                    + " piliin ang laro sa listahan ng Android. Makakansela ito kapag pinindot ang"
                    + " Home."));
        practice();
        action(
            "A single app",
            () -> {
              target.setText(R.string.practice_game);
              target.setOnClickListener(v -> next());
              demo = this::next;
            });
        break;
      case 4:
        text(
            t(
                "Drag the timer to move it. Tap it to open controls. Mark step saves a time."
                    + " Screenshot marks a frame. Mute mic keeps video running. Stop saves to your"
                    + " library.",
                "I-drag ang timer para ilipat. Pindutin para buksan ang mga kontrol. Itinatala ng"
                    + " Mark step ang oras at ng Screenshot ang frame. Patuloy ang video sa Mute"
                    + " mic. Nagse-save sa library ang Stop."));
        practice();
        game(1);
        timer();
        break;
      case 5:
        text(
            t(
                "Play or scrub to a moment. Use + Step to add it. In Steps, edit the title, pick a"
                    + " frame, crop, highlight or cover private details. Use Up, Down or More to"
                    + " organize.",
                "I-play o ilipat sa tamang oras. Pindutin ang + Step. Sa Steps, palitan ang"
                    + " pamagat, pumili ng frame, mag-crop, mag-highlight o takpan ang pribadong"
                    + " detalye. Ayusin gamit ang Up, Down o More."));
        sub(
            t(
                "Timeline follows video time. Transcript lets you fix words and timing.",
                "Oras ng video ang sinusunod ng Timeline. Itama ang mga salita at oras sa"
                    + " Transcript."));
        practice();
        action(t("Open sample editor", "Buksan ang sample editor"), () -> sample(false));
        break;
      case 6:
        text(
            t(
                "Production ZIP keeps originals, available audio, timeline and guides. Redacting a"
                    + " screenshot leaves the source video unchanged.",
                "Kasama sa Production ZIP ang orihinal na video, audio kung mayroon, timeline at"
                    + " mga gabay. Hindi nababago ang video kapag tinakpan ang bahagi ng"
                    + " larawan."));
        sub(
            t(
                "Choose PDF, Markdown or HTML for a guide, or save video, audio or reviewed images"
                    + " separately. Custom ZIP lets you pick files.",
                "Piliin ang PDF, Markdown o HTML para sa gabay. Puwede ring video, audio o larawan"
                    + " lang. Pumili ng mga file sa Custom ZIP."));
        practice();
        action(
            "Production ZIP",
            () -> {
              target.setText(t("Simulate Save", "Subukan ang Save"));
              target.setOnClickListener(
                  v -> {
                    target.setEnabled(false);
                    target.setText(R.string.practice_path);
                    text(
                        t(
                            "Practice complete. No files written. In a real export, tap Share to"
                                + " send a copy.",
                            "Tapos na. Walang file na ginawa. Sa totoong export, pindutin ang Share"
                                + " para magpadala ng kopya."));
                    demo = this::next;
                  });
            });
        break;
      case 7:
        text(
            t(
                "Your guides stay on this device. Replay any chapter from Tutorial beside"
                    + " Recordings.",
                "Nasa device mo ang mga gabay. Ulitin ang anumang kabanata mula sa Tutorial sa tabi"
                    + " ng Recordings."));
        button(
            t("Start my first recording", "Simulan ang unang recording"),
            true,
            () -> {
              done();
              main.setup();
            });
        button(
            t("Explore sample project", "Subukan ang sample"),
            false,
            () -> {
              done();
              sample(true);
            });
        button(t("Go to library", "Pumunta sa library"), false, this::done);
        break;
    }
    if (demo != null) button(t("Show me", "Ipakita"), false, this::showMe);
    LinearLayout nav = u.box(true);
    if (full && n > 0) u.grow(nav, u.button(t("Back", "Bumalik"), false, () -> show(n - 1)));
    if (n < 7)
      u.grow(
          nav,
          u.button(full ? t("Next", "Susunod") : t("Done", "Tapos"), demo == null, this::next));
    page.addView(nav);
  }

  void practice() {
    sub(
        t(
            "PRACTICE   •   Tap the yellow control",
            "PAGSASANAY   •   Pindutin ang dilaw na kontrol"));
  }

  void timer() {
    action(
        "●   00:08   ·   0",
        () -> {
          target.setText(R.string.practice_mark);
          LinearLayout row = u.box(true);
          int[] count = {0};
          target.setOnClickListener(
              v -> target.setText(u.getString(R.string.practice_count, ++count[0])));
          LinearLayout tools = u.box(true);
          Button shot =
              u.button(
                  "Screenshot",
                  false,
                  () -> {
                    target.performClick();
                    u.toast(t("Frame marked in practice", "Namarkahan ang frame sa pagsasanay"));
                  });
          Button mute = u.button("Mute mic", false, () -> {});
          mute.setOnClickListener(
              v -> {
                mute.setSelected(!mute.isSelected());
                mute.setText(mute.isSelected() ? "Enable mic" : "Mute mic");
              });
          u.grow(tools, shot);
          u.grow(tools, mute);
          Button pause = u.button("Pause", false, () -> {});
          pause.setOnClickListener(
              v -> {
                target.setEnabled(!target.isEnabled());
                shot.setEnabled(target.isEnabled());
                pause.setText(target.isEnabled() ? "Pause" : "Resume");
              });
          u.grow(row, pause);
          u.grow(row, u.button("Stop", false, this::next));
          int index = page.indexOfChild(target);
          LinearLayout group = u.box(false);
          u.add(group, tools);
          u.add(group, row);
          page.addView(group, index + 1);
          row.post(
              () -> row.requestRectangleOnScreen(new Rect(0, 0, row.getWidth(), row.getHeight())));
        });
  }

  ImageView game(int frame) {
    ImageView image = new ImageView(u);
    image.setAdjustViewBounds(true);
    image.setContentDescription(t("Star Dash sample game", "Halimbawang laro na Star Dash"));
    image.setImageBitmap(scene(frame));
    u.add(page, image);
    return image;
  }

  Bitmap scene(int frame) {
    Bitmap bitmap = Bitmap.createBitmap(840, 320, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(bitmap);
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    p.setShader(new LinearGradient(0, 0, 0, 320, 0xff222057, 0xff8552be, Shader.TileMode.CLAMP));
    c.drawRoundRect(0, 0, 840, 320, 32, 32, p);
    p.setShader(null);
    Random rand = new Random(7);
    p.setColor(0x99ffffff);
    for (int i = 0; i < 55; i++)
      c.drawCircle(22 + rand.nextInt(796), 12 + rand.nextInt(270), rand.nextInt(3) + 1, p);
    p.setTextSize(32);
    p.setColor(Color.WHITE);
    p.setFakeBoldText(true);
    c.drawText("STAR DASH", 32, 52, p);
    c.drawText("0" + (frame + 1) + " / 03", 702, 52, p);
    for (int i = 0; i < 3; i++) {
      int x = 140 + i * 268, y = 242 - i * 44;
      p.setColor(0xff151938);
      c.drawRoundRect(x - 93, y, x + 93, y + 36, 16, 16, p);
      p.setColor(0xff52e1c1);
      c.drawRoundRect(x - 93, y, x + 93, y + 12, 8, 8, p);
      if (i == frame) {
        p.setColor(Ui.GOLD);
        c.drawRoundRect(x - 35, y - 75, x + 35, y - 4, 22, 22, p);
        p.setColor(Ui.BG);
        c.drawCircle(x - 4, y - 47, 6, p);
        c.drawCircle(x + 19, y - 47, 6, p);
      } else if (i > frame) {
        p.setColor(Ui.GOLD);
        p.setTextSize(54);
        c.drawText("★", x - 24, y - 25, p);
      }
    }
    return bitmap;
  }

  void sample(boolean standalone) {
    open("Star Dash");
    u.add(page, u.label("Star Dash", 24, Ui.TEXT));
    sub(
        t(
            "Sample project   ·   Changes reset on exit",
            "Sample lang   ·   Mawawala ang mga pagbabago paglabas"));
    ImageView image = game(0);
    String[] captions = {
      t("Tap the first platform.", "Pindutin ang unang tuntungan."),
      t("Jump to the star.", "Tumalon papunta sa bituin."),
      t("Collect the last star.", "Kunin ang huling bituin.")
    };
    String[] names = {t("Start", "Simula"), t("Jump", "Talon"), t("Finish", "Dulo")};
    int[] at = {0};
    TextView caption = u.label("", 16, Ui.TEXT);
    u.add(page, caption);
    LinearLayout tabs = u.box(true);
    u.add(page, tabs);
    EditText edit = u.input(t("Step title", "Pamagat"), names[0]);
    u.add(page, edit);
    Runnable update =
        () -> {
          int i = at[0];
          image.setImageBitmap(scene(i));
          point(image);
          caption.setText(u.getString(R.string.practice_caption, Ui.clock(4000L * i), captions[i]));
          edit.setText(names[i]);
        };
    for (int i = 0; i < 3; i++) {
      int k = i;
      u.grow(
          tabs,
          u.button(
              "00:0" + (4 * k),
              false,
              () -> {
                at[0] = k;
                update.run();
              }));
    }
    update.run();
    button(
        t("Save step title", "I-save ang pamagat"),
        true,
        () -> {
          String value = edit.getText().toString().trim();
          if (!value.isEmpty()) {
            names[at[0]] = value;
            u.toast(t("Sample step updated", "Nabago ang hakbang"));
          }
        });
    button(
        t("Play sample", "I-play ang sample"),
        false,
        () -> {
          int id = ++generation;
          for (int i = 0; i < 3; i++) {
            int k = i;
            image.postDelayed(
                () -> {
                  if (id == generation && image.isAttachedToWindow()) {
                    at[0] = k;
                    update.run();
                  }
                },
                i * 1250);
          }
        });
    button(
        standalone
            ? t("Go to library", "Pumunta sa library")
            : t("Continue tutorial", "Ituloy ang tutorial"),
        false,
        () -> {
          if (standalone) close();
          else next();
        });
  }

  void faq() {
    open("FAQ");
    u.add(page, u.label(t("Troubleshooting", "Mga solusyon"), 23, Ui.TEXT));
    answer(
        "Where is my ZIP?",
        "Nasaan ang ZIP?",
        "Open a recording, tap Export and Save. Find it in Downloads / TutorialUs once saving"
            + " finishes.",
        "Buksan ang recording, pindutin ang Export at Save. Pagkatapos, tingnan ang Downloads /"
            + " TutorialUs.");
    answer(
        "Why is it silent?",
        "Bakit walang tunog?",
        "New MP4s use separate M4A tracks. Check your audio mode and permissions. Some games block"
            + " playback capture.",
        "Hiwalay ang M4A sa bagong MP4. Suriin ang audio at pahintulot. May mga larong humaharang"
            + " sa pagkuha ng tunog.");
    answer(
        "Why are taps missing?",
        "Bakit kulang ang mga tap?",
        "Clean mode suggests scene changes. Use Mark step or + Step. Enhanced looks for Android"
            + " Show taps dots, which remain visible in the footage.",
        "Mga pagbabago ng eksena ang hinahanap ng Clean. Gamitin ang Mark step o + Step. Sa"
            + " Enhanced, makikita rin sa video ang mga tuldok ng Show taps.");
    answer(
        "How can I improve quality?",
        "Paano mapapalinaw ang video?",
        "Match orientation. Try High or Production with enough space. Actual fps depends on the"
            + " game and device.",
        "Itugma ang oryentasyon. Subukan ang High o Production kung may espasyo. Depende sa laro at"
            + " device ang fps.");
    answer(
        "Why is zoom blurry?",
        "Bakit malabo kapag naka-zoom?",
        "Keep the full frame and add a detail inset at native size. Enlarging pixels cannot restore"
            + " fine text.",
        "Panatilihin ang buong larawan at magdagdag ng detalye sa orihinal na laki. Hindi"
            + " naibabalik ng zoom ang linaw ng teksto.");
    answer(
        "How do I edit a reel?",
        "Paano gumawa ng reel?",
        "Unzip Production ZIP. Keep folders together. Use tutorial.md and timeline.json with Codex,"
            + " Claude Motion or Remotion to plan cuts. Align video and audio at zero. Review"
            + " private content before sharing.",
        "I-extract ang Production ZIP. Panatilihing magkakasama ang mga folder. Gamitin ang"
            + " tutorial.md at timeline.json sa Codex, Claude Motion o Remotion. Isabay sa simula"
            + " ang audio at video. Suriin bago ibahagi.");
    answer(
        "Why did recording stop?",
        "Bakit huminto?",
        "Check free space and the library. Locking the device or ending sharing can interrupt"
            + " recording. Select the game directly in Android’s picker and wait for the timer.",
        "Suriin ang espasyo at library. Maaaring maputol kapag ni-lock ang device o itinigil ang"
            + " pagbabahagi. Piliin ang laro sa listahan ng Android at hintayin ang timer.");
    button(t("Back", "Bumalik"), false, this::menu);
  }

  void answer(String question, String tanong, String answer, String sagot) {
    TextView body = u.label(t(answer, sagot), 16, Ui.TEXT);
    body.setVisibility(View.GONE);
    button(
        t(question, tanong),
        false,
        () -> body.setVisibility(body.getVisibility() == View.GONE ? View.VISIBLE : View.GONE));
    u.add(page, body);
  }
}
