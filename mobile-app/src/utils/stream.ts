import { getToken, resolveUrl } from './request'

export interface StreamHandlers {
  onMeta?: (data: any) => void
  onCitation?: (data: { citations: any[] }) => void
  onToolStart?: (data: any) => void
  onToolEnd?: (data: any) => void
  onDelta?: (data: { content: string }) => void
  onDone?: (data: any) => void
  onError?: (data: { code?: number; message: string }) => void
}

export interface StreamController {
  abort: () => void
}

function dispatchBlock(block: string, handlers: StreamHandlers) {
  if (!block.trim()) return
  let eventName = 'message'
  const lines: string[] = []
  for (const line of block.split(/\r?\n/)) {
    if (line.startsWith('event:')) eventName = line.slice(6).trim()
    else if (line.startsWith('data:')) lines.push(line.slice(5).trim())
  }
  if (!lines.length) return
  const raw = lines.join('\n')
  let parsed: any = raw
  try {
    parsed = JSON.parse(raw)
  } catch {}
  switch (eventName) {
    case 'meta': handlers.onMeta?.(parsed); break
    case 'citation': handlers.onCitation?.(parsed); break
    case 'tool_start': handlers.onToolStart?.(parsed); break
    case 'tool_end': handlers.onToolEnd?.(parsed); break
    case 'delta': handlers.onDelta?.(parsed); break
    case 'done': handlers.onDone?.(parsed); break
    case 'error': handlers.onError?.(parsed); break
  }
}

function decodeUtf8(buf: ArrayBuffer): string {
  if (typeof TextDecoder !== 'undefined') {
    return new TextDecoder('utf-8').decode(new Uint8Array(buf), { stream: true })
  }
  const bytes = new Uint8Array(buf)
  let out = ''
  for (let i = 0; i < bytes.length; i++) out += String.fromCharCode(bytes[i])
  try {
    return decodeURIComponent(escape(out))
  } catch {
    return out
  }
}

/**
 * Cross-platform SSE stream wrapper.
 * Isolates H5 fetch / WeChat MiniProgram enableChunked / App & HarmonyOS fallback.
 */
export function startChatStream(
  payload: { sessionId?: string | null; kbId?: string | null; question: string },
  handlers: StreamHandlers
): StreamController {
  const url = resolveUrl('/api/ai/chat/stream')
  const token = getToken()

  // #ifdef H5
  const abortCtrl = new AbortController()
  ;(async () => {
    try {
      const resp = await fetch(url, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Accept: 'text/event-stream',
          ...(token ? { Authorization: `Bearer ${token}` } : {})
        },
        body: JSON.stringify(payload),
        signal: abortCtrl.signal
      })
      if (!resp.ok || !resp.body) {
        handlers.onError?.({ code: resp.status, message: `请求失败 (${resp.status})` })
        return
      }
      const reader = resp.body.getReader()
      const decoder = new TextDecoder('utf-8')
      let buffer = ''
      while (true) {
        const { done, value } = await reader.read()
        if (done) break
        buffer += decoder.decode(value, { stream: true })
        const parts = buffer.split(/\r?\n\r?\n/)
        buffer = parts.pop() || ''
        for (const p of parts) dispatchBlock(p, handlers)
      }
    } catch (e: any) {
      if (e?.name !== 'AbortError') {
        handlers.onError?.({ message: e?.message || '连接中断' })
      }
    }
  })()
  return { abort: () => abortCtrl.abort() }
  // #endif

  // #ifdef MP-WEIXIN
  let mpBuffer = ''
  const task: any = uni.request({
    url,
    method: 'POST',
    data: payload,
    enableChunked: true,
    header: {
      'Content-Type': 'application/json',
      Accept: 'text/event-stream',
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    },
    success(res) {
      if (res.statusCode >= 400) {
        handlers.onError?.({ code: res.statusCode, message: `请求失败 (${res.statusCode})` })
      } else if (mpBuffer.trim()) {
        dispatchBlock(mpBuffer, handlers)
      }
    },
    fail(err) {
      handlers.onError?.({ message: err?.errMsg || '网络异常' })
    }
  })
  task?.onChunkReceived?.((res: { data: ArrayBuffer }) => {
    mpBuffer += decodeUtf8(res.data)
    const parts = mpBuffer.split(/\r?\n\r?\n/)
    mpBuffer = parts.pop() || ''
    for (const p of parts) dispatchBlock(p, handlers)
  })
  return { abort: () => task?.abort?.() }
  // #endif

  // #ifdef APP-PLUS || APP-HARMONY
  const appTask: any = uni.request({
    url,
    method: 'POST',
    data: payload,
    responseType: 'text',
    header: {
      'Content-Type': 'application/json',
      Accept: 'text/event-stream',
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    },
    success(res) {
      if (res.statusCode >= 400) {
        handlers.onError?.({ code: res.statusCode, message: `请求失败 (${res.statusCode})` })
        return
      }
      const raw = typeof res.data === 'string' ? res.data : ''
      for (const p of raw.split(/\r?\n\r?\n/)) dispatchBlock(p, handlers)
    },
    fail(err) {
      handlers.onError?.({ message: err?.errMsg || '网络异常' })
    }
  })
  return { abort: () => appTask?.abort?.() }
  // #endif
}
