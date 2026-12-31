# GTNH 2.8.4 物质操纵者复制与替换补丁

交付物是 **`build/matter-manipulator-0.0.51-GTNH.jar` 同名替换包**。联机时请在客户端和服务端同时替换 MM，单人世界只需替换客户端。本版新增复制菜单、工具状态和一条切换开关的网络消息，原有消息编号保持不变。保留现有 GT、AE 和 ProjectRed。

## 分批建造与 ProjectRed 取料

MM 放置和替换仍遵守工具等级的数量上限。服务器每次执行建造时，把工作拆成最多 32 格一组，扫描时和组间检查 8 毫秒的时间目标。一次最多检查 4096 个候选位置，避免大面积重复粘贴长时间占用主线程。工具保持使用时，余下的队列在后续建造周期继续。已经开始的取料调用、单个机器回调和已扣电的一组需要执行完毕，所以 8 毫秒不是硬上限。大选区最初的分析、移动模式以及其他模组的后续更新不在此预算内。

连续的 ProjectRed 部件按物品、子类型和完整 NBT 汇总取料。实际放置前仍逐格检查权限、支撑、空间和已装部件。缺料时仅使用实际取到的物品。每次调用结束都把未使用的材料交回 MM，即使中途松手也不会把库存留到下次建造。普通同类方块也可在同一轮内共用一次取料。ForgeMultipart 负责连线、信号、脏标记及客户端同步，补丁省去安装成功后重复的标记和刷新。

本次建造优化沿用闪存版 v1.1.0 的网络消息格式。联机建议两端保持一致。

## 数据访问仓的闪存

在 MM 复制模式的轮盘中点「复制闪存」。每把工具单独保存开关，默认关闭。关闭时按空仓规划，粘贴到已有同型号仓时保留原有闪存。

打开后按源槽位复制普通、高级和可自动化数据访问仓中的 GT 闪存。规划时每个待填槽计一枚空白闪存。执行时优先使用数据完全一致的成品，否则消耗一枚无标签的空白闪存并写入源数据。源盘保留，写过其他内容或已改名的盘不会当成空白盘。阵列中的各份数据独立。

同槽已有相同闪存时不再扣料。目标仓忙碌、槽位冲突或缺料时跳过受影响的槽，已完成的部分保留。解决冲突或补料后可在原位置再次粘贴。不处理虚拟数据接口。

## 使用

- 使用替换模式升级激光源仓、靶仓或数据接口时，新仓沿用原位置的染色和朝向。MM 在恢复朝向后让相邻激光真空管或数据管道重新检查连接。复制粘贴也走这条路径。颜色和方向仍须匹配。补丁不会扫描或修复存档里之前已断开的线路。
- 以 MK3 的复制模式选取已压印的电路装配线控制器。全量规划每台需要空白控制器 1 个和对应的电路压印 1 枚。物品按类型、子类型和完整 NBT 匹配，普通电路不能代替压印。直接备料时请准备空白控制器，带压印的整机不作为空白件使用。
- 粘贴时调用本版本 GT 的单次压印逻辑。缺少正确压印时，已放好的空白控制器会保留。补料后在同一位置再次粘贴即可。增量规划只计缺件。控制槽中已有单枚匹配压印时优先使用它。遇到不同的永久压印或被其他物品占用的待压印槽，会提示并跳过。原机未压印时不会凭空生成压印。
- 粘贴电路装配线时，MM 按选区变换复制正面朝向、绕轴旋转、镜像和覆盖板所在面。覆盖板按实物扣料，设置沿用 GT 允许复制的范围。即使暂时缺少压印，也会先恢复方向并安装备齐的覆盖板。若目标已装同种永久压印或仍为空白，可原位重贴。增量规划按转向后的各面计算覆盖板，不会再次收取已匹配的压印和覆盖板。
- 贴面线和逻辑门要有可附着的支撑面。把支撑方块一起选进来，MM 会先放支撑再放部件。框架线可以悬空。支持同格多部件，按实际掉落物计料，保留已有部件，空间冲突时跳过。重复粘贴不会替换占用相同位置的旧门，请先移除需要更换的旧门。
- 支持 ProjectRed 贴面线、框架线、绝缘线、束线、逻辑门、部件灯和发光按钮。复制保留附件面、朝向、颜色和部件配置，重新计算连线。按钮支持普通实心侧墙。没有扩展到任意 ForgeMultipart 微方块、物流管、其他模组的部件或移动模式。混合格中只复制受支持的部件。
- 沿用 MM 的移除模式与分批建造规则，整个选区没有事务回滚。建议先在空地使用不移除已有方块的模式。预览可能看不到 ProjectRed 线框。请以服务端材料清单和实际建造结果为准。

