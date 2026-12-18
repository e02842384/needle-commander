#include <jni.h>
#include <cstring>
#include <string>

extern "C" {
int needle_init(const char *system_prompt, const char *tools_json, const char *tool_index_path);
#ifdef NEEDLE_V3
int needle_complete(const char *input, const float *audio, int audio_n, int max_new, char *out, int cap);
#else
int needle_complete(const char *input, int max_new, char *out, int cap);
#endif
void needle_reset(void);
int needle_load(const unsigned char *cact, unsigned long long n);

JNIEXPORT jint JNICALL Java_com_needle_commander_NeedleEngine_nativeInit(JNIEnv *env, jobject, jstring sys, jstring tools) {
    const char *s = env->GetStringUTFChars(sys, nullptr);
    const char *t = env->GetStringUTFChars(tools, nullptr);
    int rc = needle_init(s, t, nullptr);
    env->ReleaseStringUTFChars(sys, s); env->ReleaseStringUTFChars(tools, t);
    return rc;
}
JNIEXPORT jstring JNICALL Java_com_needle_commander_NeedleEngine_nativeComplete(JNIEnv *env, jobject, jstring input, jint maxNew) {
    const char *in = env->GetStringUTFChars(input, nullptr);
    const int cap = 65536;
    std::string buf(cap, '\0');
#ifdef NEEDLE_V3
    int rc = needle_complete(in, nullptr, 0, (int)maxNew, &buf[0], cap);
#else
    int rc = needle_complete(in, (int)maxNew, &buf[0], cap);
#endif
    env->ReleaseStringUTFChars(input, in);
    if (rc < 0) return env->NewStringUTF("");
    return env->NewStringUTF(std::string(buf.c_str()).c_str());
}
JNIEXPORT void JNICALL Java_com_needle_commander_NeedleEngine_nativeReset(JNIEnv *, jobject) { needle_reset(); }
JNIEXPORT jint JNICALL Java_com_needle_commander_NeedleEngine_nativeLoad(JNIEnv *env, jobject, jbyteArray a) {
    jsize n = env->GetArrayLength(a);
    jbyte *p = env->GetByteArrayElements(a, nullptr);
    int rc = needle_load(reinterpret_cast<const unsigned char *>(p), (unsigned long long)n);
    env->ReleaseByteArrayElements(a, p, JNI_ABORT);
    return rc;
}
}
