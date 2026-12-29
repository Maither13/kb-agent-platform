import { UserInfo } from '../common/Models';
import { SessionStore } from '../common/SessionStore';

@Component
export struct ProfileTab {
  onLogout: () => void = () => {};

  @State serverUrl: string = SessionStore.getBaseUrl();
  @State savedTip: string = '';

  private getUserName(): string {
    const user: UserInfo | null = SessionStore.getUser();
    return user !== null ? user.nickname : '未登录';
  }

  private getSubInfo(): string {
    const user: UserInfo | null = SessionStore.getUser();
    if (user === null) {
      return '';
    }
    return `${user.username} · ${user.roleCodes.join(' / ')}`;
  }

  private getInitial(): string {
    const name: string = this.getUserName();
    return name.length > 0 ? name.substring(0, 1) : 'U';
  }

  build() {
    Column({ space: 12 }) {
      // 用户信息卡片
      Row({ space: 14 }) {
        Text(this.getInitial())
          .width(50)
          .height(50)
          .fontSize(20)
          .fontWeight(FontWeight.Bold)
          .fontColor('#FFFFFF')
          .textAlign(TextAlign.Center)
          .backgroundColor('#2563EB')
          .borderRadius(25)

        Column({ space: 4 }) {
          Text(this.getUserName())
            .fontSize(17)
            .fontWeight(FontWeight.Bold)
            .fontColor('#0F172A')
          Text(this.getSubInfo())
            .fontSize(12)
            .fontColor('#64748B')
        }
        .alignItems(HorizontalAlign.Start)
      }
      .width('100%')
      .padding(16)
      .backgroundColor('#FFFFFF')
      .borderRadius(12)
      .border({ width: 1, color: '#E5EAF2' })

      // 后端网关配置
      Column({ space: 8 }) {
        Text('后端网关地址')
          .fontSize(14)
          .fontWeight(FontWeight.Bold)
          .fontColor('#0F172A')

        TextInput({ placeholder: '例如 http://192.168.1.10:8080', text: this.serverUrl })
          .height(40)
          .fontSize(13)
          .backgroundColor('#F8FAFC')
          .border({ width: 1, color: '#E2E8F0' })
          .borderRadius(8)
          .onChange((val: string) => {
            this.serverUrl = val;
          })

        Row({ space: 10 }) {
          Button('保存地址')
            .height(34)
            .fontSize(12)
            .fontColor('#FFFFFF')
            .backgroundColor('#2563EB')
            .borderRadius(8)
            .onClick(() => {
              SessionStore.setBaseUrl(this.serverUrl);
              this.savedTip = '已更新为 ' + SessionStore.getBaseUrl();
            })

          if (this.savedTip.length > 0) {
            Text(this.savedTip)
              .fontSize(11)
              .fontColor('#059669')
          }
        }
        .width('100%')

        Text('模拟器或真机连电脑后端时请填写电脑局域网 IP，不要填 127.0.0.1。')
          .fontSize(11)
          .fontColor('#94A3B8')
      }
      .width('100%')
      .alignItems(HorizontalAlign.Start)
      .padding(16)
      .backgroundColor('#FFFFFF')
      .borderRadius(12)
      .border({ width: 1, color: '#E5EAF2' })

      // 架构说明卡片
      Column({ space: 6 }) {
        Text('运行信息')
          .fontSize(14)
          .fontWeight(FontWeight.Bold)
          .fontColor('#0F172A')
        Text(SessionStore.isDemoMode() ? '当前模式：离线演示预览（无需启动后端）' : '当前模式：真实后端联调（REST + SSE）')
          .fontSize(12)
          .fontColor(SessionStore.isDemoMode() ? '#D97706' : '#059669')
        Text('技术栈：HarmonyOS 原生 ArkTS + ArkUI + @kit.NetworkKit')
          .fontSize(12)
          .fontColor('#475569')
        Text('持久化：@kit.ArkData Preferences（重启保留登录态与地址）')
          .fontSize(12)
          .fontColor('#475569')
      }
      .width('100%')
      .alignItems(HorizontalAlign.Start)
      .padding(16)
      .backgroundColor('#FFFFFF')
      .borderRadius(12)
      .border({ width: 1, color: '#E5EAF2' })

      Button('退出登录')
        .width('100%')
        .height(42)
        .fontSize(14)
        .fontColor('#DC2626')
        .backgroundColor('#FFFFFF')
        .border({ width: 1, color: '#FECACA' })
        .borderRadius(10)
        .margin({ top: 8 })
        .onClick(() => {
          SessionStore.clearAuth();
          this.onLogout();
        })
    }
    .width('100%')
    .height('100%')
    .padding(12)
    .backgroundColor('#F4F6F9')
  }
}
