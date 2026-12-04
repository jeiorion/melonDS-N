#include <jni.h>
#include <string>
#include <vector>

#include "LanSupport.h"

// Decodes UTF-8 coming from the network into UTF-16, replacing invalid sequences. NewStringUTF() expects modified
// UTF-8 and aborts on invalid input, and player names are sent by remote players, so they cannot be trusted
static jstring newStringFromUntrustedUtf8(JNIEnv* env, const std::string& input)
{
    std::vector<jchar> output;
    output.reserve(input.size());

    size_t i = 0;
    while (i < input.size())
    {
        auto byte = (unsigned char) input[i];
        uint32_t codePoint;
        int extraBytes;

        if (byte < 0x80) { codePoint = byte; extraBytes = 0; }
        else if ((byte & 0xE0) == 0xC0) { codePoint = byte & 0x1F; extraBytes = 1; }
        else if ((byte & 0xF0) == 0xE0) { codePoint = byte & 0x0F; extraBytes = 2; }
        else if ((byte & 0xF8) == 0xF0) { codePoint = byte & 0x07; extraBytes = 3; }
        else { output.push_back(0xFFFD); i++; continue; }

        bool valid = i + extraBytes < input.size();
        for (int j = 1; valid && j <= extraBytes; j++)
        {
            auto next = (unsigned char) input[i + j];
            if ((next & 0xC0) != 0x80)
                valid = false;
            else
                codePoint = (codePoint << 6) | (next & 0x3F);
        }

        if (!valid || codePoint > 0x10FFFF || (codePoint >= 0xD800 && codePoint <= 0xDFFF))
        {
            output.push_back(0xFFFD);
            i++;
            continue;
        }

        if (codePoint < 0x20)
            codePoint = 0xFFFD;

        if (codePoint >= 0x10000)
        {
            codePoint -= 0x10000;
            output.push_back((jchar) (0xD800 + (codePoint >> 10)));
            output.push_back((jchar) (0xDC00 + (codePoint & 0x3FF)));
        }
        else
        {
            output.push_back((jchar) codePoint);
        }

        i += extraBytes + 1;
    }

    return env->NewString(output.data(), (jsize) output.size());
}

static std::string jstringToString(JNIEnv* env, jstring string)
{
    if (string == nullptr)
        return "";

    const char* chars = env->GetStringUTFChars(string, nullptr);
    std::string result(chars);
    env->ReleaseStringUTFChars(string, chars);
    return result;
}

extern "C"
{

JNIEXPORT jboolean JNICALL
Java_me_magnum_melonds_MelonLan_startHost(JNIEnv* env, jobject thiz, jstring playerName, jint numPlayers, jint recvTimeoutMs, jint staleThresholdMs)
{
    return LanSupport::startHost(jstringToString(env, playerName), numPlayers, recvTimeoutMs, staleThresholdMs);
}

JNIEXPORT jboolean JNICALL
Java_me_magnum_melonds_MelonLan_startClient(JNIEnv* env, jobject thiz, jstring playerName, jstring hostAddress, jint recvTimeoutMs, jint staleThresholdMs)
{
    return LanSupport::startClient(jstringToString(env, playerName), jstringToString(env, hostAddress), recvTimeoutMs, staleThresholdMs);
}

JNIEXPORT void JNICALL
Java_me_magnum_melonds_MelonLan_setTimings(JNIEnv* env, jobject thiz, jint recvTimeoutMs, jint staleThresholdMs)
{
    LanSupport::setTimings(recvTimeoutMs, staleThresholdMs);
}

JNIEXPORT void JNICALL
Java_me_magnum_melonds_MelonLan_endSession(JNIEnv* env, jobject thiz)
{
    LanSupport::endSession();
}

JNIEXPORT jboolean JNICALL
Java_me_magnum_melonds_MelonLan_isSessionActive(JNIEnv* env, jobject thiz)
{
    return LanSupport::isSessionActive();
}

JNIEXPORT jboolean JNICALL
Java_me_magnum_melonds_MelonLan_isHost(JNIEnv* env, jobject thiz)
{
    return LanSupport::isHost();
}

JNIEXPORT jint JNICALL
Java_me_magnum_melonds_MelonLan_getMaxPlayers(JNIEnv* env, jobject thiz)
{
    return LanSupport::getMaxPlayers();
}

JNIEXPORT jobjectArray JNICALL
Java_me_magnum_melonds_MelonLan_getPlayers(JNIEnv* env, jobject thiz)
{
    std::vector<LanSupport::PlayerInfo> players = LanSupport::getPlayers();

    jclass playerClass = env->FindClass("me/magnum/melonds/domain/model/lan/LanPlayer");
    jmethodID constructor = env->GetMethodID(playerClass, "<init>", "(ILjava/lang/String;IILjava/lang/String;Z)V");
    jobjectArray result = env->NewObjectArray((jsize) players.size(), playerClass, nullptr);

    for (size_t i = 0; i < players.size(); i++)
    {
        const LanSupport::PlayerInfo& player = players[i];
        jstring name = newStringFromUntrustedUtf8(env, player.name);
        jstring address = env->NewStringUTF(player.address.c_str());
        jobject playerObject = env->NewObject(playerClass, constructor, player.id, name, player.status, player.ping, address, (jboolean) player.isLocalPlayer);
        env->SetObjectArrayElement(result, (jsize) i, playerObject);
        env->DeleteLocalRef(playerObject);
        env->DeleteLocalRef(name);
        env->DeleteLocalRef(address);
    }

    return result;
}

}
