[doc('检查 JDK、SDK、ADB、KVM 和通用 AVD')]
doctor:
    @bash scripts/emulator.sh doctor

[doc('启动或复用通用模拟器，等待系统就绪')]
emulator:
    @bash scripts/emulator.sh start

[doc('关闭所选通用模拟器，会影响正在使用它的其他项目')]
emulator-stop:
    @bash scripts/emulator.sh stop

[doc('启动模拟器，构建并覆盖安装 x86_64 调试版')]
emu-install: emu-build emulator
    @bash scripts/emulator.sh install

[doc('安装并启动本项目的模拟器调试版')]
emu-run: emu-install
    @bash scripts/emulator.sh run

[doc('截取所选模拟器画面，打印 PNG 路径')]
screenshot:
    @bash scripts/emulator.sh screenshot

[doc('跟踪本项目模拟器上的应用主进程日志')]
logs:
    @bash scripts/emulator.sh logs
