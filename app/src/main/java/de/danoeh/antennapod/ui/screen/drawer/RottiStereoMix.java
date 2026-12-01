package de.danoeh.antennapod.ui.screen.drawer;

final class RottiStereoMix {
    private RottiStereoMix() { }
    static short[] downmix51(short[] pcm) {
        if (pcm.length % 6 != 0) throw new IllegalArgumentException("Incomplete 5.1 frames");
        short[] stereo = new short[pcm.length / 3];
        for (int i = 0, j = 0; i < pcm.length; i += 6) {
            // FL FR FC LFE BL/SL BR/SR: prioritize dialogue, prevent clipping.
            double common = 0.707 * pcm[i + 2] + 0.25 * pcm[i + 3];
            stereo[j++] = sample((pcm[i] + common + 0.707 * pcm[i + 4]) / 2.664);
            stereo[j++] = sample((pcm[i + 1] + common + 0.707 * pcm[i + 5]) / 2.664);
        }
        return stereo;
    }
    private static short sample(double value) {
        return (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(value)));
    }
}
