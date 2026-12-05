@Entry
@Component
struct HengjiQuickCard {
  build() {
    Column({ space: 6 }) {
      Text('恒迹 · 记一笔')
        .fontSize(16)
        .fontWeight(FontWeight.Bold)
        .fontColor('#0F6E56')

      Text('零账户 · 本机 HUKS 加密')
        .fontSize(11)
        .fontColor('#5D635E')

      Blank()

      Button('+ 记一笔')
        .width('100%')
        .height(34)
        .fontSize(13)
        .backgroundColor('#0F6E56')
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
    .backgroundColor('#F7F5F0')
    .borderRadius(16)
  }
}
