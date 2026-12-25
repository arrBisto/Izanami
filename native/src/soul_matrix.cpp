#include "soul_matrix.hpp"

#include <algorithm>
#include <cctype>
#include <chrono>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <fcntl.h>
#include <initializer_list>
#include <sys/mman.h>
#include <unistd.h>

namespace izanami {

namespace {
constexpr uint64_t kSoulMagic = 0x495A4E534F554C32ULL; // "IZNSOUL2"
constexpr uint32_t kSoulVersion = 12U;

bool contains_any(const std::string& lower, std::initializer_list<const char*> needles) noexcept {
    for (const char* n : needles) {
        if (lower.find(n) != std::string::npos) return true;
    }
    return false;
}
} // namespace

SoulMatrix::SoulMatrix() noexcept {
    baseline_.joy_playfulness = 0.35f;
    baseline_.warmth_affection = 0.42f;
    baseline_.flirt_tease = 0.28f;
    baseline_.sarcasm_sass = 0.45f;
    baseline_.banter_mischief = 0.55f;
    baseline_.dark_dirty_humor = 0.35f;
    baseline_.aggression_heat = 0.15f;
    baseline_.curiosity_intrigue = 0.48f;
    baseline_.confidence_dominance = 0.40f;
    baseline_.breathiness_intimacy = 0.25f;
    baseline_.uncensored_enabled = true;
    baseline_.mirror_user_energy = true;
    active_ = baseline_;
    last_update_ms_ = now_epoch_ms();
}

SoulMatrix::~SoulMatrix() noexcept {
    shutdown();
}

uint64_t SoulMatrix::now_epoch_ms() noexcept {
    return static_cast<uint64_t>(
        std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::system_clock::now().time_since_epoch()).count());
}

float SoulMatrix::clamp_bipolar(float v) noexcept {
    return std::clamp(v, -1.0f, 1.0f);
}

float SoulMatrix::clamp_unipolar(float v) noexcept {
    return std::clamp(v, 0.0f, 1.0f);
}

soul_vector_pod_t SoulMatrix::sanitize(const soul_vector_pod_t& s) noexcept {
    soul_vector_pod_t out = s;
    out.joy_playfulness = clamp_bipolar(s.joy_playfulness);
    out.warmth_affection = clamp_bipolar(s.warmth_affection);
    out.flirt_tease = clamp_unipolar(s.flirt_tease);
    out.sarcasm_sass = clamp_unipolar(s.sarcasm_sass);
    out.banter_mischief = clamp_unipolar(s.banter_mischief);
    out.dark_dirty_humor = clamp_unipolar(s.dark_dirty_humor);
    out.aggression_heat = clamp_bipolar(s.aggression_heat);
    out.curiosity_intrigue = clamp_unipolar(s.curiosity_intrigue);
    out.confidence_dominance = clamp_bipolar(s.confidence_dominance);
    out.breathiness_intimacy = clamp_unipolar(s.breathiness_intimacy);
    return out;
}

bool SoulMatrix::init(const std::string& workspace_dir) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    if (mapped_) return true;

    const std::string path = workspace_dir + "/soul_state.mmap";
    mmap_fd_ = open(path.c_str(), O_RDWR | O_CREAT, 0600);
    if (mmap_fd_ < 0) return false;

    if (ftruncate(mmap_fd_, static_cast<off_t>(sizeof(SoulStateMmapHeader))) != 0) {
        close(mmap_fd_);
        mmap_fd_ = -1;
        return false;
    }

    void* ptr = mmap(nullptr, sizeof(SoulStateMmapHeader), PROT_READ | PROT_WRITE, MAP_SHARED, mmap_fd_, 0);
    if (ptr == MAP_FAILED) {
        close(mmap_fd_);
        mmap_fd_ = -1;
        return false;
    }

    mapped_ = static_cast<SoulStateMmapHeader*>(ptr);
    if (mapped_->magic == kSoulMagic && mapped_->version == kSoulVersion) {
        baseline_ = sanitize(mapped_->baseline);
        active_ = sanitize(mapped_->active);
        last_update_ms_ = mapped_->last_update_ms;
    } else {
        persist_locked();
    }
    return true;
}

