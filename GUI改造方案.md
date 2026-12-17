# GUI 全功能改造方案

## 目标
所有功能通过 GUI/表单操作完成，不依赖命令。返回按钮支持回退到上一个界面。

## 架构设计

### JE 侧：箱子 GUI 多页面系统
- **主菜单**（54格）：好友列表 | 添加好友 | 请求列表 | 设置 | 生日 | 分组管理 | 黑名单 | 返回主菜单
- **好友列表**（现有，增强）：点击好友 → 好友详情页（发消息/传送/删好友/设备注/设分组/队伍邀请）
- **请求列表**：待处理好友请求，点击接受/拒绝
- **设置页**：4个开关（请求/上线通知/传送/队伍）
- **生日设置页**：AnvilGUI 输入日期 或 物品栏选择月日
- **分组管理页**：创建/删除分组，点击好友头颅设分组
- **黑名单页**：添加/移除黑名单

### BE 侧：Floodgate Cumulus Form
- **主菜单** SimpleForm：好友列表 | 添加好友 | 请求列表 | 设置 | 生日 | 分组 | 黑名单 | 返回
- **好友列表** SimpleForm：好友名按钮 → 好友详情 SimpleForm
- **好友详情** SimpleForm：发消息/传送/删好友/设备注/设分组/邀请队伍/返回
- **添加好友** CustomForm：input 玩家名
- **请求列表** SimpleForm：每个请求一个按钮 → ModalForm 确认接受/拒绝
- **设置** CustomForm：4个 toggle
- **生日设置** CustomForm：dropdown 月(1-12) + dropdown 日(1-31)
- **分组管理** SimpleForm：创建/删除/返回 → 创建用 CustomForm input
- **黑名单** SimpleForm：添加(输入玩家名)/移除/返回
- **发消息** CustomForm：input 消息内容

### 导航系统
- **JEGuiNavigator**：维护 per-player 页面栈 Deque<String>，openPage 时 push，返回时 pop
- **BEFormNavigator**：维护 per-player 表单栈，BE 端没有原生返回，所以每个表单的返回按钮触发 reopen 上一个表单
- 好友系统从 MiragEdgeMenu 主菜单进入：MiragEdgeMenu 调用 `friend gui` 命令或直接调用 MiragEdgeFriends API

### 集成方式
MiragEdgeMenu 中已有的 action `gui:friend_main` → 调用 MiragEdgeFriends 的 openMainGUI(player)
MiragEdgeFriends 提供静态入口方法 `MiragEdgeFriends.openMain(Player)`

## 新增文件清单
```
top.miragedge.friends.gui/
├── GuiNavigator.java          — JE 页面栈管理
├── MainMenuGUI.java           — 主菜单 54格
├── FriendListGUI.java         — 好友列表（重构现有 GUIManager）
├── FriendDetailGUI.java       — 好友详情页
├── RequestListGUI.java        — 请求列表
├── SettingsGUI.java           — 设置开关页
├── BirthdayGUI.java           — 生日设置页
├── GroupManageGUI.java        — 分组管理页
├── BlacklistGUI.java          — 黑名单页
└── AddFriendGUI.java          — 添加好友页

top.miragedge.friends.bedrock/
├── BedrockFormNav.java        — BE 表单栈管理
├── BedrockMainMenu.java       — 主菜单 SimpleForm
├── BedrockFriendList.java     — 好友列表 SimpleForm
├── BedrockFriendDetail.java   — 好友详情 SimpleForm
├── BedrockAddFriend.java      — 添加好友 CustomForm
├── BedrockRequestList.java    — 请求列表 SimpleForm
├── BedrockSettings.java       — 设置 CustomForm
├── BedrockBirthday.java       — 生日设置 CustomForm
├── BedrockGroupManage.java    — 分组管理 SimpleForm
├── BedrockBlacklist.java      — 黑名单 SimpleForm
└── BedrockMessageSend.java    — 发消息 CustomForm

top.miragedge.friends.gui.FriendGUIHolder.java — 所有 GUI 的 InventoryHolder 基类
```

## 命令保留
命令保留用于管理员/高级用户，但所有玩家日常操作通过 GUI/表单完成。
`/friend gui` 打开主菜单（JE 自动检测箱子/表单）。
