// push — FCM-сповіщення про нові повідомлення (тригер send-push на INSERT у messages)
// «капсула відкрилась» ({ capsule: { id } } з x-push-secret, кличе messages.sync)
// «вхідний дзвінок» ({ call: { id } } з x-push-secret, кличе calls.start)
// і «прочитано на іншому пристрої» ({ read: { user_id, chat_id } } з заголовком x-push-secret).
// Самодостатня версія (без ../_shared), розшифровка — тими самими ключами, що й у common.ts.
import { createClient } from 'npm:@supabase/supabase-js@2'
import admin from 'npm:firebase-admin@12'

const sa = JSON.parse(Deno.env.get('FIREBASE_CONFIG') ?? '{}')
if (admin.apps.length === 0) admin.initializeApp({ credential: admin.credential.cert(sa) })

const db = createClient(Deno.env.get('SUPABASE_URL')!, Deno.env.get('SERVICE_ROLE_KEY')!)

// ── Розшифровка (сумісна з _shared/common.ts) ──
function b64decode(b64: string): Uint8Array {
  const bin = atob(b64)
  const out = new Uint8Array(bin.length)
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i)
  return out
}
function hexToBytes(hex: string): Uint8Array {
  const out = new Uint8Array(hex.length / 2)
  for (let i = 0; i < hex.length; i += 2) out[i / 2] = parseInt(hex.substring(i, i + 2), 16)
  return out
}
let userKey: CryptoKey | null = null
async function getUserKey() {
  if (userKey) return userKey
  const enc = new TextEncoder()
  const material = await crypto.subtle.importKey('raw', enc.encode(Deno.env.get('ENCRYPTION_MASTER_PASSWORD')!), 'PBKDF2', false, ['deriveKey'])
  userKey = await crypto.subtle.deriveKey(
    { name: 'PBKDF2', salt: hexToBytes(Deno.env.get('ENCRYPTION_SALT')!), iterations: 310000, hash: 'SHA-256' },
    material, { name: 'AES-GCM', length: 256 }, false, ['decrypt'])
  return userKey
}
let msgKey: CryptoKey | null = null
async function getMsgKey() {
  if (msgKey) return msgKey
  msgKey = await crypto.subtle.importKey('raw', b64decode(Deno.env.get('MESSAGE_ENCRYPTION_KEY')!), { name: 'AES-GCM' }, false, ['decrypt'])
  return msgKey
}
async function aesDecrypt(key: CryptoKey, b64: string | null | undefined): Promise<string | null> {
  if (!b64) return null
  try {
    const raw = b64decode(b64)
    const pt = await crypto.subtle.decrypt({ name: 'AES-GCM', iv: raw.slice(0, 12), tagLength: 128 }, key, raw.slice(12))
    return new TextDecoder().decode(pt)
  } catch {
    return null
  }
}

function preview(c: string): string {
  if (c.startsWith('IMAGE:') || c.startsWith('WEBP:')) return '📷 Фото'
  if (c.startsWith('STICKER:')) return '🖼 Стікер'
  if (c.startsWith('VIDEO:')) return '🎬 Відео'
  if (c.startsWith('AUDIO:')) return '🎵 Аудіо'
  if (c.startsWith('VOICE:')) return '🎤 Голосове повідомлення'
  if (c.startsWith('FILE:')) return '📎 Файл'
  if (c.startsWith('CONTACT:')) return '👤 Контакт'
  if (c.startsWith('CALL:')) return '📞 Дзвінок'
  if (c.startsWith('E2E:') || c.startsWith('SECRET_TTL:')) return '🔒 Секретне повідомлення'
  return c.length > 200 ? c.slice(0, 200) + '…' : c
}

const muted = (m: string | null) => !!m && (m === 'infinity' || Date.parse(m) > Date.now())

