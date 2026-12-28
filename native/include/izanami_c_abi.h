#pragma once
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

#ifndef IZANAMI_API
#if defined(__GNUC__) || defined(__clang__)
#define IZANAMI_API __attribute__((visibility("default")))
#else
#define IZANAMI_API
#endif
#endif

#define IZANAMI_ABI_VERSION 9

typedef enum {
    IZANAMI_OK = 0,
    IZANAMI_ERR_INVALID_ARG = -1,
    IZANAMI_ERR_ALREADY_INIT = -2,
    IZANAMI_ERR_NOT_INIT = -3,
    IZANAMI_ERR_MMAP_FAILED = -4,
    IZANAMI_ERR_MODEL_LOAD = -5,
    IZANAMI_ERR_BUSY = -6,
    IZANAMI_ERR_INTERNAL = -7
} izanami_status_t;

typedef enum {
    AGENT_STATE_IDLE = 0,
    AGENT_STATE_LOADING_MODEL = 1,
    AGENT_STATE_THINKING = 2,
    AGENT_STATE_ACTING = 3,
    AGENT_STATE_ERROR = 4,
    AGENT_STATE_GOTCHA_TRIPPED = 5,
    AGENT_STATE_LISTENING = 6
} agent_visual_state_t;

typedef enum {
    AVATAR_MODE_ORB = 0,
    AVATAR_MODE_BUST = 1,
    AVATAR_MODE_FULL_BODY = 2
} avatar_display_mode_t;

typedef enum {
    ACTION_NONE = 0,
    ACTION_TAP = 1,
    ACTION_SWIPE = 2,
    ACTION_INPUT_TEXT = 3,
    ACTION_GLOBAL_BACK = 4,
    ACTION_GLOBAL_HOME = 5,
    ACTION_STROKE_PATH = 6
} agent_action_type_t;

typedef struct {
    int32_t id;
    int32_t left;
    int32_t top;
    int32_t right;
    int32_t bottom;
    uint32_t flags; // bit 0: clickable, bit 1: editable, bit 2: scrollable
    const char* text;
    const char* content_desc;
    const char* view_id;
} ui_node_pod_t;

typedef struct {
    agent_action_type_t type;
    float x1;
    float y1;
    float x2;
    float y2;
    int32_t duration_ms;
    const char* text_payload;
} agent_action_pod_t;

typedef struct {
    float joy_playfulness;      // -1.0 (somber/melancholic) .. +1.0 (bubbly/playful)
    float warmth_affection;     // -1.0 (cold/detached)      .. +1.0 (warm/caring)
    float flirt_tease;          //  0.0 (neutral)            .. +1.0 (flirty/teasing)
    float sarcasm_sass;         //  0.0 (earnest)            .. +1.0 (sharp/sarcastic/sassy)
    float banter_mischief;      //  0.0 (straight-laced)     .. +1.0 (witty banter/mischievous)
    float dark_dirty_humor;     //  0.0 (clean)              .. +1.0 (dark/dirty jokes)
    float aggression_heat;      // -1.0 (calm/zen)           .. +1.0 (fierce/aggressive/cussing)
    float curiosity_intrigue;   //  0.0 (unbothered)         .. +1.0 (intrigued/"Oooo..." fascinated)
    float confidence_dominance; // -1.0 (shy/hesitant)       .. +1.0 (bold/commanding)
    float breathiness_intimacy; //  0.0 (crisp projection)   .. +1.0 (soft/breathy/close-mic)
    bool uncensored_enabled;
    bool mirror_user_energy;
} soul_vector_pod_t;

typedef struct {
    uint64_t checkpoint_id;
    uint64_t timestamp_ms;
    const char* trigger_reason;
    const char* active_fiber_id;
    bool is_crash_recovery;
} blackbox_checkpoint_pod_t;

typedef struct {
    uint32_t entry_id;
    uint64_t timestamp_ms;
    float confidence_score;
    const char* trigger_signature;
    const char* lesson_payload;
} memory_record_pod_t;

