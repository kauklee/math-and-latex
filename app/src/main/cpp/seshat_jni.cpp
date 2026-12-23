#include <jni.h>
#include <string>
#include <stdexcept>
#include <memory>
#include <mutex>
#include "seshat/meparser.h"

namespace {
std::mutex parserMutex;
std::string parserConfig;
std::unique_ptr<meParser> cachedParser;

std::string fromJava(JNIEnv *env, jstring value) {
    if (!value) throw std::invalid_argument("Missing file path");
    const char *chars = env->GetStringUTFChars(value, nullptr);
    if (!chars) throw std::runtime_error("Cannot read file path");
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_mathdesign_app_SeshatRecognizer_recognizeFiles(
        JNIEnv *env, jobject, jstring configPath, jstring inputPath) {
    try {
        std::string config = fromJava(env, configPath);
        std::string input = fromJava(env, inputPath);
        std::lock_guard<std::mutex> lock(parserMutex);
        if (!cachedParser || parserConfig != config) {
            auto parser = std::make_unique<meParser>(&config[0]);
            cachedParser = std::move(parser);
            parserConfig = config;
        }
        Sample sample(&input[0]);
        std::string latex = cachedParser->parse_me(&sample);
        return env->NewStringUTF(latex.c_str());
    } catch (const std::exception &error) {
        jclass type = env->FindClass("java/lang/IllegalStateException");
        if (type) env->ThrowNew(type, error.what());
    } catch (...) {
        jclass type = env->FindClass("java/lang/IllegalStateException");
        if (type) env->ThrowNew(type, "Seshat recognition failed");
    }
    return nullptr;
}
