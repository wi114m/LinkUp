import { assertEquals, assertThrows } from 'jsr:@std/assert@1'
import { audioFile, audioSource } from './voice_audio.ts'

const SB = 'https://proj.supabase.co'
const OURS = `${SB}/storage/v1/object/public/media/linkup/chat-files/u1/a.m4a`

Deno.test('audioSource: наше сховище й старий Cloudinary — так, решта — ні', () => {
  assertEquals(audioSource(OURS, SB, 'cloud'), OURS)
  assertEquals(audioSource('https://res.cloudinary.com/cloud/video/upload/v1/x.wav', SB, 'cloud'),
    'https://res.cloudinary.com/cloud/video/upload/v1/x.wav')
  for (const bad of [
    'https://res.cloudinary.com/other/video/upload/x.wav',
    `${SB}/storage/v1/object/public/avatars/x.m4a`,
    `${SB}/storage/v1/object/sign/media/linkup/x.m4a`,
    `${SB}/storage/v1/object/public/media/linkup/../../authenticated/x`,
    'https://evil.example/storage/v1/object/public/media/linkup/x.m4a',
    `http://proj.supabase.co/storage/v1/object/public/media/linkup/x.m4a`,
    `https://proj.supabase.co:8443/storage/v1/object/public/media/linkup/x.m4a`,
    'not a url',
  ]) {
    assertThrows(() => audioSource(bad, SB, 'cloud'), Error, 'Bad voice url', bad)
  }
})

Deno.test('audioFile: ім\'я та тип за розширенням', () => {
  assertEquals(audioFile(OURS), { name: 'voice.m4a', type: 'audio/mp4' })
  assertEquals(audioFile(OURS.replace('.m4a', '.wav')), { name: 'voice.wav', type: 'audio/wav' })
  assertEquals(audioFile(OURS.replace('.m4a', '.ogg')), { name: 'voice.ogg', type: 'audio/ogg' })
  assertEquals(audioFile(OURS.replace('.m4a', '.aac')), { name: 'voice.m4a', type: 'audio/mp4' })
  assertEquals(audioFile(OURS.replace('.m4a', '')), { name: 'voice.wav', type: 'audio/wav' })
})
