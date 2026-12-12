// Звідки брати аудіо голосового і як назвати його для Whisper.
//
// Голосові лежать у Supabase Storage (бакет media, як і решта медіа):
//   {SUPABASE_URL}/storage/v1/object/public/media/linkup/<папка>/<userId>/<ім'я>.<розш>
// Старі — на Cloudinary (res.cloudinary.com/<cloud>/…): акаунт закрито, але адреса ще валідна.
// Будь-яку іншу адресу не завантажуємо (SSRF).
//
// Whisper (Groq / OpenAI) визначає формат за розширенням імені файлу: m4a з Android, надісланий як
// «voice.wav», він не розпізнає. Тому ім'я й тип беремо з розширення адреси.

import { HttpError } from './common.ts'

const STORAGE_PATH = '/storage/v1/object/public/media/linkup/'

/** Перевірена адреса аудіо або 400 «Bad voice url». */
export function audioSource(raw: string, supabaseUrl: string | undefined, cloudName: string | undefined): string {
  let u: URL
  try { u = new URL(raw) } catch { throw new HttpError(400, 'Bad voice url') }
  if (u.protocol !== 'https:' || u.username || u.password || u.port) throw new HttpError(400, 'Bad voice url')

  if (supabaseUrl) {
    let base: URL | null = null
    try { base = new URL(supabaseUrl) } catch { base = null }
    // pathname уже нормалізований (без «..»), тож вийти за межі media/linkup/ не вийде
    if (base && u.hostname === base.hostname && u.pathname.startsWith(STORAGE_PATH)) return u.toString()
  }
  if (u.hostname === 'res.cloudinary.com' && (!cloudName || u.pathname.startsWith(`/${cloudName}/`))) return u.toString()
  throw new HttpError(400, 'Bad voice url')
}

const TYPES: Record<string, string> = {
  m4a: 'audio/mp4', mp4: 'audio/mp4', aac: 'audio/mp4', wav: 'audio/wav', mp3: 'audio/mpeg', mpga: 'audio/mpeg',
  ogg: 'audio/ogg', oga: 'audio/ogg', opus: 'audio/ogg', webm: 'audio/webm', weba: 'audio/webm', flac: 'audio/flac',
}

/** Ім'я й MIME для форми Whisper за розширенням адреси (невідоме — wav, як було). */
export function audioFile(url: string): { name: string; type: string } {
  let ext = ''
  try {
    const path = new URL(url).pathname
    const dot = path.lastIndexOf('.')
    if (dot > path.lastIndexOf('/')) ext = path.slice(dot + 1).toLowerCase()
  } catch { /* лишаємо порожнім */ }
  // AAC без контейнера Whisper не приймає; Android пише AAC у m4a — тож .aac теж віддаємо як m4a
  const name = ext === 'aac' ? 'm4a' : ext
  const type = TYPES[ext]
  return type ? { name: `voice.${name}`, type } : { name: 'voice.wav', type: 'audio/wav' }
}
