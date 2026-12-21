package com.kyawminlwin.prometheus;

import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.*;
import android.widget.*;

final class ViaductNav {
    private static final Class<?>[] SCREENS = { MainActivity.class, ProjectsScreen.class,
            SkillsActivity.class, AssistantActivity.class, MoreActivity.class };
    private static final String[] NAMES = {"Today", "Projects", "Skills", "Chat", "More"};

    static int dp(Activity a, int n) {
        return Math.round(a.getResources().getDisplayMetrics().density * n);
    }

    static boolean motion(Activity a) {
        return android.animation.ValueAnimator.areAnimatorsEnabled()
                && a.getSharedPreferences("viaduct", 0).getBoolean("motion", true);
    }

    static View wrap(Activity a, View page, int selected) {
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(0xff142522);
        page.setFitsSystemWindows(false);
        root.addView(page, new LinearLayout.LayoutParams(-1, 0, 1));
        View rule = new View(a);
        rule.setBackgroundColor(0xff425850);
        root.addView(rule, -1, dp(a, 1));
        LinearLayout bar = new LinearLayout(a);
        bar.setBackgroundColor(0xff101e1c);
        for (int i = 0; i < NAMES.length; i++) {
            int index = i;
            int color = i == selected ? 0xffffb77c : 0xffb5c6be;
            Button tab = new Button(a, null, android.R.attr.borderlessButtonStyle);
            tab.setAllCaps(false);
            tab.setText(NAMES[i]);
            tab.setTextSize(Folio.narrow(a)?11:12);
            tab.setContentDescription(NAMES[i]+(i==selected?", selected":""));
            tab.setMinHeight(dp(a,56));
            tab.setMinLines(1);
            tab.setSingleLine(false);
            if(a.getResources().getConfiguration().fontScale>1.35f){
                tab.setText("");
                tab.setTooltipText(NAMES[i]);
            }
            tab.setTextColor(color);
            tab.setSelected(i == selected);
            tab.setGravity(Gravity.CENTER);
            tab.setMinimumWidth(0);
            tab.setMinWidth(0);
            tab.setPadding(0, dp(a, 9), 0, dp(a, 8));
            tab.setCompoundDrawablePadding(dp(a, 4));
            Icon icon = new Icon(i, color);
            icon.setBounds(0, 0, dp(a, 22), dp(a, 22));
            tab.setCompoundDrawables(null, icon, null, null);
            tab.setOnClickListener(v -> {
                if (index == selected) {
                    if (page instanceof ScrollView) ((ScrollView) page).smoothScrollTo(0, 0);
                    else page.scrollTo(0, 0);
                    return;
                }
                Intent next = new Intent(a, SCREENS[index]);
                if (index == 0) next.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                a.startActivity(next);
                if (selected != 0 && index != 0) a.finish();
                if (motion(a)) a.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                else a.overridePendingTransition(0, 0);
            });
            bar.addView(tab, new LinearLayout.LayoutParams(0, -1, 1));
        }
        root.addView(bar, -1, -2);
        return root;
    }

    static final class Icon extends Drawable {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path;
        Icon(int i, int color) {
            p.setColor(color);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.7f);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeCap(Paint.Cap.ROUND);
            String[] forms = {
                "M2 11 L12 2 L22 11 M5 9 V21 H10 V14 H14 V21 H19 V9",
                "M2 6 V4 H9 L12 7 H21 V10 M2 6 L4 20 H20 L23 10 H6 L4 20",
                "M2 6 L6 2 L10 6 L6 10 Z M14 6 L18 2 L22 6 L18 10 Z M6 10 V12 L12 16 L18 12 V10 M12 16 L15 19 L12 22 L9 19 Z",
                "M3 3 H21 V17 H10 L5 21 V17 H3 Z M7 8 H17 M7 12 H13",
                "M3 6 H7 M11 6 H21 M3 12 H13 M17 12 H21 M3 18 H7 M11 18 H21"
            };
            path = new Path();
            int x = 0, y = 0;
            String[] tokens = forms[i].split(" ");
            for (int k = 0; k < tokens.length; k++) {
                String token = tokens[k];
                char op = token.charAt(0);
                if (op == 'Z') { path.close(); continue; }
                int value = Integer.parseInt(token.substring(1));
                if (op == 'V') y = value;
                else if (op == 'H') x = value;
                else { x = value; y = Integer.parseInt(tokens[++k]); }
                if (op == 'M') path.moveTo(x, y);
                else path.lineTo(x, y);
            }
            if (i == 4) {
                path.addCircle(9, 6, 2, Path.Direction.CW);
                path.addCircle(15, 12, 2, Path.Direction.CW);
                path.addCircle(9, 18, 2, Path.Direction.CW);
            }
        }
        @Override public void draw(Canvas c) {
            c.save();
            c.translate(getBounds().left, getBounds().top);
            c.scale(getBounds().width()/24f, getBounds().height()/24f);
            c.drawPath(path, p);
            c.restore();
        }
        @Override public void setAlpha(int alpha) { p.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter filter) { p.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
