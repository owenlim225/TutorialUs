#include <jni.h>
#include <whisper.h>
#include <vector>
#include <cstring>

// One 30 second window per call keeps sample memory bounded during long captures.
extern "C" JNIEXPORT jlong JNICALL
Java_io_tutorialrecorder_prototype_Speech_open(JNIEnv *env, jclass, jstring model) {
    auto params = whisper_context_default_params();
    params.use_gpu = false;
    const char* path = env->GetStringUTFChars(model, nullptr);
    auto* context = whisper_init_from_file_with_params(path, params);
    env->ReleaseStringUTFChars(model, path);
    return reinterpret_cast<jlong>(context);
}

extern "C" JNIEXPORT void JNICALL
Java_io_tutorialrecorder_prototype_Speech_close(JNIEnv*, jclass, jlong id) {
    whisper_free(reinterpret_cast<whisper_context*>(id));
}

extern "C" JNIEXPORT void JNICALL
Java_io_tutorialrecorder_prototype_Speech_decode(JNIEnv *env, jobject receiver, jlong id,
                                                 jfloatArray audio, jint count, jlong offset) {
    auto* context = reinterpret_cast<whisper_context*>(id);
    if (!context || count <= 0 || count > env->GetArrayLength(audio)) return;
    std::vector<float> pcm(count);
    env->GetFloatArrayRegion(audio, 0, count, pcm.data());
    auto p = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    p.print_realtime = p.print_progress = p.print_timestamps = p.print_special = false;
    p.n_threads = 3;
    p.no_context = true;
    p.language = "auto";
    if (whisper_full(context, p, pcm.data(), count)) {
        env->ThrowNew(env->FindClass("java/io/IOException"), "Speech recognition failed");
        return;
    }
    auto callback = env->GetMethodID(env->GetObjectClass(receiver),"segment","(JJ[B)V");
    for (int i=0; i<whisper_full_n_segments(context); ++i) {
        const char *text = whisper_full_get_segment_text(context, i);
        int len = strlen(text);
        auto bytes = env->NewByteArray(len);
        env->SetByteArrayRegion(bytes, 0, len, reinterpret_cast<const jbyte*>(text));
        env->CallVoidMethod(receiver, callback, offset+whisper_full_get_segment_t0(context,i)*10,
                            offset+whisper_full_get_segment_t1(context,i)*10, bytes);
        env->DeleteLocalRef(bytes);
        if (env->ExceptionCheck()) return;
    }
}