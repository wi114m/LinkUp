// send-verification-email — одноразовий код входу на пошту.
//
// Захист від перебору (див. міграцію 20261123140000_auth_security.sql):
//   • не частіше одного коду на хвилину для email;
//   • до 5 кодів на годину й 10 на добу для email, до 30 на годину з однієї IP-адреси;
//   • якщо для email за добу вже 10 неправильних кодів (auth → verify-code) — нові коди не надсилаємо.
// Код зберігається HMAC-хешем із серверним секретом (hashLoginCode), не відкритим SHA-256.

import { SMTPClient } from 'https://deno.land/x/denomailer@1.6.0/mod.ts'
import { clientIpHash, corsHeaders, db, hashEmail, hashLoginCode, rateHit, rateHits } from '../_shared/common.ts'

const RATE_LIMIT_MS = 60_000 // 1 хвилина між відправками, як у Java AuthController
const CODE_TTL_MINUTES = 10
const HOUR = 3600, DAY = 86400
const VERIFY_FAIL_LIMIT = 10   // те саме значення, що й у auth → verify-code

function tooMany(message: string): Response {
  return new Response(JSON.stringify({ error: message }), {
    status: 429,
    headers: { ...corsHeaders, 'Content-Type': 'application/json' },
  })
}

// ─────────────────────────────────────────────────────────────
// Екранування HTML — захист від XSS у листі
// ─────────────────────────────────────────────────────────────
function escapeHtml(input: string): string {
  return input
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#x27;')
}

function isValidEmail(email: string): boolean {
  if (!email || email.length > 254) return false
  return /^[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}$/.test(email)
}

// ─────────────────────────────────────────────────────────────
// Лист із кодом — у стилі iOS: світла картка, великий код, світла й темна тема.
// Верстка таблицями з інлайн-стилями — так лист однаково виглядає в Gmail, Outlook і Apple Mail.
// ─────────────────────────────────────────────────────────────
function plainEmail(code: string): string {
  return [
    'LinkUp',
    '',
    `Ваш код входу: ${code}`,
    '',
    `Код діє ${CODE_TTL_MINUTES} хвилин. Введіть його у вікні LinkUp, щоб увійти.`,
    'Нікому не повідомляйте цей код — навіть співробітникам LinkUp.',
    '',
    'Якщо ви не намагалися увійти, просто проігноруйте цей лист: без коду ніхто не отримає доступу до акаунта.',
  ].join('\n')
}

function htmlEmail(code: string, email: string): string {
  const digits = escapeHtml(code).split('').map((d) =>
    `<td class="lu-digit" style="width:44px;height:56px;background:#F2F2F7;border-radius:12px;text-align:center;vertical-align:middle;font:600 30px/56px -apple-system,'SF Pro Display','Segoe UI',Roboto,Arial,sans-serif;color:#1C1C1E;">${d}</td>`
  ).join('<td style="width:8px;"></td>')
  const to = escapeHtml(email)
  const font = `-apple-system,'SF Pro Text','Segoe UI',Roboto,Helvetica,Arial,sans-serif`
  return `<!doctype html>
<html lang="uk"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="color-scheme" content="light dark"><meta name="supported-color-schemes" content="light dark">
<title>Код входу LinkUp</title>
<style>
  @media (prefers-color-scheme: dark) {
    .lu-bg { background:#000000 !important; }
    .lu-card { background:#1C1C1E !important; }
    .lu-digit { background:#2C2C2E !important; color:#FFFFFF !important; }
    .lu-title { color:#FFFFFF !important; }
    .lu-text { color:#AEAEB2 !important; }
    .lu-note { background:#2C2C2E !important; color:#AEAEB2 !important; }
    .lu-foot { color:#636366 !important; }
  }
</style></head>
<body class="lu-bg" style="margin:0;padding:0;background:#F2F2F7;">
<div style="display:none;max-height:0;overflow:hidden;opacity:0;">Ваш код входу: ${escapeHtml(code)}. Діє ${CODE_TTL_MINUTES} хвилин.</div>
<table role="presentation" width="100%" cellpadding="0" cellspacing="0" class="lu-bg" style="background:#F2F2F7;">
  <tr><td align="center" style="padding:40px 16px;">
    <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="max-width:440px;">
      <tr><td align="center" style="padding-bottom:20px;">
        <table role="presentation" cellpadding="0" cellspacing="0"><tr>
          <td style="width:40px;height:40px;background:#007AFF;border-radius:11px;text-align:center;vertical-align:middle;font:700 20px/40px ${font};color:#FFFFFF;">L</td>
          <td style="padding-left:10px;font:600 20px ${font};color:#007AFF;">LinkUp</td>
        </tr></table>
      </td></tr>
      <tr><td class="lu-card" style="background:#FFFFFF;border-radius:20px;padding:32px 28px;">
        <div class="lu-title" style="font:700 22px/1.25 ${font};color:#1C1C1E;text-align:center;">Ваш код входу</div>
        <div class="lu-text" style="font:400 15px/1.45 ${font};color:#6C6C70;text-align:center;padding:8px 0 24px;">
          Введіть його у вікні LinkUp, щоб увійти як<br><span style="color:#007AFF;">${to}</span>
        </div>
        <table role="presentation" cellpadding="0" cellspacing="0" align="center"><tr>${digits}</tr></table>
        <div class="lu-text" style="font:400 13px/1.4 ${font};color:#8E8E93;text-align:center;padding-top:16px;">
          Код діє ${CODE_TTL_MINUTES} хвилин
        </div>
        <div class="lu-note" style="margin-top:24px;background:#F2F2F7;border-radius:12px;padding:14px 16px;font:400 13px/1.45 ${font};color:#6C6C70;">
          🔒 Нікому не повідомляйте цей код — навіть співробітникам LinkUp. Ми ніколи його не запитуємо.
        </div>
      </td></tr>
      <tr><td class="lu-foot" style="padding:20px 12px 0;font:400 12px/1.5 ${font};color:#8E8E93;text-align:center;">
        Не намагалися увійти? Просто проігноруйте цей лист — без коду ніхто не отримає доступу до акаунта.
      </td></tr>
    </table>
  </td></tr>
</table>
</body></html>`
}

