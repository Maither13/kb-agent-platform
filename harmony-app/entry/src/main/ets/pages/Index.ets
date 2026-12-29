import { ApiClient } from '../common/ApiClient';
import { MockData } from '../common/MockData';
import { LoginResult } from '../common/Models';
import { SessionStore } from '../common/SessionStore';
import { ChatTab } from '../components/ChatTab';
import { HistoryTab } from '../components/HistoryTab';
import { KbTab } from '../components/KbTab';
import { ProfileTab } from '../components/ProfileTab';
import { TicketsTab } from '../components/TicketsTab';

/**
 * 应用入口页：
 * - 未登录：展示登录页（支持连接真实后端 / 一键进入「离线演示预览」方便在 Previewer 里边写边调）
 * - 已登录：展示底部 5 Tab 工作台（问答 / 工单 / 知识库 / 历史 / 我的）
 */
@Entry
@Component
struct Index {
  @State loggedIn: boolean = false;
  @State username: string = 'employee';
  @State password: string = '';
  @State serverUrl: string = SessionStore.getBaseUrl();
  @State showServerInput: boolean = false;
  @State loading: boolean = false;
  @State errorMsg: string = '';

  @State currentTab: number = 0;
  @State chatTrigger: number = 0;
  @State ticketTrigger: number = 0;
  @State kbTrigger: number = 0;
  @State historyTrigger: number = 0;

  private tabsController: TabsController = new TabsController();

  aboutToAppear(): void {
    // 若本地 Preferences 已保存有效登录态，重启 App 自动进入工作台
    if (SessionStore.hasValidSession()) {
      this.loggedIn = true;
    }
    this.serverUrl = SessionStore.getBaseUrl();
  }

  private fillDemoAccount(u: string, p: string): void {
    this.username = u;
    this.password = p;
    this.errorMsg = '';
  }

  private async handleLogin(): Promise<void> {
    if (this.username.trim().length === 0 || this.password.length === 0) {
      this.errorMsg = '请输入用户名和密码';
      return;
    }
    this.loading = true;
    this.errorMsg = '';
    SessionStore.setBaseUrl(this.serverUrl);
    SessionStore.setDemoMode(false);
    try {
      const res: LoginResult = await ApiClient.login(this.username.trim(), this.password);
      SessionStore.setAuth(res.token, res.user);
      this.loggedIn = true;
      this.currentTab = 0;
    } catch (err) {
      this.errorMsg = err instanceof Error ? err.message : '登录失败，请检查后端是否启动或地址是否正确';
    } finally {
      this.loading = false;
    }
  }

  private enterDemoPreview(): void {
    SessionStore.setDemoMode(true);
    SessionStore.setAuth('demo-token', MockData.createDemoUser());
    this.errorMsg = '';
    this.loggedIn = true;
    this.currentTab = 0;
  }

  private handleLogout(): void {
    this.loggedIn = false;
    this.password = '';
    this.errorMsg = '';
    this.currentTab = 0;
  }

  private resumeSessionInChat(sessionId: string): void {
    SessionStore.setPendingResumeSessionId(sessionId);
    this.currentTab = 0;
    this.tabsController.changeIndex(0);
    this.chatTrigger += 1;
  }

  @Builder
  private TabItem(title: string, index: number) {
    Column({ space: 3 }) {
      Text(title)
        .fontSize(13)
        .fontWeight(this.currentTab === index ? FontWeight.Bold : FontWeight.Normal)
        .fontColor(this.currentTab === index ? '#2563EB' : '#64748B')
      Column()
        .width(this.currentTab === index ? 18 : 0)
        .height(2.5)
        .borderRadius(2)
        .backgroundColor('#2563EB')
    }
    .width('100%')
    .height('100%')
    .justifyContent(FlexAlign.Center)
    .backgroundColor('#FFFFFF')
    .border({ width: { top: 1 }, color: '#E5EAF2' })
  }

  @Builder
  private DemoChip(label: string, u: string, p: string) {
    Text(label)
      .fontSize(12)
      .fontColor('#2563EB')
      .backgroundColor('#EFF6FF')
      .borderRadius(14)
      .padding({ left: 11, right: 11, top: 5, bottom: 5 })
      .onClick(() => {
        this.fillDemoAccount(u, p);
      })
  }