typedef struct {
    float viseme_ah;     // 0.0 .. 1.0 (open jaw: "ah", "aa")
    float viseme_ee;     // 0.0 .. 1.0 (wide spread: "ee", "ih", "ay")
    float viseme_oo;     // 0.0 .. 1.0 (pursed round: "oo", "oh", "w")
    float viseme_mbp;    // 0.0 .. 1.0 (closed pressed lips: "m", "b", "p")
    float viseme_fv;     // 0.0 .. 1.0 (lower lip tuck: "f", "v")
    float brow_tilt;     // -1.0 (fierce/furrowed) .. +1.0 (playful/intrigued raised)
    float eye_squint;    //  0.0 (wide open)       .. +1.0 (smirk/laugh/sultry squint)
    float head_tilt_deg; // -6.0 .. +6.0 degrees organic speech sway
    float eye_glow;      //  0.3 .. 1.0 reactive emerald pulse
} avatar_morph_pod_t;

typedef struct {
    float left_eye_x;
    float left_eye_y;
    float right_eye_x;
    float right_eye_y;
    float mouth_center_x;
    float mouth_center_y;
    float mouth_width_ratio;
} avatar_anchor_pod_t;

typedef struct {
    bool duplex_enabled;
    bool voice_output_enabled;
    float speech_rate;      // 0.75 .. 1.50
    float pitch_shift;      // -0.20 .. +0.20
    int32_t vad_silence_ms; // default 450 ms
} voice_config_pod_t;

typedef enum {
    REMOTE_PROVIDER_OPENAI_COMPAT = 0,
    REMOTE_PROVIDER_GEMINI = 1,
    REMOTE_PROVIDER_ANTHROPIC = 2,
    REMOTE_PROVIDER_OPENROUTER = 3
} remote_provider_type_t;

typedef struct {
    const char* profile_id;
    remote_provider_type_t provider;
    const char* base_url;
    const char* model_name;
    const char* vault_key_name;
} remote_model_profile_pod_t;

typedef struct {
    uint64_t session_prompt_tokens;
    uint64_t session_completion_tokens;
    uint64_t all_time_prompt_tokens;
    uint64_t all_time_completion_tokens;
    uint64_t budget_alert_threshold;
} online_token_stats_pod_t;

typedef enum {
    STEM_DOMAIN_CALCULUS = 0,
    STEM_DOMAIN_PHYSICS = 1,
    STEM_DOMAIN_ASTROPHYSICS = 2,
    STEM_DOMAIN_ENGINEERING = 3
} stem_domain_t;

typedef enum {
    VERIFIER_OP_MATH_SIMPLIFY = 1,
    VERIFIER_OP_MATH_VERIFY = 2,
    VERIFIER_OP_ASM_ASSEMBLE = 3,
    VERIFIER_OP_ASM_DISASM = 4,
    VERIFIER_OP_BIN_SLICE = 5,
    VERIFIER_OP_ASM_EMULATE = 6,
    VERIFIER_OP_TENSOR_COMPUTE = 7,
    VERIFIER_OP_THEOREM_PROVE = 8,
    VERIFIER_OP_ASM_LIFT_CPP = 9,
    VERIFIER_OP_ASM_EMULATE_NEON = 10
} verifier_opcode_t;

typedef enum {
    ARCH_ARM64 = 0,
    ARCH_X86_64 = 1,
    ARCH_ARM32 = 2
} target_cpu_arch_t;

typedef struct {
    const char* id;
    const char* title;
    const char* icon_name;
    uint32_t argb_tint;
    const char* route;
    bool is_subhub;
    const char* parent_hub_id;
} launcher_tile_pod_t;

typedef void (*on_state_changed_fn)(agent_visual_state_t state, float tokens_per_sec, float kv_reuse_pct, const char* active_module);
typedef void (*on_speech_token_fn)(const char* utf8_chunk, bool is_final);
typedef void (*on_dispatch_action_fn)(const agent_action_pod_t* action);
typedef void (*on_page0_updated_fn)(const char* blueprint_markdown);
typedef void (*on_soul_updated_fn)(const soul_vector_pod_t* soul);
typedef void (*on_avatar_morph_fn)(const avatar_morph_pod_t* morph);
typedef void (*on_tts_pcm_chunk_fn)(const int16_t* pcm_samples, size_t sample_count, int32_t sample_rate_hz);
typedef void (*on_duplex_barge_in_fn)(void);
typedef void (*on_navigate_internal_fn)(const char* route, const char* payload_json);
typedef void (*on_tiles_updated_fn)(void);