// ── Тексти для сповіщень, які малює сама система (режим "notify"): мова — з налаштувань телефона ──
const TX: Record<string, Record<string, string>> = {
  uk: { msg: 'Нове повідомлення', secret: '🔒 Секретне повідомлення', capsule: '💌 Капсула часу', capsuleOpen: '💌 Капсула часу відкрилась', photo: '📷 Фото', sticker: '🖼 Стікер', video: '🎬 Відео', audio: '🎵 Аудіо', voice: '🎤 Голосове повідомлення', file: '📎 Файл', contact: '👤 Контакт', call: '📞 Дзвінок', group: 'Група', incoming: '📞 Вхідний дзвінок', incomingVideo: '📹 Вхідний відеодзвінок', missed: '📞 Пропущений дзвінок' },
  en: { msg: 'New message', secret: '🔒 Secret message', capsule: '💌 Time capsule', capsuleOpen: '💌 Time capsule opened', photo: '📷 Photo', sticker: '🖼 Sticker', video: '🎬 Video', audio: '🎵 Audio', voice: '🎤 Voice message', file: '📎 File', contact: '👤 Contact', call: '📞 Call', group: 'Group', incoming: '📞 Incoming call', incomingVideo: '📹 Incoming video call', missed: '📞 Missed call' },
  de: { msg: 'Neue Nachricht', secret: '🔒 Geheime Nachricht', capsule: '💌 Zeitkapsel', capsuleOpen: '💌 Zeitkapsel geöffnet', photo: '📷 Foto', sticker: '🖼 Sticker', video: '🎬 Video', audio: '🎵 Audio', voice: '🎤 Sprachnachricht', file: '📎 Datei', contact: '👤 Kontakt', call: '📞 Anruf', group: 'Gruppe', incoming: '📞 Eingehender Anruf', incomingVideo: '📹 Eingehender Videoanruf', missed: '📞 Verpasster Anruf' },
  es: { msg: 'Mensaje nuevo', secret: '🔒 Mensaje secreto', capsule: '💌 Cápsula del tiempo', capsuleOpen: '💌 Cápsula del tiempo abierta', photo: '📷 Foto', sticker: '🖼 Sticker', video: '🎬 Vídeo', audio: '🎵 Audio', voice: '🎤 Mensaje de voz', file: '📎 Archivo', contact: '👤 Contacto', call: '📞 Llamada', group: 'Grupo', incoming: '📞 Llamada entrante', incomingVideo: '📹 Videollamada entrante', missed: '📞 Llamada perdida' },
  fr: { msg: 'Nouveau message', secret: '🔒 Message secret', capsule: '💌 Capsule temporelle', capsuleOpen: '💌 Capsule temporelle ouverte', photo: '📷 Photo', sticker: '🖼 Sticker', video: '🎬 Vidéo', audio: '🎵 Audio', voice: '🎤 Message vocal', file: '📎 Fichier', contact: '👤 Contact', call: '📞 Appel', group: 'Groupe', incoming: '📞 Appel entrant', incomingVideo: '📹 Appel vidéo entrant', missed: '📞 Appel manqué' },
  it: { msg: 'Nuovo messaggio', secret: '🔒 Messaggio segreto', capsule: '💌 Capsula del tempo', capsuleOpen: '💌 Capsula del tempo aperta', photo: '📷 Foto', sticker: '🖼 Sticker', video: '🎬 Video', audio: '🎵 Audio', voice: '🎤 Messaggio vocale', file: '📎 File', contact: '👤 Contatto', call: '📞 Chiamata', group: 'Gruppo', incoming: '📞 Chiamata in arrivo', incomingVideo: '📹 Videochiamata in arrivo', missed: '📞 Chiamata persa' },
  pt: { msg: 'Nova mensagem', secret: '🔒 Mensagem secreta', capsule: '💌 Cápsula do tempo', capsuleOpen: '💌 Cápsula do tempo aberta', photo: '📷 Foto', sticker: '🖼 Figurinha', video: '🎬 Vídeo', audio: '🎵 Áudio', voice: '🎤 Mensagem de voz', file: '📎 Arquivo', contact: '👤 Contato', call: '📞 Chamada', group: 'Grupo', incoming: '📞 Chamada recebida', incomingVideo: '📹 Videochamada recebida', missed: '📞 Chamada perdida' },
}
function shown(text: string, chatType: string, lang?: string): string {
  const x = TX[lang ?? 'uk'] ?? TX.uk
  if (chatType === 'secret' || text.startsWith('E2E:') || text.startsWith('SECRET_TTL:')) return x.secret
  if (text.startsWith('CAPSULE')) return x.capsule
  if (text.startsWith('IMAGE:') || text.startsWith('WEBP:')) return x.photo
  if (text.startsWith('STICKER:')) return x.sticker
  if (text.startsWith('VIDEO:')) return x.video
  if (text.startsWith('AUDIO:')) return x.audio
  if (text.startsWith('VOICE:')) return x.voice
  if (text.startsWith('FILE:')) return x.file
  if (text.startsWith('CONTACT:')) return x.contact
  if (text.startsWith('CALL:')) {
    const st = text.split('|')[1]
    return st === 'missed' || st === 'canceled' ? (x.missed ?? x.call) : x.call
  }
  return text.length > 200 ? text.slice(0, 200) + '…' : (text || x.msg)
}

