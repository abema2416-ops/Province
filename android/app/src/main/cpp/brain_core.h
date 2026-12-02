// The residents' brain: a small language model run by llama.cpp on the phone's processor.
#pragma once
#include <functional>
#include <string>
#include <vector>

struct BrainMsg { std::string role, content; };
bool brain_load(const std::string & path, int threads);
// Builds the chat with the model's own template, generates up to max_tokens; on_piece gets every complete piece of text.
std::string brain_generate(const std::vector<BrainMsg> & msgs, int max_tokens, float temp, const std::function<void(const std::string &)> & on_piece);
