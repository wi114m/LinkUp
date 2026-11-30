// billing — LinkUp Premium: статус підписки, оплата (LiqPay), скасування, адмін-видача.
//
// Дії з сесією (x-session-token):
//   status                         → { premium, until, plan, status, cancelAtPeriodEnd, trialUsed, limits{key:{limit,used}} }
//   plans                          → { plans[], currency, configured, trialDays, limits[{key,free,premium,description}] }
//   start-trial                    → 7 днів Premium, один раз на акаунт
//   checkout   { plan }            → { url } — сторінка оплати LiqPay (503 BILLING_NOT_CONFIGURED без ключів)
//   cancel                         → не продовжувати; діє до кінця оплаченого періоду
//   resume                         → скасувати «не продовжувати»
//   admin-grant  { userId, days, plan?, note? }   (admin) → Premium на N днів (days = 0 → назавжди)
//   admin-revoke { userId }                       (admin) → зняти всі активні підписки
//   admin-status { userId }                       (admin) → те саме, що status, для будь-кого
//
// Вебхук LiqPay: POST application/x-www-form-urlencoded data=<base64>&signature=<base64>
// (server_url у checkout). Підпис: base64(sha1(private_key + data + private_key)).
// Ключі — секрети LIQPAY_PUBLIC_KEY / LIQPAY_PRIVATE_KEY; LIQPAY_SANDBOX=1 — тестові оплати.
//
// Функція деплоїться з verify_jwt = false (вебхук приходить без JWT); усе інше захищено сесією.

import {
  corsHeaders, db, fail, HttpError, json, requireAdmin, requireSession, requireUuid, type Ctx,
} from '../_shared/common.ts'

const CURRENCY = 'UAH'
const TRIAL_DAYS = 7

/** Ціни та періоди. Змінюються тут — клієнт бере їх із дії plans. */
const PLANS: Record<string, { amount: number; months: number; periodicity: 'month' | 'year'; recurring: boolean }> = {
  monthly: { amount: 99, months: 1, periodicity: 'month', recurring: true },
  yearly: { amount: 799, months: 12, periodicity: 'year', recurring: true },
  student: { amount: 49, months: 1, periodicity: 'month', recurring: true },
  family: { amount: 199, months: 1, periodicity: 'month', recurring: true },
  founder: { amount: 1999, months: 0, periodicity: 'year', recurring: false }, // назавжди, одноразово
}

const ACTIVE = ['trial', 'active', 'past_due', 'canceled']

function liqpay() {
  const pub = Deno.env.get('LIQPAY_PUBLIC_KEY'), priv = Deno.env.get('LIQPAY_PRIVATE_KEY')
  return pub && priv ? { pub, priv, sandbox: Deno.env.get('LIQPAY_SANDBOX') === '1' } : null
}

async function sha1b64(s: string): Promise<string> {
  const h = new Uint8Array(await crypto.subtle.digest('SHA-1', new TextEncoder().encode(s)))
  return btoa(String.fromCharCode(...h))
}
const utf8b64 = (s: string) => btoa(String.fromCharCode(...new TextEncoder().encode(s)))
const b64utf8 = (s: string) => new TextDecoder().decode(Uint8Array.from(atob(s), (c) => c.charCodeAt(0)))

function addMonths(from: Date, months: number): Date {
  const d = new Date(from)
  d.setUTCMonth(d.getUTCMonth() + months)
  return d
}

async function rpc<T>(fn: string, args: Record<string, unknown>): Promise<T> {
  const { data, error } = await db().rpc(fn, args)
  if (error) throw new Error(`${fn}: ${error.message}`)
  return data as T
}

async function currentSub(userId: string) {
  const { data } = await db().from('subscriptions')
    .select('id, plan, status, current_period_end, cancel_at_period_end, provider, provider_ref, family_owner')
    .eq('user_id', userId).in('status', ACTIVE)
    .order('current_period_end', { ascending: false, nullsFirst: true }).limit(1)
  return data?.[0] ?? null
}

