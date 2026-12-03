// The stub of the residents' brain for phones where the neural network does not run (32-bit ARM, x86).
// Same functions as brain_jni.cpp: the network never loads, so the game uses its own rules for the talk.
#include <jni.h>

extern "C" JNIEXPORT jboolean JNICALL Java_com_abema_province_Brain_nLoad(JNIEnv *, jclass, jstring, jint) { return JNI_FALSE; }

extern "C" JNIEXPORT jstring JNICALL Java_com_abema_province_Brain_nGenerate(JNIEnv * env, jclass, jobjectArray, jobjectArray, jint, jfloat, jobject) {
  return env->NewStringUTF("");
}
