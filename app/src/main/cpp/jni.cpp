// Cienka warstwa JNI: SuplaNative.kt <-> WearCore
#include <jni.h>
#include "wear_core.h"

#define FN(ret, name) extern "C" JNIEXPORT ret JNICALL Java_pl_lector_suplawear_SuplaNative_##name
#define CORE ((WearCore *)h)

struct Str {                                         // jstring -> UTF-8
  JNIEnv *e; jbyteArray a; std::string s;
  Str(JNIEnv *env, jbyteArray arr) : e(env), a(arr) {
    if (!a) return;
    s.resize(e->GetArrayLength(a));
    e->GetByteArrayRegion(a, 0, (jsize)s.size(), (jbyte *)&s[0]);
  }
};
static jbyteArray bytes(JNIEnv *e, const std::string &s) {
  jbyteArray a = e->NewByteArray((jsize)s.size());
  if (a) e->SetByteArrayRegion(a, 0, (jsize)s.size(), (const jbyte *)s.data());
  return a;
}

FN(jlong, create)(JNIEnv *, jobject) { return (jlong)(intptr_t)new WearCore(); }
FN(jboolean, begin)(JNIEnv *e, jobject, jlong h, jbyteArray email, jbyteArray guid, jbyteArray auth, jbyteArray name, jbyteArray ver, jbyteArray server) {
  Str m(e, email), g(e, guid), k(e, auth), n(e, name), v(e, ver), s(e, server);
  if (g.s.size() != 16 || k.s.size() != 16) return false;
  return CORE->begin(m.s.c_str(), (const uint8_t *)g.s.data(), (const uint8_t *)k.s.data(), n.s.c_str(), v.s.c_str(), s.s.c_str());
}
FN(void, end)(JNIEnv *, jobject, jlong h) { CORE->end(); }
FN(void, feed)(JNIEnv *e, jobject, jlong h, jbyteArray data) { Str d(e, data); CORE->feed((const uint8_t *)d.s.data(), (int)d.s.size()); }
FN(jboolean, step)(JNIEnv *, jobject, jlong h, jlong now) { return CORE->step((uint32_t)now); }
FN(jbyteArray, output)(JNIEnv *e, jobject, jlong h) { return bytes(e, CORE->takeOutput()); }
FN(jbyteArray, snapshot)(JNIEnv *e, jobject, jlong h) { return bytes(e, CORE->snapshot()); }
FN(jbyteArray, command)(JNIEnv *e, jobject, jlong h, jint id, jint op, jint param) { return bytes(e, CORE->command(id, op, param)); }
FN(jbyteArray, resultText)(JNIEnv *e, jobject, jlong h) { return bytes(e, suplaProtoResultText(CORE->proto.resultCode())); }
FN(jint, state)(JNIEnv *, jobject, jlong h) { return CORE->proto.state(); }
FN(jlong, changes)(JNIEnv *, jobject, jlong h) { return CORE->proto.changeCounter(); }
FN(jboolean, listComplete)(JNIEnv *, jobject, jlong h) { return CORE->proto.listComplete(); }
FN(jint, timeoutSec)(JNIEnv *, jobject, jlong h) { return CORE->proto.activityTimeout(); }
FN(jlong, actionSeq)(JNIEnv *, jobject, jlong h) { return CORE->proto.actionSeq(); }
FN(jint, actionResult)(JNIEnv *, jobject, jlong h) { return CORE->proto.actionResult(); }