async function statusFor(userId: string) {
  const [until, sub, limits, trial] = await Promise.all([
    rpc<string | null>('premium_until', { p_user: userId }),
    currentSub(userId),
    db().from('plan_limits').select('key, free, premium'),
    db().from('subscriptions').select('id').eq('user_id', userId).eq('plan', 'trial').limit(1),
  ])
  const premium = until != null && (until === 'infinity' || new Date(until).getTime() > Date.now())
  const out: Record<string, { limit: number; used: number }> = {}
  for (const l of limits.data ?? []) {
    out[l.key] = { limit: premium ? l.premium : l.free, used: 0 }
  }
  // Місячні лічильники (stt_month тощо)
  const { data: usage } = await db().from('usage_monthly').select('key, count')
    .eq('user_id', userId).eq('month', kyivMonth())
  for (const u of usage ?? []) if (out[u.key]) out[u.key].used = u.count
  return {
    premium,
    until: premium ? (until === 'infinity' ? null : until) : null,
    lifetime: premium && until === 'infinity',
    plan: premium ? sub?.plan ?? null : null,
    status: sub?.status ?? 'none',
    cancelAtPeriodEnd: !!sub?.cancel_at_period_end,
    familyOwner: sub?.family_owner ?? null,
    trialUsed: (trial.data?.length ?? 0) > 0,
    limits: out,
  }
}

function kyivMonth(): string {
  const p = new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Kyiv', year: 'numeric', month: '2-digit' }).formatToParts(new Date())
  return `${p.find((x) => x.type === 'year')!.value}-${p.find((x) => x.type === 'month')!.value}-01`
}

/** Продовжити/створити підписку після успішної оплати. Ідемпотентно за order_id. */
async function applyPayment(userId: string, plan: string, orderId: string, recurring: boolean) {
  const cfg = PLANS[plan]
  const { data: existing } = await db().from('subscriptions').select('id, current_period_end, status')
    .eq('provider', 'liqpay').eq('provider_ref', orderId).maybeSingle()
  const base = existing?.current_period_end && new Date(existing.current_period_end) > new Date()
    ? new Date(existing.current_period_end) : new Date()
  const end = cfg.months === 0 ? null : addMonths(base, cfg.months).toISOString()
  if (existing) {
    await db().from('subscriptions').update({
      status: 'active', current_period_end: end, updated_at: new Date().toISOString(),
    }).eq('id', existing.id)
    return existing.id as string
  }
  // Новий план: попередні активні (trial, gift) закриваємо, щоб не було двох поточних
  await db().from('subscriptions').update({ status: 'expired', updated_at: new Date().toISOString() })
    .eq('user_id', userId).in('status', ACTIVE).in('plan', ['trial'])
  const { data, error } = await db().from('subscriptions').insert({
    user_id: userId, plan, status: 'active', current_period_end: end,
    provider: 'liqpay', provider_ref: orderId, note: recurring ? null : 'one-time',
  }).select('id').single()
  if (error) throw new Error(error.message)
  return data.id as string
}

