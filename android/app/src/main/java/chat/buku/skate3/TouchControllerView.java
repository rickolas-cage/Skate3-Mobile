package chat.buku.skate3;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.SparseArray;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;

import org.libsdl.app.SDLControllerManager;

import java.util.ArrayList;
import java.util.List;

/** A lightweight multitouch Xbox-style controller layered over the SDL surface. */
public final class TouchControllerView extends View {
    private static final int DPAD_UP = 0x0001;
    private static final int DPAD_DOWN = 0x0002;
    private static final int DPAD_LEFT = 0x0004;
    private static final int DPAD_RIGHT = 0x0008;
    private static final int START = 0x0010;
    private static final int BACK = 0x0020;
    private static final int L3 = 0x0040;
    private static final int R3 = 0x0080;
    private static final int LB = 0x0100;
    private static final int RB = 0x0200;
    private static final int A = 0x1000;
    private static final int B = 0x2000;
    private static final int X = 0x4000;
    private static final int Y = 0x8000;
    private static final String PREFS = "skate3_touch_controller";
    private static final String PREF_VISIBLE = "visible";

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Control> controls = new ArrayList<>();
    private final SparseArray<Control> pointers = new SparseArray<>();
    private final SharedPreferences preferences;
    private boolean controlsVisible;
    private RectF toggle = new RectF();
    private RectF toggleHit = new RectF();
    private int togglePointerId = MotionEvent.INVALID_POINTER_ID;
    private float lastWidth;
    private float lastHeight;
    private int safeLeft;
    private int safeTop;
    private int safeRight;
    private int safeBottom;

    private Stick leftStick;
    private Stick rightStick;
    private Trigger leftTrigger;
    private Trigger rightTrigger;

    public TouchControllerView(Context context) {
        super(context);
        setWillNotDraw(false);
        setFocusable(false);
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(dp(2));
        label.setColor(Color.WHITE);
        label.setTextAlign(Paint.Align.CENTER);
        label.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        controlsVisible = preferences.contains(PREF_VISIBLE)
            ? preferences.getBoolean(PREF_VISIBLE, true)
            : !hasPhysicalController();
    }

    public void clearInput() {
        for (Control control : controls) control.release();
        pointers.clear();
        togglePointerId = MotionEvent.INVALID_POINTER_ID;
        sendState();
        invalidate();
    }

    public void disconnect() {
        for (Control control : controls) control.release();
        pointers.clear();
        togglePointerId = MotionEvent.INVALID_POINTER_ID;
        TouchControllerBridge.trySetState(-1, 0, 0, 0, 0, 0, 0);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        requestApplyInsets();
        sendState();
    }

