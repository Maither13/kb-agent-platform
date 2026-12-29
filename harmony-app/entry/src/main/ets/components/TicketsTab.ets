import { ApiClient } from '../common/ApiClient';
import { MockData } from '../common/MockData';
import { PageResult, TicketItem, TicketLogItem } from '../common/Models';
import { SessionStore } from '../common/SessionStore';

@Component
export struct TicketsTab {
  @Prop @Watch('onRefreshChanged') refreshTrigger: number = 0;

  @State tickets: TicketItem[] = [];
  @State loading: boolean = false;
  @State refreshing: boolean = false;
  @State tip: string = '';
  @State showCreate: boolean = false;
  @State newTitle: string = '';
  @State newDesc: string = '';
  @State detailTicket: TicketItem | null = null;

  aboutToAppear(): void {
    this.loadTickets();
  }

  onRefreshChanged(): void {
    this.loadTickets();
  }

  private async loadTickets(): Promise<void> {
    this.tip = '';
    if (SessionStore.isDemoMode()) {
      if (this.tickets.length === 0) {
        this.tickets = MockData.createTickets();
      }
      this.loading = false;
      this.refreshing = false;
      return;
    }
    this.loading = this.tickets.length === 0;
    try {
      const res: PageResult<TicketItem> = await ApiClient.listMyTickets();
      this.tickets = res.records || [];
    } catch (err) {
      this.tip = err instanceof Error ? err.message : '加载工单失败';
    } finally {
      this.loading = false;
      this.refreshing = false;
    }
  }

  private async submitCreate(): Promise<void> {
    const title: string = this.newTitle.trim();
    if (title.length === 0) {
      this.tip = '请输入工单标题';
      return;
    }
    if (SessionStore.isDemoMode()) {
      const created: TicketItem = {
        id: Date.now().toString(),
        ticketNo: 'TK20261229' + Math.floor(100 + Math.random() * 899).toString(),
        title: title,
        description: this.newDesc.trim().length > 0 ? this.newDesc.trim() : title,
        category: 'IT_SUPPORT',
        priority: 'MEDIUM',
        status: 'OPEN',
        creatorName: '演示员工',
        assigneeName: '',
        sourceType: 'MANUAL',
        createdAt: '刚刚',
        updatedAt: '刚刚',
        logs: []
      };
      const next: TicketItem[] = [created];
      for (let i = 0; i < this.tickets.length; i++) {
        next.push(this.tickets[i]);
      }
      this.tickets = next;
      this.newTitle = '';
      this.newDesc = '';
      this.showCreate = false;
      this.tip = '工单已创建（演示模式）';
      return;
    }
    try {
      await ApiClient.createTicket({
        title: title,
        description: this.newDesc.trim().length > 0 ? this.newDesc.trim() : title,
        category: 'IT_SUPPORT',
        priority: 'MEDIUM'
      });
      this.newTitle = '';
      this.newDesc = '';
      this.showCreate = false;
      this.tip = '工单已提交';
      this.loadTickets();
    } catch (err) {
      this.tip = err instanceof Error ? err.message : '创建工单失败';
    }
  }

  private async openDetail(item: TicketItem): Promise<void> {
    if (SessionStore.isDemoMode()) {
      this.detailTicket = item;
      return;
    }
    try {
      this.detailTicket = await ApiClient.getTicketDetail(item.ticketNo);
    } catch {
      this.detailTicket = item;
    }
  }

  private statusColor(status: string): string {
    if (status === 'RESOLVED') {
      return '#059669';
    }
    if (status === 'IN_PROGRESS') {
      return '#D97706';
    }
    if (status === 'CLOSED') {
      return '#64748B';
    }
    return '#2563EB';
  }

