// Додано в Edge Function `auth` (публічні дії, перед `login`) — 2026-11-02.
// Секрет: GOOGLE_CLIENT_IDS = Web Client ID з Google Cloud (кілька — через кому).
//
//   google { idToken } → { verified, ticket, registered, email, firstName, lastName, picture }

  async google(body) {
    required(body, 'idToken')
    const clientIds = (Deno.env.get('GOOGLE_CLIENT_IDS') ?? '').split(',').map((s) => s.trim()).filter(Boolean)
    if (!clientIds.length) throw new HttpError(503, 'GOOGLE_NOT_CONFIGURED')
    const res = await fetch('https://oauth2.googleapis.com/tokeninfo?id_token=' + encodeURIComponent(String(body.idToken)))
    if (!res.ok) throw new HttpError(401, 'GOOGLE_TOKEN_INVALID')
    const p = await res.json()
    if (!clientIds.includes(String(p.aud))) throw new HttpError(401, 'GOOGLE_TOKEN_INVALID')
    if (p.iss !== 'accounts.google.com' && p.iss !== 'https://accounts.google.com') throw new HttpError(401, 'GOOGLE_TOKEN_INVALID')
    if (!p.exp || Number(p.exp) * 1000 < Date.now()) throw new HttpError(401, 'GOOGLE_TOKEN_INVALID')
    if (!(p.email_verified === true || p.email_verified === 'true')) throw new HttpError(401, 'GOOGLE_EMAIL_NOT_VERIFIED')
    const email = String(p.email ?? '').trim().toLowerCase()
    if (!EMAIL_RE.test(email)) throw new HttpError(401, 'GOOGLE_TOKEN_INVALID')

    const emailHash = await hashEmail(email)
    const ticket = await issueTicket(emailHash)
    const { data: user } = await db().from('users').select('id').eq('email_hash', emailHash).maybeSingle()
    return {
      verified: true, ticket, registered: !!user, email,
      firstName: String(p.given_name ?? p.name ?? '').slice(0, 64),
      lastName: String(p.family_name ?? '').slice(0, 64),
      picture: typeof p.picture === 'string' && p.picture.startsWith('https://') ? p.picture : null,
    }
  },
