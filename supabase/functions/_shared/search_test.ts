// Тести нормалізації й фрагментів пошуку. Запуск: deno test supabase/functions/_shared/
// Ті самі випадки перевіряє десктоп (SearchTextTest.java) — реалізації мають збігатися.
import { assertEquals, assert } from 'jsr:@std/assert@1'
import { findHits, fold, foldQuery, snippet } from './search.ts'

Deno.test('fold: довжина не змінюється, регістр / ё / апострофи / пробіли', () => {
  for (const s of ['Привіт, СВІТ', 'Об’єкт', 'ЁЛКА', 'İstanbul 😀 Straße', 'a\tb\nc d']) assertEquals(fold(s).length, s.length, s)
  assertEquals(fold('Об’єкт ОБʼЄКТ'), "об'єкт об'єкт")
  assertEquals(fold('ЁЖ'), 'еж')
  assertEquals(fold('a\tb\nc d'), 'a b c d')
})

Deno.test('foldQuery: прибирає зайві пробіли', () => {
  assertEquals(foldQuery('  Зустріч   ЗАВТРА '), 'зустріч завтра')
})

Deno.test('findHits: без регістру, усі неперетинні входження', () => {
  assertEquals(findHits('Завтра зустріч. ЗУСТРІЧ о 10', foldQuery('Зустріч')), [[7, 14], [16, 23]])
  assertEquals(findHits('аааа', 'аа'), [[0, 2], [2, 4]])
  assertEquals(findHits("м'ясо", foldQuery('М’ясо')), [[0, 5]])
  assertEquals(findHits('рядок\tтаб', foldQuery('рядок таб')), [[0, 9]])
  assertEquals(findHits('нічого', 'море'), [])
})

Deno.test('snippet: підсвічене слово на своєму місці, «…» на обрізаних краях, контекст до збігу', () => {
  const text = 'Ну я тут подумала, і думаю, що найкраще поїхати на Море в серпні, поки ще тепло і не так багато людей, а у вересні вже холодно, та й квитки на потяг до Одеси тоді дорожчають'
  const s = snippet(text, findHits(text, foldQuery('море')))
  assertEquals(s.snippet.slice(s.hits[0][0], s.hits[0][1]), 'Море')
  assert(s.snippet.startsWith('…') && s.snippet.endsWith('…'), s.snippet)
  assert(s.hits[0][0] > 20, 'має лишатися контекст перед словом: ' + s.snippet)
  assert(text.includes(s.snippet.slice(1, -1)), 'фрагмент — суцільний шматок тексту')
  const body = s.snippet.slice(1, -1), at = text.indexOf(body)
  assertEquals(text[at - 1], ' ', 'початок не рве слово')
  assertEquals(text[at + body.length], ' ', 'кінець не рве слово')
})

Deno.test('snippet: короткий текст цілком, кілька збігів, емодзі не розрізаються', () => {
  assertEquals(snippet('Купи хліб', findHits('Купи хліб', 'хліб')), { snippet: 'Купи хліб', hits: [[5, 9]] })
  const two = snippet('море, море і ще раз море', findHits('море, море і ще раз море', 'море'))
  assertEquals(two.hits.length, 3)
  const emo = '😀'.repeat(30) + ' слово ' + '😀'.repeat(60)
  const se = snippet(emo, findHits(emo, 'слово'))
  assertEquals(se.snippet.slice(se.hits[0][0], se.hits[0][1]), 'слово')
  assert(!/[\uD800-\uDBFF]…$/.test(se.snippet) && !/^…[\uDC00-\uDFFF]/.test(se.snippet), 'сурогатна пара розрізана')
})
