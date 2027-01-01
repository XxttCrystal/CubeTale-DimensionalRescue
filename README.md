# CubeTale Dimensional Rescue · 方块传说：超维救援

[项目集合](https://github.com/XxttCrystal/CubeTale) · [安装与联动](https://github.com/XxttCrystal/CubeTale/blob/main/docs/INSTALL.md) · [开发指南](https://github.com/XxttCrystal/CubeTale/blob/main/docs/BUILD.md) · [MIT](LICENSE)

Minecraft **1.21.1** · NeoForge **21.1.264** · Java **21**

在 [Core](https://github.com/XxttCrystal/CubeTale-Core) 和 [Magic](https://github.com/XxttCrystal/CubeTale-Magic) 上加入入场选角、职业技能、武器、行迹成长和怪物变体。多人倒地与救援由可选的 PlayerRevive 和 CreativeCore 提供。

**0.1.0** · `cube_tale_dimensional_rescue` · 完整前置见[安装表](https://github.com/XxttCrystal/CubeTale/blob/main/docs/INSTALL.md)

## 从选角开始

确认前可滚动查看角色简介、被动、职业技能、起始道具和属性。猫飞有七个职业技能，按形态切换。Fun10156、冰糖、懒猫、136、白魔、冰系角色与无忆战士各有五个职业技能。将光标移到卡片上可查看技能详情。预览不会把固定技能写入已学法术列表。

| 角色 | 初次体验 |
| --- | --- |
| Fun10156 | 用蚀月积攒灵力，离体穿墙或携带队友引渡，最后敲响丧钟 |
| 冰糖 | 主手拿激素枪，按住左键治疗队友或攻击敌人，近战切换深海轮锯 |
| 猫飞 | 主手持切换之剑右键，在薪烛的支援与塔尔·克罗的遗绪的火焰攻击之间切换 |
| 懒猫 | 右键弹奏流风，潜行右键切换光暗，使用旋律施放五幕 |
| [136](https://github.com/XxttCrystal/CubeTale/blob/main/docs/136.md) | 用第十格蓄力，手持「葬，尸山」突袭敌人，开门和牵引生物 |
| 无忆战士·Stariver | 在三种武器间切换，沿「五星同契」解锁行迹 |
| 🧊🧊🧊 | 用冰霜武器和「冰敕」组织战场 |
| 白魔 | 携带皇后弓·冥灯和牙刻，利用飞刀召回和隐身调整位置 |
| 空职业 | 不领取职业初始装备，保留普通玩法 |

选中 **Fun10156** 后，主手拿蚀月，右键发出普通剑气，潜行右键发出穿透剑气。普通剑气和近战命中回复 2 灵力，击杀额外回复 10。捕捉灵魂、幽镰引渡和镜中倒影各消耗 25 灵力。吟唱引渡时，地面单圈标出落点。镜中倒影可再次按键换位，潜行再按合斩。丧钟需要 100 灵力和 800 魔力，初始魔力上限 200，需另行准备。丧钟次数由玩家口头约定。Fun 的近战、三种剑气和所有技能都无视目标的受击帧。一次出手的命中与击杀回复各至多结算一次。创造模式可以零灵力施法。

选中 **136** 后，在背包合成区下方放入第三件物品，按 `0` 使用，按住可蓄力。初始魔力上限 100，巴别塔和遵循指令之意各消耗 136，需要提高上限。门扉缔造者和 Poltergeist 支持滚轮调距。按键可在游戏设置中修改。

默认分号键打开「行迹之路」。所有角色共用余额，每个角色分别保存节点进度。黑龙 BOSS 由管理员强制设置，普通选角列表不提供该职业。

在「选项 → 音乐和声音」中可开启「懒猫的乐曲」，默认关闭。该设置只影响自己的客户端。同维度有存活且未处于旁观模式的懒猫时播放主题曲。关闭后保留施法音效。

### 缺少图标时

技能没有专属贴图时，界面优先显示主元素图标，无主元素时使用通用奥术图标。被动没有贴图时，文字会占满行宽。无忆战士的四项被动目前按纯文字显示。

制作资源包时，冰系与无忆战士的被动图标放在 `assets/cube_tale_dimensional_rescue/textures/gui/passive/`。无忆战士的武器轮换、施法减伤、武器增益与近战附伤依次对应 `rotation.png`、`guard.png`、`stances.png`、`melee.png`。白魔沿用 `textures/gui/white_mage/`。中英文说明使用 `character.cube_tale_dimensional_rescue.<角色 ID>.<被动 ID>`，标题键在末尾再加 `.title`。

## 白魔技能倍率

白魔常数 C = 弹射物伤害倍率 + 弹射物速度倍率 + 闪避率 − 1。初始 C 为 1.10，点满小行迹为 2.10。千刃风暴站立每刀 4C，潜行 6C，召回 2C。落华葬每刀 3C，灭龙矢从 30C 蓄至 60C，无限剑制每剑 1C。详见[白魔伤害与行迹](https://github.com/XxttCrystal/CubeTale/blob/main/docs/WHITE_MAGE.md)。

## 维度超越之地

新建世界默认使用四相空岛。北方冰相、南方火相、东方主相和西方异相围绕重生之地。单人世界载入时，星空沿像素裂纹分离，露出实际场景。旧存档保留原有地形，建议先备份。

[地貌、入场与测试坐标](https://github.com/XxttCrystal/CubeTale/blob/main/docs/TRANSCENDENCE.md) · [世界生成](src/main/java/com/xxttcrystal/cube_tale_dimensional_rescue/worldgen) · [入场动画](src/main/java/com/xxttcrystal/cube_tale_dimensional_rescue/client/menu/WorldFracture.java)

在 Windows 上进入总仓 Core 目录，按[构建说明](https://github.com/XxttCrystal/CubeTale/blob/main/docs/BUILD.md)使用 `python scripts/run_smoke.py :rescue:runSkySmokeClient -PcubeTaleSuite` 运行后台专项测试。测试独立创建临时世界、采集截图并重开存档。

## 源码导览

[角色注册](src/main/java/com/xxttcrystal/cube_tale_dimensional_rescue/api/Characters.java) · [行迹](src/main/java/com/xxttcrystal/cube_tale_dimensional_rescue/character/trace) · [怪物](src/main/java/com/xxttcrystal/cube_tale_dimensional_rescue/monster) · [白魔](src/main/java/com/xxttcrystal/cube_tale_dimensional_rescue/white) · [启动窗口](src/earlyWindow)

## 从源码构建

先安装 Git 和 JDK 21。总仓库固定三个项目的配套提交，使用 Core 提供的 Gradle Wrapper 构建。

```sh
git clone --recurse-submodules https://github.com/XxttCrystal/CubeTale.git
cd CubeTale/Core
./gradlew -PcubeTaleSuite :rescue:assemble
```

Windows PowerShell 中将 `./gradlew` 换成 `.\gradlew.bat`。在同一目录运行 `./gradlew -PcubeTaleSuite exportPlayableMods` 可导出包含联动的 12 个 JAR。运行 `exportMinimumMods` 可另取最低配置。

主包为 `DimensionalRescue/build/libs/cube_tale_dimensional_rescue-0.1.0.jar`。同目录的 `-early-window.jar` 用于客户端冷启动画面。两者用途不同。开发客户端可运行 `./gradlew -PcubeTaleSuite :rescue:runClient`。

## 素材署名

[角色素材说明](src/main/resources/assets/cube_tale_dimensional_rescue/credits.txt)列出冰糖的武器、图标、音效以及懒猫的流风和主题曲。相关第三方素材保留原有权利，不适用源码的 MIT 许可。

## 首次启动与恢复

同时更新主包和首窗包，默认启用的 NeoForge 首窗在第一次启动时自动切换为星空。关闭首窗、选用第三方窗口或手动恢复的玩家保留原选择。可在模组列表中打开超维救援的配置页恢复默认。卸载后可使用[离线脚本](tools/Restore-CubeTaleWindow.ps1)。参阅[备份说明与操作步骤](https://github.com/XxttCrystal/CubeTale/blob/main/docs/STARTUP.md)。