Deno.serve(async (req) => {
  if (req.method === 'OPTIONS') {
    return new Response('ok', { headers: corsHeaders })
  }

  try {
    const { email } = await req.json()

    if (!isValidEmail(email)) {
      return new Response(JSON.stringify({ error: 'Invalid email format' }), {
        status: 400,
        headers: { ...corsHeaders, 'Content-Type': 'application/json' },
      })
    }

    const emailHash = await hashEmail(email)
    const supabase = db()

    // ── Захист від перебору: блокування після серії неправильних кодів і ліміти відправки ──
    if ((await rateHits('verify-fail-email', emailHash, DAY)) >= VERIFY_FAIL_LIMIT) {
      return tooMany('Too many wrong codes. Try again in 24 hours')
    }
    const ipHash = await clientIpHash(req)
    if (!(await rateHit('send-ip', ipHash, 30, HOUR))) return tooMany('Too many requests from this network. Try again later')

    // ── Не частіше разу на хвилину для email ───────
    const { data: recentCode } = await supabase
      .from('verification_codes')
      .select('created_at')
      .eq('email_hash', emailHash)
      .order('created_at', { ascending: false })
      .limit(1)
      .maybeSingle()

    if (recentCode) {
      const elapsed = Date.now() - new Date(recentCode.created_at).getTime()
      if (elapsed < RATE_LIMIT_MS) {
        const secondsLeft = Math.ceil((RATE_LIMIT_MS - elapsed) / 1000)
        return new Response(JSON.stringify({
          error: `Please wait ${secondsLeft} seconds before requesting a new code`
        }), {
          status: 429,
          headers: { ...corsHeaders, 'Content-Type': 'application/json' },
        })
      }
    }

    // ── Годинний і добовий ліміти для email (зараховуються лише реальні відправки) ──
    if (!(await rateHit('send-email-h', emailHash, 5, HOUR))) return tooMany('Too many codes requested. Try again in an hour')
    if (!(await rateHit('send-email-d', emailHash, 10, DAY))) return tooMany('Too many codes requested today. Try again tomorrow')

    // ── Генеруємо криптографічно безпечний 6-значний код (без зміщення через %) ─────
    const codeArray = new Uint32Array(1)
    let n: number
    do { crypto.getRandomValues(codeArray); n = codeArray[0] } while (n >= 4294967296 - (4294967296 % 900000))
    const code = String(100000 + (n % 900000))

    const codeHash = await hashLoginCode(code)
    const expiresAt = new Date(Date.now() + CODE_TTL_MINUTES * 60_000).toISOString()

    // ── Видаляємо старі коди для цього email і записуємо новий ──
    await supabase.from('verification_codes').delete().eq('email_hash', emailHash)

    const { error: insertError } = await supabase
      .from('verification_codes')
      .insert({ email_hash: emailHash, code_hash: codeHash, expires_at: expiresAt })

    if (insertError) {
      console.error('[send-verification-email] Insert error:', insertError.message)
      return new Response(JSON.stringify({ error: 'Failed to generate code' }), {
        status: 500,
        headers: { ...corsHeaders, 'Content-Type': 'application/json' },
      })
    }

    // ── Відправка листа через SMTP ────────────────────────────
    const smtpEmail = Deno.env.get('SMTP_EMAIL')!
    const smtpPassword = Deno.env.get('SMTP_PASSWORD')!

    const client = new SMTPClient({
      connection: {
        hostname: 'smtp.gmail.com',
        port: 465,
        tls: true,
        auth: { username: smtpEmail, password: smtpPassword },
      },
    })

    await client.send({
      from: `LinkUp <${smtpEmail}>`,
      to: email,
      subject: `${code} — ваш код входу в LinkUp`,
      content: plainEmail(code),
      html: htmlEmail(code, email),
    })

    await client.close()

    // ── НЕ повертаємо код клієнту! Тільки підтвердження відправки ──
    return new Response(JSON.stringify({ success: true, message: 'Code sent' }), {
      status: 200,
      headers: { ...corsHeaders, 'Content-Type': 'application/json' },
    })

  } catch (e) {
    console.error('[send-verification-email] Error:', e.message)
    return new Response(JSON.stringify({ error: 'Internal server error' }), {
      status: 500,
      headers: { ...corsHeaders, 'Content-Type': 'application/json' },
    })
  }
})