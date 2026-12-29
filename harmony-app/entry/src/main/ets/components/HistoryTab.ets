import { ApiClient } from '../common/ApiClient';
import { MockData } from '../common/MockData';
import { SessionItem } from '../common/Models';
import { SessionStore } from '../common/SessionStore';

@Component
export struct HistoryTab {
  @Prop @Watch('onRefreshChanged') refreshTrigger: number = 0;
  onResumeSession: (sessionId: string) => void = () => {};

  @State sessions: SessionItem[] = [];
  @State loading: boolean = false;
  @State refreshing: boolean = false;
  @State tip: string = '';

  aboutToAppear(): void {
    this.loadSessions();
  }

  onRefreshChanged(): void {
    this.loadSessions();
  }

  private async loadSessions(): Promise<void> {
    this.tip = '';
    if (SessionStore.isDemoMode()) {
      if (this.sessions.length === 0) {
        this.sessions = MockData.createSessions();
      }
      this.loading = false;
      this.refreshing = false;
      return;
    }
    this.loading = this.sessions.length === 0;
    try {
      this.sessions = await ApiClient.listSessions();
    } catch (err) {
      this.tip = err instanceof Error ? err.message : '加载会话失败';
    } finally {
      this.loading = false;
      this.refreshing = false;
    }
  }

  private async removeSession(sessionId: string): Promise<void> {
    if (SessionStore.isDemoMode()) {
      const next: SessionItem[] = [];
      for (let i = 0; i < this.sessions.length; i++) {
        if (this.sessions[i].id !== sessionId) {
          next.push(this.sessions[i]);
        }
      }
      this.sessions = next;
      return;
    }
    try {
      await ApiClient.deleteSession(sessionId);
      this.loadSessions();
    } catch (err) {
      this.tip = err instanceof Error ? err.message : '删除失败';
    }
  }

  build() {
    Column() {
      Row() {
        Text('历史会话')
          .fontSize(17)
          .fontWeight(FontWeight.Bold)
          .fontColor('#0F172A')
        Blank()
        Text('刷新')
          .fontSize(13)
          .fontColor('#2563EB')
          .onClick(() => {
            this.loadSessions();
          })
      }
      .width('100%')
      .padding({ left: 14, right: 14, top: 12, bottom: 12 })
      .backgroundColor('#FFFFFF')
      .border({ width: { bottom: 1 }, color: '#E5EAF2' })

      Refresh({ refreshing: $$this.refreshing }) {
        Scroll() {
          Column({ space: 10 }) {
          if (this.tip.length > 0) {
            Text(this.tip)
              .fontSize(12)
              .fontColor('#DC2626')
              .width('100%')
          }

          if (this.loading) {
            Text('加载中...')
              .fontSize(13)
              .fontColor('#64748B')
              .padding({ top: 40 })
          } else if (this.sessions.length === 0) {
            Text('暂无历史对话')
              .fontSize(14)
              .fontColor('#94A3B8')
              .padding({ top: 60 })
          } else {
            ForEach(this.sessions, (s: SessionItem) => {
              Column({ space: 6 }) {
                Row() {
                  Text(s.title)
                    .fontSize(15)
                    .fontWeight(FontWeight.Medium)
                    .fontColor('#0F172A')
                    .layoutWeight(1)
                    .maxLines(1)
                    .textOverflow({ overflow: TextOverflow.Ellipsis })
                  Text('删除')
                    .fontSize(12)
                    .fontColor('#DC2626')
                    .padding({ left: 10 })
                    .onClick(() => {
                      this.removeSession(s.id);
                    })
                }
                .width('100%')

                Text(`${s.messageCount} 条消息 · ${s.lastMessageAt}`)
                  .fontSize(12)
                  .fontColor('#94A3B8')
              }
              .width('100%')
              .alignItems(HorizontalAlign.Start)
              .padding(14)
              .backgroundColor('#FFFFFF')
              .borderRadius(12)
              .border({ width: 1, color: '#E5EAF2' })
              .onClick(() => {
                this.onResumeSession(s.id);
              })
            }, (s: SessionItem) => s.id)
          }
        }
        .width('100%')
        .padding(12)
        }
        .width('100%')
        .height('100%')
        .scrollBar(BarState.Off)
      }
      .onRefreshing(() => {
        this.loadSessions();
      })
      .layoutWeight(1)
      .width('100%')
    }
    .width('100%')
    .height('100%')
    .backgroundColor('#F4F6F9')
  }
}
