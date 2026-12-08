// 念白 JNI 桥：只做「上游公共 C ABI ↔ Java」的极薄转发 + WAV 落盘。
// 上游核心（Talker / Code Predictor / 12Hz codec）全部在 libqwen.so 里，
// 由 core/tts/upstream/qwentts.cpp 原样源码交叉编译而来，本文件不含任何推理逻辑。
// 不使用老听本那份 572 行 AI 改过的 JNI 胶水（含 llama 文本模型 / 多重状态机）。
#include <jni.h>
#include <android/log.h>
#include <atomic>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

#include "qwen.h"

#define LOG_TAG "nianbai-jni"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO,  LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {
std::atomic<bool> g_cancel{false};
std::mutex g_handle_mu;   // qt_free 不与 qt_synthesize 并发

static bool cancelCb(void *) { return g_cancel.load(); }

static std::string jstr(JNIEnv * env, jstring s) {
    if (!s) return {};
    const char * p = env->GetStringUTFChars(s, nullptr);
    if (!p) return {};
    std::string out(p);
    env->ReleaseStringUTFChars(s, p);
    return out;
}

static jstring toJ(JNIEnv * env, const char * s) {
    return env->NewStringUTF(s ? s : "");
}

// 24 kHz / mono / 16-bit WAV。上游 qt_audio 是 float PCM，这里是纯格式转换。
static bool writeWav(const char * path, const float * samples, int n) {
    if (!path || n <= 0 || !samples) return false;
    const int32_t rate = 24000, ch = 1, bits = 16;
    const int32_t dataBytes = n * 2;
    FILE * f = fopen(path, "wb");
    if (!f) return false;
    unsigned char h[44] = {0};
    auto p32 = [&](int o, uint32_t v) {
        h[o] = v & 0xff; h[o+1] = (v >> 8) & 0xff;
        h[o+2] = (v >> 16) & 0xff; h[o+3] = (v >> 24) & 0xff;
    };
    auto p16 = [&](int o, uint16_t v) { h[o] = v & 0xff; h[o+1] = (v >> 8) & 0xff; };
    memcpy(h, "RIFF", 4);    p32(4, 36 + dataBytes);
    memcpy(h + 8, "WAVE", 4); memcpy(h + 12, "fmt ", 4);
    p32(16, 16); p16(20, 1); p16(22, ch);
    p32(24, rate); p32(28, rate * ch * 2); p16(32, ch * 2); p16(34, bits);
    memcpy(h + 36, "data", 4); p32(40, dataBytes);
    if (fwrite(h, 1, 44, f) != 44) { fclose(f); return false; }
    bool ok = true;
    int16_t buf[4096];
    for (int w = 0; w < n && ok;) {
        int m = n - w < 4096 ? n - w : 4096;
        for (int i = 0; i < m; ++i) {
            float v = samples[w + i];
            if (v > 1.0f) v = 1.0f; else if (v < -1.0f) v = -1.0f;
            buf[i] = (int16_t)(v * 32767.0f);
        }
        ok = fwrite(buf, sizeof(int16_t), (size_t)m, f) == (size_t)m;
        w += m;
    }
    fclose(f);
    if (!ok) remove(path);
    return ok;
}
}  // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_io_github_zjh1934_nianbai_core_tts_NativeTts_nativeVersion(JNIEnv * env, jobject) {
    char buf[256];
    snprintf(buf, sizeof(buf), "qwentts.cpp=%s | abi=%d | upstream", qt_version(), QT_ABI_VERSION);
    return toJ(env, buf);
}

JNIEXPORT jlong JNICALL
Java_io_github_zjh1934_nianbai_core_tts_NativeTts_nativeLoad(
        JNIEnv * env, jobject, jstring jTalker, jstring jCodec) {
    const std::string talker = jstr(env, jTalker);
    const std::string codec  = jstr(env, jCodec);
    struct qt_init_params ip;
    qt_init_default_params(&ip);
    ip.talker_path = talker.c_str();
    ip.codec_path  = codec.c_str();
    ip.use_fa = true;
    ip.clamp_fp16 = false;
    ip.max_batch = 1;
    ip.codec_chunk_sec = 0.f;   // 上游默认 24s
    ip.device = nullptr;        // CPU / 最佳可用后端
    LOGI("qt_init talker=%s codec=%s", talker.c_str(), codec.c_str());
    struct qt_context * q = qt_init(&ip);
    if (!q) LOGE("qt_init failed: %s", qt_last_error());
    return (jlong)(intptr_t)q;
}

JNIEXPORT void JNICALL
Java_io_github_zjh1934_nianbai_core_tts_NativeTts_nativeFree(JNIEnv *, jobject, jlong handle) {
    std::lock_guard<std::mutex> lk(g_handle_mu);
    if (handle) qt_free((struct qt_context *)(intptr_t)handle);
}