type Dev = { token: string, user_id: string, prefs: any }

/** Пристрої набору людей: push_tokens + старе поле users.fcm_token (для тих, хто ще не оновився). */
async function devicesOf(ids: string[], legacy: { user_id: string, token: string | null }[]): Promise<Dev[]> {
  if (!ids.length) return []
  const { data } = await db.from('push_tokens').select('token, user_id, prefs').in('user_id', ids)
  const out = new Map<string, Dev>()
  // ключ — пристрій + акаунт: на одному телефоні може бути кілька акаунтів LinkUp (кожен отримує свої пуші)
  for (const d of (data ?? []) as any[]) out.set(d.token + '|' + d.user_id, { token: d.token, user_id: d.user_id, prefs: d.prefs ?? {} })
  const known = new Set([...out.values()].map((x) => x.token))
  for (const l of legacy) if (l.token && !known.has(l.token)) out.set(l.token + '|' + l.user_id, { token: l.token, user_id: l.user_id, prefs: {} })
  return [...out.values()]
}

/** Надіслати, прибрати мертві токени, повернути підсумок. */
async function deliver(messages: any[], devs: Dev[]) {
  if (!messages.length) return { sent: 0, devices: 0, failed: [] as string[], removed: 0 }
  // FCM приймає щонайбільше 500 повідомлень за виклик (у каналі LinkUp — усі користувачі)
  const responses: any[] = []
  let successCount = 0
  for (let i = 0; i < messages.length; i += 500) {
    const part = await admin.messaging().sendEach(messages.slice(i, i + 500))
    responses.push(...part.responses)
    successCount += part.successCount
  }
  const res = { responses, successCount }
  const dead = res.responses
    .map((r, i) => (!r.success && /not-registered|invalid-argument|invalid-registration/.test(r.error?.code ?? '') ? messages[i].token : null))
    .filter(Boolean) as string[]
  if (dead.length) {
    await db.from('push_tokens').delete().in('token', dead)
    await db.from('users').update({ fcm_token: null }).in('fcm_token', dead)
  }
  const failed = res.responses.map((r) => (r.success ? null : r.error?.code ?? 'unknown')).filter(Boolean) as string[]
  if (failed.length) console.warn('[push] failed', JSON.stringify(failed))
  return { sent: res.successCount, devices: devs.length, failed, removed: dead.length }
}

const json = (o: unknown) => new Response(JSON.stringify(o), { headers: { 'Content-Type': 'application/json' } })
const TTL = 3 * 86_400_000 // повідомлення чекає на вимкнений телефон до 3 днів

