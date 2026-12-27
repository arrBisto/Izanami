#include "izanami_c_abi.h"
#include "archive_zip_engine.hpp"
#include "asset_library.hpp"
#include "avatar_alpha_keyer.hpp"
#include "binary_analysis_suite.hpp"
#include "blackbox_recorder.hpp"
#include "brain_local.hpp"
#include "brain_remote.hpp"
#include "browser_agent_bridge.hpp"
#include "cli_anything_bridge.hpp"
#include "code_auditor.hpp"
#include "cpp_lib_manager.hpp"
#include "creative_cli_bridge.hpp"
#include "exclusive_scheduler.hpp"
#include "game_roi_telemetry.hpp"
#include "game_vision_reflex.hpp"
#include "gotcha_guard.hpp"
#include "hippocampus_engine.hpp"
#include "hw_affinity.hpp"
#include "image_gen_plugin.hpp"
#include "lipsync_analyzer.hpp"
#include "memory_arenas.hpp"
#include "model_scanner.hpp"
#include "offline_apk_builder.hpp"
#include "plugin_forge.hpp"
#include "polygon_transpiler.hpp"
#include "procedural_media_dsp.hpp"
#include "rag_indexer.hpp"
#include "reflex_a11y.hpp"
#include "research_scaler.hpp"
#include "reverse_craft_bridge.hpp"
#include "security_vault.hpp"
#include "self_controller.hpp"
#include "soul_matrix.hpp"
#include "spsc_gesture_ring.hpp"
#include "stem_math_engine.hpp"
#include "swarm_scratchpad.hpp"
#include "vector_stroke_engine.hpp"
#include "verifier_ipc_bridge.hpp"
#include "voice_pipeline.hpp"

#include <atomic>
#include <condition_variable>
#include <cstring>
#include <deque>
#include <memory>
#include <mutex>
#include <string>
#include <thread>
#include <utility>

namespace {

struct PendingPromptTask {
    std::string prompt;
    bool agent_ui_mode = false;
};

struct IzanamiRuntime {
    std::string workspace_dir;
    std::string models_dir;
    izanami_host_callbacks_t callbacks{};
    izanami::ExclusiveScheduler scheduler;
    izanami::SoulMatrix soul;
    izanami::MemoryArenas arenas;
    izanami::GotchaGuard gotchas{arenas.gotchas};
    izanami::SwarmScratchPad scratchpad{arenas.scratchpad};
    izanami::HippocampusEngine hippocampus{arenas.longterm, gotchas, scheduler};
    izanami::RagIndexer rag{arenas.rag};
    izanami::BlackBoxRecorder blackbox;
    izanami::BrainLocal brain_local{scheduler, soul};
    izanami::ReflexA11y reflex;
    izanami::LipSyncAnalyzer lipsync{soul};
    izanami::VoicePipeline voice{scheduler, soul, lipsync};
    izanami::AvatarAlphaKeyer avatar;
    izanami::SecurityVault vault;
    izanami::BrainRemote brain_remote{vault};
    izanami::GameVisionReflex gamelab{scheduler};
    izanami::VerifierIpcBridge verifier;
    izanami::ReverseCraftBridge reverse_craft{scratchpad};
    izanami::PluginForge plugin_forge{blackbox};
    izanami::SelfController self_ctrl{vault};
    izanami::CreativeCliBridge creative_cli;
    izanami::ImageGenPlugin image_gen{scheduler, brain_local};
    izanami::VectorStrokeEngine vector_strokes;
    izanami::BrowserAgentBridge browser_agent{arenas.rag, scratchpad};
    izanami::CliAnythingBridge cli_anything{scratchpad};
    izanami::ResearchScaler research_scaler{browser_agent, cli_anything, gotchas, hippocampus, arenas.rag, scratchpad};
    izanami::AssetLibrary asset_library{arenas.assets, scratchpad};
    izanami::CodeAuditor code_auditor{scratchpad};
    izanami::CppLibManager cpp_libs{scratchpad};
    izanami::SpscGestureRing gesture_ring;
    izanami::ArchiveZipEngine archive_zip{scratchpad};
    izanami::OfflineApkBuilder apk_builder{scratchpad};
    izanami::BinaryAnalysisSuite binary_suite{scratchpad};
    izanami::GameRoiTelemetry game_roi{scratchpad};
    izanami::ProceduralMediaDsp media_dsp{scratchpad};
    izanami::PolygonTranspiler polygon{scheduler, brain_local, code_auditor, verifier, scratchpad};
    std::string page0_markdown = "# IZANAMI PAGE 0\n- [SPEC-01] Core engine ready\n- [T-01] Awaiting directive\n";
    std::atomic<bool> initialized{false};

