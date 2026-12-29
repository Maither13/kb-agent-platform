import { ApiClient } from '../common/ApiClient';
import { DemoAnswer, MockData } from '../common/MockData';
import {
  CitationItem,
  HistoryMessageDto,
  KbItem,
  SseCitationData,
  SseDeltaData,
  SseDoneData,
  SseErrorData,
  SseMetaData,
  SseToolEndData,
  SseToolStartData,
  ToolCallItem
} from '../common/Models';
import { SessionStore } from '../common/SessionStore';
import { SseCallbacks, SseClient } from '../common/SseClient';

/**
 * 使用 @Observed + @ObjectLink 实现细粒度刷新：
 * ForEach key 始终固定为 localId，流式吐字时只更新单个 Text 节点，
 * 避免旧版把 content.length 放进 key 导致每帧销毁重建整个气泡引发卡顿。
 */
@Observed
class ChatMsgState {
  localId: string = '';
  role: string = 'assistant';
  content: string = '';
  citations: CitationItem[] = [];
  toolCalls: ToolCallItem[] = [];
  showCitations: boolean = false;
  streaming: boolean = false;
  messageId: string = '';
  traceId: string = '';
  modelName: string = '';
  totalMs: number = 0;
  rating: number = 0;
  revision: number = 0;

  constructor(localId: string, role: string, content: string, streaming: boolean) {
    this.localId = localId;
    this.role = role;
    this.content = content;
    this.streaming = streaming;
  }
}

function parseCitations(raw: string): CitationItem[] {
  try {
    return JSON.parse(raw || '[]') as CitationItem[];
  } catch {
    return [];
  }
}

function parseTools(raw: string): ToolCallItem[] {
  try {
    return JSON.parse(raw || '[]') as ToolCallItem[];
  } catch {
    return [];
  }
}

function toolColor(status: string): string {
  if (status === 'SUCCESS') {
    return '#059669';
  }
  if (status === 'DENIED' || status === 'ERROR') {
    return '#DC2626';
  }
  if (status === 'CANCELLED') {
    return '#64748B';
  }
  return '#D97706';
}

@Component
struct ChatBubbleItem {
  @ObjectLink msg: ChatMsgState;
  onToggleCitation: (msg: ChatMsgState) => void = () => {};
  onFeedback: (msg: ChatMsgState, rating: number) => void = () => {};