typedef struct {
    on_state_changed_fn on_state_changed;
    on_speech_token_fn on_speech_token;
    on_dispatch_action_fn on_dispatch_action;
    on_page0_updated_fn on_page0_updated;
    on_soul_updated_fn on_soul_updated;
} izanami_host_callbacks_t;

// Core Lifecycle (v0.1)
IZANAMI_API int32_t izanami_get_abi_version(void);
IZANAMI_API int32_t izanami_init(const char* workspace_dir, const char* models_dir, const izanami_host_callbacks_t* callbacks);
IZANAMI_API void izanami_shutdown(void);

// Prompt, Screen Observation & Fast Reflex (v0.1)
IZANAMI_API int32_t izanami_submit_user_prompt(const char* utf8_prompt, bool agent_ui_mode);
IZANAMI_API int32_t izanami_push_screen_state(const char* foreground_pkg, const ui_node_pod_t* nodes, size_t node_count);
IZANAMI_API void izanami_interrupt_current_task(void);

// Model Folder Scanner & Sticky Single-Slot Switcher (v0.1)
IZANAMI_API int32_t izanami_scan_model_folder(const char* folder_path, char* out_json_buf, size_t buf_len);
IZANAMI_API int32_t izanami_select_active_model(const char* gguf_path, const char* mmproj_path, int32_t n_ctx);
IZANAMI_API void izanami_unload_active_model(void);

// Soul Matrix (v0.1)
IZANAMI_API int32_t izanami_soul_set_baseline(const soul_vector_pod_t* baseline);
IZANAMI_API int32_t izanami_soul_get_current(soul_vector_pod_t* out_current);

// Swarm Scratch Pad (v0.2)
IZANAMI_API int32_t izanami_scratchpad_post(const char* channel, const char* author_fiber, const char* utf8_note);
IZANAMI_API int32_t izanami_scratchpad_read(const char* channel, char* out_json_buf, size_t buf_len);
IZANAMI_API int32_t izanami_scratchpad_clear_channel(const char* channel);

// Universal Gotcha Immune System (v0.2)
IZANAMI_API int32_t izanami_gotcha_list(char* out_json_buf, size_t buf_len);
IZANAMI_API int32_t izanami_gotcha_add_manual(const char* signature, const char* avoidance_rule);
IZANAMI_API int32_t izanami_gotcha_delete(uint32_t gotcha_id);

// Hippocampus Skills & ECC Instincts (v0.2)
IZANAMI_API int32_t izanami_skills_list(char* out_json_buf, size_t buf_len);
IZANAMI_API int32_t izanami_hippocampus_consolidate_now(void);

// Zero-Copy Local RAG Indexer (v0.2)
IZANAMI_API int32_t izanami_rag_index_folder(const char* folder_path, uint32_t* out_chunks_indexed);
IZANAMI_API int32_t izanami_rag_query(const char* query_utf8, uint32_t top_k, char* out_json_buf, size_t buf_len);

// Black Box Flight Recorder & Time-Travel Rollback (v0.2)
IZANAMI_API uint64_t izanami_blackbox_create_checkpoint(const char* reason);
IZANAMI_API int32_t izanami_blackbox_rollback(uint64_t checkpoint_id);
IZANAMI_API int32_t izanami_blackbox_list_checkpoints(char* out_json_buf, size_t buf_len);
IZANAMI_API int32_t izanami_blackbox_get_last_crash_report(char* out_json_buf, size_t buf_len);

// Voice, Full-Duplex, LipSync & Avatar Skin (v0.3)
IZANAMI_API int32_t izanami_register_av_callbacks(on_avatar_morph_fn on_morph, on_tts_pcm_chunk_fn on_pcm, on_duplex_barge_in_fn on_barge_in);
IZANAMI_API int32_t izanami_voice_set_config(const voice_config_pod_t* config);
IZANAMI_API int32_t izanami_voice_push_mic_pcm(const int16_t* pcm_samples, size_t sample_count, int32_t sample_rate_hz);
IZANAMI_API int32_t izanami_voice_speak_text(const char* utf8_text);
IZANAMI_API void izanami_voice_stop_speaking(void);
IZANAMI_API int32_t izanami_avatar_set_mode(avatar_display_mode_t mode);
IZANAMI_API int32_t izanami_avatar_key_checkerboard_rgba(uint8_t* rgba_pixels, int32_t width, int32_t height, int32_t stride);
IZANAMI_API int32_t izanami_avatar_set_anchors(avatar_display_mode_t mode, const avatar_anchor_pod_t* anchors);
IZANAMI_API int32_t izanami_avatar_get_anchors(avatar_display_mode_t mode, avatar_anchor_pod_t* out_anchors);

