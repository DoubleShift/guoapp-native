package main

/*
#include <stdlib.h>
#include <jni.h>
#include <string.h>

static jstring go_jni_new_string(JNIEnv* env, const char* s) {
    return (*env)->NewStringUTF(env, s);
}

static const char* go_jni_get_string_utf_chars(JNIEnv* env, jstring s) {
    if (!s) return NULL;
    return (*env)->GetStringUTFChars(env, s, NULL);
}

static void go_jni_release_string_utf_chars(JNIEnv* env, jstring s, const char* c) {
    if (!s || !c) return;
    (*env)->ReleaseStringUTFChars(env, s, c);
}
*/
import "C"
import (
	"duanjuapp/native/core"
	"unsafe"
)

//export DuanjuRequest
func DuanjuRequest(input *C.char) *C.char {
	if input == nil {
		return C.CString(`{"ok":false,"error":"请求为空"}`)
	}
	return C.CString(core.NativeRequest(C.GoString(input)))
}

//export DuanjuFree
func DuanjuFree(value *C.char) { C.free(unsafe.Pointer(value)) }

//export Java_com_guoapp_app_core_NativeCore_nativeRequest
func Java_com_guoapp_app_core_NativeCore_nativeRequest(env *C.JNIEnv, clazz C.jclass, input C.jstring) C.jstring {
	cInput := C.go_jni_get_string_utf_chars(env, input)
	if cInput == nil {
		cs := C.CString(`{"ok":false,"error":"请求为空"}`)
		defer C.free(unsafe.Pointer(cs))
		return C.go_jni_new_string(env, cs)
	}
	goInput := C.GoString(cInput)
	C.go_jni_release_string_utf_chars(env, input, cInput)

	result := core.NativeRequest(goInput)
	cs := C.CString(result)
	defer C.free(unsafe.Pointer(cs))
	return C.go_jni_new_string(env, cs)
}

//export Java_com_guoapp_app_core_NativeCore_nativeFree
func Java_com_guoapp_app_core_NativeCore_nativeFree(env *C.JNIEnv, clazz C.jclass, value C.jstring) {
	cstr := C.go_jni_get_string_utf_chars(env, value)
	if cstr != nil {
		C.free(unsafe.Pointer(cstr))
	}
}

func main() {}
