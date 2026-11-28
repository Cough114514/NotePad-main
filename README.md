# NotePad 记事本应用 - 期中作业

## 一、项目简介

本项目基于 Android 官方示例 NotePad 进行扩展开发，实现了笔记的增删改查、时间戳显示、模糊搜索、多维度排序以及深色风格 UI 美化。

- **开发环境**：Android Studio
- **编程语言**：Java
- **minSdkVersion**：23
- **targetSdkVersion**：23
- **数据存储**：Android ContentProvider + SQLite

---

## 二、功能实现

### 2.1 基本功能

#### ✅ 笔记列表条目时间戳显示

在 `NotesList` 页面的每条笔记条目下方显示该笔记的最后修改时间，格式为 `yyyy-MM-dd HH:mm`。

**技术实现**：
- 在 `PROJECTION` 中增加 `COLUMN_NAME_MODIFICATION_DATE` 列（数据库中已存在，类型为 INTEGER，存储毫秒级时间戳）
- 继承 `SimpleCursorAdapter`，覆写 `setViewText()` 方法，将 `text2` 列的 long 值通过 `SimpleDateFormat` 格式化后显示
- 在布局文件 `noteslist_item.xml` 中新增 `@id/text2` 的 `TextView`，灰色小字体展示时间

**相关文件**：
- `NotesList.java` — PROJECTION 定义、adapter 覆写
- `res/layout/noteslist_item.xml` — 列表条目布局

> 📷 **截图**：
>
> <img src="doc/screenshot/时间戳显示.png" width="280" />

#### ✅ 笔记内容搜索功能

支持按**标题**或**内容**模糊搜索笔记，实时过滤，清空搜索框恢复全部笔记。

**技术实现**：
- 使用 Android 原生 `SearchView` 组件嵌入 ActionBar
- 在 `list_options_menu.xml` 中添加 `actionViewClass="android.widget.SearchView"` 的菜单项
- 在 `AndroidManifest.xml` 的 NotesList Activity 中声明 `android.intent.action.SEARCH` intent-filter 和 `android.app.searchable` meta-data
- 搜索逻辑：构造 SQL `WHERE title LIKE ? OR note LIKE ?` 子句，参数为 `%keyword%`，直接传给 Provider 的 `query()` 方法
- Provider 本身已透传 `selection` / `selectionArgs`，无需修改

**相关文件**：
- `NotesList.java` — `doSearch()` / `onCreateOptionsMenu()` / SearchView 监听器
- `res/menu/list_options_menu.xml` — 搜索菜单项
- `res/xml/searchable.xml` — 系统搜索配置
- `AndroidManifest.xml` — SEARCH intent-filter

> 📷 **截图**：
>
> <img src="doc/screenshot/笔记内容搜索功能.png" width="280" />

---

### 2.2 扩展功能

#### ✅ 深色风格 UI 美化

将原始 Holo.Light 主题改为**纯黑背景 + 深灰卡片 + 圆角描边**的深色 Material 2 风格。

**设计规范**：

| 元素 | 颜色值 | 说明 |
|---|---|---|
| 页面背景 | `#000000` | 纯黑 |
| 卡片背景 | `#222222` | 深灰 |
| 卡片描边 | `#333333` | 淡灰 |
| 主文字 | `#FFFFFF` | 纯白 |
| 次文字 | `#AAAAAA` | 浅灰 |
| 卡片间距 | 20dp（上下）+ 12dp（左右） | — |
| 卡片圆角 | 6dp | — |

**技术实现**：
- `res/values/colors.xml` — 定义完整深色调色板
- `res/drawable/list_item_bg.xml` — 笔记卡片 selector（pressed/默认态）
- `res/drawable/note_editor_bg.xml` — 编辑器卡片背景
- `res/layout/noteslist_item.xml` — 卡片化条目布局
- `NotesList.java` — `getListView().setBackgroundColor(Color.BLACK)` 强制纯黑底

**关键设计决策**：不修改 `AndroidManifest.xml` 中的 Activity theme，所有视觉效果通过布局层 drawable 实现，避免 Holo.Light 与自定义 theme 冲突导致的启动黑屏问题。

**相关文件**：
- `res/values/colors.xml`
- `res/drawable/list_item_bg.xml`
- `res/drawable/note_editor_bg.xml`
- `res/layout/noteslist_item.xml`
- `res/layout/note_editor.xml`

> 📷 **截图**：
>
> <img src="doc/screenshot/深色风格 UI.png" width="280" />

#### ✅ 每条笔记右侧编辑 / 删除图标

每条笔记卡片右侧新增**编辑（✎）**和**删除（🗑）**两个图标按钮，支持独立操作，不与整条 item 点击冲突。

**技术实现**：