    // Dedicated native inference worker thread (pinned to PERFORMANCE_X1 cores 4..7)
    std::mutex worker_mutex;
    std::condition_variable worker_cv;
    std::deque<PendingPromptTask> prompt_queue;
    std::atomic<bool> worker_stop{false};
    std::thread inference_worker;

    void start_inference_worker() noexcept {
        worker_stop.store(false);
        inference_worker = std::thread([this]() noexcept {
            izanami::pin_current_thread(izanami::CoreCluster::PERFORMANCE_X1);
            for (;;) {
                PendingPromptTask task;
                {
                    std::unique_lock<std::mutex> lock(worker_mutex);
                    worker_cv.wait(lock, [this]() noexcept {
                        return worker_stop.load() || !prompt_queue.empty();
                    });
                    if (worker_stop.load() && prompt_queue.empty()) {
                        break;
                    }
                    task = std::move(prompt_queue.front());
                    prompt_queue.pop_front();
                }

                blackbox.record_event_key("prompt/submit");
                const auto updated_soul = soul.on_user_utterance(task.prompt.c_str());
                if (callbacks.on_soul_updated) callbacks.on_soul_updated(&updated_soul);

                std::string warning;
                const std::string pkg = reflex.foreground_package();
                if (gotchas.check_preflight(pkg, task.prompt.c_str(), task.agent_ui_mode ? "ui_agent" : "chat", &warning)) {
                    if (callbacks.on_state_changed) {
                        callbacks.on_state_changed(AGENT_STATE_GOTCHA_TRIPPED, 0.0f, 0.0f, "memory.gotcha");
                    }
                }

                const std::string slot2 = page0_markdown + (warning.empty() ? "" : ("\n" + warning));
                std::string slot3 = scratchpad.build_slot3_swap_frame();
                if (task.agent_ui_mode) slot3 += "\n" + reflex.format_compact_node_list();

                arenas.history.append(task.prompt, 1);

                std::string out_resp;
                int32_t rc = IZANAMI_OK;
                if (brain_remote.has_active_profile()) {
                    rc = brain_remote.stream_completion("IZANAMI_SLOT1_KERNEL", task.prompt.c_str(), &out_resp);
                } else {
                    rc = brain_local.generate("IZANAMI_SLOT1_KERNEL", slot2.c_str(), slot3.c_str(),
                                              task.prompt.c_str(), task.agent_ui_mode, &out_resp);
                }

                if (!out_resp.empty()) {
                    arenas.history.append(out_resp, 2);
                }
                hippocampus.observe_task_settled(pkg + ":" + task.prompt.substr(0, 32), out_resp, rc == IZANAMI_OK);
                scratchpad.on_task_settled();
            }
        });
    }

    void stop_inference_worker() noexcept {
        brain_local.interrupt();
        {
            std::lock_guard<std::mutex> lock(worker_mutex);
            worker_stop.store(true);
            prompt_queue.clear();
        }
        worker_cv.notify_all();
        if (inference_worker.joinable()) {
            inference_worker.join();
        }
    }
};

std::unique_ptr<IzanamiRuntime> g_rt;

} // namespace