// Zero-Knowledge libsodium Vault (v0.4)
IZANAMI_API int32_t izanami_vault_unlock_with_master(const uint8_t* master_key_32b);
IZANAMI_API void izanami_vault_lock(void);
IZANAMI_API int32_t izanami_vault_store(const char* key_name, const uint8_t* secret_bytes, size_t secret_len);
IZANAMI_API int32_t izanami_vault_list_keys(char* out_json_keys, size_t buf_len);
IZANAMI_API int32_t izanami_vault_delete(const char* key_name);

// Online Model Router & Combined Token Counter (v0.4)
IZANAMI_API int32_t izanami_remote_register_profile(const remote_model_profile_pod_t* profile);
IZANAMI_API int32_t izanami_remote_activate_profile(const char* profile_id);
IZANAMI_API int32_t izanami_remote_get_token_stats(online_token_stats_pod_t* out_stats);
IZANAMI_API int32_t izanami_remote_reset_session_tokens(void);
IZANAMI_API int32_t izanami_remote_set_budget_threshold(uint64_t max_tokens);

// Deterministic STEM, Physics & Astrophysics Engine (v0.4)
IZANAMI_API int32_t izanami_stem_solve(stem_domain_t domain, const char* expression_or_json, char* out_verified_result, size_t buf_len, bool* out_is_verified);

// Game Lab Zero-Copy Frame Push & Macro Replay (v0.4)
IZANAMI_API int32_t izanami_gamelab_push_rgba_frame(const uint8_t* rgba_ptr, int32_t width, int32_t height, int32_t stride, bool force_vlm);
IZANAMI_API int32_t izanami_gamelab_record_macro_step(float norm_x, float norm_y, int32_t delay_ms);
IZANAMI_API int32_t izanami_gamelab_replay_macro(const char* macro_name, float jitter_radius_px);

// Self-Navigation & Dynamic Launcher Tile Callbacks (v0.5)
IZANAMI_API int32_t izanami_register_ui_control_callbacks(on_navigate_internal_fn on_navigate, on_tiles_updated_fn on_tiles_updated);

// Deterministic Verifier Daemon (v0.5)
IZANAMI_API int32_t izanami_verifier_exec(verifier_opcode_t op, target_cpu_arch_t arch, const char* input_payload, char* out_json_result, size_t buf_len);

// REA & Craft Anything Sandbox Pipelines (v0.5)
IZANAMI_API int32_t izanami_rea_inspect_target(const char* target_path, const char* mode, char* out_evidence_json, size_t buf_len);
IZANAMI_API int32_t izanami_craft_start_rebuild(const char* target_uri_or_path, const char* spec_prompt, bool deep_mode, char* out_job_id, size_t id_len);

// Dynamic Cordis Plugin Forge & Fiber Inspector (v0.5)
IZANAMI_API int32_t izanami_plugins_list_fibers(char* out_json_buf, size_t buf_len);
IZANAMI_API int32_t izanami_plugins_list_tiles(char* out_json_tiles, size_t buf_len);
IZANAMI_API int32_t izanami_plugins_compile_and_load(const char* plugin_name, const char* cpp_source_code, char* out_compiler_log, size_t log_len);
IZANAMI_API int32_t izanami_plugins_unload(const char* plugin_name);

// VSCodroid & GitHub CI Bridge (v0.5)
IZANAMI_API int32_t izanami_vscode_open_file(const char* rel_path, int32_t line_number);
IZANAMI_API int32_t izanami_github_trigger_and_poll_ci(const char* repo_slug, const char* workflow_file, char* out_status_json, size_t buf_len);

// v0.6 POD Extensions
typedef struct {
    const float* xs;
    const float* ys;
    size_t point_count;
    int32_t stroke_duration_ms;
} vector_stroke_pod_t;

typedef struct {
    const char* model_gguf_path;
    const char* prompt;
    const char* negative_prompt;
    int32_t width;
    int32_t height;
    int32_t steps;
    float cfg_scale;
    int64_t seed;
    const char* output_png_path;
} image_gen_request_pod_t;

