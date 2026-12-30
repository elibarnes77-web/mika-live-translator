// SPDX-License-Identifier: GPL-3.0-or-later
package io.lumavoice.soft;

import java.io.File;
import java.io.IOException;

/**
 * Speech adapter for files imported from Pocket Dungeons.
 * Call generate off the UI thread. PCM is signed 16-bit little-endian, one channel at 24,000 Hz.
 */
public final class LocalSynth implements AutoCloseable {
    public interface Sink {
        boolean active();
        boolean write(byte[] pcm);
    }
    public static final int SAMPLE_RATE = 24000;
    private final File voiceDir;
    private volatile boolean closed;
    private Speech engine;

    public LocalSynth(File voiceDir) {
        this.voiceDir = voiceDir;
    }

    public static void loadNative(String absolutePath) {
        Speech.loadNative(absolutePath);
    }

    private File prepare() throws IOException {
        if (!voiceDir.isDirectory()) throw new IOException("Mika's voice files are missing.");
        return voiceDir;
    }

    /** Marks the next generated chunk as the first of a new reading (short first chunk). */
    public void beginReading() { Speech.resetFirstChunk(); }

    /** Loads pronunciation data and the model without speaking, so the first reading starts sooner. */
    public void warmUp() throws Exception {
        if (closed) return;
        synchronized (Speech.class) {
            if (!closed && engine == null) engine = new Speech(prepare());
        }
    }

    public void generate(String text, boolean jasmine, float speed, float pitch, Sink sink) throws Exception {
        if (closed || text == null || text.trim().isEmpty() || !sink.active()) return;
        if (!(speed > 0f) || !(pitch > 0f)) throw new IllegalArgumentException("Rate and pitch must be positive multipliers.");
        synchronized (Speech.class) {
            if (closed || !sink.active()) return;
            if (engine == null) engine = new Speech(prepare());
            final boolean[] delivered = {false}, continueReading = {true};
            engine.speak(text, speed, pitch, jasmine, new Speech.Sink() {
                public boolean active() { return !closed && continueReading[0] && sink.active(); }
                public boolean write(byte[] pcm) {
                    if (!active()) return false;
                    delivered[0] = true;
                    continueReading[0] = sink.write(pcm);
                    return continueReading[0];
                }
            });
            if (!closed && delivered[0] && continueReading[0] && sink.active())
                sink.write(new byte[Speech.pauseBytes(jasmine, speed)]);
        }
    }

    @Override public void close() {
        closed = true;
        synchronized (Speech.class) {
            if (engine != null) {
                try { engine.close(); } catch (Exception ignored) {}
                engine = null;
            }
        }
    }
}
