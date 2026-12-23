package com.hafij.apphub;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.LeadingMarginSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Colours and the small set of views the screens are built from. */
final class Ui {
    static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;
    /** Smallest comfortable touch target. */
    static final int TOUCH = 48;

    final Activity c;
    final boolean night;
    final int bg, card, text, sub, accent, onAccent, accentSoft, line, good, bad;

    Ui(Activity c) {
        this.c = c;
        night = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        bg = night ? 0xFF111318 : 0xFFF4F5F8;
        card = night ? 0xFF1D2027 : 0xFFFFFFFF;
        text = night ? 0xFFE6E8EE : 0xFF1B1C20;
        sub = night ? 0xFFA6ACBA : 0xFF565A67;
        accent = night ? 0xFF8AA8FF : 0xFF3D63DD;
        onAccent = night ? 0xFF111318 : Color.WHITE;
        accentSoft = night ? 0xFF2A3350 : 0xFFE1E8FC;
        line = night ? 0xFF333844 : 0xFFDCDFE7;
        good = night ? 0xFF7BD88F : 0xFF1A7A36;
        bad = night ? 0xFFFF8A80 : 0xFFC5221F;
    }

    int dp(float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    TextView text(CharSequence s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    TextView text(CharSequence s, float sp, int color) {
        return text(s, sp, color, false);
    }

    TextView heading(CharSequence s, float sp) {
        TextView t = text(s, sp, text, true);
        if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        return t;
    }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    /** Takes the space the row's other views leave. */
    static LinearLayout.LayoutParams fill() {
        return new LinearLayout.LayoutParams(0, WRAP, 1);
    }

    LinearLayout.LayoutParams below(int w, int h, int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = dp(topDp);
        return p;
    }

    GradientDrawable shape(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    /** {@code shape} plus touch and keyboard-focus feedback. */
    Drawable pressable(GradientDrawable shape, float radiusDp) {
        int ripple = (accent & 0x00FFFFFF) | 0x33000000;
        return new RippleDrawable(ColorStateList.valueOf(ripple), shape, shape(Color.WHITE, radiusDp));
    }

    LinearLayout card() {
        LinearLayout l = column();
        l.setPadding(dp(16), dp(14), dp(16), dp(14));
        l.setBackground(shape(card, 20));
        return l;
    }

    Button button(String label, boolean filled) {
        Button b = new Button(c);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setPadding(dp(18), dp(6), dp(18), dp(6));
        b.setMinWidth(dp(88));
        b.setMinimumWidth(dp(88));
        b.setMinHeight(dp(TOUCH));
        b.setMinimumHeight(dp(TOUCH));
        b.setStateListAnimator(null);
        b.setTextColor(filled ? onAccent : accent);
        b.setBackground(pressable(shape(filled ? accent : accentSoft, 24), 24));
        return b;
    }

    ImageButton iconButton(int icon, String label) {
        ImageButton b = new ImageButton(c);
        b.setImageResource(icon);
        b.setImageTintList(ColorStateList.valueOf(text));
        b.setContentDescription(label);
        b.setTooltipText(label);
        b.setScaleType(ImageView.ScaleType.CENTER);
        b.setPadding(0, 0, 0, 0);
        b.setBackground(pressable(shape(Color.TRANSPARENT, 24), 24));
        b.setLayoutParams(lp(dp(TOUCH), dp(TOUCH)));
        return b;
    }

    /** A small rounded label, e.g. "Fixed" or "NEW". */
    TextView tag(String s, int background, int color) {
        TextView t = text(s, 11, color, true);
        t.setPadding(dp(8), dp(2), dp(8), dp(2));
        t.setBackground(shape(background, 10));
        return t;
    }

    /** The few bits of Markdown release notes use: headings, bullets and bold. */
    static CharSequence markdown(String md, int indentPx) {
        SpannableStringBuilder out = new SpannableStringBuilder();
        for (String raw : md.trim().replace("\r", "").replaceAll("\n{3,}", "\n\n").split("\n")) {
            if (out.length() > 0) out.append('\n');
            String line = raw.trim();
            int start = out.length();
            if (line.matches("#{1,6} .*")) {
                out.append(line.replaceFirst("#+ +", "").replace("**", ""));
                out.setSpan(new StyleSpan(Typeface.BOLD), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                out.setSpan(new RelativeSizeSpan(1.08f), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                continue;
            }
            if (line.matches("[-*+] .*")) {
                out.append("•  ");
                line = line.substring(2).trim();
                appendBold(out, line);
                out.setSpan(new LeadingMarginSpan.Standard(0, indentPx), start, out.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                continue;
            }
            appendBold(out, line);
        }
        return out;
    }

    private static void appendBold(SpannableStringBuilder out, String line) {
        String[] parts = line.replace("`", "").split("\\*\\*", -1);
        for (int i = 0; i < parts.length; i++) {
            int start = out.length();
            out.append(parts[i]);
            if (i % 2 == 1 && i < parts.length - 1) {
                out.setSpan(new StyleSpan(Typeface.BOLD), start, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
    }

    /** Scrolls once its content is taller than most of the screen. */
    private static final class SheetScroll extends ScrollView {
        private final int max;

        SheetScroll(Context c, int max) {
            super(c);
            this.max = max;
        }

        @Override
        protected void onMeasure(int w, int h) {
            int size = View.MeasureSpec.getMode(h) == View.MeasureSpec.UNSPECIFIED
                    ? max : Math.min(max, View.MeasureSpec.getSize(h));
            super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.AT_MOST));
        }
    }

    /** A bottom sheet on narrow screens, a centred dialog on wider ones. Not shown yet. */
    Dialog sheet(String title, View body) {
        Configuration conf = c.getResources().getConfiguration();
        boolean bottom = conf.screenWidthDp < 600;
        Dialog d = new Dialog(c, R.style.SheetTheme);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = column();
        GradientDrawable back = shape(bg, 28);
        if (bottom) {
            float r = dp(28);
            back.setCornerRadii(new float[] {r, r, r, r, 0, 0, 0, 0});
        }

        LinearLayout top = row();
        top.setPadding(dp(24), dp(12), dp(12), dp(4));
        top.addView(heading(title, 20), fill());
        ImageButton close = iconButton(R.drawable.ic_close, "Close");
        close.setOnClickListener(v -> d.dismiss());
        top.addView(close);
        box.addView(top);

        ScrollView scroll = new SheetScroll(c, dp(conf.screenHeightDp * 0.78f));
        scroll.addView(body);
        box.addView(scroll, lp(MATCH, WRAP));

        FrameLayout root = new FrameLayout(c);
        // The background is on the outer view so it also covers the space behind the gesture bar.
        root.setBackground(back);
        root.setClipToOutline(true);
        root.setFitsSystemWindows(true);
        root.addView(box, new FrameLayout.LayoutParams(MATCH, WRAP));
        d.setContentView(root);
        d.setCanceledOnTouchOutside(true);
        Window w = d.getWindow();
        if (w != null) {
            w.setLayout(bottom ? MATCH : dp(Math.min(600, conf.screenWidthDp - 48)), WRAP);
            w.setGravity(bottom ? Gravity.BOTTOM : Gravity.CENTER);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.5f);
            if (bottom) {
                w.setWindowAnimations(android.R.style.Animation_InputMethod);
                w.setNavigationBarColor(bg);
                if (Build.VERSION.SDK_INT >= 30) {
                    // Reach the bottom edge; the root view keeps the content above the gesture bar.
                    WindowManager.LayoutParams at = w.getAttributes();
                    at.setFitInsetsTypes(WindowInsets.Type.statusBars());
                    w.setAttributes(at);
                    w.setDecorFitsSystemWindows(false);
                }
            }
        }
        return d;
    }
}
