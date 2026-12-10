#include <jni.h>
#include <livekit/livekit.h>
#include <algorithm>
#include <atomic>
#include <chrono>
#include <map>
#include <memory>
#include <mutex>
#include <stdexcept>
#include <vector>

using namespace livekit;
namespace {
constexpr int rate = 48000;
using Samples = std::vector<int16_t>;

struct Inbox {
    std::mutex mutex;
    std::map<std::string, Samples> pending;

    void receive(const std::string& identity, const AudioFrame& frame) {
        const auto& pcm = frame.data();
        if (frame.sampleRate() != rate || frame.numChannels() != 1 || pcm.empty()) return;
        std::lock_guard guard(mutex);
        auto& buffer = pending[identity];
        const size_t limit = rate / 5;
        if (buffer.size() + pcm.size() > limit) buffer.clear();
        buffer.insert(buffer.end(), pcm.begin(), pcm.begin() + std::min(limit, pcm.size()));
    }
};

struct Session final : RoomDelegate {
    std::atomic<bool> interrupted{false};
    std::shared_ptr<Inbox> inbox = std::make_shared<Inbox>();
    std::shared_ptr<AudioSource> source;
    std::shared_ptr<LocalAudioTrack> mic;
    Room room; // Destroy the room and its callback threads before the delegate's other members.

    void onReconnecting(Room&, const ReconnectingEvent&) override { interrupted = true; }

    void onTrackSubscribed(Room& current, const TrackSubscribedEvent& event) override {
        if (!event.participant || !event.track || event.track->kind() != TrackKind::KIND_AUDIO) return;
        auto identity = event.participant->identity();
        AudioStream::Options opts;
        opts.capacity = 12;
        current.setOnAudioFrameCallback(identity, event.track->name(),
            [sink = inbox, identity](const AudioFrame& frame) { sink->receive(identity, frame); }, opts);
    }
};

Session& session(jlong handle) { return *reinterpret_cast<Session*>(handle); }

std::string utf(JNIEnv* env, jstring str) {
    const char* raw = env->GetStringUTFChars(str, nullptr);
    if (!raw) throw std::runtime_error("Cannot read connection details");
    std::string value(raw);
    env->ReleaseStringUTFChars(str, raw);
    return value;
}

template<class F> void guarded(JNIEnv* env, F action) {
    try { action(); }
    catch (const std::exception& error) {
        if (!env->ExceptionCheck()) env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), error.what());
    }
}
}

extern "C" {
JNIEXPORT jlong JNICALL Java_cn_apisium_yoichat_client_NativeVoice_connect(JNIEnv* env, jclass, jstring url, jstring token, jboolean team) {
    jlong result = 0;
    guarded(env, [&] {
        static std::once_flag initializeSdk;
        std::call_once(initializeSdk, [] { initialize(LogLevel::Warn); });
        auto s = std::make_unique<Session>();
        s->room.setDelegate(s.get());
        RoomOptions opts;
        // Keep publisher and subscriber SDP separate when the SFU advertises both mono and stereo Opus.
        opts.single_peer_connection = false;
        opts.join_retries = 0;
        opts.connect_timeout = std::chrono::seconds(8);
        if (!s->room.connect(utf(env, url), utf(env, token), opts)) throw std::runtime_error("LiveKit connection failed");
        auto local = s->room.localParticipant().lock();
        if (!local) throw std::runtime_error("Missing local participant");
        // Public tracks start private until Minecraft supplies the nearby player identities.
        if (!team) local->setTrackSubscriptionPermissions(false, {});
        s->source = std::make_shared<AudioSource>(rate, 1, 0);
        s->mic = local->publishAudioTrack("microphone", s->source, TrackSource::SOURCE_MICROPHONE);
        if (!s->mic) throw std::runtime_error("Could not publish microphone track");
        s->mic->mute();
        result = reinterpret_cast<jlong>(s.release());
    });
    return result;
}

JNIEXPORT void JNICALL Java_cn_apisium_yoichat_client_NativeVoice_setNearby(JNIEnv* env, jclass, jlong handle, jobjectArray identities) {
    guarded(env, [&] {
        std::vector<ParticipantTrackPermission> permissions;
        for (jsize i = 0; i < env->GetArrayLength(identities); ++i) {
            auto id = static_cast<jstring>(env->GetObjectArrayElement(identities, i));
            if (!id) return;
            permissions.push_back({utf(env, id), true, {}});
            env->DeleteLocalRef(id);
        }
        auto local = session(handle).room.localParticipant().lock();
        if (!local) throw std::runtime_error("Missing local participant");
        local->setTrackSubscriptionPermissions(false, permissions);
    });
}

JNIEXPORT void JNICALL Java_cn_apisium_yoichat_client_NativeVoice_transmit(JNIEnv* env, jclass, jlong handle, jboolean on) {
    guarded(env, [&] { auto& s = session(handle); if (on) s.mic->unmute(); else s.mic->mute(); });
}

JNIEXPORT void JNICALL Java_cn_apisium_yoichat_client_NativeVoice_send(JNIEnv* env, jclass, jlong handle, jbyteArray pcm) {
    guarded(env, [&] {
        constexpr int samples = rate / 100;
        if (env->GetArrayLength(pcm) != samples * 2) throw std::invalid_argument("Expected 10 ms of mono PCM");
        auto frame = AudioFrame::create(rate, 1, samples);
        env->GetByteArrayRegion(pcm, 0, samples * 2, reinterpret_cast<jbyte*>(frame.data().data()));
        session(handle).source->captureFrame(frame);
    });
}

// Only the Java voice worker calls these functions. SDK reader threads never enter the JVM.
JNIEXPORT jint JNICALL Java_cn_apisium_yoichat_client_NativeVoice_drain(JNIEnv* env, jclass, jlong handle, jobject sink) {
    jint state = 0;
    guarded(env, [&] {
        auto& s = session(handle);
        state = static_cast<jint>(s.room.connectionState());
        if (s.interrupted.exchange(false) && state == static_cast<jint>(ConnectionState::Connected)) {
            state = static_cast<jint>(ConnectionState::Reconnecting);
        }
        std::map<std::string, Samples> pending;
        { std::lock_guard guard(s.inbox->mutex); pending.swap(s.inbox->pending); }
        if (pending.empty()) return;
        auto method = env->GetMethodID(env->GetObjectClass(sink), "receive", "(Ljava/lang/String;[B)V");
        if (!method) return;
        for (const auto& [identity, data] : pending) {
            auto id = env->NewStringUTF(identity.c_str());
            auto size = static_cast<jsize>(data.size() * sizeof(int16_t));
            auto pcm = env->NewByteArray(size);
            if (!pcm || !id) return;
            env->SetByteArrayRegion(pcm, 0, size, reinterpret_cast<const jbyte*>(data.data()));
            env->CallVoidMethod(sink, method, id, pcm);
            env->DeleteLocalRef(pcm);
            env->DeleteLocalRef(id);
            if (env->ExceptionCheck()) return;
        }
    });
    return state;
}

JNIEXPORT void JNICALL Java_cn_apisium_yoichat_client_NativeVoice_close(JNIEnv* env, jclass, jlong handle) {
    guarded(env, [&] { delete reinterpret_cast<Session*>(handle); });
}
}
