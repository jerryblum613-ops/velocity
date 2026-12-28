import http from 'node:http'
import { randomBytes } from 'node:crypto'

const payload = randomBytes(4_000_000)
const origin = http.createServer({ requestTimeout: 15000, headersTimeout: 10000 }, (req, res) => {
  const { pathname, searchParams } = new URL(req.url, 'http://localhost')
  const finish = status => res.writeHead(status).end()
  res.setHeader('Cache-Control', 'no-store, no-transform')
  if (req.method === 'GET' && pathname === '/__down') {
    const size = Number(searchParams.get('bytes'))
    if (!Number.isSafeInteger(size) || size < 0 || size > payload.length) return finish(400)
    res.writeHead(200, { 'Content-Type': 'application/octet-stream', 'Content-Length': size })
    return res.end(payload.subarray(0, size))
  }
  if (req.method === 'POST' && pathname === '/__up') {
    const size = Number(searchParams.get('size'))
    if (!Number.isSafeInteger(size) || size < 1 || size > payload.length ||
        size !== Number(req.headers['content-length'])) return finish(400)
    let received = 0
    req.on('data', chunk => { received += chunk.length })
    req.on('end', () => finish(received === size ? 204 : 400))
    return
  }
  finish(404)
})
origin.maxConnections = 64
origin.setTimeout(15000)
origin.listen(8080, '127.0.0.1')
