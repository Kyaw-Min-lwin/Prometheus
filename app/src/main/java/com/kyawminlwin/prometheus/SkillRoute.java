package com.kyawminlwin.prometheus;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** A route drawn through real focusable controls, so the same map works with TalkBack. */
final class SkillRoute extends LinearLayout {
    private static final int COPPER = 0xffffb77c, PAPER = 0xfff3e6cb, MINT = 0xffb9d8bc;
    private static final int ENAMEL = 0xff203c35, INK = 0xff142522;
    private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final List<TextView> stops = new ArrayList<>();
    private final int[][] edges;
    private final int earned;
    private final DashPathEffect dash;
    private int terrain;
    private final Path contours = new Path();

    private SkillRoute(Context context, int[][] edges, int earned) {
        super(context);
        this.edges = edges;
        this.earned = earned;
        setOrientation(VERTICAL);
        setPadding(0, dp(6), 0, dp(6));
        setWillNotDraw(false);
        setBackgroundColor(ENAMEL);
        pen.setStrokeCap(Paint.Cap.ROUND);
        dash = new DashPathEffect(new float[]{dp(4), dp(5)}, 0);
    }

    static SkillRoute ranks(Context c, int skill, int earned, int selected, IntConsumer inspect) {
        int[][] links = new int[Atlas.RANKS.length - 1][2];
        for (int i = 0; i < links.length; i++) links[i] = new int[]{i, i + 1};
        SkillRoute map = new SkillRoute(c, links, earned);
        map.terrain = skill;
        map.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff26483e, 0xff102522}));
        for (int i = 0; i < Atlas.RANKS.length; i++) {
            int id = i;
            // Preserve ascending traversal order even on the returning stretch.
            TextView node = map.node(Atlas.RANKS[i], 18, () -> {
                map.select(id);
                inspect.accept(id);
            });
            String status = i == earned ? "current earned rank" : i < earned ? "reached" :
                    i == earned + 1 ? "next rank" : "future rank";
            node.setContentDescription("Rank " + Atlas.RANKS[i] + ", " + status + ". " + Atlas.STEPS[skill][i]);
            node.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            if (i > 0) node.setAccessibilityTraversalAfter(map.stops.get(i - 1).getId());
        }
        map.row(0, 1, 2);
        map.row(5, 4, 3);
        map.row(6, 7, 8);
        map.select(selected);
        return map;
    }

    static SkillRoute branches(Context c,int focus,int[] grades,IntConsumer open){
        java.util.List<Integer> ids=new java.util.ArrayList<>();
        for(int parent:Atlas.NEEDS[focus])ids.add(parent);
        int center=ids.size();
        ids.add(focus);
        for(int i=0;i<Atlas.NEEDS.length;i++)
            for(int parent:Atlas.NEEDS[i])if(parent==focus)ids.add(i);
        int[][] lines=new int[ids.size()-1][2];
        for(int j=0;j<lines.length;j++)lines[j]=j<center?new int[]{j,center}:new int[]{center,j+1};
        SkillRoute map=new SkillRoute(c,lines,-1);
        for(int j=0;j<ids.size();j++){
            int id=ids.get(j);
            String label=Atlas.NAMES[id]+" · "+Atlas.RANKS[grades[id]];
            TextView item=map.node(label,15,()->open.accept(id));
            item.setContentDescription((j<center?"Foundation ":j==center?"Current skill, show ranks ":"Branch ")+label);
            map.style(item,j==center?COPPER:MINT,j==center,false);
        }
        if(center>0)map.row(java.util.stream.IntStream.range(0,center).toArray());
        map.row(center);
        if(center+1<ids.size())map.row(java.util.stream.IntStream.range(center+1,ids.size()).toArray());
        map.setMinimumWidth(map.dp(Math.max(290,145*Math.max(center,ids.size()-center-1))));
        return map;
    }

    static SkillRoute research(Context c, IntConsumer open) {
        // The final junction represents the project, not a fictitious 47th skill.
        SkillRoute map = new SkillRoute(c, new int[][]{
                {0, 3}, {1, 3}, {1, 2}, {1, 4}, {2, 4}, {3, 5}, {4, 5}}, -1);
        int[] ids = {30, 32, 13, 41, 15};
        String[] labels = {"Linear algebra", "Probability", "ML", "Quantum computing", "Reinforcement learning"};
        for (int i = 0; i < ids.length; i++) {
            int id = ids[i];
            String rank = Atlas.RANKS[SkillStore.rank(c, id)];
            TextView node = map.node(labels[i] + "\n" + rank, 14, () -> open.accept(id));
            node.setContentDescription(Atlas.NAMES[id] + ", rank " + rank);
            map.style(node, MINT, false, false);
        }
        TextView project = map.node("Quantum RL  ↗", 17, () -> open.accept(-1));
        map.style(project, COPPER, true, false);
        map.row(0, 1, 2);
        map.row(3, 4);
        map.row(5);
        return map;
    }

    private void select(int index) {
        for (int i = 0; i < stops.size(); i++) {
            TextView node = stops.get(i);
            node.setSelected(i == index);
            node.setTextColor(i == earned ? INK : i < earned ? MINT : PAPER);
            node.setForeground(getContext().getDrawable(android.R.drawable.list_selector_background));
            node.setMinHeight(dp(60));
            node.setSingleLine();
            node.setAutoSizeTextTypeUniformWithConfiguration(dp(11), dp(18), 1, android.util.TypedValue.COMPLEX_UNIT_PX);
            node.setPadding(dp(8), 0, dp(8), 0);
        }
        invalidate();
    }

    private void style(TextView node, int color, boolean filled, boolean focus) {
        GradientDrawable tile = new GradientDrawable();
        tile.setColor(filled ? color : INK);
        tile.setCornerRadius(dp(earned >= 0 ? 28 : 12));
        tile.setStroke(dp(focus ? 3 : 1), focus ? COPPER : color == PAPER ? 0xff68867b : color);
        node.setTextColor(filled ? INK : color);
        node.setBackground(tile);
        node.setForeground(getContext().getDrawable(android.R.drawable.list_selector_background));
    }

    private TextView node(String label, int size, Runnable action) {
        TextView node = new TextView(getContext());
        node.setId(generateViewId());
        node.setGravity(Gravity.CENTER);
        node.setTextSize(size);
        node.setText(label);
        node.setMinHeight(dp(50));
        node.setPadding(dp(4), dp(6), dp(4), dp(6));
        node.setFocusable(true);
        node.setOnClickListener(v -> action.run());
        stops.add(node);
        return node;
    }

    private void row(int... indices) {
        LinearLayout line = new LinearLayout(getContext());
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setLayoutDirection(LAYOUT_DIRECTION_LTR);
        for (int i : indices) {
            LayoutParams lp = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1);
            int inset = dp(earned < 0 ? 5 : 3);
            lp.setMargins(inset, dp(9), inset, dp(9));
            line.addView(stops.get(i), lp);
        }
        addView(line);
    }

    // Topographic engraving, computed once for the available map size.
    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w,h,oldW,oldH);
        contours.rewind();
        if (earned < 0) return;
        for (int n = -5; n <= 26; n++) {
            for (int j = 0; j <= 90; j++) {
                double u = j / 90.0;
                float y = (float)(h * (n / 21.0 + .083 * Math.sin(u*6 + terrain + n*.16)
                        + .036 * Math.cos(u*13 - terrain*.7 - n*.21)));
                if (j == 0) contours.moveTo(0,y);
                else contours.lineTo((float)(u*w), y);
            }
        }
    }

    private void dial(Canvas c, int i) {
        TextView node = stops.get(i);
        float x = node.getX() + node.getWidth()/2f, y = centerY(node);
        float radius = Math.min(node.getWidth()/2f - dp(4), dp(26));
        if (radius <= 0) return;
        int rim = i == earned ? COPPER : i < earned ? MINT : 0xff66877c;
        pen.setStyle(Paint.Style.FILL);
        pen.setColor(0xff10201d);
        c.drawCircle(x,y,radius+dp(3),pen);
        pen.setColor(i == earned ? COPPER : i < earned ? 0xff26483c : 0xff142522);
        c.drawCircle(x,y,radius-dp(3),pen);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(dp(2));
        pen.setColor(rim);
        c.drawCircle(x,y,radius,pen);
        if (node.isSelected()) {
            pen.setColor(COPPER);
            float outer = radius + dp(5);
            for (int k=0; k<4; k++)
                c.drawArc(x-outer,y-outer,x+outer,y+outer, k*90+14,62,false,pen);
        }
        if (i < earned) {
            pen.setStyle(Paint.Style.FILL);
            pen.setColor(MINT);
            c.drawCircle(x,y+radius,dp(7),pen);
            pen.setColor(INK);
            c.drawLine(x-dp(3),y+radius,x-dp(1),y+radius+dp(2),pen);
            c.drawLine(x-dp(1),y+radius+dp(2),x+dp(3),y+radius-dp(2),pen);
        }
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        pen.setStyle(Paint.Style.FILL);
        pen.setColor(0x2648b391);
        for (int x = dp(8); x < getWidth(); x += dp(16)) {
            for (int y = dp(8); y < getHeight(); y += dp(16)) c.drawCircle(x, y, dp(1), pen);
        }
        pen.setStyle(Paint.Style.STROKE);
        pen.setColor(0x266eaf96);
        pen.setStrokeWidth(dp(1));
        c.drawPath(contours,pen);
        for (int[] link : edges) {
            TextView from = stops.get(link[0]), to = stops.get(link[1]);
            float ax = from.getX() + from.getWidth() / 2f;
            float bx = to.getX() + to.getWidth() / 2f;
            float ay = centerY(from), by = centerY(to);
            path.reset();
            path.moveTo(ax, ay);
            float mid = (ay + by) / 2f;
            path.cubicTo(ax, mid, bx, mid, bx, by);
            pen.setColor(INK);
            pen.setStrokeWidth(dp(7));
            c.drawPath(path, pen);
            pen.setStrokeWidth(dp(3));
            pen.setColor(link[1] <= earned ? MINT : link[0] == earned ? COPPER : 0xff8aafa1);
            if (link[1] > earned) pen.setPathEffect(dash);
            c.drawPath(path, pen);
            pen.setPathEffect(null);
        }
        if (earned >= 0) for (int i=0; i<stops.size(); i++) dial(c,i);
    }

    private float centerY(TextView node) {
        return ((LinearLayout) node.getParent()).getY() + node.getY() + node.getHeight() / 2f;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
