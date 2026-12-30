#include <jni.h>
#include <stdlib.h>
#include <string.h>

extern int espeak_ng_SetVoiceByName(const char *name);
extern const char *espeak_TextToPhonemes(const void **textptr, int textmode, int phonememode);

JNIEXPORT jboolean JNICALL
Java_io_lumavoice_soft_Speech_setVoice(JNIEnv *env, jclass cls, jstring name) {
    const char *utf;
    int status;
    (void)cls;
    if (name == NULL) return JNI_FALSE;
    utf = (*env)->GetStringUTFChars(env, name, NULL);
    if (utf == NULL) return JNI_FALSE;
    status = espeak_ng_SetVoiceByName(utf);
    (*env)->ReleaseStringUTFChars(env, name, utf);
    return status == 0 ? JNI_TRUE : JNI_FALSE;
}

/* mode 2 is IPA, matching libluma convert(). mode 0 is espeak mnemonics, used for Mandarin tones. */
JNIEXPORT jstring JNICALL
Java_io_lumavoice_soft_Speech_phonemeTokens(JNIEnv *env, jclass cls, jstring phrase, jint mode) {
    const char *utf;
    const char *cursor;
    char *out;
    size_t used = 0;
    size_t cap = 256;
    int steps = 0;
    (void)cls;
    if (phrase == NULL) return NULL;
    utf = (*env)->GetStringUTFChars(env, phrase, NULL);
    if (utf == NULL) return NULL;
    out = (char *)malloc(cap);
    if (out == NULL) {
        (*env)->ReleaseStringUTFChars(env, phrase, utf);
        return NULL;
    }
    out[0] = 0;
    cursor = utf;
    while (cursor != NULL && *cursor != 0 && steps < 512) {
        /* bits 8-23 hold the separator between phoneme names. Space keeps Mandarin tokens apart. */
        int phonememode = mode | (' ' << 8);
        const char *piece = espeak_TextToPhonemes((const void **)&cursor, 1, phonememode);
        size_t n;
        steps++;
        if (piece == NULL) break;
        n = strlen(piece);
        if (n == 0) continue;
        if (used + n + 2 >= cap) {
            char *grown;
            cap = (used + n + 2) * 2;
            grown = (char *)realloc(out, cap);
            if (grown == NULL) break;
            out = grown;
        }
        if (used > 0) out[used++] = '|';
        memcpy(out + used, piece, n);
        used += n;
        out[used] = 0;
        if (cursor == NULL) break;
    }
    (*env)->ReleaseStringUTFChars(env, phrase, utf);
    {
        jstring result = (*env)->NewStringUTF(env, out);
        free(out);
        return result;
    }
}