  build() {
    Stack() {
      Column() {
        Row() {
          Text('我的工单')
            .fontSize(17)
            .fontWeight(FontWeight.Bold)
            .fontColor('#0F172A')
          Blank()
          Text(this.showCreate ? '取消' : '+ 新建工单')
            .fontSize(14)
            .fontWeight(FontWeight.Medium)
            .fontColor('#2563EB')
            .onClick(() => {
              this.showCreate = !this.showCreate;
            })
        }
        .width('100%')
        .padding({ left: 14, right: 14, top: 12, bottom: 12 })
        .backgroundColor('#FFFFFF')
        .border({ width: { bottom: 1 }, color: '#E5EAF2' })

        if (this.tip.length > 0) {
          Text(this.tip)
            .fontSize(12)
            .fontColor('#2563EB')
            .width('100%')
            .textAlign(TextAlign.Center)
            .backgroundColor('#EFF6FF')
            .padding({ top: 5, bottom: 5 })
        }

        Refresh({ refreshing: $$this.refreshing }) {
          Scroll() {
            Column({ space: 10 }) {
            if (this.showCreate) {
              Column({ space: 10 }) {
                TextInput({ placeholder: '请输入工单标题', text: this.newTitle })
                  .height(40)
                  .backgroundColor('#F8FAFC')
                  .border({ width: 1, color: '#E2E8F0' })
                  .borderRadius(8)
                  .onChange((val: string) => {
                    this.newTitle = val;
                  })

                TextArea({ placeholder: '详细描述遇到的问题...', text: this.newDesc })
                  .height(78)
                  .backgroundColor('#F8FAFC')
                  .border({ width: 1, color: '#E2E8F0' })
                  .borderRadius(8)
                  .onChange((val: string) => {
                    this.newDesc = val;
                  })

                Button('提交工单')
                  .width('100%')
                  .height(40)
                  .fontSize(14)
                  .fontColor('#FFFFFF')
                  .backgroundColor('#2563EB')
                  .borderRadius(8)
                  .onClick(() => {
                    this.submitCreate();
                  })
              }
              .width('100%')
              .padding(14)
              .backgroundColor('#FFFFFF')
              .borderRadius(12)
              .border({ width: 1, color: '#E5EAF2' })
            }

            if (this.loading) {
              Text('加载中...')
                .fontSize(13)
                .fontColor('#64748B')
                .padding({ top: 40 })
            } else if (this.tickets.length === 0) {
              Text('暂无工单记录')
                .fontSize(14)
                .fontColor('#94A3B8')
                .padding({ top: 60 })
            } else {
              ForEach(this.tickets, (t: TicketItem) => {
                Column({ space: 6 }) {
                  Row() {
                    Text(t.ticketNo)
                      .fontSize(12)
                      .fontColor('#64748B')
                    Blank()
                    Text(t.status)
                      .fontSize(11)
                      .fontWeight(FontWeight.Bold)
                      .fontColor(this.statusColor(t.status))
                  }
                  .width('100%')

                  Text(t.title)
                    .fontSize(15)
                    .fontWeight(FontWeight.Medium)
                    .fontColor('#0F172A')
                    .width('100%')

                  Row() {
                    Text(`${t.category} · ${t.priority}`)
                      .fontSize(12)
                      .fontColor('#94A3B8')
                    Blank()
                    Text(t.sourceType === 'AGENT' ? 'AI 建单' : '手动创建')
                      .fontSize(11)
                      .fontColor(t.sourceType === 'AGENT' ? '#2563EB' : '#64748B')
                  }
                  .width('100%')
                }
                .width('100%')
                .alignItems(HorizontalAlign.Start)
                .padding(14)
                .backgroundColor('#FFFFFF')
                .borderRadius(12)
                .border({ width: 1, color: '#E5EAF2' })
                .onClick(() => {
                  this.openDetail(t);
                })
              }, (t: TicketItem) => t.id + '_' + t.status)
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
          this.loadTickets();
        })
        .layoutWeight(1)
        .width('100%')
      }
      .width('100%')
      .height('100%')
      .backgroundColor('#F4F6F9')

      // 工单详情弹层
      if (this.detailTicket !== null) {
        Stack({ alignContent: Alignment.Bottom }) {
          Column()
            .width('100%')
            .height('100%')
            .backgroundColor('#66000000')
            .onClick(() => {
              this.detailTicket = null;
            })

          Column({ space: 10 }) {
            Row() {
              Text(this.detailTicket.ticketNo)
                .fontSize(13)
                .fontColor('#64748B')
              Blank()
              Text('关闭')
                .fontSize(13)
                .fontColor('#2563EB')
                .onClick(() => {
                  this.detailTicket = null;
                })
            }
            .width('100%')

            Text(this.detailTicket.title)
              .fontSize(17)
              .fontWeight(FontWeight.Bold)
              .fontColor('#0F172A')
              .width('100%')

            Text(this.detailTicket.description)
              .fontSize(13)
              .lineHeight(20)
              .fontColor('#334155')
              .width('100%')

            Text(`状态：${this.detailTicket.status}  ·  优先级：${this.detailTicket.priority}  ·  处理人：${this.detailTicket.assigneeName.length > 0 ? this.detailTicket.assigneeName : '待指派'}`)
              .fontSize(12)
              .fontColor('#64748B')
              .width('100%')

            if (this.detailTicket.logs && this.detailTicket.logs.length > 0) {
              Text('流转记录')
                .fontSize(13)
                .fontWeight(FontWeight.Bold)
                .fontColor('#0F172A')
                .width('100%')
                .margin({ top: 6 })

              ForEach(this.detailTicket.logs, (l: TicketLogItem) => {
                Column({ space: 2 }) {
                  Text(`${l.operatorName} · ${l.action}`)
                    .fontSize(12)
                    .fontWeight(FontWeight.Medium)
                    .fontColor('#1E293B')
                  Text(l.remark)
                    .fontSize(12)
                    .fontColor('#475569')
                  Text(l.createdAt)
                    .fontSize(10)
                    .fontColor('#94A3B8')
                }
                .width('100%')
                .alignItems(HorizontalAlign.Start)
                .padding({ top: 6, bottom: 6 })
                .border({ width: { bottom: 1 }, color: '#F1F5F9' })
              }, (l: TicketLogItem) => l.id)
            }
          }
          .width('100%')
          .alignItems(HorizontalAlign.Start)
          .padding({ left: 16, right: 16, top: 18, bottom: 26 })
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