extern "C" {

int32_t izanami_get_abi_version(void) {
    return IZANAMI_ABI_VERSION;
}

int32_t izanami_init(const char* workspace_dir, const char* models_dir, const izanami_host_callbacks_t* callbacks) {
    if (!workspace_dir || !models_dir) return IZANAMI_ERR_INVALID_ARG;
    if (g_rt && g_rt->initialized.load()) return IZANAMI_ERR_ALREADY_INIT;

    g_rt = std::make_unique<IzanamiRuntime>();
    g_rt->workspace_dir = workspace_dir;
    g_rt->models_dir = models_dir;
    if (callbacks) g_rt->callbacks = *callbacks;

    izanami::configure_vulkan_shader_cache((g_rt->workspace_dir + "/vk_cache").c_str());
    g_rt->arenas.init(g_rt->workspace_dir);
    g_rt->soul.init(g_rt->workspace_dir);
    g_rt->gotchas.load_from_arena();
    g_rt->blackbox.init(g_rt->workspace_dir, &g_rt->arenas);
    g_rt->blackbox.set_page0_snapshot(g_rt->page0_markdown);

    std::string quarantined;
    std::string crash_summary;
    if (g_rt->blackbox.run_boot_self_heal(&quarantined, &crash_summary)) {
        g_rt->gotchas.add_rule(quarantined.c_str(), crash_summary.c_str());
    }
    g_rt->blackbox.install_signal_handlers();

    g_rt->brain_local.set_callbacks(g_rt->callbacks);
    g_rt->brain_remote.init(g_rt->workspace_dir);
    g_rt->brain_remote.set_callbacks(g_rt->callbacks.on_speech_token, g_rt->callbacks.on_state_changed);
    g_rt->voice.set_models_dir(g_rt->models_dir);
    g_rt->avatar.set_workspace_dir(g_rt->workspace_dir);
    g_rt->vault.set_workspace_dir(g_rt->workspace_dir);
    g_rt->gamelab.set_workspace_dir(g_rt->workspace_dir);
    g_rt->gamelab.set_action_callback(g_rt->callbacks.on_dispatch_action);
    g_rt->verifier.set_socket_path(g_rt->workspace_dir + "/ipc/apocrypha_verifier.sock");
    g_rt->reverse_craft.set_workspace_dir(g_rt->workspace_dir);
    g_rt->plugin_forge.set_workspace_dir(g_rt->workspace_dir);
    g_rt->creative_cli.set_workspace_dir(g_rt->workspace_dir);
    g_rt->creative_cli.set_socket_path(g_rt->workspace_dir + "/ipc/creative_cli.sock");
    g_rt->image_gen.set_models_dir(g_rt->models_dir);
    g_rt->vector_strokes.set_action_callback(g_rt->callbacks.on_dispatch_action);
    g_rt->cli_anything.set_workspace_dir(g_rt->workspace_dir);
    g_rt->cli_anything.set_socket_path(g_rt->workspace_dir + "/ipc/cli_anything.sock");
    g_rt->research_scaler.set_page0_callback(g_rt->callbacks.on_page0_updated);
    g_rt->code_auditor.set_workspace_dir(g_rt->workspace_dir);
    g_rt->cpp_libs.set_workspace_dir(g_rt->workspace_dir);
    g_rt->apk_builder.set_workspace_dir(g_rt->workspace_dir);
    g_rt->binary_suite.set_workspace_dir(g_rt->workspace_dir);
    g_rt->polygon.set_workspace_and_models(g_rt->workspace_dir, g_rt->models_dir);
    g_rt->start_inference_worker();
    g_rt->initialized.store(true);

    if (g_rt->callbacks.on_page0_updated) {
        g_rt->callbacks.on_page0_updated(g_rt->page0_markdown.c_str());
    }
    return IZANAMI_OK;
}

void izanami_shutdown(void) {
    if (!g_rt) return;
    g_rt->initialized.store(false);
    g_rt->stop_inference_worker();
    g_rt->voice.stop_speaking();
    g_rt->brain_local.unload_model();
    g_rt->vault.lock();
    g_rt->soul.shutdown();
    g_rt->arenas.shutdown();
    g_rt.reset();
}

int32_t izanami_submit_user_prompt(const char* utf8_prompt, bool agent_ui_mode) {
    if (!g_rt || !g_rt->initialized.load()) return IZANAMI_ERR_NOT_INIT;
    if (!utf8_prompt || utf8_prompt[0] == '\0') return IZANAMI_ERR_INVALID_ARG;

    {
        std::lock_guard<std::mutex> lock(g_rt->worker_mutex);
        if (g_rt->worker_stop.load()) return IZANAMI_ERR_NOT_INIT;
        g_rt->prompt_queue.push_back(PendingPromptTask{std::string(utf8_prompt), agent_ui_mode});
    }
    g_rt->worker_cv.notify_one();
    return IZANAMI_OK;
}

int32_t izanami_push_screen_state(const char* foreground_pkg, const ui_node_pod_t* nodes, size_t node_count) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->reflex.push_screen_state(foreground_pkg, nodes, node_count);
}

void izanami_interrupt_current_task(void) {
    if (!g_rt) return;
    g_rt->brain_local.interrupt();
    g_rt->voice.stop_speaking();
}

int32_t izanami_scan_model_folder(const char* folder_path, char* out_json_buf, size_t buf_len) {
    return izanami::ModelScanner::scan_folder_to_json(folder_path, out_json_buf, buf_len);
}

