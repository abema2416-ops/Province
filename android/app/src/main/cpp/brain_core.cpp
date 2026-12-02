#include "brain_core.h"
#include "llama.h"
#include <cstring>
#include <ctime>
#include <algorithm>

static llama_model * g_model = nullptr;
static const llama_vocab * g_vocab = nullptr;
static int g_threads = 4;

bool brain_load(const std::string & path, int threads) {
  if (g_model) return true;
  llama_backend_init();
  llama_model_params mp = llama_model_default_params();
  mp.n_gpu_layers = 0;
  g_model = llama_model_load_from_file(path.c_str(), mp);
  if (!g_model) return false;
  g_vocab = llama_model_get_vocab(g_model);
  g_threads = threads > 0 ? threads : 4;
  return true;
}

// the longest prefix of s that is whole UTF-8 (a token can end in the middle of a Russian letter)
static size_t utf8_whole(const std::string & s) {
  size_t i = 0, n = s.size(), ok = 0;
  while (i < n) {
    unsigned char c = (unsigned char) s[i]; size_t len = c < 0x80 ? 1 : (c >> 5) == 6 ? 2 : (c >> 4) == 14 ? 3 : (c >> 3) == 30 ? 4 : 1;
    if (i + len > n) break; i += len; ok = i;
  }
  return ok;
}

std::string brain_generate(const std::vector<BrainMsg> & msgs, int max_tokens, float temp, const std::function<void(const std::string &)> & on_piece) {
  if (!g_model) return "";
  // the chat in the model's own format
  std::vector<llama_chat_message> chat; for (auto & m : msgs) chat.push_back({ m.role.c_str(), m.content.c_str() });
  const char * tmpl = llama_model_chat_template(g_model, nullptr);
  std::vector<char> buf(16384);
  int n = llama_chat_apply_template(tmpl, chat.data(), chat.size(), true, buf.data(), (int) buf.size());
  if (n > (int) buf.size()) { buf.resize(n + 1); n = llama_chat_apply_template(tmpl, chat.data(), chat.size(), true, buf.data(), (int) buf.size()); }
  if (n < 0) return "";
  std::string prompt(buf.data(), n);
  int nt = -llama_tokenize(g_vocab, prompt.c_str(), (int) prompt.size(), nullptr, 0, true, true);
  std::vector<llama_token> toks(nt);
  llama_tokenize(g_vocab, prompt.c_str(), (int) prompt.size(), toks.data(), nt, true, true);
  // a fresh context for every question: simple and the same in every version of llama.cpp
  llama_context_params cp = llama_context_default_params();
  cp.n_ctx = std::max(1024, nt + max_tokens + 16); cp.n_batch = cp.n_ctx; cp.n_threads = g_threads; cp.n_threads_batch = g_threads;
  llama_context * ctx = llama_init_from_model(g_model, cp);
  if (!ctx) return "";
  llama_sampler * sm = llama_sampler_chain_init(llama_sampler_chain_default_params());
  llama_sampler_chain_add(sm, llama_sampler_init_penalties(64, 1.12f, 0.0f, 0.0f));
  llama_sampler_chain_add(sm, llama_sampler_init_top_k(40));
  llama_sampler_chain_add(sm, llama_sampler_init_top_p(0.9f, 1));
  llama_sampler_chain_add(sm, llama_sampler_init_temp(temp));
  llama_sampler_chain_add(sm, llama_sampler_init_dist((uint32_t) time(nullptr)));
  std::string out, pend;
  if (llama_decode(ctx, llama_batch_get_one(toks.data(), (int) toks.size())) == 0) {
    for (int i = 0; i < max_tokens; i++) {
      llama_token t = llama_sampler_sample(sm, ctx, -1);
      if (llama_vocab_is_eog(g_vocab, t)) break;
      char pb[256]; int pn = llama_token_to_piece(g_vocab, t, pb, sizeof(pb), 0, false);
      if (pn > 0) { pend.append(pb, pn); size_t w = utf8_whole(pend); if (w) { std::string piece = pend.substr(0, w); pend.erase(0, w); out += piece; on_piece(piece); } }
      if (llama_decode(ctx, llama_batch_get_one(&t, 1)) != 0) break;
    }
  }
  llama_sampler_free(sm); llama_free(ctx);
  return out;
}
