package com.glencraft.android;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;

/** Crash-proof procedural AudioTrack SFX. Never throws out of public API. */
public final class AudioEngine {
    private AudioTrack track;
    private boolean ready;
    private boolean muted;
    private final int sampleRate = 22050;

    public AudioEngine() {
        try {
            int min = AudioTrack.getMinBufferSize(sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) min = sampleRate / 4;
            track = new AudioTrack(AudioManager.STREAM_MUSIC, sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(min, sampleRate / 2), AudioTrack.MODE_STREAM);
            track.play();
            ready = true;
        } catch (Throwable t) {
            ready = false;
            track = null;
        }
    }

    public void setMuted(boolean m) { muted = m; }
    public boolean isMuted() { return muted; }
    public void toggleMute() { muted = !muted; }

    public void playBreak() { playTone(180, 0.06f, 0.45f, true); }
    public void playPlace() { playTone(320, 0.05f, 0.35f, false); }
    public void playStep() { playTone(140, 0.03f, 0.18f, true); }
    public void playJump() { playTone(420, 0.07f, 0.28f, false); }

    private void playTone(float freq, float seconds, float amp, boolean noise) {
        if (!ready || muted || track == null) return;
        try {
            int n = (int) (sampleRate * seconds);
            short[] buf = new short[n];
            for (int i = 0; i < n; i++) {
                float t = i / (float) sampleRate;
                float env = 1f - (i / (float) n);
                float s;
                if (noise) {
                    s = ((float) Math.random() * 2f - 1f) * amp * env;
                    s += (float) Math.sin(2 * Math.PI * freq * t) * amp * 0.35f * env;
                } else {
                    s = (float) Math.sin(2 * Math.PI * freq * t) * amp * env;
                    s += (float) Math.sin(2 * Math.PI * freq * 1.5f * t) * amp * 0.2f * env;
                }
                buf[i] = (short) (Math.max(-1f, Math.min(1f, s)) * 32767);
            }
            track.write(buf, 0, buf.length);
        } catch (Throwable ignored) {}
    }

    public void release() {
        try {
            if (track != null) {
                track.stop();
                track.release();
            }
        } catch (Throwable ignored) {}
        track = null;
        ready = false;
    }
}