int32_t izanami_select_active_model(const char* gguf_path, const char* mmproj_path, int32_t n_ctx) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    g_rt->blackbox.create_checkpoint("model_hot_swap", false);
    const int32_t rc = g_rt->brain_local.load_model(gguf_path, mmproj_path, n_ctx);
    if (rc == IZANAMI_OK && !g_rt->scheduler.has_default_home_model()) {
        g_rt->scheduler.set_default_home_model("brain.local", gguf_path, mmproj_path);
    }
    return rc;
}

void izanami_unload_active_model(void) {
    if (!g_rt) return;
    g_rt->brain_local.unload_model();
    g_rt->scheduler.clear_default_home_model();
    g_rt->scheduler.release_current();
}

int32_t izanami_soul_set_baseline(const soul_vector_pod_t* baseline) {
    if (!g_rt || !baseline) return IZANAMI_ERR_INVALID_ARG;
    const int32_t rc = g_rt->soul.set_baseline(*baseline);
    if (g_rt->callbacks.on_soul_updated) g_rt->callbacks.on_soul_updated(baseline);
    return rc;
}

int32_t izanami_soul_get_current(soul_vector_pod_t* out_current) {
    if (!g_rt || !out_current) return IZANAMI_ERR_INVALID_ARG;
    *out_current = g_rt->soul.get_current();
    return IZANAMI_OK;
}

int32_t izanami_scratchpad_post(const char* channel, const char* author_fiber, const char* utf8_note) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->scratchpad.post(channel, author_fiber, utf8_note);
}

int32_t izanami_scratchpad_read(const char* channel, char* out_json_buf, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->scratchpad.read_json(channel, out_json_buf, buf_len);
}

int32_t izanami_scratchpad_clear_channel(const char* channel) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->scratchpad.clear_channel(channel);
}

int32_t izanami_gotcha_list(char* out_json_buf, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->gotchas.list_json(out_json_buf, buf_len);
}

int32_t izanami_gotcha_add_manual(const char* signature, const char* avoidance_rule) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->gotchas.add_rule(signature, avoidance_rule);
}

int32_t izanami_gotcha_delete(uint32_t gotcha_id) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->gotchas.delete_rule(gotcha_id);
}

int32_t izanami_skills_list(char* out_json_buf, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->hippocampus.list_skills_json(out_json_buf, buf_len);
}

int32_t izanami_hippocampus_consolidate_now(void) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->hippocampus.consolidate_now();
}

int32_t izanami_rag_index_folder(const char* folder_path, uint32_t* out_chunks_indexed) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->rag.index_folder(folder_path, out_chunks_indexed);
}

int32_t izanami_rag_query(const char* query_utf8, uint32_t top_k, char* out_json_buf, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->rag.query(query_utf8, top_k, out_json_buf, buf_len);
}

uint64_t izanami_blackbox_create_checkpoint(const char* reason) {
    if (!g_rt) return 0;
    return g_rt->blackbox.create_checkpoint(reason, false);
}

int32_t izanami_blackbox_rollback(uint64_t checkpoint_id) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    std::string restored;
    const int32_t rc = g_rt->blackbox.rollback(checkpoint_id, &restored);
    if (rc == IZANAMI_OK) {
        g_rt->page0_markdown = restored;
        if (g_rt->callbacks.on_page0_updated) g_rt->callbacks.on_page0_updated(restored.c_str());
    }
    return rc;
}

int32_t izanami_blackbox_list_checkpoints(char* out_json_buf, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->blackbox.list_checkpoints_json(out_json_buf, buf_len);
}

int32_t izanami_blackbox_get_last_crash_report(char* out_json_buf, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->blackbox.get_last_crash_report_json(out_json_buf, buf_len);
}

int32_t izanami_register_av_callbacks(on_avatar_morph_fn on_morph, on_tts_pcm_chunk_fn on_pcm, on_duplex_barge_in_fn on_barge_in) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    g_rt->lipsync.set_morph_callback(on_morph);
    g_rt->voice.set_callbacks(on_pcm, on_barge_in);
    return IZANAMI_OK;
}

int32_t izanami_voice_set_config(const voice_config_pod_t* config) {
    if (!g_rt || !config) return IZANAMI_ERR_INVALID_ARG;
    return g_rt->voice.set_config(*config);
}

int32_t izanami_voice_push_mic_pcm(const int16_t* pcm_samples, size_t sample_count, int32_t sample_rate_hz) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->voice.push_mic_pcm(pcm_samples, sample_count, sample_rate_hz);
}

