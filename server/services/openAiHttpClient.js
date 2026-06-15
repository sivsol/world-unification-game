import net from 'node:net'
import tls from 'node:tls'

// Node 的 fetch 不一定会跟随系统“全局代理”，所以这里手写了一个最小的 HTTP CONNECT 客户端。
// 无代理时走原生 fetch；配置 OPENAI_PROXY_URL 时走代理隧道。
export async function postJsonToOpenAi(url, { headers = {}, body = {}, timeoutMs = 30000, proxyUrl = '' } = {}) {
  if (proxyUrl) return postJsonViaHttpProxy(url, { headers, body, timeoutMs, proxyUrl })

  const response = await fetch(url, {
    method: 'POST',
    signal: AbortSignal.timeout(timeoutMs),
    headers,
    body: JSON.stringify(body),
  })

  return {
    ok: response.ok,
    status: response.status,
    statusText: response.statusText,
    json: () => response.json(),
  }
}

async function postJsonViaHttpProxy(url, { headers = {}, body = {}, timeoutMs, proxyUrl }) {
  // 代理模式下的请求流程：
  // 1. 连接本地/远端 HTTP 代理
  // 2. 用 CONNECT 建立到目标域名 443 的 TCP 隧道
  // 3. 在隧道里升级 TLS
  // 4. 手动写入 HTTPS POST 请求并解析响应
  const target = new URL(url)
  const proxy = new URL(proxyUrl)

  if (!['http:', 'https:'].includes(target.protocol)) throw new Error(`不支持的 OpenAI 地址协议：${target.protocol}`)
  if (proxy.protocol !== 'http:') {
    throw new Error('OPENAI_PROXY_URL 目前请填写 HTTP/Mixed 代理地址，例如 http://127.0.0.1:7890。')
  }

  const bodyText = JSON.stringify(body)
  const proxyPort = Number(proxy.port || 80)
  const socket = await connectToProxy(proxy.hostname, proxyPort, timeoutMs)
  const tunnel = await createConnectTunnel(socket, target, proxy, timeoutMs)
  const secureSocket = await createTlsSocket(tunnel, target.hostname, timeoutMs)

  const requestHeaders = {
    Host: target.host,
    Accept: 'application/json',
    Connection: 'close',
    ...headers,
    'Content-Length': Buffer.byteLength(bodyText),
  }
  const requestLines = [
    `POST ${target.pathname}${target.search} HTTP/1.1`,
    ...Object.entries(requestHeaders).map(([key, value]) => `${key}: ${value}`),
    '',
    bodyText,
  ]

  secureSocket.write(requestLines.join('\r\n'))
  const responseBuffer = await readUntilClose(secureSocket, timeoutMs)
  const parsed = parseHttpResponse(responseBuffer)

  return {
    ok: parsed.status >= 200 && parsed.status < 300,
    status: parsed.status,
    statusText: parsed.statusText,
    json: async () => JSON.parse(parsed.body.toString('utf8') || '{}'),
  }
}

function connectToProxy(host, port, timeoutMs) {
  return new Promise((resolve, reject) => {
    const socket = net.connect({ host, port })
    const timeout = setTimeout(() => {
      socket.destroy()
      reject(new Error(`连接代理 ${host}:${port} 超过 ${timeoutMs}ms，已超时。`))
    }, timeoutMs)

    socket.once('connect', () => {
      clearTimeout(timeout)
      resolve(socket)
    })
    socket.once('error', (error) => {
      clearTimeout(timeout)
      reject(new Error(`无法连接代理 ${host}:${port}：${error.message}`))
    })
  })
}

