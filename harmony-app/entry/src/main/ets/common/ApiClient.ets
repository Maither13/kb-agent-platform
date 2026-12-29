import { http } from '@kit.NetworkKit';
import { BusinessError } from '@kit.BasicServicesKit';
import { AppConfig } from './AppConfig';
import {
  ApiResponse,
  CreateTicketPayload,
  FeedbackPayload,
  HistoryMessageDto,
  KbItem,
  LoginPayload,
  LoginResult,
  PageResult,
  SessionItem,
  TicketItem
} from './Models';
import { SessionStore } from './SessionStore';

/**
 * 统一 HTTP REST 客户端（对应原 uni-app 的 src/utils/request.ts）
 * - 自动注入 Authorization: Bearer <token>
 * - 自动解包后端统一响应体 R<T>
 * - 请求结束后必须调用 httpRequest.destroy() 释放底层连接资源
 */
export class ApiClient {
  private static async send<T>(
    method: http.RequestMethod,
    path: string,
    bodyStr?: string
  ): Promise<T> {
    const url: string = `${SessionStore.getBaseUrl()}${path}`;
    const httpRequest: http.HttpRequest = http.createHttp();
    const token: string = SessionStore.getToken();

    try {
      const headers: Record<string, string> = {
        'Content-Type': 'application/json'
      };
      if (token.length > 0) {
        headers['Authorization'] = `Bearer ${token}`;
      }
      const options: http.HttpRequestOptions = {
        method: method,
        header: headers,
        connectTimeout: AppConfig.REQUEST_TIMEOUT_MS,
        readTimeout: AppConfig.REQUEST_TIMEOUT_MS,
        expectDataType: http.HttpDataType.STRING
      };
      if (bodyStr !== undefined) {
        options.extraData = bodyStr;
      }

      const resp: http.HttpResponse = await httpRequest.request(url, options);
      if (resp.responseCode === 401) {
        SessionStore.clearAuth();
        throw new Error('登录已失效，请重新登录');
      }

      const rawText: string = typeof resp.result === 'string' ? resp.result : JSON.stringify(resp.result);
      if (resp.responseCode < 200 || resp.responseCode >= 300) {
        throw new Error(`HTTP ${resp.responseCode}: ${rawText}`);
      }

      const parsed: ApiResponse<T> = JSON.parse(rawText) as ApiResponse<T>;
      if (parsed.code !== 200) {
        throw new Error(parsed.message || '业务请求失败');
      }
      return parsed.data;
    } catch (err) {
      const bizErr = err as BusinessError;
      if (bizErr && typeof bizErr.message === 'string' && bizErr.message.length > 0) {
        throw new Error(bizErr.message);
      }
      throw new Error('网络异常，请检查后端地址与服务状态');
    } finally {
      httpRequest.destroy();
    }
  }

  static login(username: string, password: string): Promise<LoginResult> {
    const payload: LoginPayload = { username: username, password: password };
    return ApiClient.send<LoginResult>(http.RequestMethod.POST, '/api/system/auth/login', JSON.stringify(payload));
  }

  static listAuthorizedKbs(): Promise<KbItem[]> {
    return ApiClient.send<KbItem[]>(http.RequestMethod.GET, '/api/biz/kb');
  }

  static listMyTickets(): Promise<PageResult<TicketItem>> {
    return ApiClient.send<PageResult<TicketItem>>(http.RequestMethod.GET, '/api/biz/tickets?mineOnly=true');
  }

  static getTicketDetail(ticketNo: string): Promise<TicketItem> {
    return ApiClient.send<TicketItem>(http.RequestMethod.GET, `/api/biz/tickets/${ticketNo}`);
  }

  static createTicket(payload: CreateTicketPayload): Promise<TicketItem> {
    return ApiClient.send<TicketItem>(http.RequestMethod.POST, '/api/biz/tickets', JSON.stringify(payload));
  }

  static listSessions(): Promise<SessionItem[]> {
    return ApiClient.send<SessionItem[]>(http.RequestMethod.GET, '/api/ai/sessions');
  }

  static getSessionMessages(sessionId: string): Promise<HistoryMessageDto[]> {
    return ApiClient.send<HistoryMessageDto[]>(http.RequestMethod.GET, `/api/ai/sessions/${sessionId}/messages`);
  }

  static deleteSession(sessionId: string): Promise<void> {
    return ApiClient.send<void>(http.RequestMethod.DELETE, `/api/ai/sessions/${sessionId}`);
  }

  static submitFeedback(payload: FeedbackPayload): Promise<void> {
    return ApiClient.send<void>(http.RequestMethod.POST, '/api/ai/feedback', JSON.stringify(payload));
  }
}
