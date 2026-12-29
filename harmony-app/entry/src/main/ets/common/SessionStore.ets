import { common } from '@kit.AbilityKit';
import { preferences } from '@kit.ArkData';
import { AppConfig } from './AppConfig';
import { UserInfo } from './Models';

const PREF_NAME: string = 'kb_agent_prefs';
const KEY_TOKEN: string = 'auth_token';
const KEY_USER: string = 'auth_user';
const KEY_BASE_URL: string = 'base_url';
const KEY_DEMO_MODE: string = 'demo_mode';

/**
 * 全局会话与配置存储（@kit.ArkData Preferences 持久化）
 * - 真机/模拟器：杀掉 App 重启后自动保留登录态与自定义网关地址
 * - Previewer 预览器：若上下文不支持文件系统，自动降级为纯内存读写不报错
 */
export class SessionStore {
  private static _prefs: preferences.Preferences | null = null;
  private static _token: string = '';
  private static _user: UserInfo | null = null;
  private static _baseUrl: string = AppConfig.DEFAULT_BASE_URL;
  private static _demoMode: boolean = false;
  private static _pendingResumeSessionId: string = '';

  static async init(context: common.Context): Promise<void> {
    try {
      const prefs: preferences.Preferences = await preferences.getPreferences(context, PREF_NAME);
      SessionStore._prefs = prefs;

      const savedUrl: string = prefs.getSync(KEY_BASE_URL, AppConfig.DEFAULT_BASE_URL) as string;
      if (typeof savedUrl === 'string' && savedUrl.trim().length > 0) {
        SessionStore._baseUrl = savedUrl.trim();
      }

      const savedDemo: boolean = prefs.getSync(KEY_DEMO_MODE, false) as boolean;
      SessionStore._demoMode = savedDemo === true;

      const savedToken: string = prefs.getSync(KEY_TOKEN, '') as string;
      const savedUserJson: string = prefs.getSync(KEY_USER, '') as string;
      if (savedToken.length > 0 && savedUserJson.length > 0) {
        try {
          const parsedUser: UserInfo = JSON.parse(savedUserJson) as UserInfo;
          SessionStore._token = savedToken;
          SessionStore._user = parsedUser;
        } catch {
          SessionStore._token = '';
          SessionStore._user = null;
        }
      }
    } catch {
      SessionStore._prefs = null;
    }
  }

  static hasValidSession(): boolean {
    return SessionStore._token.length > 0 && SessionStore._user !== null;
  }

  static getToken(): string {
    return SessionStore._token;
  }

  static getUser(): UserInfo | null {
    return SessionStore._user;
  }

  static getBaseUrl(): string {
    return SessionStore._baseUrl;
  }

  static setBaseUrl(url: string): void {
    const trimmed: string = url.trim();
    if (trimmed.length === 0) {
      return;
    }
    const normalized: string = trimmed.endsWith('/') ? trimmed.substring(0, trimmed.length - 1) : trimmed;
    SessionStore._baseUrl = normalized;
    SessionStore.putString(KEY_BASE_URL, normalized);
  }

  static isDemoMode(): boolean {
    return SessionStore._demoMode;
  }

  static setDemoMode(enabled: boolean): void {
    SessionStore._demoMode = enabled;
    const prefs: preferences.Preferences | null = SessionStore._prefs;
    if (prefs !== null) {
      try {
        prefs.putSync(KEY_DEMO_MODE, enabled);
        prefs.flush();
      } catch {
        // 忽略预览器或磁盘写入异常
      }
    }
  }

  static setAuth(token: string, user: UserInfo): void {
    SessionStore._token = token;
    SessionStore._user = user;
    SessionStore.putString(KEY_TOKEN, token);
    SessionStore.putString(KEY_USER, JSON.stringify(user));
  }

  static clearAuth(): void {
    SessionStore._token = '';
    SessionStore._user = null;
    SessionStore._demoMode = false;
    SessionStore._pendingResumeSessionId = '';
    const prefs: preferences.Preferences | null = SessionStore._prefs;
    if (prefs !== null) {
      try {
        prefs.deleteSync(KEY_TOKEN);
        prefs.deleteSync(KEY_USER);
        prefs.putSync(KEY_DEMO_MODE, false);
        prefs.flush();
      } catch {
        // 忽略清理异常
      }
    }
  }

  static setPendingResumeSessionId(sessionId: string): void {
    SessionStore._pendingResumeSessionId = sessionId;
  }

  static consumePendingResumeSessionId(): string {
    const id: string = SessionStore._pendingResumeSessionId;
    SessionStore._pendingResumeSessionId = '';
    return id;
  }

  private static putString(key: string, value: string): void {
    const prefs: preferences.Preferences | null = SessionStore._prefs;
    if (prefs !== null) {
      try {
        prefs.putSync(key, value);
        prefs.flush();
      } catch {
        // 忽略写入异常
      }
    }
  }
}