- `noteslist_item.xml` 使用 `RelativeLayout`，左侧文本区 `layout_toLeftOf` 贴住右侧图标容器
- 图标设置 `clickable=true` + `focusable=true` 防止点击事件冒泡到整条 item
- 在 `SimpleCursorAdapter.bindView()` 中绑定点击，**通过 `cursor.getLong(_ID_index)` 读取真实主键**（不能用 position，搜索/排序后 position 与 _ID 不对应）
- 删除操作：`ContentResolver.delete(noteUri, null, null)` — Provider 自动 `notifyChange`，ListView 的 cursor watcher 静默刷新
- 编辑操作：`Intent.ACTION_EDIT` 跳 NoteEditor

**相关文件**：
- `res/layout/noteslist_item.xml` — 右侧 `@id/icon_edit` / `@id/icon_delete`
- `NotesList.java` — `bindView()` 覆写

> 📷 **截图**：
>
> <img src="doc/screenshot/编辑删除图标.png" width="280" />

#### ✅ 顶部排序条（6 种排序方式）

在列表上方固定排序控制条，支持按**时间**、**标题首字母**、**内容大小**各正序/倒序排列，共 6 种排序方式。

**交互设计**：

- 左侧 Spinner 下拉选择排序方式
- 右侧快速翻转按钮（⇅）：当前字段不变，ASC↔DESC 一键切换
- 排序切换时**保留当前搜索条件**，只换 ORDER BY

**技术实现**：
- 自定义布局 `notes_list_layout.xml`：排序条 + 分隔线 + ListView（`id=@android:id/list` 让 ListActivity 识别）
- `SORT_ORDERS[]` 数组定义 6 条 SQL ORDER BY 字符串
- `mCurrentSelection` / `mCurrentSelectionArgs` / `mSortOrder` 三个成员变量组合保存当前查询状态
- 时间排序：`modified ASC/DESC`
- 标题排序：`title COLLATE NOCASE ASC/DESC`（COLLATE NOCASE 不区分大小写）
- 大小排序：`LENGTH(note) ASC/DESC`（SQLite 内置函数）

**相关文件**：
- `res/layout/notes_list_layout.xml`（新建）
- `NotesList.java` — `initSortSpinner()` / `reloadNotes()` 带 sortOrder 参数
- `res/values/strings.xml` — `sort_options_labels` string-array

> 📷 **截图**：
>
> <img src="doc/screenshot/顶部排序条.png" width="280" />

---

## 三、项目结构

```
NotePad-main/
├── app/
│   ├── build.gradle
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/example/android/notepad/
│       │   ├── NotesList.java          ← 主列表页（时间戳、搜索、排序、图标）
│       │   ├── NoteEditor.java         ← 编辑器
│       │   ├── TitleEditor.java        ← 标题编辑对话框
│       │   ├── NotePad.java            ← Contract 常量定义
│       │   └── NotePadProvider.java    ← ContentProvider（无需修改）
│       └── res/
│           ├── layout/
│           │   ├── notes_list_layout.xml    ← 自定义主布局（新建）
│           │   ├── noteslist_item.xml       ← 卡片化条目
│           │   ├── note_editor.xml          ← 深色编辑器
│           │   └── title_editor.xml         ← 深色对话框
│           ├── drawable/
│           │   ├── list_item_bg.xml          ← 卡片 selector（新建）
│           │   ├── note_editor_bg.xml        ← 编辑器背景（新建）
│           │   ├── title_editor_edittext_bg.xml
│           │   └── ic_menu_*.png
│           ├── menu/
│           │   └── list_options_menu.xml     ← +menu_search +menu_sort
│           ├── values/
│           │   ├── colors.xml                ← 深色调色板
│           │   ├── strings.xml               ← +排序相关字符串
│           │   └── arrays.xml（或在 strings 内）
│           └── xml/
│               └── searchable.xml            ← 搜索配置（新建）
├── build.gradle              ← 阿里云镜像
├── gradle.properties         ← android.overridePathCheck=true
└── gradle-wrapper.properties ← 官方 URL（命中本地缓存）
```

---

## 四、运行说明

### 环境要求

- Android Studio（最新版本）
- JDK 11+
- Android SDK Platform 23（Marshmallow）

### 构建与运行

1. 打开 Android Studio → **File → Open** → 选择项目目录
2. 首次 Sync 会自动下载依赖（阿里云镜像加速）
3. 连接模拟器或真机 → 点击 **Run** 按钮

### 常见问题

| 问题 | 解决方案 |
|---|---|
| Gradle Sync 报 `overridePathCheck` 错误 | `gradle.properties` 已自动包含 `android.overridePathCheck=true` |
| Gradle 下载超时 | 已配置阿里云镜像，确保网络能访问 `maven.aliyun.com` |

