#include <stddef.h>
#include <jni.h>
#include <stdint.h>

// Both objects remain strongly referenced by the caller for the entire JNI call.
extern int32_t lookup_bytes(const uint8_t*, int32_t, const uint8_t*, int32_t);
int32_t with_arrays(JNIEnv *env, jstring query, jobject index) {
    if (!query || !index) return -2;
    jlong length=(*env)->GetDirectBufferCapacity(env,index);
    if(length<4 || length>2097152) return -2;
    const uint8_t *rules=(*env)->GetDirectBufferAddress(env,index);
    if(!rules) return -2;
    jsize size=(*env)->GetStringUTFLength(env,query);
    if(size<=0 || size>253) return -2;
    const char *name=(*env)->GetStringUTFChars(env,query,NULL);
    if(!name) return -2;
    int32_t result=lookup_bytes((const uint8_t*)name,size,rules,(int32_t)length);
    (*env)->ReleaseStringUTFChars(env,query,name);
    return result;
}