  build() {
    Row() {
      if (this.msg.role === 'user') {
        Blank()
        Text(this.msg.content)
          .fontSize(14)
          .lineHeight(22)
          .fontColor('#FFFFFF')
          .backgroundColor('#2563EB')
          .borderRadius({ topLeft: 14, topRight: 4, bottomLeft: 14, bottomRight: 14 })
          .padding({ left: 12, right: 12, top: 9, bottom: 9 })
          .constraintSize({ maxWidth: '82%' })
      } else {
        Column({ space: 6 }) {
          if (this.msg.toolCalls.length > 0) {
            Column({ space: 5 }) {
              ForEach(this.msg.toolCalls, (tc: ToolCallItem) => {
                Row({ space: 6 }) {
                  Text(tc.toolName)
                    .fontSize(11)
                    .fontWeight(FontWeight.Medium)
                    .fontColor('#1E293B')
                  Text(tc.status)
                    .fontSize(10)
                    .fontWeight(FontWeight.Bold)
                    .fontColor(toolColor(tc.status))
                  Text(tc.resultSummary.length > 0 ? tc.resultSummary : tc.argsSummary)
                    .fontSize(11)
                    .fontColor('#64748B')
                    .maxLines(1)
                    .textOverflow({ overflow: TextOverflow.Ellipsis })
                    .layoutWeight(1)
                }
                .width('100%')
                .backgroundColor('#F8FAFC')
                .borderRadius(6)
                .border({ width: 1, color: '#E2E8F0' })
                .padding({ left: 8, right: 8, top: 5, bottom: 5 })
              }, (tc: ToolCallItem) => tc.callId + '_' + tc.status)
            }
            .width('100%')
          }

          Text(this.msg.content.length > 0 ? this.msg.content : (this.msg.streaming ? '正在思考...' : '已停止生成'))
            .fontSize(14)
            .lineHeight(22)
            .fontColor('#0F172A')
            .width('100%')

          if (this.msg.citations.length > 0) {
            Column({ space: 6 }) {
              Text((this.msg.showCitations ? '收起' : '展开') + `引用来源 (${this.msg.citations.length})`)
                .fontSize(12)
                .fontWeight(FontWeight.Medium)
                .fontColor('#2563EB')
                .onClick(() => {
                  this.onToggleCitation(this.msg);
                })

              if (this.msg.showCitations) {
                ForEach(this.msg.citations, (c: CitationItem) => {
                  Column({ space: 2 }) {
                    Text(`[${c.index}] ${c.docName} (p${c.pageNo} · ${c.score})`)
                      .fontSize(11)
                      .fontWeight(FontWeight.Medium)
                      .fontColor('#334155')
                    Text(c.snippet)
                      .fontSize(11)
                      .lineHeight(17)
                      .fontColor('#64748B')
                  }
                  .width('100%')
                  .alignItems(HorizontalAlign.Start)
                  .backgroundColor('#F8FAFC')
                  .borderRadius(6)
                  .padding(8)
                }, (c: CitationItem) => c.chunkId)
              }
            }
            .width('100%')
            .alignItems(HorizontalAlign.Start)
            .padding({ top: 6 })
            .border({ width: { top: 1 }, color: '#EEF2F6' })
          }

          if (!this.msg.streaming && this.msg.messageId.length > 0) {
            Row() {
              Text(this.msg.totalMs > 0 ? `${this.msg.totalMs}ms` : '')
                .fontSize(10)
                .fontColor('#94A3B8')
              Blank()
              Text('有用')
                .fontSize(12)
                .fontColor(this.msg.rating === 1 ? '#2563EB' : '#64748B')
                .fontWeight(this.msg.rating === 1 ? FontWeight.Bold : FontWeight.Normal)
                .margin({ right: 16 })
                .onClick(() => {
                  this.onFeedback(this.msg, 1);
                })
              Text('无用')
                .fontSize(12)
                .fontColor(this.msg.rating === -1 ? '#DC2626' : '#64748B')
                .fontWeight(this.msg.rating === -1 ? FontWeight.Bold : FontWeight.Normal)
                .onClick(() => {
                  this.onFeedback(this.msg, -1);
                })
            }
            .width('100%')
            .padding({ top: 4 })
          }
        }
        .alignItems(HorizontalAlign.Start)
        .backgroundColor('#FFFFFF')
        .border({ width: 1, color: '#E5EAF2' })
        .borderRadius({ topLeft: 4, topRight: 14, bottomLeft: 14, bottomRight: 14 })
        .padding({ left: 12, right: 12, top: 10, bottom: 10 })
        .constraintSize({ maxWidth: '88%' })
        Blank()
      }
    }
    .width('100%')
  }
}

@Component
export struct ChatTab {
  @Prop @Watch('onRefreshTriggerChanged') refreshTrigger: number = 0;

  @State kbs: KbItem[] = [];
  @State selectedKbId: string = '';
  @State selectedKbName: string = '全部授权知识库';
  @State showKbPicker: boolean = false;
  @State sessionId: string = '';
  @State messages: ChatMsgState[] = [];
  @State draft: string = '';
  @State streaming: boolean = false;
  @State statusTip: string = '';

  private scroller: Scroller = new Scroller();
  private sseClient: SseClient = new SseClient();
  private demoTimerId: number = -1;
  private idSeq: number = 1;
  private lastScrollAt: number = 0;
  private activeAiMsg: ChatMsgState | null = null;

  aboutToAppear(): void {
    this.loadKbs();
    this.checkResumeSession();
  }

  aboutToDisappear(): void {
    this.stopGeneration(false);
  }

  onRefreshTriggerChanged(): void {
    this.loadKbs();
    this.checkResumeSession();
  }

  private async loadKbs(): Promise<void> {
    if (SessionStore.isDemoMode()) {
      if (this.kbs.length === 0) {
        this.kbs = MockData.createKbs();
      }
      return;
    }
    try {
      this.kbs = await ApiClient.listAuthorizedKbs();
    } catch {
      this.kbs = [];
    }
  }

