import { http } from '@kit.NetworkKit';
import { util } from '@kit.ArkTS';
import { BusinessError } from '@kit.BasicServicesKit';
import { AppConfig } from './AppConfig';
import {
  ChatRequestPayload,
  SseCitationData,
  SseDeltaData,
  SseDoneData,
  SseErrorData,
  SseMetaData,
  SseToolEndData,
  SseToolStartData
} from './Models';
import { SessionStore } from './SessionStore';

/**
 * 鸿蒙原生 SSE 流式事件回调集合（严格对应 kb-agent-platform 7 类事件）
 */
export interface SseCallbacks {
  onMeta: (data: SseMetaData) => void;
  onCitation: (data: SseCitationData) => void;
  onToolStart: (data: SseToolStartData) => void;
  onToolEnd: (data: SseToolEndData) => void;
  onDelta: (data: SseDeltaData) => void;
  onDone: (data: SseDoneData) => void;
  onError: (data: SseErrorData) => void;
}

/**
 * HarmonyOS 原生 SSE 客户端（对应原 uni-app 的 src/utils/stream.ts）
 * 核心原理：
 * 1. httpRequest.requestInStream() 发起流式 POST 请求
 * 2. on('dataReceive') 收到二进制 ArrayBuffer 后用 util.TextDecoder 解码为 UTF-8
 * 3. TCP 分包可能切断文本行，因此用 buffer 缓存未以空行结束的半包
 * 4. 结束或手动停止时务必调用 off() + destroy() 防止内存泄漏
 */
export class SseClient {
  private httpRequest: http.HttpRequest | null = null;
  private decoder: util.TextDecoder = util.TextDecoder.create('utf-8', { ignoreBOM: true });
  private buffer: string = '';
  private stopped: boolean = false;
  private finished: boolean = false;

  startChat(payload: ChatRequestPayload, callbacks: SseCallbacks): void {
    this.stop();
    this.stopped = false;
    this.finished = false;
    this.buffer = '';

    const url: string = `${SessionStore.getBaseUrl()}/api/ai/chat/stream`;
    const token: string = SessionStore.getToken();
    const req: http.HttpRequest = http.createHttp();
    this.httpRequest = req;

    req.on('dataReceive', (chunk: ArrayBuffer) => {
      if (this.stopped) {
        return;
      }
      const text: string = this.decoder.decodeToString(new Uint8Array(chunk));
      this.buffer += text;
      this.flushBlocks(callbacks, false);
    });

    req.on('dataEnd', () => {
      if (this.stopped) {
        return;
      }
      this.flushBlocks(callbacks, true);
      this.finished = true;
      this.destroy();
    });

    const headers: Record<string, string> = {
      'Content-Type': 'application/json',
      'Accept': 'text/event-stream',
      'Cache-Control': 'no-cache',
      'Authorization': `Bearer ${token}`
    };
    const options: http.HttpRequestOptions = {
      method: http.RequestMethod.POST,
      header: headers,
      readTimeout: AppConfig.SSE_READ_TIMEOUT_MS,
      connectTimeout: AppConfig.REQUEST_TIMEOUT_MS,
      extraData: JSON.stringify(payload)
    };

    req.requestInStream(url, options).then((responseCode: number) => {
      if (responseCode < 200 || responseCode >= 300) {
        callbacks.onError({ code: responseCode, message: `流式请求失败 (${responseCode})` });
        this.destroy();
      }
    }).catch((err: BusinessError) => {
      if (!this.stopped) {
        callbacks.onError({ code: err.code, message: err.message || '网络连接中断' });
      }
      this.destroy();
    });
  }

  stop(): void {
    this.stopped = true;
    this.destroy();
  }

  private flushBlocks(callbacks: SseCallbacks, flushAll: boolean): void {
    const normalized: string = this.buffer.replace(/\r\n/g, '\n');
    const blocks: string[] = normalized.split('\n\n');
    if (flushAll) {
      this.buffer = '';
    } else {
      this.buffer = blocks.pop() || '';
    }

    for (let i = 0; i < blocks.length; i++) {
      this.dispatchBlock(blocks[i], callbacks);
    }
  }

  private dispatchBlock(block: string, callbacks: SseCallbacks): void {
    const trimmed: string = block.trim();
    if (trimmed.length === 0) {
      return;
    }

    let eventName: string = 'message';
    const dataLines: string[] = [];
    const lines: string[] = trimmed.split('\n');

    for (let i = 0; i < lines.length; i++) {
      const line: string = lines[i];
      if (line.startsWith('event:')) {
        eventName = line.substring(6).trim();
      } else if (line.startsWith('data:')) {
        dataLines.push(line.substring(5).trim());
      }
    }

    if (dataLines.length === 0) {
      return;
    }
    const raw: string = dataLines.join('\n');

    try {
      if (eventName === 'meta') {
        callbacks.onMeta(JSON.parse(raw) as SseMetaData);
      } else if (eventName === 'citation') {
        callbacks.onCitation(JSON.parse(raw) as SseCitationData);
      } else if (eventName === 'tool_start') {
        callbacks.onToolStart(JSON.parse(raw) as SseToolStartData);
      } else if (eventName === 'tool_end') {
        callbacks.onToolEnd(JSON.parse(raw) as SseToolEndData);
      } else if (eventName === 'delta') {
        callbacks.onDelta(JSON.parse(raw) as SseDeltaData);
      } else if (eventName === 'done') {
        callbacks.onDone(JSON.parse(raw) as SseDoneData);
      } else if (eventName === 'error') {
        callbacks.onError(JSON.parse(raw) as SseErrorData);
      }
    } catch {
      // 忽略异常半包，避免单帧损坏中断整条对话流
    }
  }

  private destroy(): void {
    const req: http.HttpRequest | null = this.httpRequest;
    this.httpRequest = null;
    if (req !== null) {
      try {
        req.off('dataReceive');
        req.off('dataEnd');
        req.destroy();
      } catch {
        // 忽略重复销毁异常
      }
    }
    if (!this.finished && this.stopped) {
      this.buffer = '';
    }
  }
}