## 来源和适配

检查了 [原作者仓库](https://github.com/RecursivePineapple/MatterManipulator) 和 [GTNH 维护分支](https://github.com/GTNewHorizons/MatterManipulator)。目标 MM 对应 [0.0.51-GTNH](https://github.com/GTNewHorizons/MatterManipulator/tree/0.0.51-GTNH)。该版本忽略了 FMP 宿主，且把 CAL 的 `Type` 直接作为控制器物品 NBT，导致空白控制器无法匹配。

ProjectRed 的捕获、变换和放置流程移植自 Luca（@Luca-Guettinger）和 RecursivePineapple 的 [上游 #34，9d76ed6](https://github.com/GTNewHorizons/MatterManipulator/commit/9d76ed6e8ec87da8f55404893ea3b5ebe6912759)，GTNH 首个包含该提交的发布标签为 `0.1.23-GTNH`。本地适配按精确材料扣除，用本版 ProjectRed 判断支撑，增量补齐缺件。上游采用 [LGPL v3](https://github.com/GTNewHorizons/MatterManipulator/blob/0.2.15-GTNH/LICENSE)，本地移植沿用该许可。仅在本地生成整包。

检查到 [0.2.15-GTNH 的 CALImprintProperty](https://github.com/GTNewHorizons/MatterManipulator/blob/0.2.15-GTNH/src/main/java/com/recursive_pineapple/matter_manipulator/common/compat/BlockPropertyRegistry.java#L1727-L1784) 仍把压印保存在控制器物品上，并采用新版 GT 的数字 ID。这里用 2.8.4 的 BartWorks `Type` 还原真实压印物品，放入控制槽并调用 `imprintMachine`。只适配下列原包和 GT 5.09.51.482，升级后应重做接口检查。

## 构建与校验

在项目根目录运行以下命令。

```bash
bash inspect-mm.sh
bash build.sh
sha256sum build/matter-manipulator-0.0.51-GTNH.jar
```

在 Linux 上准备 GTNH 2.8.4 的 Prism 实例、JDK 25、Bash、Python 3、curl、unzip、sha256sum 和 Prism 库中的 ASM 9.10.1（含 asm-commons、asm-tree、asm-util、asm-analysis）。默认路径见 `tools/setup.sh`，可设置以下变量。

| 变量 | 指向 |
| --- | --- |
| `PRISM_HOME` | PrismLauncher 数据目录，包含 libraries |
| `GTNH_INSTANCE` | 实例根目录，包含 .minecraft |
| `MM_JDK` | JDK 根目录，包含 bin |
| `MCP_SRG_ZIP` | 可选的 1.7.10 SRG 映射压缩包 |
| `MM_API` | 可选的本地 Minecraft / Forge SRG 编译接口包 |

首次构建从 Forge Maven 下载并检查映射文件的 SHA-256，再从本机 Minecraft 和 Forge 库生成仅供 javac 使用的接口。离线构建可指定 `MCP_SRG_ZIP`。不要把 `build/api.jar` 放入游戏或发布到仓库。

需要由你自己提供原始的 MM 0.0.51-GTNH。已安装补丁时，请在运行上述命令前设置 `export MM_ORIGINAL=/path/to/original/matter-manipulator-0.0.51-GTNH.jar`。仓库和发行页提供源码及构建工具，整包留在本地生成。

| 文件 | SHA-256 |
| --- | --- |
| 原版 MM | `baaa14b418818dba8469421beca370011233096a577a9507431c830e73217946` |
| 补丁 MM | `13028f2bb07c3586775e03408ed440326332dce4dcf380f0fc086d9e16710b64` |

`tools/Patch.java` 核对方法描述符和调用次数，修改 `BlockAnalyzer`、`PendingBlock`、`PendingBuild`、`GTAnalysisResult`、`MMState`、`ItemMatterManipulator` 和 `Messages`。`src/` 为 Java 8 运行时代码。`tools/pack.py` 限制新增类清单并逐项比对原包内容，保留 Manifest、Mixin、AT、modid 和其他资源。只安装上面这个 JAR。

## 隔离回归

可选的服务端回归需要 Linux、bubblewrap、JDK 25，以及已完成依赖下载和 EULA 配置的 GTNH 2.8.4 测试服务端。先构建，再执行以下命令。

```bash
GTNH_TEST_SERVER=/path/to/test-server bash tests/run.sh
```

脚本从指定目录复制运行依赖到 `build/` 下的新目录，在隔离网络中创建测试世界并重启验证。请使用专用测试环境。测试模组会放置方块并关闭测试进程，严禁安装到实际游戏中。

测试使用 Forge 模拟玩家和 MK3，走 `MMState.getPendingBlocks`、`BlockAnalyzer.getRequiredItemsForBuild` 和 `PendingBuild.tryPlaceBlocks`。原包对一个已压印控制器加两种线只给出一台带标签整机，备好四个散件仍未放置。补丁预期得到三格、四种材料，第二次增量规划为空。另测 IV 至 LuV 的 256 A 激光仓升级，在重载前验证单管和四管线路的实际 EU 传输、异色隔离及光纤两端的连接。重启后应保持压印、同格线材、中继器延迟，红石信号能接通和断开。

闪存测试调用实际复制菜单构建方法和服务端开关消息，验证三种实体仓、增量规划、缺料重试、冲突保护、GT 装配线配方阵列复制和重载后的配方读取。

批量测试模拟首次取料延迟 25 毫秒，检查慢调用后的分组暂停、取消退款、供料不足、缺失支撑、跨组通断、混合线材、普通方块续建和扣电次数。断网环境使用玩家背包，性能结论不能直接套用到大型 AE 网络。

## 安装和回退

1. 先在隔离联机环境验证两端同版连接、规划界面和 AE 自动合成提交，再检查换维度、断线重连和实际机器成型生产。现有自动化覆盖了服务端规划和背包取料，没有真实客户端、玩家会话或生产 AE 网络参与。
2. 备份前，正常停服或退出单人实例。把世界、配置和原 MM 备份到 `mods/` 之外。核对原包摘要后两端仅替换同名 MM，各保留一份。不要覆盖服务器定制的 GT、AE2、AE2FC。
3. 启动并检查 FML 日志，在空地按上面的三格用例核对清单、扣料、压印、连线和重进结果。异常时停止测试，正常退出后两端恢复原 MM 并复核摘要。回退 JAR 不会撤销已放置方块、已消耗材料或永久压印。


## 许可与来源

补丁和构建工具采用 [GNU LGPL v3](LICENSE)，另附完整 [GNU GPL v3](COPYING)。本项目为社区维护的移植，未获 GTNH 官方背书。GTNH 的 [MM 0.0.51-GTNH 源码](https://github.com/GTNewHorizons/MatterManipulator/tree/0.0.51-GTNH) 对应构建输入。上游贡献、移植范围和修改日期见 [NOTICE.md](NOTICE.md)。
