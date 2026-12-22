#include <jni.h>
#include <sched.h>
#include <unistd.h>

#include <cstdio>
#include <string>
#include <vector>

#include "engine.h"

namespace {

std::string text_of(JNIEnv * env, jbyteArray bytes) {
    std::string text(env->GetArrayLength(bytes), '\0');
    env->GetByteArrayRegion(bytes, 0, (jsize) text.size(), reinterpret_cast<jbyte *>(&text[0]));
    return text;
}

// Text crosses as UTF-8 bytes, because JNI strings use another encoding for some characters.
jbyteArray bytes_of(JNIEnv * env, const std::string & text) {
    jbyteArray bytes = env->NewByteArray((jsize) text.size());
    if (bytes) env->SetByteArrayRegion(bytes, 0, (jsize) text.size(), reinterpret_cast<const jbyte *>(text.data()));
    return bytes;
}

honya::Engine * engine_of(jlong handle) { return reinterpret_cast<honya::Engine *>(handle); }

}  // namespace

extern "C" {

JNIEXPORT void JNICALL
Java_app_honya_browser_engine_NativeEngine_prepare(JNIEnv * env, jobject, jbyteArray folder) {
    honya::prepare(text_of(env, folder));
}

JNIEXPORT jbyteArray JNICALL
Java_app_honya_browser_engine_NativeEngine_processor(JNIEnv * env, jobject) {
    return bytes_of(env, honya::processor());
}

// Keeps the calling thread, and the worker threads it starts later, off the fastest cores. Those
// run the hottest, and scrolling needs them. Returns how many cores remain, or 0 when nothing changed.
JNIEXPORT jint JNICALL
Java_app_honya_browser_engine_NativeEngine_avoidFastestCores(JNIEnv *, jobject, jint needed) {
    const int cores = (int) sysconf(_SC_NPROCESSORS_CONF);
    std::vector<long> speed(cores, 0);
    long fastest = 0;
    for (int i = 0; i < cores; i++) {
        char path[96];
        snprintf(path, sizeof(path), "/sys/devices/system/cpu/cpu%d/cpufreq/cpuinfo_max_freq", i);
        if (FILE * file = fopen(path, "r")) {
            if (fscanf(file, "%ld", &speed[i]) != 1) speed[i] = 0;
            fclose(file);
        }
        if (speed[i] > fastest) fastest = speed[i];
    }
    cpu_set_t set;
    CPU_ZERO(&set);
    int chosen = 0;
    for (int i = 0; i < cores; i++) {
        // Small cores would hold the others back, so those are left out as well.
        if (speed[i] > 0 && speed[i] < fastest && speed[i] * 10 >= fastest * 6) { CPU_SET(i, &set); chosen++; }
    }
    if (chosen < needed) return 0;
    return sched_setaffinity(0, sizeof(set), &set) == 0 ? chosen : 0;
}

JNIEXPORT jlong JNICALL
Java_app_honya_browser_engine_NativeEngine_open(JNIEnv * env, jobject, jbyteArray path, jint threads) {
    return reinterpret_cast<jlong>(honya::Engine::open(text_of(env, path), threads));
}

JNIEXPORT void JNICALL
Java_app_honya_browser_engine_NativeEngine_setThreads(JNIEnv *, jobject, jlong handle, jint threads) {
    engine_of(handle)->set_threads(threads);
}

// Fills numbers with: prompt tokens, answer tokens, prompt microseconds, answer microseconds. After a
// failure it returns null and fills them with: error code, answer tokens, prompt tokens, 0.
JNIEXPORT jbyteArray JNICALL
Java_app_honya_browser_engine_NativeEngine_ask(JNIEnv * env, jobject, jlong handle, jbyteArray prompt, jint max_tokens, jlongArray numbers) {
    const honya::Answer answer = engine_of(handle)->ask(text_of(env, prompt), max_tokens);
    if (!answer.ok) {
        const jlong failure[4] = {answer.error, answer.answer_tokens, answer.prompt_tokens, 0};
        env->SetLongArrayRegion(numbers, 0, 4, failure);
        return nullptr;
    }
    const jlong values[4] = {answer.prompt_tokens, answer.answer_tokens, answer.prompt_us, answer.answer_us};
    env->SetLongArrayRegion(numbers, 0, 4, values);
    return bytes_of(env, answer.text);
}

JNIEXPORT void JNICALL
Java_app_honya_browser_engine_NativeEngine_cancel(JNIEnv *, jobject, jlong handle) {
    engine_of(handle)->cancel();
}

JNIEXPORT void JNICALL
Java_app_honya_browser_engine_NativeEngine_close(JNIEnv *, jobject, jlong handle) {
    delete engine_of(handle);
}

}