function createConnectTunnel(socket, target, proxy, timeoutMs) {
  return new Promise((resolve, reject) => {
    let buffer = Buffer.alloc(0)
    // CONNECT 必须带端口，例如 api.openai.com:443；只写域名时部分代理会直接断开。
    const connectTarget = `${target.hostname}:${target.port || 443}`
    const timeout = setTimeout(() => {
      cleanup()
      socket.destroy()
      reject(new Error(`代理 CONNECT ${connectTarget} 超过 ${timeoutMs}ms，已超时。`))
    }, timeoutMs)

    function cleanup() {
      clearTimeout(timeout)
      socket.off('data', onData)
      socket.off('error', onError)
    }

    function onError(error) {
      cleanup()
      reject(new Error(`代理 CONNECT 失败：${error.message}`))
    }

    function onData(chunk) {
      buffer = Buffer.concat([buffer, chunk])
      const headerEnd = buffer.indexOf('\r\n\r\n')
      if (headerEnd === -1) return

      const headerText = buffer.slice(0, headerEnd).toString('latin1')
      const status = Number(headerText.match(/^HTTP\/\d\.\d\s+(\d+)/)?.[1] || 0)
      if (status < 200 || status >= 300) {
        cleanup()
        socket.destroy()
        reject(new Error(`代理 CONNECT 返回 ${status || '未知状态'}。请确认 OPENAI_PROXY_URL 是 HTTP/Mixed 代理端口。`))
        return
      }

      const leftover = buffer.slice(headerEnd + 4)
      cleanup()
      if (leftover.length) socket.unshift(leftover)
      resolve(socket)
    }

    socket.on('data', onData)
    socket.once('error', onError)

    const headers = [`CONNECT ${connectTarget} HTTP/1.1`, `Host: ${connectTarget}`, 'Connection: keep-alive']
    const proxyAuth = getProxyAuthHeader(proxy)
    if (proxyAuth) headers.push(`Proxy-Authorization: ${proxyAuth}`)
    socket.write(`${headers.join('\r\n')}\r\n\r\n`)
  })
}

function createTlsSocket(socket, servername, timeoutMs) {
  return new Promise((resolve, reject) => {
    const secureSocket = tls.connect({ socket, servername })
    const timeout = setTimeout(() => {
      secureSocket.destroy()
      reject(new Error(`TLS 连接 ${servername} 超过 ${timeoutMs}ms，已超时。`))
    }, timeoutMs)

    secureSocket.once('secureConnect', () => {
      clearTimeout(timeout)
      resolve(secureSocket)
    })
    secureSocket.once('error', (error) => {
      clearTimeout(timeout)
      reject(new Error(`TLS 连接失败：${error.message}`))
    })
  })
}

function readUntilClose(socket, timeoutMs) {
  return new Promise((resolve, reject) => {
    const chunks = []
    const timeout = setTimeout(() => {
      socket.destroy()
      reject(new Error(`等待 OpenAI 响应超过 ${timeoutMs}ms，已超时。`))
    }, timeoutMs)

    socket.on('data', (chunk) => chunks.push(chunk))
    socket.once('end', () => {
      clearTimeout(timeout)
      resolve(Buffer.concat(chunks))
    })
    socket.once('error', (error) => {
      clearTimeout(timeout)
      reject(new Error(`读取 OpenAI 响应失败：${error.message}`))
    })
  })
}

function parseHttpResponse(buffer) {
  // 这里不是通用 HTTP 客户端，只解析模型接口需要的状态行、响应头和 JSON body。
  const headerEnd = buffer.indexOf('\r\n\r\n')
  if (headerEnd === -1) throw new Error('OpenAI 返回了无法解析的 HTTP 响应。')

  const headerText = buffer.slice(0, headerEnd).toString('latin1')
  const bodyBuffer = buffer.slice(headerEnd + 4)
  const lines = headerText.split('\r\n')
  const statusMatch = lines[0].match(/^HTTP\/\d\.\d\s+(\d+)\s*(.*)$/)
  const status = Number(statusMatch?.[1] || 0)
  const statusText = statusMatch?.[2] || ''
  const responseHeaders = {}

  for (const line of lines.slice(1)) {
    const index = line.indexOf(':')
    if (index === -1) continue
    responseHeaders[line.slice(0, index).trim().toLowerCase()] = line.slice(index + 1).trim()
  }

  const body = responseHeaders['transfer-encoding']?.toLowerCase().includes('chunked')
    ? decodeChunkedBody(bodyBuffer)
    : bodyBuffer

  return { status, statusText, headers: responseHeaders, body }
}

function decodeChunkedBody(buffer) {
  // 某些代理/服务端会使用 Transfer-Encoding: chunked，这里把分块 body 还原成完整 JSON。
  const chunks = []
  let offset = 0

  while (offset < buffer.length) {
    const lineEnd = buffer.indexOf('\r\n', offset)
    if (lineEnd === -1) break
    const sizeText = buffer.slice(offset, lineEnd).toString('latin1').split(';')[0]
    const size = Number.parseInt(sizeText, 16)
    if (!Number.isFinite(size)) throw new Error('OpenAI 返回了无法解析的分块响应。')
    offset = lineEnd + 2
    if (size === 0) break
    chunks.push(buffer.slice(offset, offset + size))
    offset += size + 2
  }

  return Buffer.concat(chunks)
}

function getProxyAuthHeader(proxy) {
  if (!proxy.username) return ''
  const username = decodeURIComponent(proxy.username)
  const password = decodeURIComponent(proxy.password || '')
  return `Basic ${Buffer.from(`${username}:${password}`).toString('base64')}`
}