    @Override
    protected void onDetachedFromWindow() {
        disconnect();
        super.onDetachedFromWindow();
    }

    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (!hasWindowFocus) clearInput();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility != VISIBLE) clearInput();
    }

    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        Insets safe = insets.getInsets(
            WindowInsets.Type.displayCutout() | WindowInsets.Type.navigationBars());
        if (safe.left != safeLeft || safe.top != safeTop ||
            safe.right != safeRight || safe.bottom != safeBottom) {
            safeLeft = safe.left;
            safeTop = safe.top;
            safeRight = safe.right;
            safeBottom = safe.bottom;
            if (lastWidth > 0 && lastHeight > 0) buildControls(lastWidth, lastHeight);
        }
        return super.onApplyWindowInsets(insets);
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        buildControls(width, height);
    }

    private void buildControls(float totalWidth, float totalHeight) {
        lastWidth = totalWidth;
        lastHeight = totalHeight;
        for (Control control : controls) control.release();
        pointers.clear();
        togglePointerId = MotionEvent.INVALID_POINTER_ID;
        controls.clear();

        float left = safeLeft;
        float top = safeTop;
        float width = Math.max(1f, totalWidth - safeLeft - safeRight);
        float height = Math.max(1f, totalHeight - safeTop - safeBottom);
        float unit = Math.min(width / 16f, height / 9f);
        float stickRadius = unit * 0.78f;
        float buttonRadius = unit * 0.38f;

        leftStick = new Stick("L", left + width * .16f, top + height * .73f, stickRadius, true);
        rightStick = new Stick("R", left + width * .67f, top + height * .77f, stickRadius, false);
        controls.add(leftStick);
        controls.add(rightStick);

        float dpadX = left + width * .32f;
        float dpadY = top + height * .72f;
        controls.add(new Dpad(dpadX, dpadY, unit * .98f));

        float faceX = left + width * .85f;
        float faceY = top + height * .68f;
        controls.add(new ButtonControl("A", faceX, faceY + unit * .68f, buttonRadius, A));
        controls.add(new ButtonControl("B", faceX + unit * .68f, faceY, buttonRadius, B));
        controls.add(new ButtonControl("X", faceX - unit * .68f, faceY, buttonRadius, X));
        controls.add(new ButtonControl("Y", faceX, faceY - unit * .68f, buttonRadius, Y));

        float shoulderW = unit * 1.25f;
        float shoulderH = Math.max(dp(26), unit * .55f);
        float shoulderY = Math.max(top + shoulderH * .5f + dp(6), top + height * .10f);
        float ltX = Math.max(left + shoulderW * .5f + dp(6), left + width * .07f);
        float rtX = Math.min(left + width - shoulderW * .5f - dp(6), left + width * .93f);
        float lbX = Math.max(ltX + shoulderW + dp(8), left + width * .20f);
        float rbX = Math.min(rtX - shoulderW - dp(8), left + width * .80f);
        leftTrigger = new Trigger("LT", ltX, shoulderY, shoulderW, shoulderH, true);
        rightTrigger = new Trigger("RT", rtX, shoulderY, shoulderW, shoulderH, false);
        controls.add(leftTrigger);
        controls.add(new RectButton("LB", lbX, shoulderY, shoulderW, shoulderH, LB));
        controls.add(new RectButton("RB", rbX, shoulderY, shoulderW, shoulderH, RB));
        controls.add(rightTrigger);

        float centerBtnH = Math.max(dp(24), unit * .45f);
        float centerBtnY = Math.min(top + height - centerBtnH * .5f - dp(6), top + height * .79f);
        controls.add(new RectButton("BACK", left + width * .44f, centerBtnY,
                                    unit * .88f, centerBtnH, BACK));
        controls.add(new RectButton("START", left + width * .55f, centerBtnY,
                                    unit * .98f, centerBtnH, START));

        float l3Radius = buttonRadius * .82f;
        float l3X = Math.max(left + l3Radius + dp(6), left + width * .07f);
        controls.add(new ButtonControl("L3", l3X, top + height * .48f, l3Radius, L3));
        controls.add(new ButtonControl("R3", left + width * .73f, top + height * .48f,
                                       l3Radius, R3));

        float toggleWidth = Math.max(dp(controlsVisible ? 54 : 62),
                                     controlsVisible ? unit * 1.15f : unit * 1.45f);
        float toggleHeight = Math.max(dp(26), unit * .48f);
        float toggleTop = Math.max(top + dp(6), top + height * .035f);
        float toggleCenterX = left + width * .5f;
        toggle.set(toggleCenterX - toggleWidth * .5f, toggleTop,
                   toggleCenterX + toggleWidth * .5f, toggleTop + toggleHeight);
        float hitPad = dp(8);
        toggleHit.set(toggle.left - hitPad, Math.max(0f, toggle.top - hitPad),
                      toggle.right + hitPad, Math.min(totalHeight, toggle.bottom + hitPad));
        sendState();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        drawToggle(canvas);
        if (!controlsVisible) return;
        for (Control control : controls) control.draw(canvas);
    }

    private void drawToggle(Canvas canvas) {
        fill.setColor(Color.argb(175, 15, 15, 18));
        stroke.setColor(Color.argb(220, 255, 112, 28));
        canvas.drawRoundRect(toggle, dp(9), dp(9), fill);
        canvas.drawRoundRect(toggle, dp(9), dp(9), stroke);
        String text = controlsVisible ? "HIDE" : "TOUCH";
        drawFittedLabel(canvas, text, toggle.centerX(), toggle.centerY(),
                        dp(11), toggle.width() - dp(10), toggle.height() - dp(6));
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        int index = event.getActionIndex();
        int pointerId = event.getPointerId(index);
        float x = event.getX(index);
        float y = event.getY(index);

        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            if (toggleHit.contains(x, y)) {
                togglePointerId = pointerId;
                setControlsVisible(!controlsVisible);
                performClick();
                return true;
            }
            if (!controlsVisible) return false;
            for (int i = controls.size() - 1; i >= 0; --i) {
                Control control = controls.get(i);
                if (!control.inUse && control.contains(x, y)) {
                    pointers.put(pointerId, control);
                    control.press(x, y);
                    sendState();
                    invalidate();
                    return true;
                }
            }
            return false;
        }

        if (action == MotionEvent.ACTION_MOVE) {
            boolean handled = false;
            for (int i = 0; i < event.getPointerCount(); ++i) {
                int id = event.getPointerId(i);
                if (id == togglePointerId) {
                    handled = true;
                    continue;
                }
                Control control = pointers.get(id);
                if (control != null) {
                    control.move(event.getX(i), event.getY(i));
                    handled = true;
                }
            }
            if (handled) {
                sendState();
                invalidate();
            }
            return handled;
        }

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) {
            if (pointerId == togglePointerId) {
                togglePointerId = MotionEvent.INVALID_POINTER_ID;
                return true;
            }
            Control control = pointers.get(pointerId);
            if (control == null) return false;
            control.release();
            pointers.remove(pointerId);
            sendState();
            invalidate();
            return true;
        }

        if (action == MotionEvent.ACTION_CANCEL) {
            clearInput();
            return true;
        }
        return false;
    }

    private void setControlsVisible(boolean visible) {
        controlsVisible = visible;
        preferences.edit().putBoolean(PREF_VISIBLE, visible).apply();
        int activeTogglePointer = togglePointerId;
        if (lastWidth > 0 && lastHeight > 0) buildControls(lastWidth, lastHeight);
        togglePointerId = activeTogglePointer;
        sendState();
        invalidate();
    }

    private void sendState() {
        if (!controlsVisible) {
            TouchControllerBridge.trySetState(-1, 0, 0, 0, 0, 0, 0);
            return;
        }
        int buttons = 0;
        for (Control control : controls) buttons |= control.buttons();
        TouchControllerBridge.trySetState(
            buttons,
            leftStick == null ? 0 : leftStick.xValue,
            leftStick == null ? 0 : leftStick.yValue,
            rightStick == null ? 0 : rightStick.xValue,
            rightStick == null ? 0 : rightStick.yValue,
            leftTrigger != null && leftTrigger.inUse ? 1 : 0,
            rightTrigger != null && rightTrigger.inUse ? 1 : 0);
    }

    private boolean hasPhysicalController() {
        for (int deviceId : InputDevice.getDeviceIds()) {
            if (SDLControllerManager.isDeviceSDLJoystick(deviceId)) return true;
        }
        return false;
    }

    private abstract class Control {
        boolean inUse;
        abstract boolean contains(float x, float y);
        void press(float x, float y) { inUse = true; move(x, y); }
        void move(float x, float y) {}
        void release() { inUse = false; }
        int buttons() { return 0; }
        abstract void draw(Canvas canvas);
    }

    private final class ButtonControl extends Control {
        final String text;
        final float x;
        final float y;
        final float radius;
        final int mask;
        ButtonControl(String text, float x, float y, float radius, int mask) {
            this.text = text; this.x = x; this.y = y; this.radius = radius; this.mask = mask;
        }
        boolean contains(float px, float py) {
            float dx = px - x, dy = py - y;
            return dx * dx + dy * dy <= radius * radius * 1.35f;
        }
        int buttons() { return inUse ? mask : 0; }
        void draw(Canvas canvas) {
            drawCircle(canvas, x, y, radius, inUse);
            drawFittedLabel(canvas, text, x, y, radius * .72f, radius * 1.55f, radius * 1.3f);
        }
    }

    private class RectButton extends Control {
        final String text;
        final RectF bounds;
        final int mask;
        RectButton(String text, float x, float y, float width, float height, int mask) {
            this.text = text;
            this.bounds = new RectF(x - width / 2, y - height / 2,
                                    x + width / 2, y + height / 2);
            this.mask = mask;
        }
        boolean contains(float x, float y) { return bounds.contains(x, y); }
        int buttons() { return inUse ? mask : 0; }
        void draw(Canvas canvas) {
            fill.setColor(inUse ? Color.argb(190, 255, 112, 28) : Color.argb(105, 12, 12, 15));
            stroke.setColor(Color.argb(205, 255, 255, 255));
            canvas.drawRoundRect(bounds, dp(10), dp(10), fill);
            canvas.drawRoundRect(bounds, dp(10), dp(10), stroke);
            drawFittedLabel(canvas, text, bounds.centerX(), bounds.centerY(),
                            dp(11), bounds.width() - dp(8), bounds.height() - dp(6));
        }
    }

    private final class Trigger extends RectButton {
        Trigger(String text, float x, float y, float width, float height, boolean left) {
            super(text, x, y, width, height, 0);
        }
    }

    private final class Stick extends Control {
        final String text;
        final float centerX;
        final float centerY;
        final float radius;
        final boolean left;
        float xValue;
        float yValue;
        Stick(String text, float x, float y, float radius, boolean left) {
            this.text = text; this.centerX = x; this.centerY = y;
            this.radius = radius; this.left = left;
        }
        boolean contains(float x, float y) {
            float dx = x - centerX, dy = y - centerY;
            return dx * dx + dy * dy <= radius * radius * 1.55f;
        }
        void move(float x, float y) {
            float dx = (x - centerX) / radius;
            float dy = (y - centerY) / radius;
            float length = (float) Math.sqrt(dx * dx + dy * dy);
            if (length > 1) { dx /= length; dy /= length; }
            float deadzone = .08f;
            xValue = Math.abs(dx) < deadzone ? 0 : dx;
            yValue = Math.abs(dy) < deadzone ? 0 : -dy;
        }
        void release() { super.release(); xValue = 0; yValue = 0; }
        void draw(Canvas canvas) {
            drawCircle(canvas, centerX, centerY, radius, false);
            float knobX = centerX + xValue * radius * .58f;
            float knobY = centerY - yValue * radius * .58f;
            drawCircle(canvas, knobX, knobY, radius * .43f, inUse);
            drawFittedLabel(canvas, text, knobX, knobY,
                            radius * .34f, radius * .72f, radius * .72f);
        }
    }

    private final class Dpad extends Control {
        final float centerX;
        final float centerY;
        final float radius;
        int mask;
        Dpad(float x, float y, float radius) { centerX = x; centerY = y; this.radius = radius; }
        boolean contains(float x, float y) {
            return Math.abs(x - centerX) <= radius && Math.abs(y - centerY) <= radius;
        }
        void move(float x, float y) {
            float dx = x - centerX, dy = y - centerY;
            float threshold = radius * .20f;
            mask = 0;
            if (dx < -threshold) mask |= DPAD_LEFT;
            if (dx > threshold) mask |= DPAD_RIGHT;
            if (dy < -threshold) mask |= DPAD_UP;
            if (dy > threshold) mask |= DPAD_DOWN;
        }
        void release() { super.release(); mask = 0; }
        int buttons() { return inUse ? mask : 0; }
        void draw(Canvas canvas) {
            float arm = radius * .36f;
            float corner = dp(6);
            int idleColor = Color.argb(105, 12, 12, 15);
            int activeColor = Color.argb(190, 255, 112, 28);
            RectF vertical = new RectF(centerX - arm, centerY - radius,
                                       centerX + arm, centerY + radius);
            RectF horizontal = new RectF(centerX - radius, centerY - arm,
                                         centerX + radius, centerY + arm);
            fill.setColor(idleColor);
            canvas.drawRoundRect(vertical, corner, corner, fill);
            canvas.drawRoundRect(horizontal, corner, corner, fill);

            if (inUse && mask != 0) {
                fill.setColor(activeColor);
                if ((mask & DPAD_UP) != 0) {
                    canvas.drawRoundRect(new RectF(centerX - arm, centerY - radius,
                                                   centerX + arm, centerY - arm * .2f),
                                         corner, corner, fill);
                }
                if ((mask & DPAD_DOWN) != 0) {
                    canvas.drawRoundRect(new RectF(centerX - arm, centerY + arm * .2f,
                                                   centerX + arm, centerY + radius),
                                         corner, corner, fill);
                }
                if ((mask & DPAD_LEFT) != 0) {
                    canvas.drawRoundRect(new RectF(centerX - radius, centerY - arm,
                                                   centerX - arm * .2f, centerY + arm),
                                         corner, corner, fill);
                }
                if ((mask & DPAD_RIGHT) != 0) {
                    canvas.drawRoundRect(new RectF(centerX + arm * .2f, centerY - arm,
                                                   centerX + radius, centerY + arm),
                                         corner, corner, fill);
                }
            }

            stroke.setColor(Color.argb(205, 255, 255, 255));
            canvas.drawRoundRect(vertical, corner, corner, stroke);
            canvas.drawRoundRect(horizontal, corner, corner, stroke);
        }
    }

    private void drawCircle(Canvas canvas, float x, float y, float radius, boolean pressed) {
        fill.setColor(pressed ? Color.argb(190, 255, 112, 28) : Color.argb(105, 12, 12, 15));
        stroke.setColor(Color.argb(205, 255, 255, 255));
        canvas.drawCircle(x, y, radius, fill);
        canvas.drawCircle(x, y, radius, stroke);
    }

    private void drawFittedLabel(Canvas canvas, String text, float x, float y,
                                 float preferredSize, float maxWidth, float maxHeight) {
        float size = Math.max(dp(6), preferredSize);
        if (maxHeight > 0 && size > maxHeight * .78f) size = maxHeight * .78f;
        label.setTextSize(size);
        float measured = label.measureText(text);
        if (maxWidth > 0 && measured > maxWidth && measured > 0) {
            size *= maxWidth / measured;
            label.setTextSize(Math.max(dp(5), size));
        }
        Paint.FontMetrics metrics = label.getFontMetrics();
        canvas.drawText(text, x, y - (metrics.ascent + metrics.descent) / 2, label);
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
