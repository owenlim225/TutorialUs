package io.tutorialrecorder.prototype;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;

abstract class Ui extends Activity {
  static final int BG = 0xff101216,
      CARD = 0xff1d2129,
      TEXT = 0xfff7f8fa,
      SUB = 0xffb4bcc9,
      GOLD = 0xffffca43,
      RED = 0xffff807b;

  int dp(int px) {
    return Math.round(px * getResources().getDisplayMetrics().density);
  }

  GradientDrawable shape(int color, int radius) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(dp(radius));
    return d;
  }

  LinearLayout box(boolean horizontal) {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(horizontal ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
    if (horizontal) l.setGravity(Gravity.CENTER_VERTICAL);
    return l;
  }

  LinearLayout panel() {
    LinearLayout l = box(false);
    l.setBackground(shape(CARD, 18));
    l.setPadding(dp(16), dp(12), dp(16), dp(12));
    return l;
  }

  void root(View v) {
    v.setBackgroundColor(BG);
    v.setOnApplyWindowInsetsListener(
        (view, insets) -> {
          view.setPadding(
              insets.getSystemWindowInsetLeft(),
              insets.getSystemWindowInsetTop(),
              insets.getSystemWindowInsetRight(),
              insets.getSystemWindowInsetBottom());
          return insets;
        });
    if (android.os.Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
    setContentView(v);
  }

  TextView label(String title, int sp, int color) {
    TextView t = new TextView(this);
    t.setText(title);
    t.setTextSize(sp);
    t.setTextColor(color);
    t.setPadding(0, dp(5), 0, dp(5));
    if (sp >= 18) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    return t;
  }

  Button button(String title, boolean primary, Runnable click) {
    Button b = new Button(this);
    b.setText(title);
    b.setAllCaps(false);
    b.setTextSize(15);
    b.setTextColor(primary ? BG : TEXT);
    b.setMinWidth(0);
    b.setMinimumWidth(0);
    b.setMinHeight(dp(48));
    b.setPadding(dp(12), dp(8), dp(12), dp(8));
    b.setBackground(
        new RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x35ffffff),
            shape(primary ? GOLD : 0xff303540, 14),
            null));
    b.setOnClickListener(v -> click.run());
    return b;
  }

  EditText input(String hint, String text) {
    EditText e = new EditText(this);
    e.setTextColor(TEXT);
    e.setHintTextColor(SUB);
    e.setHint(hint);
    e.setText(text);
    e.setContentDescription(hint);
    e.setTextSize(16);
    e.setSingleLine();
    e.setMinimumHeight(dp(50));
    e.setMinHeight(dp(50));
    return e;
  }

  void grow(LinearLayout row, View v) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
    p.setMargins(dp(3), 0, dp(3), 0);
    row.addView(v, p);
  }

  void add(LinearLayout page, View v) {
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.bottomMargin = dp(10);
    page.addView(v, p);
  }

  ScrollView scroll(LinearLayout page) {
    ScrollView s = new ScrollView(this);
    s.addView(page);
    page.setPadding(dp(18), dp(16), dp(18), dp(28));
    return s;
  }

  void toast(String text) {
    Toast.makeText(this, text, Toast.LENGTH_LONG).show();
  }

  static String clock(long ms) {
    return String.format(Locale.US, "%02d:%02d", ms / 60000, (ms / 1000) % 60);
  }
}
