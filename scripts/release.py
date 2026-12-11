"""Build and verify a CPF release, then optionally publish it to GitHub."""
import argparse
import hashlib
import json
import re
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
VERSION_FILE = ROOT / "VERSION"
# Keep updates installable over the published Android application.
SIGNER_SHA256 = "e561d7e273a4548eacd184e80aef8e34318306f66da40896185c24ba54f332e2"


def output(*args: str) -> str:
    return subprocess.check_output(args, cwd=ROOT, text=True).strip()


def run(*args: str) -> None:
    subprocess.run(args, cwd=ROOT, check=True)


def version_code(version: str) -> int:
    if not re.fullmatch(r"(0|[1-9]\d{0,3})\.(0|[1-9]\d{0,2})\.(0|[1-9]\d{0,2})", version, re.ASCII):
        sys.exit("版本号须为主版.次版.修订，例如 0.2.2")
    major, minor, patch = map(int, version.split("."))
    code = major * 1_000_000 + minor * 1_000 + patch
    if not 1 <= code <= 2_100_000_000:
        sys.exit("版本号超出 Android 支持范围")
    return code


def apk_path(version: str) -> Path:
    return ROOT / "release" / f"CPF-{version}-arm64-v8a.apk"


def verify_apk(version: str) -> str:
    apk = apk_path(version)
    certs = output("apksigner", "verify", "--print-certs", str(apk))
    if f"certificate SHA-256 digest: {SIGNER_SHA256}" not in certs:
        sys.exit("签名与已发布版本不同，现有用户将无法覆盖安装")
    badging = output("aapt", "dump", "badging", str(apk))
    expected = f"package: name='com.cpflogger.app' versionCode='{version_code(version)}' versionName='{version}'"
    if not badging.startswith(expected) or "launchable-activity: name='com.cpflogger.app.MainActivity'" not in badging:
        sys.exit("APK 包名、版本或启动入口与发布信息不符")
    digest = hashlib.sha256(apk.read_bytes()).hexdigest()
    print(f"{apk.name}  SHA-256 {digest}", flush=True)
    return "sha256:" + digest


def changelog_entry(tag: str) -> str:
    content = (ROOT / "CHANGELOG.md").read_text()
    section = re.search(rf"^## {re.escape(tag)}(?=\s|$)[^\n]*\n([\s\S]*?)(?=^## |\Z)", content, re.M)
    if not section or not section[1].strip().removesuffix("---").strip():
        sys.exit(f"请先在 CHANGELOG.md 中填写 {tag} 的更新内容")
    return section[1].strip().removesuffix("---").rstrip()


def release_info(tag: str) -> dict | None:
    result = subprocess.run(["gh", "release", "view", tag, "--json", "tagName,assets,url,isDraft"],
                            cwd=ROOT, text=True, capture_output=True)
    if result.returncode == 0:
        return json.loads(result.stdout)
    if "release not found" in result.stderr.lower() or "http 404" in result.stderr.lower():
        return None
    sys.exit(result.stderr.strip() or "无法查询 GitHub Release")


def verify_asset(info: dict, apk: Path, digest: str) -> None:
    asset = next((asset for asset in info["assets"] if asset["name"] == apk.name), None)
    if not asset or asset["size"] != apk.stat().st_size or asset.get("digest") != digest:
        sys.exit("远端附件与本地 APK 的大小或 SHA-256 不符")
    print(info["url"], flush=True)


def publish(version: str, notes: str, digest: str) -> None:
    tag = "v" + version
    apk = apk_path(version)
    branch = output("git", "symbolic-ref", "--short", "HEAD")
    run("git", "push", "--atomic", "origin", f"HEAD:refs/heads/{branch}", f"refs/tags/{tag}")
    info = release_info(tag)
    if info is None:
        previous = subprocess.run(["git", "rev-parse", "-q", "--verify", f"refs/tags/{tag}"],
                                  cwd=ROOT, text=True, capture_output=True)
        if previous.returncode == 0:
            sys.exit("该版本标签已推送但 Release 不存在。请检查网络与权限后重试，标签不会被覆盖。")
        with tempfile.TemporaryDirectory() as directory:
            body = Path(directory) / "notes.md"
            body.write_text(notes)
            run("gh", "release", "create", tag, str(apk), "--verify-tag", "--title", f"碳蛋脂 CPF {tag}",
                "--notes-file", str(body))
    elif not any(asset["name"] == apk.name for asset in info["assets"]):
        run("gh", "release", "upload", tag, str(apk))
    info = release_info(tag)
    if not info or info["isDraft"]:
        sys.exit("GitHub Release 尚未公开")
    verify_asset(info, apk, digest)


def release(version: str, github: bool) -> None:
    old = VERSION_FILE.read_text()
    tag = "v" + version
    if version_code(version) < version_code(old.strip()):
        sys.exit("版本号低于当前 VERSION")
    if output("git", "status", "--porcelain"):
        sys.exit("请先提交源码、CHANGELOG.md 和文档，再发布")
    notes = changelog_entry(tag)
    tagged = bool(output("git", "tag", "--list", tag))
    if tagged and (output("git", "rev-parse", f"{tag}^{{commit}}") != output("git", "rev-parse", "HEAD")
                   or version != old.strip()):
        sys.exit("现有标签与当前源码或 VERSION 不符")
    if github:
        run("gh", "auth", "status")
        output("git", "symbolic-ref", "--short", "HEAD")
        repo_url = output("gh", "repo", "view", "--json", "url", "--jq", ".url")
        notes += f"\n\n[完整更新记录]({repo_url}/blob/{tag}/CHANGELOG.md)\n"
    if not tagged or not apk_path(version).is_file():
        try:
            VERSION_FILE.write_text(version + "\n")
            run("just", "check")
            digest = verify_apk(version)
            if old.strip() != version:
                run("git", "commit", "--only", "-m", f"release: {tag}", "--", "VERSION")
        except BaseException:
            VERSION_FILE.write_text(old)
            raise
    else:
        digest = verify_apk(version)
    if not tagged:
        run("git", "tag", "-a", tag, "-m", tag)
    if github:
        publish(version, notes, digest)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("version", nargs="?", default=VERSION_FILE.read_text().strip())
    modes = parser.add_mutually_exclusive_group()
    modes.add_argument("--github", "-g", action="store_true", help="推送分支与标签，发布并核对远端附件")
    modes.add_argument("--verify", action="store_true", help="检查本地 APK 版本、启动入口和签名")
    modes.add_argument("--verify-github", action="store_true", help="核对 GitHub Release 附件与本地 APK")
    args = parser.parse_args()
    version_code(args.version)
    if args.verify or args.verify_github:
        digest = verify_apk(args.version)
        if args.verify_github:
            info = release_info("v" + args.version)
            if not info or info["isDraft"]:
                sys.exit("未找到已发布的 GitHub Release")
            verify_asset(info, apk_path(args.version), digest)
    else:
        release(args.version, args.github)


if __name__ == "__main__":
    main()
