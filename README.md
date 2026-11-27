# 更简易的自动合成 / Easy Autocrafting

面向 **Minecraft `26.1.2` / NeoForge `26.1.2.124`** 的一键递归合成树与多制作方块直出自动合成模组，采用 **AGPL-3.0-only** 开源协议。

## 设计初衷

游玩我的世界大型整合包（尤其是科技包与多步骤饰品冒险包）时，经常会遇到金属锭加锤子敲板、加剪线钳剪电线、裹橡胶做绝缘线、拼电路板、装机械外壳、再逐级合成机器的长链路配方。传统仓储模组的自动合成需要逐条编写样板，而只靠配方查询又要反复手动翻页搓中间产物。

**Easy Autocrafting（更简易的自动合成）** 让你无需编写任何样板：打开终端或手持升级卡，一键解析完整递归合成树并直接从已连接仓储中抽取原料、保留可复用工具（锤子、钳子、空桶等）并一步合成最终产物。

## 核心特性

- **一键递归合成树引擎（纯 Java 独立模块 `engine`）**：
  - 自动递归展开多层中间产物、复用多出的副产物、按需回溯替代原料（如标签/多配方）。
  - 自动识别并归还耐久工具与容器余物（`CraftingRecipe.getRemainingItems` / `getCraftingRemainder`），锤子、剪线钳、桶不会在连续合成中断链或丢失。
  - 二分查找批量合成（`Shift + 左键` 至多 64 个），原料不足时精确提示缺少的底层原材料及数量。
  - 环检测与深度限制，执行异常时全量回滚已抽取材料。
- **跨模组仓储兼容（零硬前置）**：
  - 原生接入 NeoForge `Capabilities.Item.BLOCK`（`ResourceHandler<ItemResource>` 事务接口），开箱即用兼容 **虚无圣殿 虚空宝库 (`templenihility:nihility_vault`)**、**AE2（应用能源2）**、**Refined Storage（精致存储）**、**Tom's Simple Storage**、**Sophisticated / Functional Storage** 与所有原版箱子/木桶/潜影盒/漏斗。
  - 内置零硬依赖反射桥接（`ReflectiveTerminalStorageProvider`），补充兼容不直接暴露物品能力的终端节点。
- **JEI 深度联动**：
  - `compileOnly` 编译接入 JEI API（不打包 JEI 代码），在终端界面内直接点击 JEI `+` 号即可从整个相连仓储网络与背包自动填充 3×3 合成格。
- **多制作方块统一合成树**：
  - 终端旁或线缆网络内接入对应制作方块后自动解锁该站点的配方树，顶部状态芯片实时高亮：
    - 原版工作台（默认常驻）
    - 切石机 (`Stonecutter`)
    - 锻造台 (`Smithing Table`)
    - 熔炉 / 高炉 / 烟熏炉 (`Furnace / Blast Furnace / Smoker`)
    - **工匠作坊 (`Artisan Worktables`)** 反射配方适配器

## 物品与方块

| 名称 | ID | 说明 |
| --- | --- | --- |
| 自动合成升级卡 | `xxsx_easy_autocrafting:autocrafting_upgrade` | 右键任意仓储/终端绑定并直接打开；潜行+右键绑定目标或关联到简易自动合成终端；绑定后 64 格同维度内随时无线打开 |
| 简易自动合成终端 | `xxsx_easy_autocrafting:autocrafting_terminal` | 集成了统一存储+可合成视图、搜索栏、制作方块状态条与持久化 3×3 合成格的终端方块 |
| 仓储网络线缆 | `xxsx_easy_autocrafting:network_cable` | 将多个箱子、虚空宝库、AE2/精致存储节点及制作方块连成统一网络（最多 256 节点） |
| 容器桥接器 | `xxsx_easy_autocrafting:container_connector` | 扩展与桥接容器及制作方块节点 |

## 构建与测试

需要 JDK 25：

```bash
./gradlew clean check build --no-daemon
```

产物位于：`neoforge-26.1.2/build/libs/xxsx-easy-autocrafting-neoforge-26.1.2-0.1.0.jar`

## 开源协议

本项目基于 [GNU Affero General Public License v3.0 (AGPL-3.0-only)](./LICENSE) 开源。