int32_t izanami_voice_speak_text(const char* utf8_text) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->voice.speak_text(utf8_text);
}

void izanami_voice_stop_speaking(void) {
    if (!g_rt) return;
    g_rt->voice.stop_speaking();
}

int32_t izanami_avatar_set_mode(avatar_display_mode_t mode) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->avatar.set_mode(mode);
}

int32_t izanami_avatar_key_checkerboard_rgba(uint8_t* rgba_pixels, int32_t width, int32_t height, int32_t stride) {
    return izanami::AvatarAlphaKeyer::key_checkerboard_rgba(rgba_pixels, width, height, stride);
}

int32_t izanami_avatar_set_anchors(avatar_display_mode_t mode, const avatar_anchor_pod_t* anchors) {
    if (!g_rt || !anchors) return IZANAMI_ERR_INVALID_ARG;
    return g_rt->avatar.set_anchors(mode, *anchors);
}

int32_t izanami_avatar_get_anchors(avatar_display_mode_t mode, avatar_anchor_pod_t* out_anchors) {
    if (!g_rt || !out_anchors) return IZANAMI_ERR_INVALID_ARG;
    return g_rt->avatar.get_anchors(mode, out_anchors);
}

int32_t izanami_vault_unlock_with_master(const uint8_t* master_key_32b) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->vault.unlock_with_master(master_key_32b);
}

void izanami_vault_lock(void) {
    if (!g_rt) return;
    g_rt->vault.lock();
}

int32_t izanami_vault_store(const char* key_name, const uint8_t* secret_bytes, size_t secret_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->vault.store(key_name, secret_bytes, secret_len);
}

int32_t izanami_vault_list_keys(char* out_json_keys, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->vault.list_keys_json(out_json_keys, buf_len);
}

int32_t izanami_vault_delete(const char* key_name) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->vault.delete_key(key_name);
}

int32_t izanami_remote_register_profile(const remote_model_profile_pod_t* profile) {
    if (!g_rt || !profile) return IZANAMI_ERR_INVALID_ARG;
    return g_rt->brain_remote.register_profile(*profile);
}

int32_t izanami_remote_activate_profile(const char* profile_id) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->brain_remote.activate_profile(profile_id);
}

int32_t izanami_remote_get_token_stats(online_token_stats_pod_t* out_stats) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->brain_remote.get_token_stats(out_stats);
}

int32_t izanami_remote_reset_session_tokens(void) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->brain_remote.reset_session_tokens();
}

int32_t izanami_remote_set_budget_threshold(uint64_t max_tokens) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->brain_remote.set_budget_threshold(max_tokens);
}

int32_t izanami_stem_solve(stem_domain_t domain, const char* expression_or_json, char* out_verified_result, size_t buf_len, bool* out_is_verified) {
    return izanami::StemMathEngine::solve(domain, expression_or_json, out_verified_result, buf_len, out_is_verified);
}

int32_t izanami_gamelab_push_rgba_frame(const uint8_t* rgba_ptr, int32_t width, int32_t height, int32_t stride, bool force_vlm) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->gamelab.push_rgba_frame(rgba_ptr, width, height, stride, force_vlm);
}

int32_t izanami_gamelab_record_macro_step(float norm_x, float norm_y, int32_t delay_ms) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->gamelab.record_macro_step(norm_x, norm_y, delay_ms);
}

int32_t izanami_gamelab_replay_macro(const char* macro_name, float jitter_radius_px) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->gamelab.replay_macro(macro_name, jitter_radius_px);
}

int32_t izanami_register_ui_control_callbacks(on_navigate_internal_fn on_navigate, on_tiles_updated_fn on_tiles_updated) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    g_rt->self_ctrl.set_navigate_callback(on_navigate);
    g_rt->plugin_forge.set_tiles_callback(on_tiles_updated);
    g_rt->asset_library.set_navigate_callback(on_navigate);
    return IZANAMI_OK;
}

int32_t izanami_verifier_exec(verifier_opcode_t op, target_cpu_arch_t arch, const char* input_payload, char* out_json_result, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->verifier.exec(op, arch, input_payload, out_json_result, buf_len);
}

int32_t izanami_rea_inspect_target(const char* target_path, const char* mode, char* out_evidence_json, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->reverse_craft.rea_inspect_target(target_path, mode, out_evidence_json, buf_len);
}

