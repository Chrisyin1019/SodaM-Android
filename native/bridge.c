#include <jni.h>
#include <stdint.h>
#include <string.h>
extern char *soda_call(int32_t op, const uint8_t *data, size_t len);
extern void soda_free(char *ptr);

// Use UTF-8 bytes instead of JNI modified UTF-8. No pinned Java memory during IO.
JNIEXPORT jbyteArray JNICALL Java_dev_sodam_android_GuestApi_request(
        JNIEnv *env, jobject self, jint op, jbyteArray input) {
    if (!input) return NULL;
    jsize len = (*env)->GetArrayLength(env, input);
    jbyte buf[1024];
    if (len < 0 || len > (jsize)sizeof(buf)) return NULL;
    (*env)->GetByteArrayRegion(env, input, 0, len, buf);
    if ((*env)->ExceptionCheck(env)) return NULL;
    char *body = soda_call(op, (const uint8_t *)buf, (size_t)len);
    if (!body) return NULL;
    size_t size = strlen(body);
    jbyteArray result = NULL;
    if (size < 4 * 1024 * 1024) {
        result = (*env)->NewByteArray(env, (jsize)size);
        if (result) (*env)->SetByteArrayRegion(env, result, 0, (jsize)size, (const jbyte *)body);
    }
    soda_free(body);
    return result;
}
