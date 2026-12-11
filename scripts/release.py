"""Build, test, tag, and optionally publish the release APK to GitHub Releases via gh CLI."""
import argparse
import re
import subprocess
import sys
from pathlib import Path


def git(*args: str) -> str:
    return subprocess.check_output(["git", *args], text=True).strip()


def previous_tag_before(target_tag: str) -> str | None:
    tags = [t for t in git("tag", "--sort=-v:refname").splitlines() if t and t != target_tag]
    return tags[0] if tags else None


def collect_commit_notes(prev_tag: str | None, end_ref: str = "HEAD") -> str:
    rev_range = f"{prev_tag}..{end_ref}" if prev_tag else end_ref
    raw = git("log", "--no-merges", "--pretty=format:- %h %s", rev_range)
    lines = [line for line in raw.splitlines() if line.strip()]
    if not lines:
        lines = [f"- {git('rev-parse', '--short', end_ref)} {git('log', '-1', '--pretty=%s', end_ref)}"]
    return "\n".join(lines)


def publish_github_release(version: str, tag: str, apk_path: Path, notes: str) -> None:
    if not apk_path.is_file():
        sys.exit(f"未找到安装包：{apk_path}")

    notes = notes.rstrip() + "\n\n详细见 [CHANGELOG](https://github.com/pu-007/CPFlogger/blob/main/CHANGELOG.md)"

    remotes = git("remote").splitlines()
    if "origin" not in remotes:
        sys.exit("未配置 git remote origin，无法推送并创建 GitHub Release。")

    branch = git("rev-parse", "--abbrev-ref", "HEAD")
    if branch and branch != "HEAD":
        subprocess.run(["git", "push", "-u", "origin", branch], check=True)
    subprocess.run(["git", "push", "origin", tag], check=True)

    exists = subprocess.run(
        ["gh", "release", "view", tag],
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
    ).returncode == 0

    if exists:
        subprocess.run(
            ["gh", "release", "upload", tag, str(apk_path), "--clobber"],
            check=True,
        )
        subprocess.run(
            ["gh", "release", "edit", tag, "--title", f"碳蛋脂 CPF {tag}", "--notes", notes],
            check=True,
        )
    else:
        subprocess.run(
            [
                "gh",
                "release",
                "create",
                tag,
                str(apk_path),
                "--title",
                f"碳蛋脂 CPF {tag}",
                "--notes",
                notes,
            ],
            check=True,
        )


def release(version: str, publish_github: bool) -> None:
    if not re.fullmatch(r"(0|[1-9]\d{0,3})\.(0|[1-9]\d{0,2})\.(0|[1-9]\d{0,2})", version, re.ASCII):
        sys.exit("请使用 主版.次版.修订，例如 0.1.1。")
    tag = "v" + version
    path = Path("VERSION")
    old = path.read_text()
    parts = tuple(map(int, version.split(".")))
    code = parts[0] * 1_000_000 + parts[1] * 1_000 + parts[2]
    if parts < tuple(map(int, old.strip().split("."))) or not 1 <= code <= 2_100_000_000:
        sys.exit("版本号须递增，且在 Android 支持的范围内。")
    if git("status", "--porcelain", "--", ".", ":(exclude)release/"):
        sys.exit("请先提交要发布的源码（含 CHANGELOG.md），标签将指向该版本的完整代码。")

    tagged = bool(git("tag", "--list", tag))
    if tagged and (git("rev-list", "-1", tag) != git("rev-parse", "HEAD") or version != old.strip()):
        sys.exit("这个版本的标签已指向其他内容，请使用新版本号。")

    prev_tag = previous_tag_before(tag)
    try:
        path.write_text(version + "\n")
        subprocess.run(["just", "test", "build"], check=True)
        notes = collect_commit_notes(prev_tag, "HEAD")
        subprocess.run(
            ["gh", "release", "view", tag],
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
        )
        if version != old.strip():
            git("commit", "--only", "-m", f"release: {tag}", "--", "VERSION")
    except BaseException:
        path.write_text(old)
        raise

    if not tagged:
        git("tag", "-a", tag, "-m", tag)

    apk_path = Path("release") / f"CPF-{version}-arm64-v8a.apk"
    if not notes:
        notes = collect_commit_notes(prev_tag, tag)
    print(f"已准备发布 {tag} -> {apk_path}\n变更提交记录：\n{notes}")

    if publish_github:
        publish_github_release(version, tag, apk_path, notes)


def main() -> None:
    parser = argparse.ArgumentParser(description="统一构建、打标并可选上传 GitHub Release")
    parser.add_argument("version", help="语义化版本号，如 0.1.1")
    parser.add_argument(
        "--github",
        "-g",
        action="store_true",
        help="推送分支与标签，并使用 gh CLI 将 release APK 与区间 Git 提交记录发布到 GitHub Release",
    )
    args = parser.parse_args()
    release(args.version, args.github)


if __name__ == "__main__":
    main()
