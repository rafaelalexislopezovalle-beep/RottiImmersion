#include <jni.h>
#include <stdint.h>
#include "lame.h"

#define JNI_METHOD(name) Java_de_danoeh_antennapod_ui_screen_drawer_RottiMp3Encoder_##name

JNIEXPORT jlong JNICALL JNI_METHOD(nativeOpen)(
        JNIEnv *env, jclass cls,
        jint rate, jint channels, jint bitrate) {

    if (rate < 8000 || rate > 192000 ||
        (channels != 1 && channels != 2)) {
        return 0;
    }

    lame_t encoder = lame_init();
    if (!encoder) return 0;

    lame_set_in_samplerate(encoder, rate);
    lame_set_num_channels(encoder, channels);
    lame_set_brate(encoder, bitrate);
    lame_set_quality(encoder, 2);
    lame_set_VBR(encoder, vbr_off);
    lame_set_bWriteVbrTag(encoder, 0);

    lame_set_mode(encoder,
        channels == 1 ? MONO : JOINT_STEREO);

    if (lame_init_params(encoder) < 0) {
        lame_close(encoder);
        return 0;
    }

    return (jlong)(intptr_t)encoder;
}

JNIEXPORT jint JNICALL JNI_METHOD(nativeEncode)(
        JNIEnv *env, jclass cls,
        jlong handle, jshortArray pcm,
        jint frames, jint channels, jbyteArray output) {

    if (!handle || !pcm || !output ||
        frames <= 0 || frames > 65536 ||
        (channels != 1 && channels != 2)) return -1;

    if ((*env)->GetArrayLength(env, pcm) <
        frames * channels) return -2;

    int capacity = (*env)->GetArrayLength(env, output);

    if (capacity < frames * 1.25 + 7200) return -3;

    jshort *samples =
        (*env)->GetShortArrayElements(env, pcm, NULL);

    if (!samples) return -4;

    jbyte *bytes =
        (*env)->GetByteArrayElements(env, output, NULL);

    if (!bytes) {
        (*env)->ReleaseShortArrayElements(
            env, pcm, samples, JNI_ABORT);
        return -4;
    }

    lame_t encoder = (lame_t)(intptr_t)handle;

    int result;

    if (channels == 2) {
        result = lame_encode_buffer_interleaved(
            encoder, samples, frames,
            (unsigned char *)bytes, capacity);
    } else {
        result = lame_encode_buffer(
            encoder, samples, samples, frames,
            (unsigned char *)bytes, capacity);
    }

    (*env)->ReleaseShortArrayElements(
        env, pcm, samples, JNI_ABORT);

    (*env)->ReleaseByteArrayElements(
        env, output, bytes, 0);

    return result;
}

JNIEXPORT jint JNICALL JNI_METHOD(nativeFlush)(
        JNIEnv *env, jclass cls,
        jlong handle, jbyteArray output) {

    if (!handle || !output) return -1;

    int capacity = (*env)->GetArrayLength(env, output);
    if (capacity < 7200) return -2;

    jbyte *bytes =
        (*env)->GetByteArrayElements(env, output, NULL);

    if (!bytes) return -3;

    int result = lame_encode_flush(
        (lame_t)(intptr_t)handle,
        (unsigned char *)bytes, capacity);

    (*env)->ReleaseByteArrayElements(
        env, output, bytes, 0);

    return result;
}

JNIEXPORT void JNICALL JNI_METHOD(nativeClose)(
        JNIEnv *env, jclass cls, jlong handle) {

    if (handle) lame_close((lame_t)(intptr_t)handle);
}