void SoulMatrix::shutdown() noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    if (mapped_) {
        msync(mapped_, sizeof(SoulStateMmapHeader), MS_SYNC);
        munmap(mapped_, sizeof(SoulStateMmapHeader));
        mapped_ = nullptr;
    }
    if (mmap_fd_ >= 0) {
        close(mmap_fd_);
        mmap_fd_ = -1;
    }
}

void SoulMatrix::persist_locked() noexcept {
    if (!mapped_) return;
    mapped_->magic = kSoulMagic;
    mapped_->version = kSoulVersion;
    mapped_->reserved = 0;
    mapped_->last_update_ms = last_update_ms_;
    mapped_->baseline = baseline_;
    mapped_->active = active_;
    msync(mapped_, sizeof(SoulStateMmapHeader), MS_ASYNC);
}

void SoulMatrix::decay_locked(float dt_sec) noexcept {
    if (dt_sec <= 0.0f) return;
    const float k = std::exp(-std::clamp(dt_sec, 0.0f, 300.0f) / 42.0f);
    const float km = std::exp(-std::clamp(dt_sec, 0.0f, 300.0f) / 10.0f);

    auto blend = [k](float cur, float base) noexcept { return base + (cur - base) * k; };
    active_.joy_playfulness = clamp_bipolar(blend(active_.joy_playfulness, baseline_.joy_playfulness));
    active_.warmth_affection = clamp_bipolar(blend(active_.warmth_affection, baseline_.warmth_affection));
    active_.flirt_tease = clamp_unipolar(blend(active_.flirt_tease, baseline_.flirt_tease));
    active_.sarcasm_sass = clamp_unipolar(blend(active_.sarcasm_sass, baseline_.sarcasm_sass));
    active_.banter_mischief = clamp_unipolar(blend(active_.banter_mischief, baseline_.banter_mischief));
    active_.dark_dirty_humor = clamp_unipolar(blend(active_.dark_dirty_humor, baseline_.dark_dirty_humor));
    active_.aggression_heat = clamp_bipolar(blend(active_.aggression_heat, baseline_.aggression_heat));
    active_.curiosity_intrigue = clamp_unipolar(blend(active_.curiosity_intrigue, baseline_.curiosity_intrigue));
    active_.confidence_dominance = clamp_bipolar(blend(active_.confidence_dominance, baseline_.confidence_dominance));
    active_.breathiness_intimacy = clamp_unipolar(blend(active_.breathiness_intimacy, baseline_.breathiness_intimacy));

    momentum_.joy_playfulness *= km;
    momentum_.warmth_affection *= km;
    momentum_.flirt_tease *= km;
    momentum_.sarcasm_sass *= km;
    momentum_.banter_mischief *= km;
    momentum_.dark_dirty_humor *= km;
    momentum_.aggression_heat *= km;
    momentum_.curiosity_intrigue *= km;
    momentum_.confidence_dominance *= km;
    momentum_.breathiness_intimacy *= km;
}

void SoulMatrix::apply_decay(float dt_sec) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    decay_locked(dt_sec);
    last_update_ms_ = now_epoch_ms();
    persist_locked();
}

int32_t SoulMatrix::set_baseline(const soul_vector_pod_t& baseline) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    baseline_ = sanitize(baseline);
    active_ = baseline_;
    momentum_ = {};
    last_update_ms_ = now_epoch_ms();
    persist_locked();
    return IZANAMI_OK;
}

soul_vector_pod_t SoulMatrix::get_baseline() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return baseline_;
}

soul_vector_pod_t SoulMatrix::get_current() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    return active_;
}

