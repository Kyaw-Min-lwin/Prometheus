package com.kyawminlwin.prometheus;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Picture;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

public final class ViaductView extends View {
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Picture valley = new Picture();
    private final ValueAnimator crossing = ValueAnimator.ofFloat(0, 1);
    private float engine = 235;

    public ViaductView(Context context, AttributeSet attrs) {
        super(context, attrs);
        if (android.os.Build.VERSION.SDK_INT < 28) {
            setLayerType(LAYER_TYPE_SOFTWARE, null);
        }
        drawValley();
        crossing.setDuration(19000);
        crossing.setRepeatCount(ValueAnimator.INFINITE);
        crossing.setInterpolator(new LinearInterpolator());
        crossing.addUpdateListener(animation -> {
            engine = -30 + 560 * animation.getAnimatedFraction();
            invalidate();
        });
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (visible && ValueAnimator.areAnimatorsEnabled()
                && getContext().getSharedPreferences("viaduct", 0).getBoolean("motion", true)) {
            if (!crossing.isStarted()) {
                crossing.start();
                crossing.setCurrentPlayTime(9000);
            }
        } else {
            crossing.cancel();
        }
    }

    @Override protected void onDetachedFromWindow() {
        crossing.cancel();
        super.onDetachedFromWindow();
    }

    private void ridge(Canvas scene, int colour, int[] altitude) {
        Path path = new Path();
        path.moveTo(-5, 290);
        for (int i = 0; i < altitude.length; i++) {
            path.lineTo(4 * i - 5, altitude[i]);
        }
        path.lineTo(400, 290);
        path.close();
        ink.setColor(colour);
        scene.drawPath(path, ink);
    }

    private void drawValley() {
        Canvas scene = valley.beginRecording(390, 290);
        ink.setShader(new LinearGradient(0, 0, 0, 290,
                new int[]{0xff6a8b84, 0xfff1b57d, 0xffe48350},
                new float[]{0, .46f, .8f}, Shader.TileMode.CLAMP));
        scene.drawPaint(ink);
        ink.setShader(null);
        ink.setColor(0x40ffde93);
        scene.drawCircle(296, 114, 63, ink);
        ink.setColor(0xffffe0a2);
        scene.drawCircle(296, 114, 53, ink);
        ink.setColor(0x70ffe3b6);
        scene.drawOval(155, 86, 312, 94, ink);
        scene.drawOval(210, 80, 270, 93, ink);
        scene.drawOval(307, 113, 410, 121, ink);
        ridge(scene, 0xff8a8b70, new int[] {
            164, 164, 164, 170, 168, 171, 167, 167, 171, 169, 162, 162, 159, 154, 150, 147,
            142, 139, 139, 132, 128, 126, 122, 125, 121, 121, 123, 118, 121, 122, 125, 126,
            127, 127, 131, 135, 137, 136, 138, 140, 139, 139, 142, 143, 142, 143, 139, 141,
            139, 145, 141, 144, 147, 147, 150, 152, 155, 158, 161, 162, 164, 165, 166, 169,
            174, 171, 169, 170, 170, 168, 163, 161, 155, 156, 149, 143, 140, 140, 137, 130,
            132, 125, 122, 121, 121, 124, 123, 126, 123, 124, 129, 129, 130, 133, 130, 131,
            132, 135, 134, 136, 136, 135
        });
        ridge(scene, 0xff536f62, new int[] {
            175, 175, 176, 176, 175, 167, 169, 167, 166, 162, 157, 156, 157, 150, 151, 149,
            149, 147, 150, 152, 156, 159, 158, 161, 164, 170, 176, 179, 181, 188, 191, 194,
            193, 197, 195, 199, 197, 199, 201, 196, 195, 195, 190, 190, 191, 185, 188, 184,
            183, 185, 182, 179, 182, 181, 183, 182, 183, 183, 182, 182, 180, 175, 174, 172,
            172, 172, 165, 161, 159, 159, 158, 155, 149, 148, 148, 148, 151, 148, 153, 155,
            157, 155, 162, 164, 171, 175, 174, 178, 183, 187, 187, 189, 191, 194, 193, 195,
            195, 194, 195, 193, 190, 191
        });
        ridge(scene, 0xff2b4943, new int[] {
            204, 205, 204, 206, 207, 203, 205, 205, 206, 208, 203, 209, 207, 206, 210, 213,
            216, 220, 220, 224, 223, 225, 229, 230, 234, 235, 235, 236, 236, 234, 230, 228,
            227, 225, 218, 217, 210, 209, 206, 201, 195, 193, 195, 190, 189, 190, 187, 188,
            189, 188, 190, 188, 194, 196, 193, 193, 198, 197, 199, 200, 197, 199, 203, 200,
            201, 203, 198, 200, 201, 203, 203, 207, 208, 211, 209, 213, 213, 220, 220, 225,
            229, 233, 231, 232, 237, 234, 234, 233, 237, 233, 230, 226, 223, 221, 218, 213,
            207, 205, 202, 199, 196, 192
        });
        ink.setColor(0xff192f2c);
        scene.drawRect(0, 182, 390, 192, ink);
        scene.drawRect(0, 177, 390, 178, ink);
        for (int x = 0; x < 390; x += 6) {
            scene.drawRect(x, 177, x + 1, 182, ink);
        }
        Path stone = new Path();
        for (int x = -15; x < 390; x += 60) {
            stone.moveTo(x, 191);
            stone.lineTo(x, 290);
            stone.lineTo(x + 7, 290);
            stone.lineTo(x + 7, 222);
            stone.cubicTo(x + 7, 188, x + 53, 188, x + 53, 222);
            stone.lineTo(x + 53, 290);
            stone.lineTo(x + 60, 290);
            stone.lineTo(x + 60, 191);
            stone.close();
        }
        scene.drawPath(stone, ink);
        ink.setShader(new LinearGradient(0, 210, 0, 290, 0x00142522,
                0xff142522, Shader.TileMode.CLAMP));
        scene.drawRect(0, 210, 390, 290, ink);
        ink.setShader(null);
        valley.endRecording();
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.scale(getWidth() / 390f, getHeight() / 290f);
        canvas.drawPicture(valley);
        canvas.translate(engine, 182);
        ink.setColor(0xff132825);
        canvas.drawRect(-25, -15, -14, -3, ink);
        canvas.drawRect(-27, -16, -13, -14, ink);
        canvas.drawRect(-14, -10, 1, -3, ink);
        canvas.drawRect(-6, -16, -2, -8, ink);
        for (int i = 0; i < 4; i++) {
            int x = -25 - i * 28;
            ink.setColor(0xff132825);
            canvas.drawCircle(x + 6, -3, 3, ink);
            canvas.drawCircle(x + 21, -3, 3, ink);
            if (i > 0) {
                canvas.drawRect(x, -13, x + 26, -3, ink);
            }
            ink.setColor(0xffffcd90);
            for (int j = 0; j < (i == 0 ? 1 : 4); j++) {
                canvas.drawRect(x + 3 + j * 6, -11, x + 6 + j * 6, -7, ink);
            }
        }
        for (int i = 0; i < 10; i++) {
            float age = (engine + 30 + i * 6) % 60;
            ink.setColor(0xfff8dfb6);
            ink.setAlpha((int) (160 - age * 2.6f));
            canvas.drawCircle(-4 - age, -18 - age * .5f, 2 + age * .14f, ink);
        }
    }
}
