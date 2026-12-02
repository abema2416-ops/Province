// Which small neural network talks best like a living resident (in Russian)? Several models, the same questions.
import { pipeline, env } from '@huggingface/transformers';
import fs from 'node:fs';
env.allowRemoteModels = false; env.localModelPath = process.argv[2];
const models = JSON.parse(fs.readFileSync(process.argv[3], 'utf8'));
const rules = 'Ты — живой человек, житель провинции. Говори только от своего имени, по-русски, коротко (1–2 предложения), просто и по-житейски, как в разговоре на улице. Никогда не говори, что ты ИИ или помощник, не предлагай помощь. Отвечай на сам вопрос.';
const card = 'Ты — Леонид Агафонов, 44 года, врач в поликлинике города Берёзогорск. Жена Нелли, двое детей. Живёте в старой пятиэтажке. Характер: общительный, немного колючий. Тебе важна семья. Управляющему фондом (он с тобой говорит) ты пока не очень доверяешь. В городе мало врачей, безработица 6%.';
const shots = [['Как жизнь?', 'Да помаленьку. Работы выше крыши, а зарплата всё та же.'], ['Что думаете о новом мосте?', 'Мост — дело хорошее. Только дороги к нему так и не сделали.']];
const qs = ['Здравствуйте! Как у вас дела?', 'Что нужно построить в городе в первую очередь?', 'Вы мне доверяете?', 'Расскажите про свою семью.', 'Почему небо голубое?'];
let out = '';
for (const m of models) {
  out += `\n===== ${m.id} (${m.dtype}) =====\n`;
  try {
    const t0 = Date.now(); const gen = await pipeline('text-generation', m.id, { dtype: m.dtype }); out += `загрузка ${((Date.now() - t0) / 1000).toFixed(1)} с\n`;
    for (const q of qs) {
      const msgs = [{ role: m.nosys ? 'user' : 'system', content: rules + '\n\n' + card + '\n\nПример, как ты говоришь:\n' + shots.map(s => '— ' + s[0] + '\n— ' + s[1]).join('\n') }];
      if (m.nosys) msgs.push({ role: 'assistant', content: 'Понял.' });
      msgs.push({ role: 'user', content: q });
      const t1 = Date.now(); const r = await gen(msgs, { max_new_tokens: 80, do_sample: false, repetition_penalty: 1.1 });
      const a = r[0].generated_text.at(-1).content.trim(); const n = (await gen.tokenizer(a)).input_ids.dims.at(-1);
      out += `— ${q}\n— ${a}\n  (${((Date.now() - t1) / 1000).toFixed(1)} с, ${n} токенов)\n`;
    }
  } catch (e) { out += 'ОШИБКА: ' + e.message + '\n'; }
  fs.writeFileSync('bench.txt', out);
}
console.log(out);
