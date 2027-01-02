# 上传 GitHub 与分享

## 上传源码

把当前目录作为一个独立仓库上传，仓库根目录应直接包含 src、scripts、examples 和 README.md。

在 GitHub 创建空仓库后，可以用网页的 Upload files 上传，或使用 GitHub Desktop 添加当前目录并发布。第一次发布前检查暂存列表，不应包含个人报告或本机复核记录。

若使用 Git，在当前目录执行以下命令。最后一条地址需替换成你创建的仓库地址。

```shell
git init
git add .
git commit -m "Initial SkillAudit desktop release"
git branch -M main
git remote add origin https://github.com/YOUR_NAME/SkillAudit.git
git push -u origin main
```

本项目未自动创建仓库、提交或上传文件。原课程目录位于一个更大的 Git 仓库内，这份导出目录尚未初始化独立 Git 仓库。

## 给普通使用者

分享同时提供的 skill-audit-desktop.zip。解压后双击启动脚本，或运行 `java -jar skill-audit.jar`。需要 Java 21 或更高版本，桌面系统需要图形环境。

也可在 GitHub 创建 Release，将桌面分发 ZIP 上传为附件。不要仅让使用者下载源码 ZIP 后寻找预编译 JAR，源码仓库中的 dist 被 .gitignore 排除。

GitHub Actions 会在 Windows 和 Linux 上编译并运行扫描器自检、可靠性回归和面向对象设计测试，成功后保留可下载的 JAR artifact。只有上传并运行工作流后才能确认远程检查成功。

## 发布前的作者决定

目前没有添加开源许可证。请根据你的分享意图选择许可证后再授予修改和再分发权利。当前扫描器规则版本为 1.0。

CLI 自检使用 `java -cp skill-audit.jar SkillAudit --self-test`。JAR 默认入口为 GUI，不要用 `java -jar skill-audit.jar --self-test` 执行命令行自检。