int32_t izanami_craft_start_rebuild(const char* target_uri_or_path, const char* spec_prompt, bool deep_mode, char* out_job_id, size_t id_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->reverse_craft.craft_start_rebuild(target_uri_or_path, spec_prompt, deep_mode, out_job_id, id_len);
}

int32_t izanami_plugins_list_fibers(char* out_json_buf, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->plugin_forge.list_fibers_json(out_json_buf, buf_len);
}

int32_t izanami_plugins_list_tiles(char* out_json_tiles, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->plugin_forge.list_tiles_json(out_json_tiles, buf_len);
}

int32_t izanami_plugins_compile_and_load(const char* plugin_name, const char* cpp_source_code, char* out_compiler_log, size_t log_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->plugin_forge.compile_and_load(plugin_name, cpp_source_code, out_compiler_log, log_len);
}

int32_t izanami_plugins_unload(const char* plugin_name) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->plugin_forge.unload(plugin_name);
}

int32_t izanami_vscode_open_file(const char* rel_path, int32_t line_number) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->self_ctrl.vscode_open_file(rel_path, line_number);
}

int32_t izanami_github_trigger_and_poll_ci(const char* repo_slug, const char* workflow_file, char* out_status_json, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->self_ctrl.github_trigger_and_poll_ci(repo_slug, workflow_file, out_status_json, buf_len);
}

// v0.6 C ABI Exports
int32_t izanami_godot_cli_exec(const char* project_dir, const char* cli_args, char* out_log_buf, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->creative_cli.exec_headless(project_dir, cli_args, out_log_buf, buf_len);
}

int32_t izanami_blender_cli_exec(const char* blend_or_py_path, const char* cli_args, char* out_log_buf, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->creative_cli.exec_background(blend_or_py_path, cli_args, out_log_buf, buf_len);
}

int32_t izanami_image_generate_offline(const image_gen_request_pod_t* req) {
    if (!g_rt || !req) return IZANAMI_ERR_INVALID_ARG;
    return g_rt->image_gen.generate_offline(*req);
}

int32_t izanami_vector_dispatch_strokes(const vector_stroke_pod_t* strokes, size_t stroke_count) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->vector_strokes.dispatch_strokes(strokes, stroke_count);
}

int32_t izanami_context_set_slot_budgets(const slot_budget_pod_t* budgets) {
    if (!g_rt || !budgets) return IZANAMI_ERR_INVALID_ARG;
    return g_rt->brain_local.set_slot_budgets(*budgets);
}

int32_t izanami_brain_set_draft_model(const char* draft_gguf_path, int32_t n_draft_tokens) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->brain_local.set_draft_model(draft_gguf_path, n_draft_tokens);
}

int32_t izanami_remote_get_provider_breakdown(char* out_json_buf, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->brain_remote.get_provider_breakdown_json(out_json_buf, buf_len);
}

int32_t izanami_remote_export_ledger(const char* export_path, bool as_csv) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->brain_remote.export_ledger(export_path, as_csv);
}

// v0.7 C ABI Exports — Agentic Browser Bridge
int32_t izanami_register_browser_callback(on_browser_command_fn on_browser_cmd) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    g_rt->browser_agent.set_command_callback(on_browser_cmd);
    return IZANAMI_OK;
}

int32_t izanami_browser_dispatch(const browser_command_pod_t* cmd) {
    if (!g_rt || !cmd) return IZANAMI_ERR_INVALID_ARG;
    return g_rt->browser_agent.dispatch(*cmd);
}

int32_t izanami_browser_push_dom_snapshot(const char* url,
                                          const char* title,
                                          const char* clean_markdown,
                                          const char* interactive_elements_json,
                                          bool auto_ingest_rag) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->browser_agent.push_dom_snapshot(url, title, clean_markdown, interactive_elements_json, auto_ingest_rag);
}

bool izanami_browser_should_block_url(const char* url, bool is_bot_worker) {
    if (!g_rt) return false;
    return g_rt->browser_agent.should_block_url(url, is_bot_worker);
}

int32_t izanami_register_shared_arena_buffer(void* direct_ptr, size_t capacity) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->browser_agent.register_shared_arena_buffer(direct_ptr, capacity);
}

// v0.7 C ABI Exports — HKUDS/CLI-Anything & cli-anything-hub
int32_t izanami_clianything_hub_search(const char* keyword, char* out_json_buf, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->cli_anything.hub_search(keyword, out_json_buf, buf_len);
}

