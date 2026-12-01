package de.danoeh.antennapod.ui.screen.drawer;

import java.io.IOException;
import java.io.OutputStream;

public final class RottiMp3Encoder implements AutoCloseable {

    static {
        System.loadLibrary("rotti_mp3");
    }

    private long handle;
    private final int channels;
    private boolean finished;

    private final byte[] encoded = new byte[100000];

    public RottiMp3Encoder(int sampleRate, int channels)
            throws IOException {

        this.channels = channels;

        handle = nativeOpen(sampleRate, channels, 192);

        if (handle == 0) {
            throw new IOException("No se pudo iniciar LAME");
        }
    }

    public synchronized void encode(short[] pcm, int frames,
                                    OutputStream out)
            throws IOException {

        if (handle == 0 || finished) {
            throw new IOException("Codificador cerrado");
        }

        int size = nativeEncode(
                handle, pcm, frames, channels, encoded);

        if (size < 0) {
            throw new IOException("Error LAME: " + size);
        }

        out.write(encoded, 0, size);
    }

    public synchronized void finish(OutputStream out)
            throws IOException {

        if (handle == 0 || finished) {
            return;
        }

        int size = nativeFlush(handle, encoded);

        if (size < 0) {
            throw new IOException("Error final LAME: " + size);
        }

        out.write(encoded, 0, size);
        out.flush();
        finished = true;
    }

    @Override
    public synchronized void close() {
        if (handle != 0) {
            nativeClose(handle);
            handle = 0;
        }
    }

    private static native long nativeOpen(
            int rate, int channels, int bitrate);

    private static native int nativeEncode(
            long handle, short[] pcm, int frames,
            int channels, byte[] output);

    private static native int nativeFlush(
            long handle, byte[] output);

    private static native void nativeClose(long handle);
}
