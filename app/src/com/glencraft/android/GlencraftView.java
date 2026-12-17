package com.glencraft.android;

import android.content.Context;
import android.opengl.GLSurfaceView;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

/** GLSurfaceView with gamepad / TV controller support. */
public final class GlencraftView extends GLSurfaceView {
    private final GameState state;
    private final GameRenderer renderer;

    public GlencraftView(Context ctx, GameState state) {
        super(ctx);
        this.state = state;
        setEGLContextClientVersion(2);
        setPreserveEGLContextOnPause(true);
        renderer = new GameRenderer(state);
        setRenderer(renderer);
        setRenderMode(RENDERMODE_CONTINUOUSLY);
        setFocusable(true);
        setFocusableInTouchMode(true);
    }

    public GameRenderer getGameRenderer() { return renderer; }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        if ((event.getSource() & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                && event.getAction() == MotionEvent.ACTION_MOVE) {
            float lx = axis(event, MotionEvent.AXIS_X);
            float ly = axis(event, MotionEvent.AXIS_Y);
            float rx = axis(event, MotionEvent.AXIS_Z);
            if (Math.abs(rx) < 0.05f) rx = axis(event, MotionEvent.AXIS_RX);
            float ry = axis(event, MotionEvent.AXIS_RZ);
            if (Math.abs(ry) < 0.05f) ry = axis(event, MotionEvent.AXIS_RY);
            state.stickX = dead(lx);
            state.stickY = -dead(ly);
            state.lookDX += dead(rx) * 10f;
            state.lookDY += dead(ry) * 10f;
            float lt = event.getAxisValue(MotionEvent.AXIS_LTRIGGER);
            float rt = event.getAxisValue(MotionEvent.AXIS_RTRIGGER);
            if (lt > 0.6f) state.requestBreak = true;
            if (rt > 0.6f) state.requestPlace = true;
            return true;
        }
        return super.onGenericMotionEvent(event);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_W: state.stickY = 1; return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_S: state.stickY = -1; return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_A: state.stickX = -1; return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_D: state.stickX = 1; return true;
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_SPACE: state.jumpPressed = true; return true;
            case KeyEvent.KEYCODE_BUTTON_X:
            case KeyEvent.KEYCODE_BUTTON_L1: state.requestBreak = true; return true;
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_BUTTON_R1: state.requestPlace = true; return true;
            case KeyEvent.KEYCODE_BUTTON_Y: state.requestFlyToggle = true; return true;
            case KeyEvent.KEYCODE_BUTTON_L2: state.requestBreak = true; return true;
            case KeyEvent.KEYCODE_BUTTON_R2: state.requestPlace = true; return true;
            case KeyEvent.KEYCODE_BUTTON_THUMBL:
            case KeyEvent.KEYCODE_Q:
                if (state.player != null) state.player.hotbarNext(-1);
                return true;
            case KeyEvent.KEYCODE_BUTTON_THUMBR:
            case KeyEvent.KEYCODE_E:
                if (state.player != null) state.player.hotbarNext(1);
                return true;
            default: return super.onKeyDown(keyCode, event);
        }
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_W:
            case KeyEvent.KEYCODE_S: state.stickY = 0; return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_A:
            case KeyEvent.KEYCODE_D: state.stickX = 0; return true;
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_SPACE: state.jumpPressed = false; return true;
            default: return super.onKeyUp(keyCode, event);
        }
    }

    private static float axis(MotionEvent e, int axis) {
        return e.getAxisValue(axis);
    }

    private static float dead(float v) {
        return Math.abs(v) < 0.18f ? 0f : v;
    }
}
