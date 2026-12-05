@Entry
@Component
struct HengjiQuickCard {
  build() {
    Column({ space: 8 }) {
      Row({ space: 8 }) {
        Image($r('app.media.app_icon'))
          .width(24)
          .height(24)
          .borderRadius(6)
        Column({ space: 2 }) {
          Text('恒迹 · 记一笔')
            .fontSize(15)
            .fontWeight(FontWeight.Bold)
            .fontColor('#0F172A')
          Text('零账户 · HUKS 硬件加密')
            .fontSize(11)
            .fontColor('#526075')
        }.alignItems(HorizontalAlign.Start)
      }.width('100%')

      Blank()

      Button('+ 记一笔')
        .width('100%')
        .height(34)
        .fontSize(13)
        .fontWeight(FontWeight.SemiBold)
        .borderRadius(17)
        .backgroundColor('#155EEF')
        .fontColor('#FFFFFF')
        .onClick(() => {
          postCardAction(this, {
            action: 'router',
            abilityName: 'EntryAbility',
            params: {
              hengjiQuickEntry: true
            }
          });
        })
    }
    .width('100%')
    .height('100%')
    .padding(14)
    .backgroundColor('#FFFFFF')
    .borderRadius(20)
  }
}
