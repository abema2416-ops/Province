#include <jni.h>
#include "brain_core.h"

extern "C" JNIEXPORT jboolean JNICALL Java_com_abema_province_Brain_nLoad(JNIEnv * env, jclass, jstring path, jint threads) {
  const char * p = env->GetStringUTFChars(path, nullptr); std::string s(p); env->ReleaseStringUTFChars(path, p);
  return brain_load(s, threads) ? JNI_TRUE : JNI_FALSE;
}

static jstring jstr(JNIEnv * env, const std::string & s) {           // UTF-8 → Java string without the "modified UTF-8" trap
  jbyteArray arr = env->NewByteArray((jsize) s.size()); env->SetByteArrayRegion(arr, 0, (jsize) s.size(), (const jbyte *) s.data());
  jclass sc = env->FindClass("java/lang/String"); jmethodID ctor = env->GetMethodID(sc, "<init>", "([BLjava/lang/String;)V");
  jstring r = (jstring) env->NewObject(sc, ctor, arr, env->NewStringUTF("UTF-8")); env->DeleteLocalRef(arr); return r;
}

extern "C" JNIEXPORT jstring JNICALL Java_com_abema_province_Brain_nGenerate(JNIEnv * env, jclass, jobjectArray roles, jobjectArray contents, jint maxTokens, jfloat temp, jobject cb) {
  std::vector<BrainMsg> msgs; jsize n = env->GetArrayLength(roles);
  for (jsize i = 0; i < n; i++) {
    jstring r = (jstring) env->GetObjectArrayElement(roles, i), c = (jstring) env->GetObjectArrayElement(contents, i);
    const char * rs = env->GetStringUTFChars(r, nullptr); const char * cs = env->GetStringUTFChars(c, nullptr);
    msgs.push_back({ rs, cs }); env->ReleaseStringUTFChars(r, rs); env->ReleaseStringUTFChars(c, cs);
  }
  jclass cc = env->GetObjectClass(cb); jmethodID m = env->GetMethodID(cc, "onPiece", "(Ljava/lang/String;)V");
  std::string out = brain_generate(msgs, maxTokens, temp, [&](const std::string & piece) { jstring js = jstr(env, piece); env->CallVoidMethod(cb, m, js); env->DeleteLocalRef(js); });
  return jstr(env, out);
}
