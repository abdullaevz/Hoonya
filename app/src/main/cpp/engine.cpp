#include "engine.h"

#include <algorithm>
#include <vector>

#include "ggml-backend.h"
#include "llama.h"

namespace honya {

namespace {
constexpr int CONTEXT = 2048;
constexpr int BATCH = 512;
}

void prepare(const std::string & library_folder) {
    static bool done = false;
    if (done) return;
    done = true;
    llama_log_set([](ggml_log_level, const char *, void *) {}, nullptr);
    if (library_folder.empty()) ggml_backend_load_all();
    else ggml_backend_load_all_from_path(library_folder.c_str());
    llama_backend_init();
}

std::string processor() {
    std::string names;
    for (size_t i = 0; i < ggml_backend_reg_count(); i++) {
        ggml_backend_reg_t reg = ggml_backend_reg_get(i);
        auto features = (ggml_backend_get_features_t) ggml_backend_reg_get_proc_address(reg, "ggml_backend_get_features");
        names += ggml_backend_reg_name(reg);
        if (!features) continue;
        for (ggml_backend_feature * f = features(reg); f && f->name; f++) {
            if (std::string(f->value) != "0") names += std::string(" ") + f->name;
        }
    }
    return names;
}

Engine * Engine::open(const std::string & model_path, int threads) {
    llama_model_params model_params = llama_model_default_params();
    model_params.n_gpu_layers = 0;
    llama_model * model = llama_model_load_from_file(model_path.c_str(), model_params);
    if (!model) return nullptr;

    llama_context_params params = llama_context_default_params();
    params.n_ctx = CONTEXT;
    params.n_batch = BATCH;
    params.n_ubatch = BATCH;
    params.n_threads = threads;
    params.n_threads_batch = threads;
    llama_context * context = llama_init_from_model(model, params);
    if (!context) {
        llama_model_free(model);
        return nullptr;
    }

    auto * engine = new Engine();
    engine->model = model;
    engine->context = context;
    // The most likely word every time, so the same balloon always gets the same translation.
    engine->sampler = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(engine->sampler, llama_sampler_init_penalties(
        llama_vocab_n_tokens(llama_model_get_vocab(model)), 64, 1.05f, 0.0f, 0.0f));
    llama_sampler_chain_add(engine->sampler, llama_sampler_init_greedy());
    llama_set_abort_callback(context, [](void * self) { return static_cast<Engine *>(self)->cancelled.load(); }, engine);
    return engine;
}

Engine::~Engine() {
    if (sampler) llama_sampler_free(sampler);
    if (context) llama_free(context);
    if (model) llama_model_free(model);
}

void Engine::set_threads(int threads) {
    llama_set_n_threads(context, threads, threads);
}

Answer Engine::ask(const std::string & prompt, int max_tokens) {
    Answer answer;
    cancelled = false;
    const llama_vocab * vocab = llama_model_get_vocab(model);

    std::vector<llama_token> tokens(prompt.size() + 8);
    const int count = llama_tokenize(vocab, prompt.c_str(), (int32_t) prompt.size(), tokens.data(), (int32_t) tokens.size(), false, true);
    if (count <= 0 || count + max_tokens > CONTEXT) {
        answer.error = 100;
        return answer;
    }
    tokens.resize(count);
    answer.prompt_tokens = count;

    // The last token is always read again, because the first word of the answer comes from it.
    int known = 0;
    while (known < count - 1 && known < (int) held.size() && held[known] == tokens[known]) known++;
    held.clear();
    llama_memory_t memory = llama_get_memory(context);
    if (!llama_memory_seq_rm(memory, 0, known, -1)) {
        llama_memory_clear(memory, true);
        known = 0;
    }
    llama_sampler_reset(sampler);

    const int64_t started = llama_time_us();
    for (int at = known; at < count; at += BATCH) {
        answer.error = llama_decode(context, llama_batch_get_one(tokens.data() + at, std::min(BATCH, count - at)));
        if (answer.error != 0) return answer;
    }
    held = tokens;
    const int64_t read = llama_time_us();
    answer.prompt_us = read - started;

    for (int i = 0; i < max_tokens; i++) {
        llama_token token = llama_sampler_sample(sampler, context, -1);
        if (llama_vocab_is_eog(vocab, token)) break;
        char piece[256];
        const int length = llama_token_to_piece(vocab, token, piece, sizeof(piece), 0, false);
        if (length > 0) answer.text.append(piece, length);
        answer.answer_tokens++;
        if (cancelled) return answer;
        answer.error = llama_decode(context, llama_batch_get_one(&token, 1));
        if (answer.error != 0) return answer;
    }
    answer.answer_us = llama_time_us() - read;
    answer.ok = !cancelled;
    return answer;
}

}  // namespace honya
