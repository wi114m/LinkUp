// upload — підпис для прямого завантаження файлу в Cloudinary. Вимагає сесію.
// api_secret ніколи не залишає сервер.
//
//   sign  { folder, video? }  → { cloudName, apiKey, timestamp, signature, folder, eager?, eagerAsync? }
//
// Клієнт робить POST https://api.cloudinary.com/v1_1/<cloudName>/<auto|video>/upload
// з полями file, api_key, timestamp, signature, folder (+ eager, eager_async для відео).

import { HttpError, serveActions } from '../_shared/common.ts'

const ALLOWED_FOLDERS = new Set(['chat-files', 'stickers', 'avatars', 'banners', 'channels', 'linkup-chat-media'])
const VIDEO_EAGER = 'q_auto,f_mp4'

async function sha1Hex(text: string): Promise<string> {
  const d = await crypto.subtle.digest('SHA-1', new TextEncoder().encode(text))
  return Array.from(new Uint8Array(d)).map((b) => b.toString(16).padStart(2, '0')).join('')
}

serveActions('upload', {
  async sign(body, ctx) {
    const folderName = String(body.folder ?? 'chat-files')
    if (!ALLOWED_FOLDERS.has(folderName)) throw new HttpError(400, 'Folder not allowed')

    const cloudName = Deno.env.get('CLOUDINARY_CLOUD_NAME')
    const apiKey = Deno.env.get('CLOUDINARY_API_KEY')
    const apiSecret = Deno.env.get('CLOUDINARY_API_SECRET')
    if (!cloudName || !apiKey || !apiSecret) throw new Error('Cloudinary not configured')

    // Окрема підпапка для кожного користувача — легше модерувати й чистити
    const folder = `linkup/${folderName}/${ctx.userId}`
    const timestamp = String(Math.round(Date.now() / 1000))
    const params: Record<string, string> = { folder, timestamp }
    if (body.video) {
      params.eager = VIDEO_EAGER
      params.eager_async = 'true'
    }
    const toSign = Object.keys(params).sort().map((k) => `${k}=${params[k]}`).join('&') + apiSecret
    const signature = await sha1Hex(toSign)

    return {
      cloudName, apiKey, timestamp, signature, folder,
      ...(body.video ? { eager: VIDEO_EAGER, eagerAsync: 'true' } : {}),
    }
  },
})
