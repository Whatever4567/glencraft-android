package com.glencraft.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

/** Canvas HUD: stick, look, JUMP/FLY/BREAK/PLACE, hotbar, FPS, SOUND, UPDATE. */
public final class HudOverlay extends View {
    private final GameState state;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tmp = new RectF();

    private float stickCX, stickCY, stickR;
    private int stickPointer = -1;
    private int lookPointer = -1;
    private float lastLookX, lastLookY;

    // Hit regions (screen px)
    public RectF btnJump = new RectF();
    public RectF btnFly = new RectF();
    public RectF btnBreak = new RectF();
    public RectF btnPlace = new RectF();
    public RectF btnSound = new RectF();
    public RectF btnUpdate = new RectF();
    public RectF[] hotbarSlots = new RectF[8];

    public interface UpdateClickListener { void onUpdateClicked(); }
    private UpdateClickListener updateListener;

    public HudOverlay(Context ctx, GameState state) {
        super(ctx);
        this.state = state;
        setClickable(true);
        setFocusable(true);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setColor(0xFFFFFFFF);
        for (int i = 0; i < 8; i++) hotbarSlots[i] = new RectF();
    }

    public void setUpdateClickListener(UpdateClickListener l) { updateListener = l; }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        float s = Math.min(w, h);
        stickR = s * 0.14f;
        stickCX = stickR + w * 0.04f;
        stickCY = h - stickR - h * 0.06f;

        float bw = s * 0.13f, bh = s * 0.09f;
        float right = w - w * 0.03f;
        float bottom = h - h * 0.05f;
        btnPlace.set(right - bw, bottom - bh, right, bottom);
        btnBreak.set(right - bw * 2.15f, bottom - bh, right - bw * 1.15f, bottom);
        btnJump.set(right - bw, bottom - bh * 2.25f, right, bottom - bh * 1.25f);
        btnFly.set(right - bw * 2.15f, bottom - bh * 2.25f, right - bw * 1.15f, bottom - bh * 1.25f);

        float topBtnW = s * 0.12f, topBtnH = s * 0.055f;
        btnSound.set(w - topBtnW * 2.2f - w * 0.03f, h * 0.03f, w - topBtnW * 1.2f - w * 0.03f, h * 0.03f + topBtnH);
        btnUpdate.set(w - topBtnW - w * 0.02f, h * 0.03f, w - w * 0.02f, h * 0.03f + topBtnH);

        float slot = s * 0.075f;
        float gap = slot * 0.12f;
        float total = 8 * slot + 7 * gap;
        float hx = (w - total) * 0.5f;
        float hy = h - slot - h * 0.025f;
        for (int i = 0; i < 8; i++) {
            float x = hx + i * (slot + gap);
            hotbarSlots[i].set(x, hy, x + slot, hy + slot);
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        // Crosshair
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.5f);
        paint.setColor(0xE0FFFFFF);
        float cx = w * 0.5f, cy = h * 0.5f, cr = Math.min(w, h) * 0.012f;
        c.drawLine(cx - cr * 2, cy, cx + cr * 2, cy, paint);
        c.drawLine(cx, cy - cr * 2, cx, cy + cr * 2, paint);

