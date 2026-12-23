// Те саме, що packer/main.go, але без Go: стаб + tar.zst із папки + підпис. Потрібен Node 22.15+.
//   node pack.mjs <стаб або старий LinkUp-Setup.exe> <root> <версія> <вихідний .exe>
import fs from 'node:fs'
import path from 'node:path'
import zlib from 'node:zlib'
import { once } from 'node:events'
import { finished } from 'node:stream/promises'

const [stubFile, root, version, out] = process.argv.slice(2)
if (!out) { console.error('node pack.mjs <стаб> <root> <версія> <вихідний .exe>'); process.exit(2) }

const MAGIC = 'LUPAYLD1'
let stub = fs.readFileSync(stubFile)
if (stub.length > 32 && stub.toString('latin1', stub.length - 32, stub.length - 24) === MAGIC)
  stub = stub.subarray(0, Number(stub.readBigUInt64LE(stub.length - 24)))   // готовий інсталятор — беремо лише вікно

function header(name, size, mtime, type = '0') {
  const h = Buffer.alloc(512)
  const nm = Buffer.from(name)
  if (nm.length > 100) throw new Error('задовга назва: ' + name)
  nm.copy(h)
  h.write('0000644\0' + '0000000\0' + '0000000\0', 100, 'latin1')
  h.write(size.toString(8).padStart(11, '0') + '\0', 124, 'latin1')
  h.write(Math.floor(mtime).toString(8).padStart(11, '0') + '\0', 136, 'latin1')
  h.write('        ' + type, 148, 'latin1')
  h.write('ustar\0' + '00', 257, 'latin1')
  const sum = h.reduce((a, b) => a + b, 0)
  h.write(sum.toString(8).padStart(6, '0') + '\0 ', 148, 'latin1')
  return h
}

const files = fs.readdirSync(root, { recursive: true, withFileTypes: true })
  .filter(e => e.isFile()).map(e => path.join(e.parentPath, e.name)).sort()
const total = files.reduce((s, f) => s + fs.statSync(f).size, 0)

const dst = fs.createWriteStream(out)
dst.write(stub)
const z = zlib.createZstdCompress({ params: {
  [zlib.constants.ZSTD_c_compressionLevel]: 19,
  [zlib.constants.ZSTD_c_windowLog]: 25,
  [zlib.constants.ZSTD_c_checksumFlag]: 1,
} })
let packed = 0
z.on('data', b => { packed += b.length })
z.pipe(dst, { end: false })

async function entry(name, data, mtime) {
  const pad = Buffer.alloc((512 - (data.length % 512)) % 512)
  for (const b of [header(name, data.length, mtime), data, pad]) if (b.length && !z.write(b)) await once(z, 'drain')
}
await entry('payload.json', Buffer.from(JSON.stringify({ version, total, files: files.length })), Date.now() / 1000)
for (const f of files) await entry(path.relative(root, f).replaceAll('\\', '/'), fs.readFileSync(f), fs.statSync(f).mtimeMs / 1000)
z.end(Buffer.alloc(1024))
await once(z, 'end')

const foot = Buffer.alloc(32)
foot.write(MAGIC, 'latin1')
foot.writeBigUInt64LE(BigInt(stub.length), 8)
foot.writeBigUInt64LE(BigInt(packed), 16)
dst.end(foot)
await finished(dst)
console.log(`${out}: ${files.length} файлів, ${(total / 1048576).toFixed(1)} МБ → архів ${(packed / 1048576).toFixed(1)} МБ`)