int32_t izanami_clianything_hub_install(const char* cli_name, char* out_log_buf, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->cli_anything.hub_install(cli_name, out_log_buf, buf_len);
}

int32_t izanami_clianything_generate_harness(const char* target_repo_or_api,
                                             const char* output_name,
                                             char* out_log_buf,
                                             size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->cli_anything.generate_harness(target_repo_or_api, output_name, out_log_buf, buf_len);
}

int32_t izanami_clianything_run_json(const char* cli_binary,
                                     const char* args_json,
                                     char* out_result_json,
                                     size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->cli_anything.run_json(cli_binary, args_json, out_result_json, buf_len);
}

// v0.7 C ABI Exports — Autonomous Research & Self-Improvement Scaler
int32_t izanami_research_start_mission(const char* topic_or_goal,
                                       int32_t max_pages,
                                       bool synthesize_skill_or_cli,
                                       char* out_mission_id,
                                       size_t id_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->research_scaler.start_mission(topic_or_goal, max_pages, synthesize_skill_or_cli, out_mission_id, id_len);
}

int32_t izanami_research_get_status(const char* mission_id, char* out_status_json, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->research_scaler.get_status(mission_id, out_status_json, buf_len);
}

void izanami_research_stop_mission(const char* mission_id) {
    if (!g_rt) return;
    g_rt->research_scaler.stop_mission(mission_id);
}

// v0.7 C ABI Exports — Zero-Copy Asset Library
int32_t izanami_assets_scan_and_index(const char* root_folder, uint32_t* out_total_indexed) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->asset_library.scan_and_index(root_folder, out_total_indexed);
}

int32_t izanami_assets_query(asset_category_t category,
                             const char* search_query,
                             uint32_t top_k,
                             char* out_json_buf,
                             size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->asset_library.query(category, search_query, top_k, out_json_buf, buf_len);
}

int32_t izanami_assets_register_generated(asset_category_t category,
                                          const char* file_path,
                                          const char* tags_csv,
                                          const char* description) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->asset_library.register_generated(category, file_path, tags_csv, description, "Generated");
}

int32_t izanami_assets_send_to_target(uint32_t asset_id, const char* target_tool) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->asset_library.send_to_target(asset_id, target_tool);
}

// v0.7 C ABI Exports — Deterministic Multi-Language Code Audit Gate
int32_t izanami_audit_run(const char* target_path,
                          const char* language_hint,
                          char* out_unified_json,
                          size_t buf_len,
                          uint32_t* out_critical_count) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->code_auditor.run_audit(target_path, language_hint, out_unified_json, buf_len, out_critical_count);
}

// v0.8 C ABI Exports — C++ Libs Manager
int32_t izanami_cpplib_list_catalog(const char* search_query, char* out_json_buf, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->cpp_libs.list_catalog_json(search_query, out_json_buf, buf_len);
}

int32_t izanami_cpplib_install_from_git(const char* lib_id,
                                        const char* git_url,
                                        const char* git_tag,
                                        const char* cmake_flags,
                                        bool target_android_arm64,
                                        char* out_build_log,
                                        size_t log_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->cpp_libs.install_from_git(lib_id, git_url, git_tag, cmake_flags, target_android_arm64, out_build_log, log_len);
}

int32_t izanami_cpplib_list_installed(char* out_json_buf, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->cpp_libs.list_installed_json(out_json_buf, buf_len);
}

int32_t izanami_cpplib_remove(const char* lib_id) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->cpp_libs.remove(lib_id);
}

// v0.8 C ABI Exports — Zero-Allocation Lock-Free SPSC Gesture Ring Buffer
int32_t izanami_ring_bind_shared_buffer(void* direct_ptr, size_t capacity_bytes) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    izanami::prewarm_mmap_region(direct_ptr, capacity_bytes);
    return g_rt->gesture_ring.bind_shared_buffer(direct_ptr, capacity_bytes);
}

// v0.8 C ABI Exports — Persistent Kernel KV-Cache Snapshot
int32_t izanami_brain_save_kernel_kv_snapshot(const char* snapshot_path) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->brain_local.save_kernel_kv_snapshot(snapshot_path);
}

int32_t izanami_brain_load_kernel_kv_snapshot(const char* snapshot_path) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->brain_local.load_kernel_kv_snapshot(snapshot_path);
}

// v0.9 C ABI Exports — Zero-Copy Archive Tool
int32_t izanami_archive_list(const char* archive_path, char* out_json_buf, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->archive_zip.list_entries(archive_path, out_json_buf, buf_len);
}