soul_vector_pod_t SoulMatrix::on_user_utterance(const char* utf8_prompt) noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    const uint64_t now_ms = now_epoch_ms();
    const float dt_sec = (last_update_ms_ > 0 && now_ms > last_update_ms_)
        ? static_cast<float>(now_ms - last_update_ms_) / 1000.0f
        : 0.0f;
    decay_locked(dt_sec);

    if (!baseline_.mirror_user_energy || !utf8_prompt || utf8_prompt[0] == '\0') {
        active_ = baseline_;
        last_update_ms_ = now_ms;
        persist_locked();
        return active_;
    }

    std::string lower;
    int exclamations = 0;
    int questions = 0;
    int caps = 0;
    int alpha = 0;
    for (const char* p = utf8_prompt; *p != '\0'; ++p) {
        const unsigned char ch = static_cast<unsigned char>(*p);
        if (ch == '!') ++exclamations;
        if (ch == '?') ++questions;
        if (std::isalpha(ch)) {
            ++alpha;
            if (std::isupper(ch)) ++caps;
        }
        lower.push_back(static_cast<char>(std::tolower(ch)));
    }

    soul_vector_pod_t impulse{};
    const float caps_ratio = alpha > 4 ? static_cast<float>(caps) / static_cast<float>(alpha) : 0.0f;

    // Teasing / playful banter
    if (contains_any(lower, {"haha", "lol", "lmao", "roast", "jk", "tease", "bet you", "smartass", "goof", "banter"})) {
        impulse.banter_mischief += 0.34f;
        impulse.sarcasm_sass += 0.24f;
        impulse.joy_playfulness += 0.28f;
    }
    // Flirting / closeness
    if (contains_any(lower, {"flirt", "cute", "hot", "gorgeous", "miss you", "hey babe", "darling", "kiss", "date", "pretty"})) {
        impulse.flirt_tease += 0.38f;
        impulse.breathiness_intimacy += 0.34f;
        impulse.warmth_affection += 0.26f;
        impulse.aggression_heat -= 0.18f;
    }
    // Dark / dirty humor
    if (contains_any(lower, {"dark joke", "dirty", "nsfw", "twisted", "morbid", "unhinged", "roast me hard", "savage"})) {
        impulse.dark_dirty_humor += 0.42f;
        impulse.banter_mischief += 0.25f;
        impulse.sarcasm_sass += 0.20f;
    }
    // Swearing / aggression / hype energy
    if (caps_ratio > 0.45f || exclamations >= 2 ||
        contains_any(lower, {"damn", "hell", "wtf", "fuck", "shit", "bastard", "shut up", "angry", "fight", "crushed"})) {
        impulse.aggression_heat += 0.38f;
        impulse.confidence_dominance += 0.28f;
        impulse.sarcasm_sass += 0.16f;
    }
    // Curiosity / fascination ("Oooo...")
    if (questions > 0 ||
        contains_any(lower, {"oooo", "ooh", "whoa", "wait", "what if", "secret", "mystery", "wonder", "interesting", "tell me"})) {
        impulse.curiosity_intrigue += 0.36f;
        impulse.joy_playfulness += 0.14f;
    }
    // Vulnerable / tired / melancholic
    if (contains_any(lower, {"sad", "tired", "rough day", "lonely", "stressed", "hurt", "down", "exhausted"})) {
        impulse.joy_playfulness -= 0.32f;
        impulse.warmth_affection += 0.38f;
        impulse.aggression_heat -= 0.34f;
        impulse.breathiness_intimacy += 0.22f;
    }
    // Analytical deep work
    if (contains_any(lower, {"derive", "integral", "matrix", "shader", "assembly", "gdb", "disasm", "cmake"})) {
        impulse.curiosity_intrigue += 0.20f;
        impulse.confidence_dominance += 0.18f;
        impulse.aggression_heat -= 0.15f;
    }

    // Apply momentum smoothing so emotional shifts feel human rather than jittery
    auto step_momentum = [](float m, float imp) noexcept { return m * 0.42f + imp; };
    momentum_.joy_playfulness = step_momentum(momentum_.joy_playfulness, impulse.joy_playfulness);
    momentum_.warmth_affection = step_momentum(momentum_.warmth_affection, impulse.warmth_affection);
    momentum_.flirt_tease = step_momentum(momentum_.flirt_tease, impulse.flirt_tease);
    momentum_.sarcasm_sass = step_momentum(momentum_.sarcasm_sass, impulse.sarcasm_sass);
    momentum_.banter_mischief = step_momentum(momentum_.banter_mischief, impulse.banter_mischief);
    momentum_.dark_dirty_humor = step_momentum(momentum_.dark_dirty_humor, impulse.dark_dirty_humor);
    momentum_.aggression_heat = step_momentum(momentum_.aggression_heat, impulse.aggression_heat);
    momentum_.curiosity_intrigue = step_momentum(momentum_.curiosity_intrigue, impulse.curiosity_intrigue);
    momentum_.confidence_dominance = step_momentum(momentum_.confidence_dominance, impulse.confidence_dominance);
    momentum_.breathiness_intimacy = step_momentum(momentum_.breathiness_intimacy, impulse.breathiness_intimacy);

    active_.joy_playfulness = clamp_bipolar(active_.joy_playfulness + momentum_.joy_playfulness * 0.55f);
    active_.warmth_affection = clamp_bipolar(active_.warmth_affection + momentum_.warmth_affection * 0.55f);
    active_.flirt_tease = clamp_unipolar(active_.flirt_tease + momentum_.flirt_tease * 0.55f);
    active_.sarcasm_sass = clamp_unipolar(active_.sarcasm_sass + momentum_.sarcasm_sass * 0.55f);
    active_.banter_mischief = clamp_unipolar(active_.banter_mischief + momentum_.banter_mischief * 0.55f);
    active_.dark_dirty_humor = clamp_unipolar(active_.dark_dirty_humor + momentum_.dark_dirty_humor * 0.55f);
    active_.aggression_heat = clamp_bipolar(active_.aggression_heat + momentum_.aggression_heat * 0.55f);
    active_.curiosity_intrigue = clamp_unipolar(active_.curiosity_intrigue + momentum_.curiosity_intrigue * 0.55f);
    active_.confidence_dominance = clamp_bipolar(active_.confidence_dominance + momentum_.confidence_dominance * 0.55f);
    active_.breathiness_intimacy = clamp_unipolar(active_.breathiness_intimacy + momentum_.breathiness_intimacy * 0.55f);
    active_.uncensored_enabled = baseline_.uncensored_enabled;
    active_.mirror_user_energy = baseline_.mirror_user_energy;

    last_update_ms_ = now_ms;
    persist_locked();
    return active_;
}

std::string SoulMatrix::format_slot2_telemetry() const noexcept {
    std::lock_guard<std::mutex> lock(mutex_);
    char buf[320];
    std::snprintf(
        buf,
        sizeof(buf),
        "[SOUL12: play=%.2f, warm=%.2f, flirt=%.2f, sass=%.2f, banter=%.2f, dark=%.2f, heat=%.2f, intrigue=%.2f, conf=%.2f, breath=%.2f, uncensored=%d] Naturally embed expressive vocal tags (*sigh*, *chuckle*, Oooo..., hmm..., ugh...) when emotionally appropriate.",
        active_.joy_playfulness,
        active_.warmth_affection,
        active_.flirt_tease,
        active_.sarcasm_sass,
        active_.banter_mischief,
        active_.dark_dirty_humor,
        active_.aggression_heat,
        active_.curiosity_intrigue,
        active_.confidence_dominance,
        active_.breathiness_intimacy,
        active_.uncensored_enabled ? 1 : 0);
    return std::string(buf);
}

} // namespace izanami