  private async checkResumeSession(): Promise<void> {
    const resumeId: string = SessionStore.consumePendingResumeSessionId();
    if (resumeId.length === 0) {
      return;
    }
    this.stopGeneration(false);
    this.sessionId = resumeId;
    if (SessionStore.isDemoMode()) {
      const m1: ChatMsgState = new ChatMsgState(this.nextLocalId(), 'user', 'VPN 远程办公怎么申请？', false);
      const m2: ChatMsgState = new ChatMsgState(
        this.nextLocalId(),
        'assistant',
        '员工远程办公前需提交「权限与账号」类型工单申请开通企业 VPN，IT 团队将在 1 个工作日内完成审批 [1]。',
        false
      );
      m2.citations = MockData.getReplyForQuestion('VPN').citations;
      m2.toolCalls = [
        {
          callId: 'c1',
          toolName: 'search_knowledge_base',
          argsSummary: '{"query":"VPN"}',
          status: 'SUCCESS',
          resultSummary: '命中 1 条切片（最高相关度 0.82）',
          durationMs: 24
        }
      ];
      m2.messageId = '6002';
      m2.traceId = 'seedtrace0000001';
      m2.modelName = 'kb-agent-mock-v1';
      m2.totalMs = 290;
      m2.rating = 1;
      this.messages = [m1, m2];
      this.scrollToBottom(true);
      return;
    }
    try {
      const list: HistoryMessageDto[] = await ApiClient.getSessionMessages(resumeId);
      const next: ChatMsgState[] = [];
      for (let i = 0; i < list.length; i++) {
        const dto: HistoryMessageDto = list[i];
        const m: ChatMsgState = new ChatMsgState(this.nextLocalId(), dto.role, dto.content, false);
        m.citations = parseCitations(dto.citationsJson);
        m.toolCalls = parseTools(dto.toolCallsJson);
        m.messageId = dto.id;
        m.traceId = dto.traceId || '';
        m.modelName = dto.modelName || '';
        m.rating = dto.userRating !== null ? dto.userRating : 0;
        next.push(m);
      }
      this.messages = next;
      this.scrollToBottom(true);
    } catch (err) {
      this.statusTip = err instanceof Error ? err.message : '加载历史会话失败';
    }
  }

  private nextLocalId(): string {
    const id: string = 'm_' + this.idSeq.toString();
    this.idSeq += 1;
    return id;
  }

  private scrollToBottom(force: boolean = false): void {
    const now: number = Date.now();
    if (!force && now - this.lastScrollAt < 140) {
      return;
    }
    this.lastScrollAt = now;
    setTimeout(() => {
      this.scroller.scrollEdge(Edge.Bottom);
    }, 16);
  }

  private startNewChat(): void {
    this.stopGeneration(false);
    this.sessionId = '';
    this.messages = [];
    this.statusTip = '';
  }

  private stopGeneration(userTriggered: boolean): void {
    this.sseClient.stop();
    if (this.demoTimerId !== -1) {
      clearInterval(this.demoTimerId);
      this.demoTimerId = -1;
    }
    if (this.streaming) {
      this.streaming = false;
      const target: ChatMsgState | null = this.activeAiMsg;
      if (target !== null) {
        target.streaming = false;
        if (userTriggered) {
          if (target.content.trim().length === 0) {
            target.content = '已停止生成';
          } else {
            target.content += '\n[已停止生成]';
          }
          const updatedTools: ToolCallItem[] = [];
          for (let i = 0; i < target.toolCalls.length; i++) {
            const tc: ToolCallItem = target.toolCalls[i];
            if (tc.status === 'RUNNING') {
              updatedTools.push({
                callId: tc.callId,
                toolName: tc.toolName,
                argsSummary: tc.argsSummary,
                status: 'CANCELLED',
                resultSummary: '已手动中止',
                durationMs: tc.durationMs
              });
            } else {
              updatedTools.push(tc);
            }
          }
          target.toolCalls = updatedTools;
          target.revision += 1;
          this.statusTip = '已停止生成';
        }
      }
      this.activeAiMsg = null;
      this.scrollToBottom(true);
    }
  }

  private quickSend(question: string): void {
    this.draft = question;
    this.sendMessage();
  }