int32_t izanami_archive_extract(const char* archive_path, const char* dest_dir, bool zero_copy_mmap) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->archive_zip.extract(archive_path, dest_dir, zero_copy_mmap);
}

int32_t izanami_archive_compress(const char* source_dir_or_file, const char* out_zip_path, int32_t compression_level) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->archive_zip.compress(source_dir_or_file, out_zip_path, compression_level);
}

// v0.9 C ABI Exports — Offline APK Compiler & Signer
int32_t izanami_apk_compile_offline(const char* project_dir, const char* project_type,
                                    const char* out_apk_path, char* out_build_log, size_t log_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->apk_builder.compile_offline(project_dir, project_type, out_apk_path, out_build_log, log_len);
}

// v0.9 C ABI Exports — Expanded Software & Binary Architecture Suite
int32_t izanami_bin_diff_and_symbols(const char* bin_a_path, const char* bin_b_path,
                                     char* out_diff_json, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->binary_suite.diff_and_symbols(bin_a_path, bin_b_path, out_diff_json, buf_len);
}

int32_t izanami_bin_trace_execution(const char* target_bin_path, const char* args_str,
                                    char* out_trace_json, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->binary_suite.trace_execution(target_bin_path, args_str, out_trace_json, buf_len);
}

int32_t izanami_pcap_to_cpp_struct(const char* pcap_path, char* out_cpp_header, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->binary_suite.pcap_to_cpp_struct(pcap_path, out_cpp_header, buf_len);
}

// v0.9 C ABI Exports — 144Hz ROI HUD Watcher, SoC Thermal Telemetry & ROG AirTriggers
int32_t izanami_gamelab_set_roi_boxes(const hud_roi_box_pod_t* boxes, size_t count) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->game_roi.set_roi_boxes(boxes, count);
}

int32_t izanami_hw_get_thermal_and_fps(float* out_soc_temp_c, float* out_current_fps) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->game_roi.get_thermal_and_fps(out_soc_temp_c, out_current_fps);
}

int32_t izanami_hw_on_airtrigger_event(int32_t trigger_side, bool is_pressed) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->game_roi.on_airtrigger_event(trigger_side, is_pressed);
}

// v0.9 C ABI Exports — Procedural DSP SFX & PBR Texture Generator
int32_t izanami_dsp_generate_sfx_wav(sfx_preset_t preset, float pitch_hz, float duration_sec,
                                     uint32_t seed, const char* out_wav_path) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->media_dsp.generate_sfx_wav(preset, pitch_hz, duration_sec, seed, out_wav_path);
}

int32_t izanami_pbr_generate_maps(const char* albedo_png_path, const char* out_normal_png,
                                  const char* out_roughness_png, float bump_strength) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->media_dsp.generate_pbr_maps(albedo_png_path, out_normal_png, out_roughness_png, bump_strength);
}

// v1.0 C ABI Exports — Polygon Cross-Language Transpiler, Advanced Maths & NEON SIMD Assembly
int32_t izanami_polygon_analyze_project(const char* source_path, char* out_dep_graph_json, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->polygon.analyze_project(source_path, out_dep_graph_json, buf_len);
}

int32_t izanami_polygon_convert(const polygon_job_pod_t* job, char* out_report_json, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->polygon.convert(job, out_report_json, buf_len);
}

int32_t izanami_stem_solve_advanced(advanced_math_mode_t mode, int32_t precision_bits,
                                    const char* expr_or_tensor_json,
                                    char* out_proof_markdown, size_t buf_len, bool* out_verified) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return izanami::StemMathEngine::solve_advanced(mode, precision_bits, expr_or_tensor_json, out_proof_markdown, buf_len, out_verified);
}

int32_t izanami_asm_emulate_with_neon(target_cpu_arch_t arch, const char* asm_or_hex,
                                      char* out_gp_and_neon_json, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->verifier.exec(VERIFIER_OP_ASM_EMULATE_NEON, arch, asm_or_hex, out_gp_and_neon_json, buf_len);
}

int32_t izanami_asm_lift_to_cpp20(target_cpu_arch_t arch, const char* asm_or_hex,
                                  char* out_cpp20_code, size_t buf_len) {
    if (!g_rt) return IZANAMI_ERR_NOT_INIT;
    return g_rt->polygon.lift_asm_to_cpp20(arch, asm_or_hex, out_cpp20_code, buf_len);
}

} // extern "C"