  build() {
    if (!this.loggedIn) {
      Scroll() {
        Column({ space: 18 }) {
          // 品牌头部
          Column({ space: 10 }) {
            Text('KB')
              .width(62)
              .height(62)
              .fontSize(24)
              .fontWeight(FontWeight.Bold)
              .fontColor('#FFFFFF')
              .textAlign(TextAlign.Center)
              .borderRadius(18)
              .linearGradient({
                angle: 135,
                colors: [['#2563EB', 0.0], ['#38BDF8', 1.0]]
              })
            Text('智库 Agent 助手')
              .fontSize(23)
              .fontWeight(FontWeight.Bold)
              .fontColor('#0F172A')
            Text('HarmonyOS 原生端 · 知识库问答与工单协作')
              .fontSize(13)
              .fontColor('#64748B')
          }
          .padding({ top: 52, bottom: 10 })

          // 登录表单卡片
          Column({ space: 14 }) {
            Column({ space: 6 }) {
              Text('用户名')
                .fontSize(13)
                .fontColor('#475569')
                .width('100%')
              TextInput({ placeholder: '请输入企业账号', text: this.username })
                .height(44)
                .fontSize(15)
                .backgroundColor('#F8FAFC')
                .border({ width: 1, color: '#E2E8F0' })
                .borderRadius(10)
                .onChange((val: string) => {
                  this.username = val;
                })
            }

            Column({ space: 6 }) {
              Text('密码')
                .fontSize(13)
                .fontColor('#475569')
                .width('100%')
              TextInput({ placeholder: '请输入密码', text: this.password })
                .type(InputType.Password)
                .height(44)
                .fontSize(15)
                .backgroundColor('#F8FAFC')
                .border({ width: 1, color: '#E2E8F0' })
                .borderRadius(10)
                .onChange((val: string) => {
                  this.password = val;
                })
            }

            if (this.showServerInput) {
              Column({ space: 6 }) {
                Text('后端网关地址（模拟器请填局域网 IP）')
                  .fontSize(12)
                  .fontColor('#64748B')
                  .width('100%')
                TextInput({ placeholder: 'http://192.168.1.10:8080', text: this.serverUrl })
                  .height(40)
                  .fontSize(13)
                  .backgroundColor('#F8FAFC')
                  .border({ width: 1, color: '#E2E8F0' })
                  .borderRadius(10)
                  .onChange((val: string) => {
                    this.serverUrl = val;
                  })
              }
            }

            if (this.errorMsg.length > 0) {
              Text(this.errorMsg)
                .fontSize(12)
                .fontColor('#DC2626')
                .width('100%')
            }

            Button(this.loading ? '登录中...' : '登 录')
              .width('100%')
              .height(44)
              .fontSize(15)
              .fontWeight(FontWeight.Medium)
              .fontColor('#FFFFFF')
              .backgroundColor('#2563EB')
              .borderRadius(10)
              .enabled(!this.loading)
              .onClick(() => {
                this.handleLogin();
              })

            // 预览器离线体验按钮
            Button('离线演示预览（无需启动后端）')
              .width('100%')
              .height(40)
              .fontSize(13)
              .fontColor('#2563EB')
              .backgroundColor('#EFF6FF')
              .borderRadius(10)
              .onClick(() => {
                this.enterDemoPreview();
              })
          }
          .width('100%')
          .padding(18)
          .backgroundColor('#FFFFFF')
          .borderRadius(16)
          .border({ width: 1, color: '#E5EAF2' })
          .shadow({ radius: 16, color: '#0A0F172A', offsetX: 0, offsetY: 4 })

          // 演示账号快速填充 + 网关展开
          Row({ space: 8 }) {
            Text('快速填充：')
              .fontSize(12)
              .fontColor('#64748B')
            this.DemoChip('员工', 'employee', 'User@123')
            this.DemoChip('主管', 'support', 'Support@123')
            this.DemoChip('管理员', 'admin', 'Admin@123')
          }

          Text(this.showServerInput ? '收起后端地址设置' : '配置后端网关地址')
            .fontSize(12)
            .fontColor('#64748B')
            .onClick(() => {
              this.showServerInput = !this.showServerInput;
            })
        }
        .width('100%')
        .padding({ left: 20, right: 20, bottom: 32 })
      }
      .width('100%')
      .height('100%')
      .backgroundColor('#F4F6F9')
      .scrollBar(BarState.Off)
    } else {
      Tabs({ barPosition: BarPosition.End, index: this.currentTab, controller: this.tabsController }) {
        TabContent() {
          ChatTab({ refreshTrigger: this.chatTrigger })
        }.tabBar(this.TabItem('问答', 0))

        TabContent() {
          TicketsTab({ refreshTrigger: this.ticketTrigger })
        }.tabBar(this.TabItem('工单', 1))

        TabContent() {
          KbTab({ refreshTrigger: this.kbTrigger })
        }.tabBar(this.TabItem('知识库', 2))

        TabContent() {
          HistoryTab({
            refreshTrigger: this.historyTrigger,
            onResumeSession: (sid: string) => {
              this.resumeSessionInChat(sid);
            }
          })
        }.tabBar(this.TabItem('历史', 3))

        TabContent() {
          ProfileTab({
            onLogout: () => {
              this.handleLogout();
            }
          })
        }.tabBar(this.TabItem('我的', 4))
      }
      .barHeight(54)
      .scrollable(false)
      .animationDuration(150)
      .expandSafeArea([SafeAreaType.SYSTEM], [SafeAreaEdge.TOP, SafeAreaEdge.BOTTOM])
      .backgroundColor('#F4F6F9')
      .onChange((idx: number) => {
        this.currentTab = idx;
        if (!SessionStore.isDemoMode()) {
          if (idx === 1) {
            this.ticketTrigger += 1;
          } else if (idx === 2) {
            this.kbTrigger += 1;
          } else if (idx === 3) {
            this.historyTrigger += 1;
          }
        }
      })
      .width('100%')
      .height('100%')
    }
  }
}