async function webhook(req: Request): Promise<Response> {
  const lp = liqpay()
  if (!lp) return fail('BILLING_NOT_CONFIGURED', 503)
  const form = new URLSearchParams(await req.text())
  const data = form.get('data') ?? '', signature = form.get('signature') ?? ''
  if (!data || signature !== await sha1b64(lp.priv + data + lp.priv)) return fail('Bad signature', 403)

  const p = JSON.parse(b64utf8(data))
  const orderId = String(p.order_id ?? '')
  const [userId, plan] = String(p.info ?? '').split(':')
  if (!orderId || !userId || !PLANS[plan]) return fail('Bad payload', 400)
  const status = String(p.status ?? '')
  const paymentId = String(p.payment_id ?? `${orderId}:${status}:${p.end_date ?? p.create_date ?? ''}`)

  const pstatus = ['success', 'subscribed', 'sandbox'].includes(status) ? 'success'
    : status === 'reversed' ? 'reversed'
    : status === 'refund' ? 'refund'
    : ['failure', 'error'].includes(status) ? 'failure' : 'pending'

  // Журнал (без даних картки). Повторний вебхук того ж платежу нічого не змінює.
  const { sender_card_mask2: _m, sender_card_bank: _b, sender_card_type: _t, sender_first_name: _f, sender_last_name: _l, sender_phone: _p, ...safe } = p
  const { data: logged } = await db().from('payments').upsert({
    user_id: userId, amount: Number(p.amount ?? 0), currency: String(p.currency ?? CURRENCY),
    status: pstatus, provider: 'liqpay', provider_payment_id: paymentId, raw: safe,
  }, { onConflict: 'provider,provider_payment_id', ignoreDuplicates: true }).select('id')
  if (!logged?.length) return json({ ok: true, duplicate: true })

  if (pstatus === 'success') {
    const subId = await applyPayment(userId, plan, orderId, PLANS[plan].recurring)
    await db().from('payments').update({ subscription_id: subId }).eq('id', logged[0].id)
  } else if (pstatus === 'failure') {
    await db().from('subscriptions').update({ status: 'past_due', updated_at: new Date().toISOString() })
      .eq('provider', 'liqpay').eq('provider_ref', orderId).eq('status', 'active')
  } else if (pstatus === 'reversed' || pstatus === 'refund') {
    await db().from('subscriptions').update({ status: 'expired', updated_at: new Date().toISOString() })
      .eq('provider', 'liqpay').eq('provider_ref', orderId)
  }
  if (status === 'unsubscribed') {
    await db().from('subscriptions').update({ cancel_at_period_end: true, status: 'canceled', updated_at: new Date().toISOString() })
      .eq('provider', 'liqpay').eq('provider_ref', orderId).in('status', ['active', 'past_due'])
  }
  return json({ ok: true })
}

async function liqpayRequest(params: Record<string, unknown>) {
  const lp = liqpay()!
  const data = utf8b64(JSON.stringify({ version: 3, public_key: lp.pub, ...params }))
  const signature = await sha1b64(lp.priv + data + lp.priv)
  const r = await fetch('https://www.liqpay.ua/api/request', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ data, signature }),
  })
  return await r.json().catch(() => ({}))
}

type H = (body: Record<string, any>, ctx: Ctx) => Promise<unknown>

