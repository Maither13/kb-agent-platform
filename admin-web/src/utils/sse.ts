export interface SseEventHandlers {
  onMeta?: (data: any) => void
  onCitation?: (data: { citations: any[] }) => void
  onToolStart?: (data: any) => void
  onToolEnd?: (data: any) => void
  onDelta?: (data: { content: string }) => void
  onDone?: (data: any) => void
  onError?: (data: { code?: number; message: string }) => void
}

export async function streamChatSse(
  payload: { sessionId?: string | number | null; kbId?: string | number | null; question: string },
  handlers: SseEventHandlers,
  signal?: AbortSignal
) {
  const token = localStorage.getItem('kb_token')
  const base = import.meta.env.VITE_API_BASE || ''
  const resp = await fetch(`${base}/api/ai/chat/stream`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Accept: 'text/event-stream',
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    },
    body: JSON.stringify(payload),
    signal
  })

  if (!resp.ok || !resp.body) {
    const text = await resp.text().catch(() => '')
    handlers.onError?.({ code: resp.status, message: text || `请求失败 (${resp.status})` })
    return
  }

  const reader = resp.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''

  while (true) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })
    const blocks = buffer.split(/\r?\n\r?\n/)
    buffer = blocks.pop() || ''

    for (const block of blocks) {
      if (!block.trim()) continue
      let eventName = 'message'
      const dataLines: string[] = []
      for (const line of block.split(/\r?\n/)) {
        if (line.startsWith('event:')) {
          eventName = line.slice(6).trim()
        } else if (line.startsWith('data:')) {
          dataLines.push(line.slice(5).trim())
        }
      }
      if (dataLines.length === 0) continue
      const raw = dataLines.join('\n')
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
  }
}