  private sendMessage(): void {
    const question: string = this.draft.trim();
    if (question.length === 0 || this.streaming) {
      return;
    }
    this.draft = '';
    this.statusTip = '';

    const userMsg: ChatMsgState = new ChatMsgState(this.nextLocalId(), 'user', question, false);
    const aiMsg: ChatMsgState = new ChatMsgState(this.nextLocalId(), 'assistant', '', true);
    this.activeAiMsg = aiMsg;

    const next: ChatMsgState[] = this.messages.slice();
    next.push(userMsg);
    next.push(aiMsg);
    this.messages = next;
    this.streaming = true;
    this.scrollToBottom(true);

    if (SessionStore.isDemoMode()) {
      this.runDemoStream(aiMsg, question);
      return;
    }

    const callbacks: SseCallbacks = {
      onMeta: (data: SseMetaData) => {
        this.sessionId = data.sessionId;
        aiMsg.messageId = data.messageId;
        aiMsg.traceId = data.traceId;
        aiMsg.modelName = data.modelName;
      },
      onToolStart: (data: SseToolStartData) => {
        const list: ToolCallItem[] = aiMsg.toolCalls.slice();
        list.push({
          callId: data.callId,
          toolName: data.toolName,
          argsSummary: data.argsSummary,
          status: 'RUNNING',
          resultSummary: '',
          durationMs: 0
        });
        aiMsg.toolCalls = list;
        this.scrollToBottom(false);
      },
      onToolEnd: (data: SseToolEndData) => {
        const list: ToolCallItem[] = aiMsg.toolCalls.slice();
        for (let i = 0; i < list.length; i++) {
          if (list[i].callId === data.callId) {
            list[i] = {
              callId: data.callId,
              toolName: data.toolName,
              argsSummary: list[i].argsSummary,
              status: data.status,
              resultSummary: data.resultSummary,
              durationMs: data.durationMs
            };
            break;
          }
        }
        aiMsg.toolCalls = list;
        this.scrollToBottom(false);
      },
      onCitation: (data: SseCitationData) => {
        aiMsg.citations = data.citations;
        this.scrollToBottom(false);
      },
      onDelta: (data: SseDeltaData) => {
        aiMsg.content += data.content;
        this.scrollToBottom(false);
      },
      onDone: (data: SseDoneData) => {
        aiMsg.streaming = false;
        aiMsg.totalMs = data.totalMs;
        aiMsg.modelName = data.modelName || aiMsg.modelName;
        this.streaming = false;
        this.activeAiMsg = null;
        this.scrollToBottom(true);
      },
      onError: (data: SseErrorData) => {
        aiMsg.content += (aiMsg.content.length > 0 ? '\n' : '') + `[提示] ${data.message}`;
        aiMsg.streaming = false;
        this.streaming = false;
        this.activeAiMsg = null;
        this.scrollToBottom(true);
      }
    };

    this.sseClient.startChat(
      {
        sessionId: this.sessionId.length > 0 ? this.sessionId : null,
        kbId: this.selectedKbId.length > 0 ? this.selectedKbId : null,
        question: question
      },
      callbacks
    );
  }

  private runDemoStream(aiMsg: ChatMsgState, question: string): void {
    const reply: DemoAnswer = MockData.getReplyForQuestion(question);
    aiMsg.messageId = 'demo_' + Date.now().toString();
    aiMsg.traceId = 'demotrace' + Math.floor(1000 + Math.random() * 8999).toString();
    aiMsg.modelName = 'preview-mock-v1';
    aiMsg.toolCalls = [
      {
        callId: 'demo_c1',
        toolName: reply.toolName,
        argsSummary: question,
        status: reply.toolStatus,
        resultSummary: reply.toolSummary,
        durationMs: 28
      }
    ];
    aiMsg.citations = reply.citations;

    let cursor: number = 0;
    const step: number = 8;
    this.demoTimerId = setInterval(() => {
      if (this.activeAiMsg !== aiMsg || !this.streaming) {
        clearInterval(this.demoTimerId);
        this.demoTimerId = -1;
        return;
      }
      if (cursor >= reply.answer.length) {
        clearInterval(this.demoTimerId);
        this.demoTimerId = -1;
        aiMsg.streaming = false;
        aiMsg.totalMs = 360;
        this.streaming = false;
        this.activeAiMsg = null;
        this.scrollToBottom(true);
        return;
      }
      const chunk: string = reply.answer.substring(cursor, Math.min(reply.answer.length, cursor + step));
      cursor += step;
      aiMsg.content += chunk;
      this.scrollToBottom(false);
    }, 45);
  }

