#include <jni.h>

extern "C" JNIEXPORT jint JNICALL
Java_app_simpletag_game_nativecheck_NativeBridge_selfCheck(JNIEnv*, jobject, jint challenge) {
    return challenge ^ 0x5347;
}
