// Computer-side check of the engine, see CMakeLists.txt. Prompts are separated by a line with "---".
#include <cstdio>
#include <fstream>
#include <memory>
#include <sstream>

#include "engine.h"

int main(int argc, char ** argv) {
    if (argc < 3) return 2;
    honya::prepare("");
    printf("%s\n", honya::processor().c_str());
    std::unique_ptr<honya::Engine> engine(honya::Engine::open(argv[1], 4));
    if (!engine) { printf("model not opened\n"); return 1; }
    std::ifstream file(argv[2], std::ios::binary);
    std::string line, prompt;
    auto run = [&] {
        honya::Answer a = engine->ask(prompt, 400);
        printf("[%s %d+%d tokens, %.2f+%.2f s]\n%s\n", a.ok ? "ok" : "failed", a.prompt_tokens, a.answer_tokens,
               a.prompt_us / 1e6, a.answer_us / 1e6, a.text.c_str());
        prompt.clear();
    };
    while (std::getline(file, line)) {
        if (line == "---") run();
        else prompt += (prompt.empty() ? "" : "\n") + line;
    }
    if (!prompt.empty()) run();
    return 0;
}
