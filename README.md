# 每日陪伴助手 (Daily Companion)

> 一款用 Java Swing 开发的桌面「日程规划 + AI 对话」陪伴助手。把每天想做的事排成时间表，到点用柔和的声音提醒你；同时内置多平台 AI 对话面板，随时提问、随手记录。

数据全部以 JSON 保存在本地，**无需数据库、无需联网即可使用**（AI 功能除外）。打包后可生成自带运行时的 Windows exe，**对方电脑不装 Java 也能双击运行**。

---

## ✨ 功能特性

### 📅 每日任务时间表
- 表格化管理一天的时间段：开始/结束时间、事项、提醒文案、标签、是否启用
- 时间支持下拉选择或**手动输入** `HH:mm`
- 标签可**自定义**（工作 / 学习 / 休息 / 运动 / …，也可自己填）

### ⏰ 定时声音提醒
- 后台每 5 秒轮询，**到点即时触发**（不早不晚）
- 任务**开始**和**结束**都会提醒
- 提醒内容 = 自定义提醒文案（留空则自动生成）
- 弹窗 + 声音双重提示；**5 秒内未点确认会自动重复提醒**，点「知道了」后停止
- 每个任务每天只提醒一次，不会无限打扰

### 🔊 声音系统（零延迟 + 温柔女声）
- 4 种内置合成音效：柔和木琴 / 温暖钢琴 / 经典叮咚 / 三连音
- 合成音采用**指数衰减 + 升余弦起音**，圆润不刺耳（告别生硬的「电子叮」）
- **温柔女声播报**：到点提醒时用 Windows 系统女声（默认 `Microsoft Huihui` 中文女声）**念出提醒文案**，语速可调、越慢越温柔
  - 完全**离线**、无需联网或密钥；打包成 exe 后对方电脑也能直接用
  - 菜单 **声音 → 温柔女声播报设置**：开关 / 选语音 / 语速 / 音量 / 一键试听
- 支持**导入自定义音频**（WAV / AIFF / AU / SND）
- 所有音效启动时预合成为 PCM 缓存，播放**无延迟**

### 🧸 桌宠陪伴（最小化形态）
- 点最小化即缩成一个**桌面二次元形象**（豆包式），主窗口从任务栏隐藏，只在桌面留下会动的它
- **可设置自定义形象**：菜单 **视图 → 设置桌宠形象图片**，选一张透明 PNG 即可（未设置时显示内置可爱萌宠）
- 精心打磨的动画：**呼吸缩放 + 上下轻浮 + 眨眼 + 弹入淡入**，柔和不生硬
- 可**拖动**摆放；**双击**打开主界面；**右键**弹出菜单（打开 / 换形象 / 退出）
- **系统托盘图标**作为兜底入口（打开主界面 / 缩成桌宠 / 退出）
- 最小化状态下到点提醒 → 桌宠**头顶弹出对话气泡** + 女声播报，点气泡即恢复窗口

### 🤖 多平台 AI 对话
- 统一接入 **OpenAI / DeepSeek / Claude / Ollama / 自定义(OpenAI 兼容)**
- 支持**流式输出**（打字机效果）
- 前端可视化配置：API 地址、API Key、模型、系统提示词
- **一键获取模型列表**：填好地址和 Key 后自动拉取可选模型，免去手填
- 气泡式聊天界面，支持 UTF-8 与 Emoji 显示

### 💬 多会话历史
- 可创建多个独立对话，各自保留完整上下文
- 左侧列表切换会话，支持新建 / 重命名 / 删除
- 首条消息自动生成会话标题
- 所有对话随配置持久化到本地

### 🎨 界面个性化
- 柔和圆角卡片风（薰衣草紫主色），顶部渐变头栏 + 自绘圆角聊天气泡，观赏性更好
- 浅色 / 深色主题切换（基于 FlatLaf）
- **内置淡雅渐变背景**，开箱即用
- 可**导入自定义背景图**，自动 cover 缩放铺满窗口，随窗口大小自适应
- **背景浓度可调**，默认较淡以保证文字清晰

### 💾 本地配置持久化
- 任务表、AI 配置、对话历史、界面设置全部存为 JSON
- 支持多份配置文件的**保存 / 另存为 / 加载 / 删除**
- 退出时自动保存，下次启动自动恢复

---

## 🛠️ 技术栈

