// 引擎 .so 尚未随包编译时使用的 ABI 桩：函数签名与真桥完全一致，
// 所有入口返回「不可用」而不是抛 UnsatisfiedLinkError / 让 App 崩溃。
// 有 libqwen.so 时 CMake 编 nianbai_jni.cpp，本文件不参与编译。
#include <jni.h>
#include <cstdint>
extern "C" {
JNIEXPORT jstring JNICALL Java_io_github_zjh1934_nianbai_core_tts_NativeTts_nativeVersion(JNIEnv * e, jobject) { return e->NewStringUTF("upstream engine .so 未随本包编译"); }
JNIEXPORT jlong   JNICALL Java_io_github_zjh1934_nianbai_core_tts_NativeTts_nativeLoad(JNIEnv *, jobject, jstring, jstring) { return 0; }
JNIEXPORT void    JNICALL Java_io_github_zjh1934_nianbai_core_tts_NativeTts_nativeFree(JNIEnv *, jobject, jlong) {}
JNIEXPORT jstring JNICALL Java_io_github_zjh1934_nianbai_core_tts_NativeTts_nativeModelType(JNIEnv * e, jobject, jlong) { return e->NewStringUTF(""); }
JNIEXPORT jstring JNICALL Java_io_github_zjh1934_nianbai_core_tts_NativeTts_nativeSpeakers(JNIEnv * e, jobject, jlong) { return e->NewStringUTF(""); }
JNIEXPORT jstring JNICALL Java_io_github_zjh1934_nianbai_core_tts_NativeTts_nativeLanguages(JNIEnv * e, jobject, jlong) { return e->NewStringUTF(""); }
JNIEXPORT void    JNICALL Java_io_github_zjh1934_nianbai_core_tts_NativeTts_nativeCancel(JNIEnv *, jobject) {}
JNIEXPORT void    JNICALL Java_io_github_zjh1934_nianbai_core_tts_NativeTts_nativeCancelReset(JNIEnv *, jobject) {}
JNIEXPORT jstring JNICALL Java_io_github_zjh1934_nianbai_core_tts_NativeTts_nativeLastError(JNIEnv * e, jobject) { return e->NewStringUTF("引擎 .so 未随包编译；本地合成不可用"); }
JNIEXPORT jint    JNICALL Java_io_github_zjh1934_nianbai_core_tts_NativeTts_nativeSynthesize(JNIEnv *, jobject, jlong, jstring, jstring, jstring, jstring, jstring, jlong, jint, jfloat, jint, jfloat, jfloat, jfloat, jint, jfloat) { return -100; }
}