        // Virtual stick base
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x55FFFFFF);
        c.drawCircle(stickCX, stickCY, stickR, paint);
        paint.setColor(0xAAFFFFFF);
        float kx = stickCX + state.stickX * stickR * 0.55f;
        float ky = stickCY - state.stickY * stickR * 0.55f;
        c.drawCircle(kx, ky, stickR * 0.38f, paint);

        drawBtn(c, btnJump, "JUMP", state.jumpPressed);
        drawBtn(c, btnFly, state.player != null && state.player.flying ? "FLY ON" : "FLY", state.player != null && state.player.flying);
        drawBtn(c, btnBreak, "BREAK", false);
        drawBtn(c, btnPlace, "PLACE", false);
        drawBtn(c, btnSound, state.audio != null && state.audio.isMuted() ? "MUTED" : "SOUND", false);
        drawBtn(c, btnUpdate, "UPDATE", false);

        // Hotbar
        if (state.player != null) {
            for (int i = 0; i < 8; i++) {
                RectF r = hotbarSlots[i];
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(i == state.player.hotbarSlot ? 0xCCFFFFFF : 0x66000000);
                c.drawRoundRect(r, 8, 8, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(i == state.player.hotbarSlot ? 4f : 2f);
                paint.setColor(i == state.player.hotbarSlot ? 0xFFFFE082 : 0x99FFFFFF);
                c.drawRoundRect(r, 8, 8, paint);
                // Block colour chip
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(blockColor(state.player.hotbar[i]));
                float m = r.width() * 0.22f;
                tmp.set(r.left + m, r.top + m, r.right - m, r.bottom - m);
                c.drawRoundRect(tmp, 6, 6, paint);
            }
        }

        // FPS / coords / pack
        text.setTextSize(Math.min(w, h) * 0.035f);
        text.setShadowLayer(3, 1, 1, 0xFF000000);
        String line = "FPS " + state.fps;
        if (state.player != null) {
            line += String.format("  %.0f %.0f %.0f", state.player.x, state.player.y, state.player.z);
        }
        if (state.packVersion != null && state.packVersion.length() > 0) {
            line += "  pack " + state.packVersion;
        }
        c.drawText(line, w * 0.03f, h * 0.06f, text);
        invalidate(); // continuous HUD refresh
    }

    private void drawBtn(Canvas c, RectF r, String label, boolean on) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(on ? 0xCC81C784 : 0x99000000);
        c.drawRoundRect(r, 14, 14, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f);
        paint.setColor(0xCCFFFFFF);
        c.drawRoundRect(r, 14, 14, paint);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(r.height() * 0.38f);
        c.drawText(label, r.centerX(), r.centerY() + text.getTextSize() * 0.35f, text);
        text.setTextAlign(Paint.Align.LEFT);
    }

    private static int blockColor(byte id) {
        switch (id) {
            case Blocks.GRASS: return 0xFF4CAF50;
            case Blocks.DIRT: return 0xFF795548;
            case Blocks.STONE: return 0xFF9E9E9E;
            case Blocks.BRICK: return 0xFFC62828;
            case Blocks.WOOD: return 0xFF6D4C41;
            case Blocks.LEAVES: return 0xFF2E7D32;
            case Blocks.CRYSTAL: return 0xFFAB47BC;
            case Blocks.SAND: return 0xFFF5DEB3;
            case Blocks.SNOW: return 0xFFF5F5F5;
            case Blocks.WATER: return 0xFF1976D2;
            default: return 0xFF607D8B;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        int idx = e.getActionIndex();
        int pid = e.getPointerId(idx);
        float x = e.getX(idx), y = e.getY(idx);

        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                if (hit(btnUpdate, x, y)) {
                    if (updateListener != null) updateListener.onUpdateClicked();
                    return true;
                }
                if (hit(btnSound, x, y)) { state.requestMuteToggle = true; return true; }
                if (hit(btnJump, x, y)) { state.jumpPressed = true; return true; }
                if (hit(btnFly, x, y)) { state.requestFlyToggle = true; return true; }
                if (hit(btnBreak, x, y)) { state.requestBreak = true; return true; }
                if (hit(btnPlace, x, y)) { state.requestPlace = true; return true; }
                for (int i = 0; i < 8; i++) {
                    if (hit(hotbarSlots[i], x, y) && state.player != null) {
                        state.player.hotbarSlot = i;
                        return true;
                    }
                }
                float dx = x - stickCX, dy = y - stickCY;
                if (dx * dx + dy * dy <= stickR * stickR * 2.2f) {
                    stickPointer = pid;
                    updateStick(x, y);
                    return true;
                }
                // Look drag anywhere else on right half preferentially
                lookPointer = pid;
                lastLookX = x;
                lastLookY = y;
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                for (int i = 0; i < e.getPointerCount(); i++) {
                    int id = e.getPointerId(i);
                    float px = e.getX(i), py = e.getY(i);
                    if (id == stickPointer) updateStick(px, py);
                    else if (id == lookPointer) {
                        state.lookDX += (px - lastLookX);
                        state.lookDY += (py - lastLookY);
                        lastLookX = px;
                        lastLookY = py;
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_CANCEL: {
                if (pid == stickPointer) {
                    stickPointer = -1;
                    state.stickX = 0;
                    state.stickY = 0;
                }
                if (pid == lookPointer) lookPointer = -1;
                state.jumpPressed = false;
                return true;
            }
        }
        return super.onTouchEvent(e);
    }

    private void updateStick(float x, float y) {
        float dx = (x - stickCX) / stickR;
        float dy = (stickCY - y) / stickR;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len > 1f) { dx /= len; dy /= len; }
        state.stickX = dx;
        state.stickY = dy;
    }

    private static boolean hit(RectF r, float x, float y) {
        return r.contains(x, y);
    }
}