| 类别 | 选型 |
|------|------|
| 语言 / 平台 | Java 17 |
| 构建工具 | Maven |
| GUI | Java Swing + [FlatLaf](https://www.formdev.com/flatlaf/) 3.4.1 |
| JSON | [Gson](https://github.com/google/gson) 2.10.1 |
| HTTP | [OkHttp](https://square.github.io/okhttp/) 4.12.0 |
| 音频 | `javax.sound.sampled`（JDK 内置） |
| 打包 | maven-shade-plugin（fat jar） + `jpackage`（原生 exe） |

---

## 📂 项目结构

```
daily-companion/
├── pom.xml
└── src/main/java/com/companion/
    ├── App.java                     # 程序入口
    ├── model/                       # 数据模型（可序列化为 JSON）
    │   ├── DailyTask.java           #   单条任务（时间段 / 事项 / 提醒文案 / 标签）
    │   ├── AiProviderConfig.java    #   AI 提供商配置
    │   ├── AppConfig.java           #   应用总配置（任务 + AI + 对话 + 界面）
    │   ├── ChatMessage.java         #   单条对话消息
    │   └── ChatSession.java         #   一次对话会话
    ├── service/                     # 业务逻辑层
    │   ├── ConfigService.java       #   配置读写（JSON 持久化）
    │   ├── RemindEngine.java        #   定时提醒引擎（到点播提示音 + 女声播报）
    │   ├── SoundService.java        #   音效合成 / 播放 / 导入（柔化音色）
    │   ├── VoiceService.java        #   温柔女声播报（Windows 系统 TTS，离线）
    │   └── AiService.java           #   多平台 AI API 调用（含流式与获取模型）
    ├── ui/
    │   ├── MainFrame.java           # 主窗口（全部界面与交互）
    │   ├── MascotWindow.java        # 桌宠窗口（最小化后的桌面形象）
    │   └── UiKit.java               # UI 样式工具箱（调色板 / 圆角卡片 / 气泡 / 头栏）
    └── util/
        └── JsonUtil.java            # Gson 工厂 + LocalTime 适配器
```

---

## 🚀 快速开始

### 环境要求
- JDK 17 及以上
- Maven 3.6+

### 构建与运行

```bash
# 克隆
git clone https://github.com/<your-name>/daily-companion.git
cd daily-companion

# 编译并打包成 fat jar
mvn clean package -DskipTests

# 运行
java -jar target/daily-companion-1.0.0.jar
```

> Windows 终端如遇中文乱码，可先执行 `chcp 65001` 切换到 UTF-8。

---

## 📦 打包成 Windows exe（自带 JRE，免安装）

用 JDK 自带的 `jpackage` 生成绿色版：对方电脑**不需要安装 Java**。

```bash
# 1. 准备只含 fat jar 的输入目录
mkdir jpackage-input
cp target/daily-companion-1.0.0.jar jpackage-input/

# 2. 生成 app-image（内含 exe + 精简 JRE）
jpackage --type app-image \
  --name "陪伴助手" \
  --input jpackage-input \
  --main-jar daily-companion-1.0.0.jar \
  --main-class com.companion.App \
  --dest dist \
  --java-options "-Dfile.encoding=UTF-8"
```

产物在 `dist/陪伴助手/`：

```
陪伴助手/
├── 陪伴助手.exe        # 双击运行（启动器，依赖同目录文件夹）
├── app/                # 程序 jar
└── runtime/            # 内嵌 Java 运行时
```

> ⚠️ 分发时必须打包**整个文件夹**（压缩成 zip），不能只发单独的 exe。

---

## ⚙️ AI 配置说明

菜单栏 **AI → 配置 AI 提供商**：

1. 选择 API 类型（`openai` / `deepseek` / `claude` / `ollama` / `other`）
2. 填写 **API URL** 与 **API Key**
3. 点「获取模型列表」自动拉取，或手动填入模型名
4. （可选）设置系统提示词
5. 保存后即可在右侧下拉切换使用

各类型内置了默认 API 地址，选中后自动填充，可再修改：

| 类型 | 默认地址 | 说明 |
|------|----------|------|
| openai | `https://api.openai.com/v1/chat/completions` | OpenAI 官方 |
| deepseek | `https://api.deepseek.com/chat/completions` | DeepSeek |
| claude | `https://api.anthropic.com/v1/messages` | Anthropic Claude |
| ollama | `http://localhost:11434/api/chat` | 本地 Ollama |
| other | *(自行填写)* | 任意 OpenAI 兼容接口（硅基流动 / 通义千问等） |

> API Key 仅保存在本地配置文件中，不会上传到除对应 AI 服务商以外的任何地方。

---

## 🗂️ 配置文件位置

配置以 JSON 形式保存在**程序同目录**下的 `daily-companion-config/` 文件夹：

- 直接运行 jar 时：位于 jar 所在目录
- 打包成 exe 后：位于 `陪伴助手.exe` 同级目录

主要文件 `last-config.json` 记录任务、AI 提供商、对话历史与界面设置，退出时自动写入、启动时自动读取。

---

## ❓ 常见问题

**Q：对方电脑没装 Java 能用吗？**
A：能。用 `jpackage` 打包的版本自带精简 JRE，解压后双击 exe 即可，无需任何环境。

**Q：为什么只发 exe 对方打不开？**
A：exe 只是启动器，依赖同目录的 `app/` 和 `runtime/`。请压缩并分发**整个文件夹**。

**Q：背景图太淡/太浓？**
A：菜单 **视图 → 背景浓度** 输入 0–100 调节；也可切换内置背景、导入自定义图片或关闭背景。

**Q：AI 回复乱码？**
A：程序已按 UTF-8 解析响应；若仍异常，多为 API 返回格式非标准，可换用 `other` 类型手动配置。

**Q：温柔女声不出声 / 想换声音？**
A：语音走 Windows 系统 TTS（`System.Speech`），仅 Windows 可用，完全离线。到 **声音 → 温柔女声播报设置** 里可开关、选语音（默认中文女声 `Microsoft Huihui`）、调语速与音量，并「试听」。若列表里没有中文女声，可在系统「设置 → 时间和语言 → 语音」中添加中文语音包。

**Q：怎么用自己的二次元形象当桌宠？**
A：**视图 → 设置桌宠形象图片**，选一张**透明背景的 PNG**（人物立绘/头像皆可）即可；想换回内置萌宠用「恢复默认萌宠形象」。点最小化或标题栏「缩成桌宠」即可缩成桌面形象，双击形象或系统托盘图标恢复窗口。

---

## 📝 开源许可

建议在仓库根目录添加一个 `LICENSE` 文件（例如 [MIT](https://choosealicense.com/licenses/mit/)）。本项目供学习与个人使用。

---

## 🙌 致谢

- [FlatLaf](https://www.formdev.com/flatlaf/) — 现代化的 Swing 外观
- [Gson](https://github.com/google/gson) — JSON 序列化
- [OkHttp](https://square.github.io/okhttp/) — HTTP 客户端
