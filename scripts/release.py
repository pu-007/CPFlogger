"""Build, test and tag the requested version. Never move an existing tag."""
import re
import subprocess
import sys
from pathlib import Path


def git(*args):
    return subprocess.check_output(["git", *args], text=True).strip()


def release(version):
    if not re.fullmatch(r"(0|[1-9]\d{0,3})\.(0|[1-9]\d{0,2})\.(0|[1-9]\d{0,2})", version, re.ASCII):
        sys.exit("请使用 主版.次版.修订，例如 0.1.0。")
    tag = "v" + version
    path = Path("VERSION")
    old = path.read_text()
    parts = tuple(map(int, version.split(".")))
    if parts < tuple(map(int, old.strip().split("."))) or not 1 <= parts[0]*1000000 + parts[1]*1000 + parts[2] <= 2100000000:
        sys.exit("版本号须递增，且在 Android 支持的范围内。")
    if git("status", "--porcelain", "--", ".", ":(exclude)release/"):
        sys.exit("请先提交要发布的源码，标签将指向该版本的完整代码。")
    tagged = bool(git("tag", "--list", tag))
    if tagged and (git("rev-list", "-1", tag) != git("rev-parse", "HEAD") or version != old.strip()):
        sys.exit("这个版本的标签已指向其他内容，请使用新版本号。")
    try:
        path.write_text(version + "\n")
        subprocess.run(["just", "test", "build"], check=True)
        if version != old.strip():
            git("commit", "--only", "-m", f"release: {tag}", "--", "VERSION")
    except BaseException:
        path.write_text(old)
        raise
    if not tagged:
        git("tag", "-a", tag, "-m", tag)


if __name__ == "__main__":
    release(sys.argv[1])
