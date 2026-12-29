import { ApiClient } from '../common/ApiClient';
import { MockData } from '../common/MockData';
import { KbItem } from '../common/Models';
import { SessionStore } from '../common/SessionStore';

@Component
export struct KbTab {
  @Prop @Watch('onRefreshChanged') refreshTrigger: number = 0;

  @State kbs: KbItem[] = [];
  @State loading: boolean = false;
  @State refreshing: boolean = false;
  @State errorTip: string = '';

  aboutToAppear(): void {
    this.loadKbs();
  }

  onRefreshChanged(): void {
    this.loadKbs();
  }

  private async loadKbs(): Promise<void> {
    this.errorTip = '';
    if (SessionStore.isDemoMode()) {
      if (this.kbs.length === 0) {
        this.kbs = MockData.createKbs();
      }
      this.loading = false;
      this.refreshing = false;
      return;
    }
    this.loading = this.kbs.length === 0;
    try {
      this.kbs = await ApiClient.listAuthorizedKbs();
    } catch (err) {
      this.errorTip = err instanceof Error ? err.message : '加载知识库失败';
    } finally {
      this.loading = false;
      this.refreshing = false;
    }
  }

  build() {
    Column() {
      Row() {
        Text('已授权企业知识库')
          .fontSize(17)
          .fontWeight(FontWeight.Bold)
          .fontColor('#0F172A')
        Blank()
        Text('刷新')
          .fontSize(13)
          .fontColor('#2563EB')
          .onClick(() => {
            this.loadKbs();
          })
      }
      .width('100%')
      .padding({ left: 14, right: 14, top: 12, bottom: 12 })
      .backgroundColor('#FFFFFF')
      .border({ width: { bottom: 1 }, color: '#E5EAF2' })

      Refresh({ refreshing: $$this.refreshing }) {
        Scroll() {
          Column({ space: 10 }) {
          if (this.errorTip.length > 0) {
            Text(this.errorTip)
              .fontSize(12)
              .fontColor('#DC2626')
              .width('100%')
          }

          if (this.loading) {
            Text('加载中...')
              .fontSize(13)
              .fontColor('#64748B')
              .padding({ top: 40 })
          } else if (this.kbs.length === 0) {
            Text('当前账号暂无可访问知识库')
              .fontSize(14)
              .fontColor('#94A3B8')
              .padding({ top: 60 })
          } else {
            ForEach(this.kbs, (kb: KbItem) => {
              Column({ space: 6 }) {
                Row() {
                  Text(kb.kbName)
                    .fontSize(16)
                    .fontWeight(FontWeight.Bold)
                    .fontColor('#0F172A')
                    .layoutWeight(1)
                  Text(`${kb.docCount} 篇`)
                    .fontSize(11)
                    .fontColor('#2563EB')
                    .backgroundColor('#EFF6FF')
                    .borderRadius(8)
                    .padding({ left: 8, right: 8, top: 3, bottom: 3 })
                }
                .width('100%')

                Text(kb.description)
                  .fontSize(13)
                  .lineHeight(20)
                  .fontColor('#475569')
                  .width('100%')

                Text(`编码：${kb.kbCode}`)
                  .fontSize(11)
                  .fontColor('#94A3B8')
              }
              .width('100%')
              .alignItems(HorizontalAlign.Start)
              .padding(14)
              .backgroundColor('#FFFFFF')
              .borderRadius(12)
              .border({ width: 1, color: '#E5EAF2' })
            }, (kb: KbItem) => kb.id)
          }

          Text('提示：文档上传与重新切片属于管理端重操作，请在 Web 管理后台完成。')
            .fontSize(11)
            .fontColor('#94A3B8')
            .padding({ top: 10 })
        }
        .width('100%')
        .padding(12)
        }
        .width('100%')
        .height('100%')
        .scrollBar(BarState.Off)
      }
      .onRefreshing(() => {
        this.loadKbs();
      })
      .layoutWeight(1)
      .width('100%')
    }
    .width('100%')
    .height('100%')
    .backgroundColor('#F4F6F9')
  }
}
