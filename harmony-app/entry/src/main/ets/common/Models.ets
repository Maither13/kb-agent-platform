/**
 * 强类型数据模型（ArkTS 严格模式禁止使用 any 和无类型对象字面量）
 * 所有字段均与 kb-agent-platform 后端 REST / SSE 契约一一对应
 */

export interface ApiResponse<T> {
  code: number;
  message: string;
  traceId: string;
  data: T;
  timestamp: number;
}

export interface RoleItem {
  id: string;
  roleCode: string;
  roleName: string;
}

export interface UserInfo {
  id: string;
  username: string;
  nickname: string;
  email: string;
  roleIds: string[];
  roleCodes: string[];
  roles?: RoleItem[];
}

export interface LoginPayload {
  username: string;
  password: string;
}

export interface LoginResult {
  token: string;
  expiresIn: number;
  user: UserInfo;
}

export interface PageResult<T> {
  total: number;
  pageNum: number;
  pageSize: number;
  records: T[];
}

export interface KbItem {
  id: string;
  kbCode: string;
  kbName: string;
  description: string;
  docCount: number;
  status: number;
}

export interface TicketLogItem {
  id: string;
  ticketNo: string;
  action: string;
  fromStatus: string;
  toStatus: string;
  operatorName: string;
  remark: string;
  createdAt: string;
}

export interface TicketItem {
  id: string;
  ticketNo: string;
  title: string;
  description: string;
  category: string;
  priority: string;
  status: string;
  creatorName: string;
  assigneeName: string;
  sourceType: string;
  createdAt: string;
  updatedAt: string;
  logs?: TicketLogItem[];
}

export interface CreateTicketPayload {
  title: string;
  description: string;
  category: string;
  priority: string;
}

export interface CitationItem {
  index: number;
  chunkId: string;
  kbId: string;
  docId: string;
  docName: string;
  pageNo: number;
  heading: string;
  snippet: string;
  score: number;
}

export interface ToolCallItem {
  callId: string;
  toolName: string;
  argsSummary: string;
  status: string; // RUNNING | SUCCESS | DENIED | TIMEOUT | ERROR
  resultSummary: string;
  durationMs: number;
}

export interface ChatMessage {
  localId: string;
  role: string; // 'user' | 'assistant'
  content: string;
  citations: CitationItem[];
  toolCalls: ToolCallItem[];
  showCitations: boolean;
  streaming: boolean;
  messageId: string;
  traceId: string;
  modelName: string;
  totalMs: number;
  rating: number; // 0 未评 | 1 有用 | -1 无用
}

export interface ChatRequestPayload {
  sessionId: string | null;
  kbId: string | null;
  question: string;
}

export interface FeedbackPayload {
  messageId: string;
  sessionId: string | null;
  rating: number;
}

export interface SessionItem {
  id: string;
  title: string;
  kbId: string | null;
  messageCount: number;
  lastMessageAt: string;
}

export interface HistoryMessageDto {
  id: string;
  sessionId: string;
  role: string;
  content: string;
  citationsJson: string;
  toolCallsJson: string;
  modelName: string;
  traceId: string;
  userRating: number | null;
  createdAt: string;
}

// SSE 事件载荷结构
export interface SseMetaData {
  sessionId: string;
  messageId: string;
  traceId: string;
  modelName: string;
  provider: string;
}

export interface SseCitationData {
  citations: CitationItem[];
}

export interface SseToolStartData {
  callId: string;
  toolName: string;
  argsSummary: string;
}

export interface SseToolEndData {
  callId: string;
  toolName: string;
  status: string;
  resultSummary: string;
  durationMs: number;
}

export interface SseDeltaData {
  content: string;
}

export interface SseDoneData {
  sessionId: string;
  messageId: string;
  modelName: string;
  totalMs: number;
  hitChunkCount: number;
  isRefused: boolean;
}

export interface SseErrorData {
  code: number;
  message: string;
}