JNIEXPORT jstring JNICALL
Java_io_github_zjh1934_nianbai_core_tts_NativeTts_nativeModelType(JNIEnv * env, jobject, jlong h) {
    return toJ(env, h ? qt_model_type((struct qt_context *)(intptr_t)h) : "");
}

JNIEXPORT jstring JNICALL
Java_io_github_zjh1934_nianbai_core_tts_NativeTts_nativeSpeakers(JNIEnv * env, jobject, jlong h) {
    if (!h) return toJ(env, "");
    auto * q = (struct qt_context *)(intptr_t)h;
    std::string s;
    int n = qt_n_speakers(q);
    for (int i = 0; i < n; ++i) {
        if (i) s += ",";
        const char * name = qt_speaker_name(q, i);
        s += name ? name : "";
    }
    return toJ(env, s.c_str());
}

JNIEXPORT jstring JNICALL
Java_io_github_zjh1934_nianbai_core_tts_NativeTts_nativeLanguages(JNIEnv * env, jobject, jlong h) {
    if (!h) return toJ(env, "");
    auto * q = (struct qt_context *)(intptr_t)h;
    std::string s;
    int n = qt_n_languages(q);
    for (int i = 0; i < n; ++i) {
        if (i) s += ",";
        const char * name = qt_language_name(q, i);
        s += name ? name : "";
    }
    return toJ(env, s.c_str());
}

JNIEXPORT void JNICALL
Java_io_github_zjh1934_nianbai_core_tts_NativeTts_nativeCancel(JNIEnv *, jobject) {
    g_cancel.store(true);
}

JNIEXPORT void JNICALL
Java_io_github_zjh1934_nianbai_core_tts_NativeTts_nativeCancelReset(JNIEnv *, jobject) {
    g_cancel.store(false);
}

JNIEXPORT jstring JNICALL
Java_io_github_zjh1934_nianbai_core_tts_NativeTts_nativeLastError(JNIEnv * env, jobject) {
    return toJ(env, qt_last_error());
}

// 返回值：>=0 成功（写入 WAV 字节数由 Kotlin 侧读文件），<0 为上游 qt_status。
JNIEXPORT jint JNICALL
Java_io_github_zjh1934_nianbai_core_tts_NativeTts_nativeSynthesize(
        JNIEnv * env, jobject, jlong h,
        jstring jText, jstring jLang, jstring jSpeaker, jstring jInstruct,
        jstring jOutWav,
        jlong seed, jint maxNew, jfloat temp, jint topK, jfloat topP, jfloat repPenalty,
        jfloat subTemp, jint subTopK, jfloat subTopP) {
    if (!h) return -1;
    const std::string text    = jstr(env, jText);
    const std::string lang    = jstr(env, jLang);
    const std::string speaker = jstr(env, jSpeaker);
    const std::string instr   = jstr(env, jInstruct);
    const std::string out     = jstr(env, jOutWav);
    if (text.empty() || out.empty()) return -2;

    struct qt_tts_params p;
    qt_tts_default_params(&p);
    p.text = text.c_str();
    p.lang = lang.empty() ? nullptr : lang.c_str();
    p.speaker = speaker.empty() ? nullptr : speaker.c_str();
    p.instruct = instr.empty() ? nullptr : instr.c_str();
    p.seed = (int64_t)seed;
    p.max_new_tokens = maxNew;
    p.temperature = temp;
    p.top_k = topK;
    p.top_p = topP;
    p.repetition_penalty = repPenalty;
    p.subtalker_temperature = subTemp;
    p.subtalker_top_k = subTopK;
    p.subtalker_top_p = subTopP;
    p.cancel = cancelCb;
    p.cancel_user_data = nullptr;
    p.on_chunk = nullptr;          // buffered 路径：out 拿完整 PCM，一次写 WAV
    p.on_chunk_user_data = nullptr;

    struct qt_audio a = {0};
    int st;
    {
        std::lock_guard<std::mutex> lk(g_handle_mu);
        g_cancel.store(false);
        st = (int)qt_synthesize((struct qt_context *)(intptr_t)h, &p, &a);
    }
    if (st < 0) {
        LOGE("qt_synthesize=%d: %s", st, qt_last_error());
        qt_audio_free(&a);
        remove(out.c_str());
        return st;
    }
    bool ok = writeWav(out.c_str(), a.samples, a.n_samples);
    qt_audio_free(&a);
    if (!ok) { remove(out.c_str()); return -3; }
    LOGI("wav written %s", out.c_str());
    return 0;
}
}  // extern "C"