typedef struct {
    uint32_t slot1_kernel_budget;
    uint32_t slot2_blueprint_budget;
    uint32_t slot3_swap_budget;
    uint32_t slot4_tail_budget;
} slot_budget_pod_t;

// Headless Godot CLI & Blender CLI Dispatch (runs inside proot /shared/workspace)
IZANAMI_API int32_t izanami_godot_cli_exec(const char* project_dir, const char* cli_args, char* out_log_buf, size_t buf_len);
IZANAMI_API int32_t izanami_blender_cli_exec(const char* blend_or_py_path, const char* cli_args, char* out_log_buf, size_t buf_len);

// Offline Stable Diffusion GGUF Image Generation (Exclusive Sequential Slot)
IZANAMI_API int32_t izanami_image_generate_offline(const image_gen_request_pod_t* req);

// Multi-Stroke Vector Drawing (Freedive Canvas Sketching)
IZANAMI_API int32_t izanami_vector_dispatch_strokes(const vector_stroke_pod_t* strokes, size_t stroke_count);

// SlotComposer Budget Tuner & Speculative Draft Pairing
IZANAMI_API int32_t izanami_context_set_slot_budgets(const slot_budget_pod_t* budgets);
IZANAMI_API int32_t izanami_brain_set_draft_model(const char* draft_gguf_path, int32_t n_draft_tokens);

// Online Token Ledger Per-Provider Breakdown & Audit Export
IZANAMI_API int32_t izanami_remote_get_provider_breakdown(char* out_json_buf, size_t buf_len);
IZANAMI_API int32_t izanami_remote_export_ledger(const char* export_path, bool as_csv);

// v0.7 Built-In Agentic Browser Bridge
typedef enum {
    BROWSER_CMD_NAVIGATE = 0,
    BROWSER_CMD_CLICK_SELECTOR = 1,
    BROWSER_CMD_TYPE_SELECTOR = 2,
    BROWSER_CMD_SCROLL = 3,
    BROWSER_CMD_EXTRACT_DOM = 4,
    BROWSER_CMD_EVAL_JS = 5,
    BROWSER_CMD_GO_BACK = 6,
    BROWSER_CMD_RELOAD = 7
} browser_cmd_type_t;

typedef struct {
    browser_cmd_type_t cmd;
    const char* url_or_selector;
    const char* text_or_js;
    int32_t scroll_dy;
} browser_command_pod_t;

typedef void (*on_browser_command_fn)(const browser_command_pod_t* cmd);

IZANAMI_API int32_t izanami_register_browser_callback(on_browser_command_fn on_browser_cmd);
IZANAMI_API int32_t izanami_browser_dispatch(const browser_command_pod_t* cmd);
IZANAMI_API int32_t izanami_browser_push_dom_snapshot(const char* url,
                                          const char* title,
                                          const char* clean_markdown,
                                          const char* interactive_elements_json,
                                          bool auto_ingest_rag);
IZANAMI_API bool izanami_browser_should_block_url(const char* url, bool is_bot_worker);
IZANAMI_API int32_t izanami_register_shared_arena_buffer(void* direct_ptr, size_t capacity);

// v0.7 HKUDS/CLI-Anything & cli-anything-hub Integration
IZANAMI_API int32_t izanami_clianything_hub_search(const char* keyword, char* out_json_buf, size_t buf_len);
IZANAMI_API int32_t izanami_clianything_hub_install(const char* cli_name, char* out_log_buf, size_t buf_len);
IZANAMI_API int32_t izanami_clianything_generate_harness(const char* target_repo_or_api,
                                             const char* output_name,
                                             char* out_log_buf,
                                             size_t buf_len);
IZANAMI_API int32_t izanami_clianything_run_json(const char* cli_binary,
                                     const char* args_json,
                                     char* out_result_json,
                                     size_t buf_len);

// v0.7 Autonomous Research & Self-Improvement Scaler
IZANAMI_API int32_t izanami_research_start_mission(const char* topic_or_goal,
                                       int32_t max_pages,
                                       bool synthesize_skill_or_cli,
                                       char* out_mission_id,
                                       size_t id_len);
IZANAMI_API int32_t izanami_research_get_status(const char* mission_id, char* out_status_json, size_t buf_len);
IZANAMI_API void izanami_research_stop_mission(const char* mission_id);