const actions: Record<string, H> = {
  status: (_b, ctx) => statusFor(ctx.userId),

  async plans() {
    const { data: limits } = await db().from('plan_limits').select('key, free, premium, description').order('key')
    return {
      currency: CURRENCY,
      configured: !!liqpay(),
      trialDays: TRIAL_DAYS,
      plans: Object.entries(PLANS).map(([id, p]) => ({ id, amount: p.amount, months: p.months, recurring: p.recurring })),
      limits: limits ?? [],   // порівняння Free / Premium для екрана підписки
    }
  },

  async 'start-trial'(_b, ctx) {
    const { data: used } = await db().from('subscriptions').select('id').eq('user_id', ctx.userId).eq('plan', 'trial').limit(1)
    if (used?.length) throw new HttpError(409, 'TRIAL_USED')
    if (await rpc<boolean>('is_premium', { p_user: ctx.userId })) throw new HttpError(409, 'ALREADY_PREMIUM')
    await db().from('subscriptions').insert({
      user_id: ctx.userId, plan: 'trial', status: 'trial', provider: 'manual',
      current_period_end: new Date(Date.now() + TRIAL_DAYS * 86400_000).toISOString(),
    })
    return statusFor(ctx.userId)
  },

  async checkout(body, ctx) {
    const plan = String(body.plan ?? '')
    const cfg = PLANS[plan]
    if (!cfg) throw new HttpError(400, 'Unknown plan')
    const lp = liqpay()
    if (!lp) throw new HttpError(503, 'BILLING_NOT_CONFIGURED')
    const orderId = `lu-${plan}-${crypto.randomUUID()}`
    const fnUrl = `${Deno.env.get('SUPABASE_URL')}/functions/v1/billing`
    const params: Record<string, unknown> = {
      version: 3, public_key: lp.pub,
      action: cfg.recurring ? 'subscribe' : 'pay',
      amount: cfg.amount, currency: CURRENCY,
      description: `LinkUp Premium — ${plan}`,
      order_id: orderId, info: `${ctx.userId}:${plan}`,
      server_url: fnUrl, language: 'uk',
    }
    if (cfg.recurring) {
      params.subscribe = '1'
      params.subscribe_periodicity = cfg.periodicity
      params.subscribe_date_start = new Date().toISOString().replace('T', ' ').slice(0, 19)
    }
    if (lp.sandbox) params.sandbox = '1'
    const data = utf8b64(JSON.stringify(params))
    const signature = await sha1b64(lp.priv + data + lp.priv)
    const url = `https://www.liqpay.ua/api/3/checkout?${new URLSearchParams({ data, signature })}`
    return { url, orderId }
  },

  async cancel(_b, ctx) {
    const sub = await currentSub(ctx.userId)
    if (!sub || sub.status === 'trial') throw new HttpError(404, 'NO_SUBSCRIPTION')
    if (sub.provider === 'liqpay' && sub.provider_ref && liqpay()) {
      const r = await liqpayRequest({ action: 'unsubscribe', order_id: sub.provider_ref })
      if (r?.status && r.status !== 'unsubscribed' && r.result !== 'ok') console.error('[billing:cancel]', JSON.stringify(r).slice(0, 300))
    }
    await db().from('subscriptions').update({ cancel_at_period_end: true, status: 'canceled', updated_at: new Date().toISOString() })
      .eq('id', sub.id)
    return statusFor(ctx.userId)
  },

  async resume(_b, ctx) {
    const sub = await currentSub(ctx.userId)
    if (!sub || sub.status !== 'canceled') throw new HttpError(404, 'NOTHING_TO_RESUME')
    // Регулярний платіж у LiqPay після unsubscribe не відновити — лише нове оформлення
    if (sub.provider === 'liqpay') throw new HttpError(409, 'CHECKOUT_REQUIRED')
    await db().from('subscriptions').update({ cancel_at_period_end: false, status: 'active', updated_at: new Date().toISOString() })
      .eq('id', sub.id)
    return statusFor(ctx.userId)
  },

  async 'admin-grant'(body, ctx) {
    requireAdmin(ctx)
    requireUuid(body, 'userId')
    const days = Number(body.days ?? 30)
    if (!Number.isFinite(days) || days < 0 || days > 3650) throw new HttpError(400, 'Bad days')
    const plan = ['admin', 'gift', 'founder', 'student', 'family'].includes(body.plan) ? body.plan : 'admin'
    const { data: u } = await db().from('users').select('id').eq('id', body.userId).maybeSingle()
    if (!u) throw new HttpError(404, 'User not found')
    // Продовжуємо від поточного кінця Premium, якщо він ще діє
    const until = await rpc<string | null>('premium_until', { p_user: body.userId })
    if (until === 'infinity' && days > 0) throw new HttpError(409, 'ALREADY_LIFETIME')
    const base = until && new Date(until) > new Date() ? new Date(until) : new Date()
    await db().from('subscriptions').insert({
      user_id: body.userId, plan, status: 'active', provider: 'manual',
      current_period_end: days === 0 ? null : new Date(base.getTime() + days * 86400_000).toISOString(),
      gifted_by: ctx.userId, note: body.note ? String(body.note).slice(0, 200) : null,
    })
    return statusFor(body.userId)
  },

  async 'admin-revoke'(body, ctx) {
    requireAdmin(ctx)
    requireUuid(body, 'userId')
    await db().from('subscriptions').update({ status: 'expired', updated_at: new Date().toISOString() })
      .eq('user_id', body.userId).in('status', ACTIVE)
    return statusFor(body.userId)
  },

  async 'admin-status'(body, ctx) {
    requireAdmin(ctx)
    requireUuid(body, 'userId')
    return statusFor(body.userId)
  },
}

Deno.serve(async (req) => {
  if (req.method === 'OPTIONS') return new Response('ok', { headers: corsHeaders })
  let action = '?'
  try {
    if ((req.headers.get('content-type') ?? '').includes('application/x-www-form-urlencoded')) return await webhook(req)
    const body = await req.json().catch(() => ({}))
    action = String(body?.action ?? '')
    const handler = actions[action]
    if (!handler) return fail(`Unknown action: ${action}`, 400)
    const ctx = await requireSession(req)
    return json((await handler(body, ctx)) ?? { success: true })
  } catch (e) {
    if (e instanceof HttpError) return fail(e.message, e.status)
    console.error(`[billing:${action}] Error:`, (e as Error).message)
    return fail('Internal server error', 500)
  }
})
