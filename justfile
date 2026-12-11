gradle := env("GRADLE", "./gradlew")
version := trim(read("VERSION"))

# 列出常用命令
default:
    @just --list

# 运行 JVM 回归测试
test:
    "{{gradle}}" :app:testDebugUnitTest

# 在已连接的设备或模拟器上安装调试版
install-debug:
    "{{gradle}}" :app:installDebug

# 构建当前版本 APK
build:
    "{{gradle}}" :app:assembleRelease
    mkdir -p release
    cp app/build/outputs/apk/release/app-release.apk "release/CPF-{{version}}-arm64-v8a.apk"

# 验证 APK 包名、版本、签名和启动入口
verify-apk target=version:
    python3 scripts/release.py "{{target}}" --verify

# 检查差异，运行测试并构建验证 APK
check:
    git diff --check HEAD
    just test build verify-apk

# 生成版本提交和带注释标签，可追加 --github
release $version *flags:
    python3 scripts/release.py "$version" {{flags}}

# 发布 GitHub Release，并核对上传附件
release-github $version:
    python3 scripts/release.py "$version" --github

# 将远端 Release 附件与本地 APK 对照
verify-release target=version:
    python3 scripts/release.py "{{target}}" --verify-github
