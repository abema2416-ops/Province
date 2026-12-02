// A check of the residents' neural network on the build machine: three questions to one resident.
import { pipeline, env } from '@huggingface/transformers';
env.allowRemoteModels = false; env.localModelPath = process.argv[2];
const t0 = Date.now();
const gen = await pipeline('text-generation', 'onnx-community/Qwen2.5-0.5B-Instruct', { dtype: process.argv[3] || 'q8' });
const rules = 'Ты играешь роль жителя в экономической игре «Провинция». Отвечай ТОЛЬКО как этот человек: от первого лица, по-русски, живо и разговорно, 1–3 коротких предложения. Не говори, что ты ИИ или персонаж игры. Не выдумывай чисел, которых нет ниже. Если тебе не доверяют — отвечай суше и осторожнее; если уважают — теплее.';
const card = 'Тебя зовут Леонид Григорьевич Агафонов. Мужчина, 44 лет. Живёшь: Берёзогорск. Работа: врач, получаешь около $2 007 в месяц. Образование: университет. Характер: общительный, колючий. Главное для тебя: семья и дети. Семья: жена Нелли, детей 2. Жильё: старая пятиэтажка. К управляющему фондом ты относишься так: присматриваешься (50 из 100). Что ты знаешь об области: жителей 38 472, безработица 6%, настроение людей 53 из 100. Главная беда: медицины мало.';
let out = `Загрузка модели: ${((Date.now() - t0) / 1000).toFixed(1)} с\n\n`;
for (const q of ['Здравствуйте! Как у вас дела?', 'Что нужно построить в городе в первую очередь?', 'Вы мне доверяете?']) {
  const t1 = Date.now();
  const r = await gen([{ role: 'system', content: rules + '\n\nКто ты:\n' + card }, { role: 'user', content: q }], { max_new_tokens: 90, do_sample: false, repetition_penalty: 1.15 });
  const a = r[0].generated_text.at(-1).content;
  out += `— ${q}\n— ${a}\n(${((Date.now() - t1) / 1000).toFixed(1)} с)\n\n`;
}
console.log(out);
await import('node:fs').then(fs => fs.writeFileSync('llm-test.txt', out));
