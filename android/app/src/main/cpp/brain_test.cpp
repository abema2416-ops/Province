// The same brain on the build machine: a few questions to one resident, to check the Russian and the speed.
#include "brain_core.h"
#include <chrono>
#include <cstdio>
#include <thread>
int main(int argc, char ** argv) {
  if (argc < 2 || !brain_load(argv[1], (int) std::thread::hardware_concurrency())) { printf("НЕ ЗАГРУЗИЛАСЬ\n"); return 1; }
  std::string sys = "Ты — живой человек, житель провинции. Говори только от своего имени, по-русски, коротко (1–2 предложения), просто и по-житейски, как в разговоре на улице. Никогда не говори, что ты ИИ или помощник, не предлагай помощь. Отвечай на сам вопрос.\n\nКто ты: Леонид Агафонов, 44 года, врач в поликлинике города Берёзогорск. Жена Нелли, двое детей. Живёте в старой пятиэтажке. Характер: общительный, немного колючий. Тебе важна семья. Управляющему фондом (он с тобой говорит) ты пока не очень доверяешь (40 из 100). В городе мало врачей, безработица 6%.\n\nПример, как ты говоришь:\n— Как жизнь?\n— Да помаленьку. Работы выше крыши, а зарплата всё та же.";
  const char * qs[] = { "Здравствуйте! Как у вас дела?", "Что нужно построить в городе в первую очередь?", "Вы мне доверяете?", "Расскажите про свою семью.", "Почему небо голубое?", "Ты дурак!" };
  for (auto q : qs) {
    auto t0 = std::chrono::steady_clock::now(); int pieces = 0;
    std::string a = brain_generate({ { "system", sys }, { "user", q } }, 80, 0.6f, [&](const std::string &) { pieces++; });
    double s = std::chrono::duration<double>(std::chrono::steady_clock::now() - t0).count();
    printf("— %s\n— %s\n  (%.1f с, %d кусков)\n", q, a.c_str(), s, pieces); fflush(stdout);
  }
}