  private handleToggleCitation(msg: ChatMsgState): void {
    msg.showCitations = !msg.showCitations;
  }

  private async handleFeedback(msg: ChatMsgState, rating: number): Promise<void> {
    if (msg.messageId.length === 0) {
      return;
    }
    msg.rating = rating;
    if (SessionStore.isDemoMode()) {
      this.statusTip = rating === 1 ? '已记录点赞（演示模式）' : '已记录反馈（演示模式）';
      return;
    }
    try {
      await ApiClient.submitFeedback({
        messageId: msg.messageId,
        sessionId: this.sessionId.length > 0 ? this.sessionId : null,
        rating: rating
      });
      this.statusTip = rating === 1 ? '已点赞反馈' : '已记录点踩';
    } catch (err) {
      this.statusTip = err instanceof Error ? err.message : '反馈提交失败';
    }
  }

  @Builder
  private QuickChip(label: string, query: string) {
    Text(label)
      .fontSize(13)
      .fontColor('#334155')
      .textAlign(TextAlign.Center)
      .backgroundColor('#FFFFFF')
      .borderRadius(10)
      .border({ width: 1, color: '#E2E8F0' })
      .padding({ top: 13, bottom: 13, left: 10, right: 10 })
      .layoutWeight(1)
      .onClick(() => {
        this.quickSend(query);
      })
  }

