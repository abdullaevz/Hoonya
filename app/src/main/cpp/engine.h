#pragma once

#include <atomic>
#include <cstdint>
#include <string>
#include <vector>

struct llama_model;
struct llama_context;
struct llama_sampler;

namespace honya {

struct Answer {
    bool ok = false;
    int error = 0;  // what llama_decode returned, or 100 when the text does not fit
    std::string text;
    int prompt_tokens = 0;
    int answer_tokens = 0;
    int64_t prompt_us = 0;
    int64_t answer_us = 0;
};

// Loads the processor code found in the folder. Needed once, before the first model.
void prepare(const std::string & library_folder);

// Names the processor code in use, for the speed report.
std::string processor();

// Runs one language model. Not safe to use from two threads at once, except for cancel().
class Engine {
public:
    static Engine * open(const std::string & model_path, int threads);
    ~Engine();

    Engine(const Engine &) = delete;
    Engine & operator=(const Engine &) = delete;

    void set_threads(int threads);
    Answer ask(const std::string & prompt, int max_tokens);
    void cancel() { cancelled = true; }

private:
    Engine() = default;

    llama_model * model = nullptr;
    llama_context * context = nullptr;
    llama_sampler * sampler = nullptr;
    std::atomic<bool> cancelled{false};
    // The last prompt, which is still in the model's memory. Prompts begin with the same instruction,
    // so only the part that differs has to be read.
    std::vector<int32_t> held;
};

}  // namespace honya