// v0.7 Zero-Copy Asset Library (apocrypha-cpp sparse mmap + NEON SimHash + MiniLM embeddings)
typedef enum {
    ASSET_CAT_ALL = 0,
    ASSET_CAT_CHARACTERS_VRM = 1,
    ASSET_CAT_WORLD_ENV = 2,
    ASSET_CAT_SPRITES_2D_25D = 3,
    ASSET_CAT_MODELS_3D = 4,
    ASSET_CAT_TEXTURES_MATS = 5,
    ASSET_CAT_VFX_SHADERS = 6,
    ASSET_CAT_SFX_AUDIO = 7
} asset_category_t;

IZANAMI_API int32_t izanami_assets_scan_and_index(const char* root_folder, uint32_t* out_total_indexed);
IZANAMI_API int32_t izanami_assets_query(asset_category_t category,
                             const char* search_query,
                             uint32_t top_k,
                             char* out_json_buf,
                             size_t buf_len);
IZANAMI_API int32_t izanami_assets_register_generated(asset_category_t category,
                                          const char* file_path,
                                          const char* tags_csv,
                                          const char* description);
IZANAMI_API int32_t izanami_assets_send_to_target(uint32_t asset_id, const char* target_tool);

// v0.7 Deterministic Multi-Language Code Audit Gate
IZANAMI_API int32_t izanami_audit_run(const char* target_path,
                          const char* language_hint,
                          char* out_unified_json,
                          size_t buf_len,
                          uint32_t* out_critical_count);

// v0.8 C++ Libs Manager (Git/CMake arm64-v8a & sandbox builder using Ninja -j8 + lld + ccache)
IZANAMI_API int32_t izanami_cpplib_list_catalog(const char* search_query, char* out_json_buf, size_t buf_len);
IZANAMI_API int32_t izanami_cpplib_install_from_git(const char* lib_id,
                                        const char* git_url,
                                        const char* git_tag,
                                        const char* cmake_flags,
                                        bool target_android_arm64,
                                        char* out_build_log,
                                        size_t log_len);
IZANAMI_API int32_t izanami_cpplib_list_installed(char* out_json_buf, size_t buf_len);
IZANAMI_API int32_t izanami_cpplib_remove(const char* lib_id);

// v0.8 Zero-Allocation Lock-Free SPSC Gesture Ring Buffer (DirectByteBuffer)
IZANAMI_API int32_t izanami_ring_bind_shared_buffer(void* direct_ptr, size_t capacity_bytes);

// v0.8 Persistent Kernel KV-Cache Snapshot (Instant Cold-Start Warmup)
IZANAMI_API int32_t izanami_brain_save_kernel_kv_snapshot(const char* snapshot_path);
IZANAMI_API int32_t izanami_brain_load_kernel_kv_snapshot(const char* snapshot_path);

// v0.9 POD Extensions — 144Hz ROI HUD Watcher & Procedural DSP SFX
typedef struct {
    uint32_t roi_id;
    float norm_x;
    float norm_y;
    float norm_w;
    float norm_h;
    const char* watch_label;
} hud_roi_box_pod_t;

typedef enum {
    SFX_PRESET_CLICK = 0,
    SFX_PRESET_LASER = 1,
    SFX_PRESET_EXPLOSION = 2,
    SFX_PRESET_FOOTSTEP = 3,
    SFX_PRESET_POWERUP = 4,
    SFX_PRESET_AMBIENT_DRONE = 5
} sfx_preset_t;

// v0.9 Zero-Copy Archive Tool (Zip / Unzip / APK / Jar inspection & compression)
IZANAMI_API int32_t izanami_archive_list(const char* archive_path, char* out_json_buf, size_t buf_len);
IZANAMI_API int32_t izanami_archive_extract(const char* archive_path, const char* dest_dir, bool zero_copy_mmap);
IZANAMI_API int32_t izanami_archive_compress(const char* source_dir_or_file, const char* out_zip_path, int32_t compression_level);

// v0.9 100% Offline On-Device APK Compiler & Signer (Zero Internet Required)
IZANAMI_API int32_t izanami_apk_compile_offline(const char* project_dir, const char* project_type,
                                    const char* out_apk_path, char* out_build_log, size_t log_len);

// v0.9 Expanded Software & Binary Architecture Suite (Compiler/Build Verification Context)
IZANAMI_API int32_t izanami_bin_diff_and_symbols(const char* bin_a_path, const char* bin_b_path,
                                     char* out_diff_json, size_t buf_len);