  build() {
    Stack({ alignContent: Alignment.Bottom }) {
      Column() {
        Row() {
          Row({ space: 4 }) {
            Text('知识库：')
              .fontSize(13)
              .fontColor('#64748B')
            Text(this.selectedKbName + ' ▾')
              .fontSize(13)
              .fontWeight(FontWeight.Medium)
              .fontColor('#0F172A')
              .maxLines(1)
              .textOverflow({ overflow: TextOverflow.Ellipsis })
          }
          .layoutWeight(1)
          .onClick(() => {
            this.showKbPicker = true;
          })

          if (SessionStore.isDemoMode()) {
            Text('演示')
              .fontSize(10)
              .fontColor('#D97706')
              .backgroundColor('#FFFBEB')
              .border({ width: 1, color: '#FDE68A' })
              .borderRadius(8)
              .padding({ left: 6, right: 6, top: 2, bottom: 2 })
              .margin({ right: 10 })
          }

          Text('新对话')
            .fontSize(13)
            .fontWeight(FontWeight.Medium)
            .fontColor('#2563EB')
            .onClick(() => {
              this.startNewChat();
            })
        }
        .width('100%')
        .padding({ left: 14, right: 14, top: 11, bottom: 11 })
        .backgroundColor('#FFFFFF')
        .border({ width: { bottom: 1 }, color: '#E5EAF2' })

        if (this.statusTip.length > 0) {
          Text(this.statusTip)
            .fontSize(11)
            .fontColor('#2563EB')
            .backgroundColor('#EFF6FF')
            .width('100%')
            .textAlign(TextAlign.Center)
            .padding({ top: 4, bottom: 4 })
        }

        Scroll(this.scroller) {
          Column({ space: 12 }) {
            if (this.messages.length === 0) {
              Column({ space: 16 }) {
                Text('有什么可以帮您？')
                  .fontSize(19)
                  .fontWeight(FontWeight.Bold)
                  .fontColor('#0F172A')
                Text('支持 RAG 知识溯源与受权限约束的工单工具调用')
                  .fontSize(12)
                  .fontColor('#64748B')

                Column({ space: 10 }) {
                  Row({ space: 10 }) {
                    this.QuickChip('差旅报销规范', '差旅报销需要哪些材料？几天内提交？')
                    this.QuickChip('VPN 申请流程', 'VPN 远程办公怎么申请？')
                  }
                  .width('100%')

                  Row({ space: 10 }) {
                    this.QuickChip('自动创建工单', '帮我提个工单：三楼会议室投影仪故障')
                    this.QuickChip('越权指派测试', '把工单 TK20261220001 指派给管理员')
                  }
                  .width('100%')
                }
                .width('100%')
                .margin({ top: 6 })
              }
              .width('100%')
              .padding({ top: 56, left: 6, right: 6 })
            }

            ForEach(this.messages, (m: ChatMsgState) => {
              ChatBubbleItem({
                msg: m,
                onToggleCitation: (item: ChatMsgState) => {
                  this.handleToggleCitation(item);
                },
                onFeedback: (item: ChatMsgState, rating: number) => {
                  this.handleFeedback(item, rating);
                }
              })
            }, (m: ChatMsgState) => m.localId)
          }
          .width('100%')
          .padding({ left: 12, right: 12, top: 12, bottom: 96 })
        }
        .layoutWeight(1)
        .width('100%')
        .scrollBar(BarState.Off)
      }
      .width('100%')
      .height('100%')
      .backgroundColor('#F4F6F9')

      // 浮空毛玻璃胶囊发送栏（renderGroup 离屏缓存保证流畅度）
      Row({ space: 8 }) {
        TextInput({ placeholder: '输入问题或说「帮我提个工单」...', text: this.draft })
          .layoutWeight(1)
          .height(38)
          .fontSize(14)
          .fontColor('#0F172A')
          .placeholderColor('#94A3B8')
          .backgroundColor(Color.Transparent)
          .onChange((val: string) => {
            this.draft = val;
          })
          .onSubmit(() => {
            this.sendMessage();
          })

        if (this.streaming) {
          Button('停止')
            .height(36)
            .fontSize(13)
            .fontColor('#FFFFFF')
            .backgroundColor('#DC2626')
            .borderRadius(18)
            .padding({ left: 16, right: 16 })
            .onClick(() => {
              this.stopGeneration(true);
            })
        } else {
          Button('发送')
            .height(36)
            .fontSize(13)
            .fontColor('#FFFFFF')
            .backgroundColor(this.draft.trim().length > 0 ? '#2563EB' : '#93C5FD')
            .borderRadius(18)
            .padding({ left: 16, right: 16 })
            .onClick(() => {
              this.sendMessage();
            })
        }
      }
      .padding({ left: 14, right: 6, top: 5, bottom: 5 })
      .margin({ left: 12, right: 12, bottom: 12 })
      .backgroundColor('#EEFFFFFF')
      .backdropBlur(8)
      .borderRadius(28)
      .border({ width: 1, color: '#E2E8F0' })
      .shadow({ radius: 12, color: '#180F172A', offsetX: 0, offsetY: 4 })
      .renderGroup(true)

      if (this.showKbPicker) {
        Stack({ alignContent: Alignment.Bottom }) {
          Column()
            .width('100%')
            .height('100%')
            .backgroundColor('#66000000')
            .onClick(() => {
              this.showKbPicker = false;
            })

          Column({ space: 8 }) {
            Text('选择检索知识库范围')
              .fontSize(15)
              .fontWeight(FontWeight.Bold)
              .fontColor('#0F172A')
              .margin({ bottom: 6 })

            Text('全部授权知识库')
              .width('100%')
              .fontSize(14)
              .fontColor(this.selectedKbId.length === 0 ? '#2563EB' : '#334155')
              .backgroundColor(this.selectedKbId.length === 0 ? '#EFF6FF' : '#F8FAFC')
              .borderRadius(8)
              .padding(12)
              .onClick(() => {
                this.selectedKbId = '';
                this.selectedKbName = '全部授权知识库';
                this.showKbPicker = false;
              })

            ForEach(this.kbs, (kb: KbItem) => {
              Text(kb.kbName)
                .width('100%')
                .fontSize(14)
                .fontColor(this.selectedKbId === kb.id ? '#2563EB' : '#334155')
                .backgroundColor(this.selectedKbId === kb.id ? '#EFF6FF' : '#F8FAFC')
                .borderRadius(8)
                .padding(12)
                .onClick(() => {
                  this.selectedKbId = kb.id;
                  this.selectedKbName = kb.kbName;
                  this.showKbPicker = false;
                })
            }, (kb: KbItem) => kb.id)
          }
          .width('100%')
          .padding({ left: 16, right: 16, top: 18, bottom: 24 })
          .backgroundColor('#FFFFFF')
          .borderRadius({ topLeft: 18, topRight: 18 })
        }
        .width('100%')
        .height('100%')
      }
    }
    .width('100%')
    .height('100%')
  }
}
