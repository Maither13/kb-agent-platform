/**
 * 全局基础配置（可在登录页或「我的」页面动态修改，无需重新编译）
 *
 * 避坑提示：
 * - 在鸿蒙模拟器 / 真机中，127.0.0.1 指向设备自身而不是电脑！
 * - 联调本机 kb-agent-platform（端口 8080）时，请把地址改成电脑局域网 IP，例如 http://127.0.0.1:8080
 */
export class AppConfig {
  static readonly DEFAULT_BASE_URL: string = 'http://127.0.0.1:8080';
  static readonly REQUEST_TIMEOUT_MS: number = 15000;
  static readonly SSE_READ_TIMEOUT_MS: number = 120000;
}
