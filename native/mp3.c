#include <jni.h>
#include <stdint.h>
#include <lame.h>

JNIEXPORT jlong JNICALL Java_dev_sodam_android_Mp3Encoder_create(
        JNIEnv *env, jobject self, jint sample_rate, jint channels) {
    if (sample_rate < 8000 || sample_rate > 192000 || (channels != 1 && channels != 2)) return 0;
    lame_t encoder = lame_init();
    if (!encoder) return 0;
    if (lame_set_num_channels(encoder, channels) < 0 ||
        lame_set_in_samplerate(encoder, sample_rate) < 0 ||
        lame_set_out_samplerate(encoder, sample_rate == 48000 ? 48000 : 44100) < 0 ||
        lame_set_mode(encoder, channels == 1 ? MONO : JOINT_STEREO) < 0 ||
        lame_set_brate(encoder, channels == 1 ? 128 : 192) < 0 ||
        lame_set_quality(encoder, 3) < 0 || lame_set_bWriteVbrTag(encoder, 0) < 0 ||
        lame_init_params(encoder) < 0) {
        lame_close(encoder);
        return 0;
    }
    return (jlong)(intptr_t)encoder;
}

// The decoder supplies little-endian 16-bit interleaved PCM. Null signals end of input.
JNIEXPORT jint JNICALL Java_dev_sodam_android_Mp3Encoder_encode(
        JNIEnv *env, jobject self, jlong handle, jobject pcm, jint bytes, jbyteArray output) {
    lame_t encoder = (lame_t)(intptr_t)handle;
    if (!encoder || !output || bytes < 0 || bytes > 32768) return -1;
    int channels = lame_get_num_channels(encoder);
    if (channels < 1 || channels > 2 || bytes % (2 * channels) != 0) return -1;
    int frames = bytes / (2 * channels);
    int capacity = (*env)->GetArrayLength(env, output);
    if (capacity < 7200 + (frames * 5 + 3) / 4) return -1;
    short *samples = NULL;
    if (pcm) {
        if ((*env)->GetDirectBufferCapacity(env, pcm) < bytes) return -1;
        samples = (*env)->GetDirectBufferAddress(env, pcm);
        if (!samples || (uintptr_t)samples % 2 != 0) return -1;
    }
    jbyte *buffer = (*env)->GetByteArrayElements(env, output, NULL);
    if (!buffer) return -1;
    unsigned char *out = (unsigned char *)buffer;
    int count = !pcm ? lame_encode_flush(encoder, out, capacity)
        : channels == 1 ? lame_encode_buffer(encoder, samples, samples, frames, out, capacity)
        : lame_encode_buffer_interleaved(encoder, samples, frames, out, capacity);
    (*env)->ReleaseByteArrayElements(env, output, buffer, 0);
    return count;
}

JNIEXPORT void JNICALL Java_dev_sodam_android_Mp3Encoder_destroy(
        JNIEnv *env, jobject self, jlong handle) {
    if (handle) lame_close((lame_t)(intptr_t)handle);
}