Deno.serve(async (req) => {
  try {
    const body = await req.json().catch(() => ({}))

    // ── Чат прочитали на одному пристрої → прибрати картку на інших (виклик лише з наших функцій) ──
    if (body?.read) {
      const secret = req.headers.get('x-push-secret') ?? ''
      const ok = !!secret && (secret === Deno.env.get('SERVICE_ROLE_KEY') || secret === Deno.env.get('SUPABASE_SERVICE_ROLE_KEY'))
      if (!ok) return new Response('forbidden', { status: 403 })
      const userId = String(body.read.user_id ?? ''), chatId = String(body.read.chat_id ?? '')
      if (!/^[0-9a-f-]{36}$/i.test(userId) || !/^[0-9a-f-]{36}$/i.test(chatId)) return new Response('bad', { status: 400 })
      const { data: me } = await db.from('users').select('fcm_token').eq('id', userId).maybeSingle()
      const devs = await devicesOf([userId], [{ user_id: userId, token: me?.fcm_token ?? null }])
      const msgs = devs.map((d) => ({ token: d.token, data: { kind: 'read', chat_id: chatId, to_user: d.user_id }, android: { priority: 'normal' as const, ttl: 86_400_000 } }))
      return json(await deliver(msgs, devs))
    }

    // ── Настав день капсули часу (виклик лише з наших функцій): «капсула відкрилась» усім учасникам, без вмісту ──
    if (body?.capsule) {
      const secret = req.headers.get('x-push-secret') ?? ''
      const ok = !!secret && (secret === Deno.env.get('SERVICE_ROLE_KEY') || secret === Deno.env.get('SUPABASE_SERVICE_ROLE_KEY'))
      if (!ok) return new Response('forbidden', { status: 403 })
      const id = String(body.capsule.id ?? '')
      if (!/^[0-9a-f-]{36}$/i.test(id)) return new Response('bad', { status: 400 })
      const { data: cm } = await db.from('messages')
        .select('id, chat_id, sender_id, unlock_at, is_deleted, chats!inner(type, name), users!sender_id(first_name, last_name)')
        .eq('id', id).maybeSingle()
      if (!cm || cm.is_deleted || !cm.unlock_at || Date.parse(cm.unlock_at) > Date.now() + 5000) return new Response('skip')
      const cchat = (cm as any).chats
      const { data: cparts } = await db.from('chat_participants')
        .select('user_id, muted_until, users!inner(fcm_token, first_name, last_name)').eq('chat_id', cm.chat_id)
      const clive = (cparts ?? []).filter((p: any) => !muted(p.muted_until))
      const cdevs = await devicesOf(clive.map((p: any) => p.user_id),
        clive.map((p: any) => ({ user_id: p.user_id, token: p.users?.fcm_token ?? null })))
      if (!cdevs.length) return new Response('no recipients')
      const uk = await getUserKey()
      const nameOf = async (u: any) => [await aesDecrypt(uk, u?.first_name), await aesDecrypt(uk, u?.last_name)].filter(Boolean).join(' ') || 'LinkUp'
      const author = await nameOf((cm as any).users)
      const other = (cparts ?? []).find((p: any) => p.user_id !== cm.sender_id)
      const partner = other ? await nameOf((other as any).users) : author
      const cmulti = cchat.type === 'group' || cchat.type === 'channel'
      const cmsgs: any[] = []
      for (const d of cdevs) {
        const p = d.prefs ?? {}
        if (p.enabled === false) continue
        // автор бачить ім'я того, кому писав; решта — автора
        const who = d.user_id === cm.sender_id ? partner : author
        const data = {
          kind: 'capsule', to_user: d.user_id, chat_id: String(cm.chat_id), sender_id: String(cm.sender_id), message_id: String(cm.id),
          sender: who, chat_name: cmulti ? String(cchat.name ?? '') : '',
          title: cmulti ? `${cchat.name ?? 'Група'} · ${who}` : who, body: 'CAPSULE_OPEN:',
        }
        if (p.mode === 'notify') {
          const x = TX[p.lang] ?? TX.uk
          cmsgs.push({
            token: d.token, data,
            notification: { title: p.locked ? 'LinkUp' : data.title, body: x.capsuleOpen ?? x.capsule },
            android: {
              priority: 'high', ttl: TTL,
              notification: {
                tag: 'chat_' + cm.chat_id, icon: 'lu_ic_notification', color: '#4E6FB8', visibility: 'private',
                ...(typeof p.channel === 'string' ? { channelId: p.channel } : {}),
              },
            },
          })
        } else {
          cmsgs.push({ token: d.token, data, android: { priority: 'high', ttl: TTL } })
        }
      }
      return json(await deliver(cmsgs, cdevs))
    }

    // ── Вхідний дзвінок (виклик лише з calls.start): будимо телефон того, кому дзвонять ──
    if (body?.call) {
      const secret = req.headers.get('x-push-secret') ?? ''
      const ok = !!secret && (secret === Deno.env.get('SERVICE_ROLE_KEY') || secret === Deno.env.get('SUPABASE_SERVICE_ROLE_KEY'))
      if (!ok) return new Response('forbidden', { status: 403 })
      const id = String(body.call.id ?? '')
      if (!/^[0-9a-f-]{36}$/i.test(id)) return new Response('bad', { status: 400 })
      const { data: c } = await db.from('call_sessions')
        .select('id, chat_id, caller_id, callee_id, kind, status, users!caller_id(first_name, last_name, avatar_url, aura_color)')
        .eq('id', id).maybeSingle()
      if (!c || (c as any).status !== 'ringing') return new Response('skip')
      const callee = String((c as any).callee_id)
      const { data: cu } = await db.from('users').select('fcm_token').eq('id', callee).maybeSingle()
      const kdevs = await devicesOf([callee], [{ user_id: callee, token: (cu as any)?.fcm_token ?? null }])
      if (!kdevs.length) return new Response('no recipients')
      const ku = (c as any).users
      const kuk = await getUserKey()
      const caller = [await aesDecrypt(kuk, ku?.first_name), await aesDecrypt(kuk, ku?.last_name)].filter(Boolean).join(' ') || 'LinkUp'
      const video = (c as any).kind === 'video'
      const kdata = {
        kind: 'call', call_id: String(c.id), chat_id: String((c as any).chat_id), caller_id: String((c as any).caller_id),
        caller_name: caller, caller_avatar: String(ku?.avatar_url ?? ''), caller_aura: String(ku?.aura_color ?? ''),
        call_kind: video ? 'video' : 'audio',
      }
      const kmsgs: any[] = []
      for (const d of kdevs) {
        const p = d.prefs ?? {}
        if (p.enabled === false) continue
        if (p.mode === 'notify') {
          // телефон не будить застосунок у фоні — хоча б системне сповіщення «Вхідний дзвінок»
          const x = TX[p.lang] ?? TX.uk
          kmsgs.push({
            token: d.token, data: { ...kdata, to_user: d.user_id },
            notification: { title: p.locked ? 'LinkUp' : caller, body: video ? (x.incomingVideo ?? x.call) : (x.incoming ?? x.call) },
            android: {
              priority: 'high', ttl: 45_000,
              notification: {
                tag: 'call_' + c.id, icon: 'lu_ic_notification', color: '#34C759', visibility: 'public',
                ...(typeof p.channel === 'string' ? { channelId: p.channel } : {}),
              },
            },
          })
        } else {
          kmsgs.push({ token: d.token, data: { ...kdata, to_user: d.user_id }, android: { priority: 'high', ttl: 45_000 } })
        }
      }
      return json(await deliver(kmsgs, kdevs))
    }

    const record = body?.record
    if (!record?.id) return new Response('skip')

    // Не довіряємо тілу запиту — беремо повідомлення з БД
    const { data: msg } = await db.from('messages')
      .select('id, chat_id, sender_id, content, is_deleted, created_at, chats!inner(type, name), users!sender_id(first_name, last_name)')
      .eq('id', record.id).maybeSingle()
    if (!msg || msg.is_deleted) return new Response('skip')
    // Лише щойно надіслане: інакше будь-хто, знаючи id повідомлення, міг би знову й знову розсилати по ньому пуші
    if (Date.now() - Date.parse((msg as any).created_at) > 5 * 60_000) return new Response('stale')
    const chat = (msg as any).chats
    if (chat.type === 'notes') return new Response('skip')

    const { data: parts } = await db.from('chat_participants')
      .select('user_id, muted_until, users!inner(fcm_token)')
      .eq('chat_id', msg.chat_id).neq('user_id', msg.sender_id)
    const live = (parts ?? []).filter((p: any) => !muted(p.muted_until))
    const devs = await devicesOf(live.map((p: any) => p.user_id),
      live.map((p: any) => ({ user_id: p.user_id, token: p.users?.fcm_token ?? null })))
    if (!devs.length) return new Response('no recipients')

    const u = (msg as any).users
    const uk = await getUserKey()
    const sender = [await aesDecrypt(uk, u?.first_name), await aesDecrypt(uk, u?.last_name)].filter(Boolean).join(' ') || 'LinkUp'
    const multi = chat.type === 'group' || chat.type === 'channel'
    const text = (await aesDecrypt(await getMsgKey(), msg.content)) ?? ''
    // У даних — сирий вміст (застосунок сам підпише "📷 Фото" своєю мовою); секретне й капсула — без вмісту
    const raw = chat.type === 'secret' || text.startsWith('E2E:') ? 'E2E:' : text.startsWith('CAPSULE:') ? 'CAPSULE:' : text.startsWith('MESH:') ? (text.length <= 2800 ? text : 'MESH:') : text.slice(0, 1500) // MESH — зашифровано для отримувача, телефон розшифрує сам
    const data = {
      kind: 'msg',
      chat_id: String(msg.chat_id),
      sender_id: String(msg.sender_id),
      message_id: String(msg.id),
      sender,
      chat_name: multi ? String(chat.name ?? '') : '',
      title: multi ? `${chat.name ?? 'Група'} · ${sender}` : sender, // для старих версій застосунку
      body: raw,
    }

    const messages: any[] = []
    for (const d of devs) {
      const p = d.prefs ?? {}
      if (p.enabled === false) continue // людина вимкнула сповіщення в LinkUp на цьому телефоні
      if (p.mode === 'notify') {
        // Телефон, що не будить застосунок у фоні: сповіщення показує сама система — з урахуванням налаштувань
        const x = TX[p.lang] ?? TX.uk
        const title = p.locked ? 'LinkUp' : (multi ? `${chat.name ?? x.group} · ${sender}` : sender)
        const shownBody = p.locked || p.preview === false || text.startsWith('MESH:') ? x.msg : shown(text, chat.type, p.lang)
        messages.push({
          token: d.token,
          data: { ...data, to_user: d.user_id }, // якому з акаунтів телефона
          notification: { title, body: shownBody },
          android: {
            priority: 'high', ttl: TTL,
            notification: {
              tag: 'chat_' + msg.chat_id, // одна картка на чат: нове повідомлення замінює попереднє
              icon: 'lu_ic_notification', color: '#4E6FB8',
              visibility: 'private',
              ...(typeof p.channel === 'string' ? { channelId: p.channel } : {}),
            },
          },
        })
      } else {
        messages.push({ token: d.token, data: { ...data, to_user: d.user_id }, android: { priority: 'high', ttl: TTL } })
      }
    }
    return json(await deliver(messages, devs))
  } catch (e) {
    console.error('[push]', (e as Error).message)
    return new Response('error', { status: 500 })
  }
})
