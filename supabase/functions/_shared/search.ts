// Пошук підрядка в розшифрованому тексті: нормалізація й фрагмент із підсвіткою.
// Без залежностей від БД і ключів — щоб логіку можна було перевірити окремо.
// Ту саму нормалізацію повторює десктоп (utils/SearchText.java): клієнт шукає текстові
// повідомлення локально, сервер — голосові, і збіги мають поводитися однаково.

/**
 * Регістр і дрібні відмінності письма, які людина не вважає різними: «Ё»→«е», різні апострофи
 * (’ ʼ ‘ ` ´) → «'», перенос рядка, табуляція й нерозривний пробіл → пробіл. Довжина в UTF-16
 * не змінюється, тож позиції збігів у нормалізованому рядку збігаються з позиціями в оригіналі
 * (символи, які при зміні регістру «розростаються», лишаємо як є).
 */
export function fold(s: string): string {
  let out = ''
  for (const ch of s) {
    let c = ch.toLowerCase()
    if (c.length !== ch.length) c = ch
    if (c === 'ё') c = 'е'
    else if (c === '’' || c === 'ʼ' || c === '‘' || c === '`' || c === '´') c = "'"
    else if (c === '\n' || c === '\r' || c === '\t' || c === '\u00a0') c = ' '
    out += c
  }
  return out
}

/** Пробіли по краях і повтори пробілів у запиті прибираємо, регістр — через fold. */
export function foldQuery(q: string): string {
  return fold(q.replace(/\s+/g, ' ').trim())
}

/** Усі неперетинні входження needle (уже нормалізованого) у текст. [start, end) у UTF-16. */
export function findHits(text: string, needle: string): Array<[number, number]> {
  const hits: Array<[number, number]> = []
  if (!needle) return hits
  const hay = fold(text)
  for (let i = hay.indexOf(needle); i >= 0; i = hay.indexOf(needle, i + needle.length)) {
    hits.push([i, i + needle.length])
  }
  return hits
}

const isLow = (s: string, i: number) => i > 0 && i < s.length && /[\uDC00-\uDFFF]/.test(s[i])

/**
 * Фрагмент навколо першого збігу: ~before символів до і ~after після, межі — по пробілах,
 * з «…» там, де текст обрізано. hits — позиції збігів уже всередині фрагмента.
 */
export function snippet(text: string, hits: Array<[number, number]>, before = 40, after = 90):
    { snippet: string; hits: Array<[number, number]> } {
  if (!hits.length) return { snippet: text.slice(0, before + after).replace(/[\r\n\t]/g, ' '), hits: [] }
  const [s0, e0] = hits[0]
  let start = Math.max(0, s0 - before)
  let end = Math.min(text.length, e0 + after)
  // Не рвемо слова на краях: зсуваємося всередину до найближчого пробілу, але не за межі збігу
  if (start > 0) {
    const sp = text.indexOf(' ', start)
    if (sp >= 0 && sp < s0) start = sp + 1
  }
  if (end < text.length) {
    const sp = text.lastIndexOf(' ', end)
    if (sp > e0) end = sp
  }
  if (isLow(text, start)) start--   // не розрізаємо сурогатну пару (емодзі)
  if (isLow(text, end)) end++
  const head = start > 0 ? '…' : ''
  const tail = end < text.length ? '…' : ''
  const body = text.slice(start, end).replace(/[\r\n\t]/g, ' ')   // заміна 1:1 — позиції не зсуваються
  const inner = hits
    .filter(([s, e]) => s >= start && e <= end)
    .map(([s, e]) => [s - start + head.length, e - start + head.length] as [number, number])
  return { snippet: head + body + tail, hits: inner }
}