IZANAMI_API int32_t izanami_bin_trace_execution(const char* target_bin_path, const char* args_str,
                                    char* out_trace_json, size_t buf_len);
IZANAMI_API int32_t izanami_pcap_to_cpp_struct(const char* pcap_path, char* out_cpp_header, size_t buf_len);

// v0.9 144Hz ROI HUD Watcher, SoC Thermal Telemetry & ROG AirTrigger Hooks
IZANAMI_API int32_t izanami_gamelab_set_roi_boxes(const hud_roi_box_pod_t* boxes, size_t count);
IZANAMI_API int32_t izanami_hw_get_thermal_and_fps(float* out_soc_temp_c, float* out_current_fps);
IZANAMI_API int32_t izanami_hw_on_airtrigger_event(int32_t trigger_side, bool is_pressed);

// v0.9 Procedural C++ DSP SFX & NEON PBR Texture Synthesizer
IZANAMI_API int32_t izanami_dsp_generate_sfx_wav(sfx_preset_t preset, float pitch_hz, float duration_sec,
                                     uint32_t seed, const char* out_wav_path);
IZANAMI_API int32_t izanami_pbr_generate_maps(const char* albedo_png_path, const char* out_normal_png,
                                  const char* out_roughness_png, float bump_strength);

// v1.0 Polygon Cross-Language Transpiler, Advanced Theoretical Maths & NEON SIMD Assembly
typedef enum {
    POLY_LANG_CPP20 = 0,
    POLY_LANG_RUST = 1,
    POLY_LANG_PYTHON = 2,
    POLY_LANG_KOTLIN = 3,
    POLY_LANG_TYPESCRIPT = 4,
    POLY_LANG_GO = 5,
    POLY_LANG_CSHARP = 6,
    POLY_LANG_GDSCRIPT = 7,
    POLY_LANG_ASM_ARM64 = 8
} polygon_lang_t;

typedef struct {
    const char* source_path;          // single file OR entire project directory in /shared/workspace
    const char* output_dir;
    polygon_lang_t source_lang;
    polygon_lang_t target_lang;
    bool preserve_zero_copy_patterns; // enforces apocrypha-cpp mmap/span idioms when targeting C++20/Rust
    bool incorporate_math_and_re;     // auto-detects equations -> SymEngine/Eigen & binary slice hooks
    bool run_build_and_audit_verify;  // compiles target & runs Code Auditor + equivalence check
} polygon_job_pod_t;

typedef enum {
    ADV_MATH_SYMBOLIC_CALCULUS = 0,
    ADV_MATH_TENSOR_RELATIVITY = 1,   // Christoffel symbols, Riemann/Ricci tensors, metric geodesics
    ADV_MATH_PDE_TRANSFORMS = 2,      // Laplace, Fourier, differential equations, boundary problems
    ADV_MATH_QUANTUM_ASTRO = 3,       // Schrodinger eigenstates, Friedmann cosmology, N-body relativistic
    ADV_MATH_THEOREM_EQUIV_PROOF = 4  // Symbolic identity & theoretical derivation step-by-step proof
} advanced_math_mode_t;

// Polygon Cross-Language Transpiler & Project Converter
IZANAMI_API int32_t izanami_polygon_analyze_project(const char* source_path, char* out_dep_graph_json, size_t buf_len);
IZANAMI_API int32_t izanami_polygon_convert(const polygon_job_pod_t* job, char* out_report_json, size_t buf_len);

// Upgraded Theoretical Maths, Tensor Calculus & Arbitrary-Precision Engine
IZANAMI_API int32_t izanami_stem_solve_advanced(advanced_math_mode_t mode, int32_t precision_bits,
                                    const char* expr_or_tensor_json,
                                    char* out_proof_markdown, size_t buf_len, bool* out_verified);

// Upgraded Assembly Engine (ARM64 NEON SIMD Vector Lanes + Assembly-to-C++20 Lifter)
IZANAMI_API int32_t izanami_asm_emulate_with_neon(target_cpu_arch_t arch, const char* asm_or_hex,
                                      char* out_gp_and_neon_json, size_t buf_len);
IZANAMI_API int32_t izanami_asm_lift_to_cpp20(target_cpu_arch_t arch, const char* asm_or_hex,
                                  char* out_cpp20_code, size_t buf_len);

#ifdef __cplusplus
}
#endif
