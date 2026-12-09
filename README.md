# 烘焙坊：明厨（Bakeries: Open Kitchen）

[烘焙坊（Bakeries）](https://modrinth.com/mod/bakeries-renyigesai)的附属模组。烤箱、发酵箱、搅拌机、面团制作台不再打开界面：东西直接放进去、拿出来，进度看食物本身的样子。厨台的顶面变成台面，可以在上面叠蛋糕、给模具装料。

An add-on for Bakeries: its oven, fermentation box, blender and dough crafting table no longer open a screen. An English summary is at the end.

## 需要什么

| | 版本 |
| --- | --- |
| Minecraft | 1.21.1 |
| NeoForge | 21.1.219 以上（在 21.1.268 上开发） |
| 烘焙坊 | 1.21.1-NeoForge-1.0.7，只对这一版 |
| 机械动力（可选） | 6.0.x（在 6.0.10 上开发） |
| JEI（可选） | 19.x |

- 服务器和客户端都要装。
- 明厨用 mixin 改了烘焙坊的类。烘焙坊换了版本，游戏可能直接启动不了，等明厨跟上再升级。
- 烘焙坊的教程书教的是界面操作，装了明厨以后对不上。可以在 `config/bakeries-common.toml` 里把 `provideTutorialBooks` 关掉。

## 怎么用

四台机器通用的几条：

- 烤箱、发酵箱有门，搅拌机是机头。门开着才能放、取；门关着机器才工作。中途开门就停下，进度留着，关上接着来。做好了响一声钟，不会自己开门。
- 右键控制区是开关门：烤箱是正面右侧那条旋钮，发酵箱是正面最上面那一条，搅拌机是顶面。门关着时右键别的地方只是把门打开。
- 放：手里拿着机器用得上的东西，右键放 1 个，潜行右键整叠放。
- 取：空手或者拿着别的东西，右键取准星指着的那一个，潜行右键全部取出。

### 烤箱

- 六个位置，每位各烤各的。
- 准星对着右侧旋钮滚滚轮调温度，每格 5 度，潜行时每格 1 度，准星下方显示度数。新放下的烤箱是 180 度。
- 面团在架子上慢慢鼓起、颜色变深。温度高过配方上限会越烤越黑，冒黑烟，最后是木炭；不到下限不点火。
- 时间、温度范围和"完美"的规则是烘焙坊原来的。

### 发酵箱

- 准星对着正面最上面那一条滚滚轮设发酵时长，每格 10 刻，潜行时每格 1 刻，范围 430 到 1200 刻。新放下的发酵箱是 600 刻。
- 准星对着那一条时，准星下方有三行字：今日气温、发酵时间、今日建议发酵时间。发酵时间那一行变成金色，出来的面团就带"完美发酵"。合格的时长每天不一样，要重新看一眼。
- 那一条上从左到右是指示灯（在发酵时亮）、跟着时长转的旋钮、气温表盘。
- 关上门后面团慢慢变大，发满时长变成发酵面团。发好的放多久都不会坏；没发好就取出来，拿回的还是原来的面团。

### 搅拌机

- 机头抬起时往碗里放原料，共 9 个位置。一个位置里放一叠，就是连做那么多轮。
- 配方要的瓶子、桶、模具，右键放到碗旁边。
- 机头放下后，碗里正好是一条配方的原料、容器也在，转 100 刻出成品。
- 桶装、瓶装的原料用完会腾出空容器。配方要的容器正好是这种时，直接用腾出来的装成品；多出来的摆在搅拌机左侧，右键能取。
- 打发蛋白、蛋黄糊做出来留在碗里，可以接着放别的料做蛋糕糊。要拿出来得有空桶：机器旁边有空桶时空手右键连桶拿走，没有时潜行拿着空桶右键舀出来。

### 面团制作台

- 顶面是案板，侧面还是原来的柜子。
- 面团右键放上案板，摆出来的就是分好的样子。准星对着案板滚滚轮换一种分法，最后一档是"不分"。
- 右键拿走分好的那几个。选的分法按成品记着，下一批同样的面团还这么分。

### 厨台

侧面照旧打开柜子，顶面是台面：

- 蛋糕胚切片右键放在厨台上，一格最多叠两片。在切片上右键一次加一层，摆齐就变成成品：
  - 奶油蛋糕：切片、打发奶油、切片、打发奶油、甜浆果。
  - 提拉米苏：浸润切片、奶酪奶油、浸润切片、奶酪奶油、可可粉。
  - 芋泥蛋糕：切片、芋泥。
- 空手右键拿回最上面一层。
- 装咖啡的摩卡壶右键没抹东西的切片，这一格的切片变成浸润的，一壶够两片。
- 整块蛋糕胚放在厨台上用面包刀右键，原地切成两片。
- 红丝绒蛋糕胚放在厨台上，拿奶酪奶油右键，变成红丝绒蛋糕。
- 空模具放在厨台上装料：蛋糕模具倒蛋糕糊桶，吐司模具放 3 个圆面包面胚，装好后空手右键拿走。

装了 JEI 时多三页：厨台叠蛋糕、厨台模具装料、油纸上的自定义蛋糕（最后一页写的是烘焙坊自己的做法）。

## 自动化

门不影响自动化，但机器只在门关着时工作。

装了机械动力时：

- 进：只能用打包机把包裹拆进去，一个包裹要么整个收下，要么整个不收。搅拌机要碗是空的，包裹里正好是一条配方的原料各一份。
- 出：漏斗、管道、动力臂只能取做好的东西。动力臂可以把四台机器设成取物点。
- 搅拌机做打发蛋白、蛋黄糊的包裹要带一个空桶；和面的包裹要自己带水桶，做完后管道要把水桶一起取走。

没装机械动力时，漏斗和管道能往里送能加工的东西，也只能取做好的。

## 顺手修掉的烘焙坊的问题

- 烤箱某一位取走东西后进度不清零，下一个放进去的会提前烤好。
- 烤箱的进度读档后丢失。
- 发酵箱出过一个"完美"的成品后，这条配方之后出的每一个都是完美的。
- 烤吐司机满了以后再右键，手里的东西照扣但放不进去。

## 已知的限制

- 纸杯蛋糕糊、奶酪可可吐司面胚和其他约 20 条食物合成没有搬到台面上，还在工作台做。
- 屏幕上几乎没有文字提示，操作方法以这一页为准。

## 构建

需要 JDK 21。

```
gradlew build
```

jar 在 `build/libs/`。

```
gradlew runClient
```

开一个只有 NeoForge、烘焙坊和明厨的开发客户端。加 `-Pwith_create=true` 带上机械动力，加 `-Pwith_jei=true` 带上 JEI。`gradlew runGameTestServer` 跑 GameTest。

`src/` 是从作者的整合包工作区导出的，日常开发在那边做。

## 许可

- 代码：BSD-3-Clause。
- 四张贴图由烘焙坊的贴图改成（搅拌机、发酵箱的表盘和旋钮、切片切开的一面），沿用烘焙坊资源的 CC BY-NC-SA 4.0，原作者 Renyigesai、1-weibai-1、NeptuneTADASHI、zhifan。

全文见 [LICENSE](LICENSE)。

## English

Bakeries: Open Kitchen is an add-on for [Bakeries](https://modrinth.com/mod/bakeries-renyigesai) on Minecraft 1.21.1 (NeoForge). It needs Bakeries 1.21.1-NeoForge-1.0.7 exactly, on both server and client; Create 6.0.x and JEI 19.x are optional.

- The oven, fermentation box, blender and dough crafting table open no screen. Right-click puts one item in or takes one out; sneak to move a whole stack or everything.
- The oven and the fermentation box have a door and the blender has a head. They work only while shut and stop when opened. Right-click the strip of knobs (the blender's top) to open or shut.
- Scroll on the oven's knobs to set its temperature, on the fermentation box's top strip to set its time, and on the dough table's board to choose what the dough is divided into.
- The top of a cupboard is a worktop: stack cake slices, cream and toppings there to make cakes, soak slices with a moka pot, cut a cake base with a bread knife, and fill moulds.
- With Create, the machines take ingredients only from packagers, and funnels, pipes and mechanical arms take only finished food.

Code is under BSD-3-Clause. Four textures are made from Bakeries' textures and stay under CC BY-NC-SA 4.0; see [LICENSE](LICENSE).
