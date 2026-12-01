package de.danoeh.antennapod.ui.screen.drawer;

import android.content.Context;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.os.SystemClock;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class RottiAudioConverter {

    public interface Progress {
        void update(int percent);
    }

    public static void convert(Context context, Uri source,
                               File output, Progress progress)
            throws Exception {

        MediaExtractor extractor = new MediaExtractor();
        MediaCodec decoder = null;
        RottiMp3Encoder encoder = null;
        boolean success = false;

        try {
            extractor.setDataSource(context, source, null);

            int track = -1;
            int count = 0;
            int russian = -1;
            int russianCount = 0;

            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat f = extractor.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);

                if (mime != null && mime.startsWith("audio/")) {
                    track = i;
                    count++;

                    String language = f.getString(MediaFormat.KEY_LANGUAGE);

                    if ("rus".equalsIgnoreCase(language)
                            || "ru".equalsIgnoreCase(language)) {
                        russian = i;
                        russianCount++;
                    }
                }
            }

            if (track < 0) {
                throw new IOException("No se encontro audio");
            }

            if (count > 1) {
                if (russianCount != 1) {
                    throw new IOException(
                            "Hay varias pistas. Usa un video con una sola pista rusa.");
                }
                track = russian;
            }

            extractor.selectTrack(track);
            MediaFormat format = extractor.getTrackFormat(track);

            long duration = format.containsKey(MediaFormat.KEY_DURATION)
                    ? format.getLong(MediaFormat.KEY_DURATION) : 0;

            decoder = MediaCodec.createDecoderByType(
                    format.getString(MediaFormat.KEY_MIME));

            decoder.configure(format, null, null, 0);
            decoder.start();

            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

            boolean inputDone = false;
            boolean outputDone = false;

            int channels = 0;
            int sampleRate = 0;
            int previousProgress = -1;

            long totalFrames = 0;
            long lastActivity = SystemClock.elapsedRealtime();

            try (FileOutputStream file = new FileOutputStream(output);
                 BufferedOutputStream out =
                         new BufferedOutputStream(file, 262144)) {

                while (!outputDone) {

                    if (Thread.currentThread().isInterrupted()) {
                        throw new InterruptedException("Conversion cancelada");
                    }

                    if (SystemClock.elapsedRealtime()
                            - lastActivity > 30000) {
                        throw new IOException("El decodificador no responde");
                    }

                    if (!inputDone) {
                        int inputIndex = decoder.dequeueInputBuffer(10000);

                        if (inputIndex >= 0) {
                            ByteBuffer input =
                                    decoder.getInputBuffer(inputIndex);

                            if (input == null) {
                                throw new IOException("Buffer no disponible");
                            }

                            input.clear();
                            int size = extractor.readSampleData(input, 0);

                            if (size < 0) {
                                decoder.queueInputBuffer(
                                        inputIndex, 0, 0, 0,
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                                inputDone = true;
                            } else {
                                decoder.queueInputBuffer(
                                        inputIndex, 0, size,
                                        extractor.getSampleTime(), 0);
                                extractor.advance();
                            }

                            lastActivity = SystemClock.elapsedRealtime();
                        }
                    }

                    int index = decoder.dequeueOutputBuffer(info, 10000);

                    if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {

                        MediaFormat pcm = decoder.getOutputFormat();

                        int newRate = pcm.getInteger(
                                MediaFormat.KEY_SAMPLE_RATE);

                        int newChannels = pcm.getInteger(
                                MediaFormat.KEY_CHANNEL_COUNT);

                        int encoding = pcm.containsKey("pcm-encoding")
                                ? pcm.getInteger("pcm-encoding")
                                : AudioFormat.ENCODING_PCM_16BIT;

                        if (encoding != AudioFormat.ENCODING_PCM_16BIT) {
                            throw new IOException("Formato PCM no compatible");
                        }

                        if (newChannels == 6) {
                            int mask = pcm.containsKey("channel-mask")
                                    ? pcm.getInteger("channel-mask") : 0;
                            // Android OUT_5POINT1 (back) and OUT_5POINT1_SIDE.
                            if (mask != 0xfc && mask != 0x63c) {
                                throw new IOException("Distribucion 5.1 no identificada");
                            }
                        } else if (newChannels != 1 && newChannels != 2) {
                            throw new IOException("Distribucion de canales no compatible");
                        }

                        if (encoder != null &&
                                (channels != newChannels
                                || sampleRate != newRate)) {
                            throw new IOException(
                                    "El formato de audio cambio durante la conversion");
                        }

                        channels = newChannels;
                        sampleRate = newRate;

                        if (encoder == null) {
                            encoder = new RottiMp3Encoder(
                                    sampleRate, channels == 6 ? 2 : channels);
                        }

                        lastActivity = SystemClock.elapsedRealtime();

                    } else if (index >= 0) {

                        try {
                            ByteBuffer pcm = decoder.getOutputBuffer(index);

                            if (info.size > 0 && pcm != null
                                    && (info.flags
                                    & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {

                                if (encoder == null) {
                                    throw new IOException(
                                            "Formato de audio desconocido");
                                }

                                pcm.position(info.offset);
                                pcm.limit(info.offset + info.size);
                                pcm.order(ByteOrder.nativeOrder());

                                int frameBytes = channels * 2;

                                if (pcm.remaining() % frameBytes != 0) {
                                    throw new IOException("PCM incompleto");
                                }

                                while (pcm.remaining() >= frameBytes) {

                                    int frames = Math.min(8192,
                                            pcm.remaining() / frameBytes);

                                    short[] samples =
                                            new short[frames * channels];

                                    for (int j = 0; j < samples.length; j++) {
                                        samples[j] = pcm.getShort();
                                    }

                                    if (channels == 6) {
                                        samples = RottiStereoMix.downmix51(samples);
                                    }
                                    encoder.encode(samples, frames, out);
                                    totalFrames += frames;
                                }

                                if (duration > 0) {
                                    int percent = (int) Math.min(99,
                                            Math.max(0,
                                            info.presentationTimeUs
                                            * 100.0 / duration));

                                    if (percent != previousProgress) {
                                        previousProgress = percent;
                                        progress.update(percent);
                                    }
                                }
                            }

                            outputDone = (info.flags
                                    & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;

                        } finally {
                            decoder.releaseOutputBuffer(index, false);
                        }

                        lastActivity = SystemClock.elapsedRealtime();
                    }
                }

                if (encoder == null || totalFrames <= 0) {
                    throw new IOException("No se obtuvo audio");
                }

                encoder.finish(out);
                out.flush();
                file.getFD().sync();
            }

            long expectedMs = totalFrames * 1000L / sampleRate;

            if (duration > 0 &&
                    Math.abs(expectedMs - duration / 1000L)
                            > Math.max(2000L, duration / 50000L)) {
                throw new IOException(
                        "La duracion decodificada no coincide");
            }

            verify(output, expectedMs);
            success = true;
            progress.update(100);

        } finally {
            if (encoder != null) encoder.close();

            if (decoder != null) {
                try { decoder.stop(); } catch (Exception ignored) {}
                decoder.release();
            }

            extractor.release();

            if (!success) output.delete();
        }
    }

    private static void verify(File file, long expectedMs)
            throws Exception {

        if (!file.isFile() || file.length() < 1000) {
            throw new IOException("MP3 vacio o incompleto");
        }

        MediaExtractor test = new MediaExtractor();

        try {
            test.setDataSource(file.getAbsolutePath());

            for (int i = 0; i < test.getTrackCount(); i++) {
                MediaFormat f = test.getTrackFormat(i);

                if ("audio/mpeg".equals(f.getString(
                        MediaFormat.KEY_MIME))
                        && f.containsKey(MediaFormat.KEY_DURATION)) {

                    long actualMs = f.getLong(
                            MediaFormat.KEY_DURATION) / 1000L;

                    if (Math.abs(actualMs - expectedMs)
                            > Math.max(2000L, expectedMs / 50L)) {
                        throw new IOException("Duracion MP3 incorrecta");
                    }

                    test.selectTrack(i);

                    decodeToEnd(test, f, expectedMs);
                    return;
                }
            }

            throw new IOException("No se pudo verificar el MP3");

        } finally {
            test.release();
        }
    }

    private static void decodeToEnd(MediaExtractor extractor, MediaFormat format,
            long expectedMs) throws Exception {
        MediaCodec codec = MediaCodec.createDecoderByType("audio/mpeg");
        try {
            codec.configure(format, null, null, 0);
            codec.start();
            boolean inDone = false;
            boolean outDone = false;
            int rate = 0;
            int channels = 0;
            long frames = 0;
            long activity = SystemClock.elapsedRealtime();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            while (!outDone) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new InterruptedIOException("Verificacion cancelada");
                }
                if (SystemClock.elapsedRealtime() - activity > 30000) {
                    throw new IOException("El MP3 no se puede decodificar completamente");
                }
                if (!inDone) {
                    int index = codec.dequeueInputBuffer(10000);
                    if (index >= 0) {
                        ByteBuffer input = codec.getInputBuffer(index);
                        if (input == null) throw new IOException("Buffer MP3 no disponible");
                        input.clear();
                        int size = extractor.readSampleData(input, 0);
                        if (size < 0) {
                            codec.queueInputBuffer(index, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inDone = true;
                        } else {
                            codec.queueInputBuffer(index, 0, size,
                                    extractor.getSampleTime(), 0);
                            extractor.advance();
                        }
                        activity = SystemClock.elapsedRealtime();
                    }
                }
                int index = codec.dequeueOutputBuffer(info, 10000);
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat pcm = codec.getOutputFormat();
                    int newRate = pcm.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    int newChannels = pcm.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    int encoding = pcm.containsKey("pcm-encoding")
                            ? pcm.getInteger("pcm-encoding") : AudioFormat.ENCODING_PCM_16BIT;
                    if (encoding != AudioFormat.ENCODING_PCM_16BIT
                            || newRate <= 0 || newChannels < 1 || newChannels > 2
                            || (rate != 0 && (rate != newRate || channels != newChannels))) {
                        throw new IOException("PCM de verificacion incompatible");
                    }
                    rate = newRate;
                    channels = newChannels;
                    activity = SystemClock.elapsedRealtime();
                } else if (index >= 0) {
                    try {
                        if (info.size > 0
                                && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            if (rate <= 0 || channels <= 0 || info.size % (2 * channels) != 0) {
                                throw new IOException("PCM MP3 incompleto");
                            }
                            frames += info.size / (2 * channels);
                        }
                        outDone = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    } finally {
                        codec.releaseOutputBuffer(index, false);
                    }
                    activity = SystemClock.elapsedRealtime();
                }
            }
            if (rate <= 0 || frames <= 0 || Math.abs(frames * 1000L / rate - expectedMs)
                    > Math.max(2000L, expectedMs / 50L)) {
                throw new IOException("Duracion del MP3 decodificado incorrecta");
            }
        } finally {
            try { codec.stop(); } catch (Exception ignored) { }
            codec.release();
        }
    }
}
