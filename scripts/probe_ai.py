#!/usr/bin/env python3
"""Explicit, synthetic-only AI diagnostics. Never print credentials, URLs or response bodies."""
import argparse
import base64
import io
import json
import re
import shlex
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

def config():
    values = {}
    for line in (Path(__file__).resolve().parent.parent / ".env").read_text().splitlines():
        match = re.match(r"^\s*(?:export\s+)?(endpoint|key)\s*=\s*(.*)$", line)
        if match:
            parts = shlex.split(match[2], comments=True)
            if parts:
                values[match[1]] = parts[0]
    endpoint = values["endpoint"].rstrip("/")
    parsed = urllib.parse.urlsplit(endpoint)
    if parsed.scheme != "https" or not parsed.hostname or parsed.username or parsed.query or parsed.fragment:
        raise ValueError("invalid endpoint")
    return endpoint, values["key"]

class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None

def run(args):
    endpoint, token = config()
    opener = urllib.request.build_opener(NoRedirect)
    headers = {"Authorization": "Bearer " + token, "Content-Type": "application/json"}
    if args.list_models:
        with opener.open(urllib.request.Request(endpoint + "/models", headers=headers), timeout=30) as response:
            data = json.load(response)
        names = sorted({item["id"] for item in data.get("data", []) if isinstance(item.get("id"), str)})
        shown = [name for name in names if not args.filter or args.filter.casefold() in name.casefold()]
        print(json.dumps({"count": len(names), "matches": shown[:30]}, ensure_ascii=False))
        return
    if not args.model:
        raise ValueError("model required")
    responses = args.protocol == "responses"
    prompt = "请从一数到二十，用中文数字，逗号分隔。"
    parts = [{"type": "input_text" if responses else "text", "text": prompt}]
    expected = None
    if args.mode == "image":
        from PIL import Image, ImageDraw, ImageFont
        expected = str(1000 + time.time_ns() % 9000)
        photo = Image.new("RGB", (512, 384), "white")
        draw = ImageDraw.Draw(photo)
        font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 110)
        draw.text((256, 192), expected, font=font, anchor="mm", fill="black")
        output = io.BytesIO()
        photo.save(output, "JPEG", quality=82)
        url = "data:image/jpeg;base64," + base64.b64encode(output.getvalue()).decode()
        parts[0]["text"] = "请只回复图片中的四位数字。"
        parts.append({"type": "input_image", "image_url": url} if responses else {"type": "image_url", "image_url": {"url": url}})
    body = {"model": args.model, "stream": True}
    if responses:
        body.update(store=False, instructions="合成连接测试，不读取用户数据。", reasoning={"summary": "auto"},
                    input=[{"role": "user", "content": parts}])
    else:
        body.update(stream_options={"include_usage": True}, messages=[{"role": "user", "content": parts}])
    if args.mode == "tool":
        parts[0]["text"] = '请调用 guide，query 为 test。'
        definition = {"name": "guide", "description": "只读合成测试",
                      "parameters": {"type": "object", "properties": {"query": {"type": "string"}}, "required": ["query"], "additionalProperties": False}}
        body["tools"] = [{"type": "function", **definition}] if responses else [{"type": "function", "function": definition}]
    started = time.monotonic()
    first_text = first_summary = None
    chunks = 0
    text = ""
    usage = None
    complete = False
    tool_calls = 0
    request = urllib.request.Request(endpoint + ("/responses" if responses else "/chat/completions"),
                                     data=json.dumps(body, ensure_ascii=False).encode(), headers=headers)
    with opener.open(request, timeout=90) as response:
        headers_ms = round((time.monotonic() - started) * 1000)
        is_sse = "text/event-stream" in response.headers.get("Content-Type", "")
        def accept(event):
            nonlocal first_text, first_summary, chunks, text, usage, complete, tool_calls
            now = round((time.monotonic() - started) * 1000)
            delta = ""
            kind = event.get("type", "")
            if responses:
                if kind == "response.output_text.delta":
                    delta = event.get("delta", "")
                elif kind == "response.reasoning_summary_text.delta" and event.get("delta"):
                    first_summary = first_summary if first_summary is not None else now
                elif kind == "response.output_item.done" and event.get("item", {}).get("type") == "function_call":
                    tool_calls += 1
                elif kind == "response.completed":
                    complete = True
                    usage = event.get("response", {}).get("usage")
            else:
                for choice in event.get("choices", []):
                    delta += (choice.get("delta") or {}).get("content") or ""
                    if choice.get("finish_reason") in ("stop", "tool_calls"):
                        complete = True
                    tool_calls += len((choice.get("delta") or {}).get("tool_calls") or [])
                usage = event.get("usage") or usage
            if delta:
                first_text = first_text if first_text is not None else now
                chunks += 1
                text += delta
        if is_sse:
            payload = []
            for raw in response:
                line = raw.decode("utf-8").rstrip("\r\n")
                if not line and payload:
                    packed = "\n".join(payload)
                    payload = []
                    if packed == "[DONE]":
                        break
                    accept(json.loads(packed))
                elif line.startswith("data:"):
                    payload.append(line[5:].lstrip())
        else:
            event = json.load(response)
            complete = event.get("status") == "completed" or bool(event.get("choices"))
            usage = event.get("usage")
    safe_usage = {k: v for k, v in (usage or {}).items() if k in ("input_tokens", "output_tokens", "total_tokens", "prompt_tokens", "completion_tokens") and isinstance(v, int)}
    print(json.dumps({"model": args.model, "protocol": args.protocol, "mode": args.mode,
                      "sse": is_sse, "headers_ms": headers_ms, "summary_ms": first_summary, "first_text_ms": first_text,
                      "total_ms": round((time.monotonic() - started) * 1000), "text_chunks": chunks, "tool_events": tool_calls,
                      "complete": complete, "image_correct": expected in text if expected else None, "usage": safe_usage}, ensure_ascii=False))

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--live", action="store_true", required=True)
    parser.add_argument("--list-models", action="store_true")
    parser.add_argument("--filter", default="")
    parser.add_argument("--model")
    parser.add_argument("--protocol", choices=["responses", "chat"], default="responses")
    parser.add_argument("--mode", choices=["text", "image", "tool"], default="text")
    args = parser.parse_args()
    try:
        run(args)
    except urllib.error.HTTPError as error:
        # No body, URL or exception message: any of those can contain credentials.
        print(json.dumps({"error": "HTTP", "status": error.code}))
        raise SystemExit(1)
    except urllib.error.URLError as error:
        print(json.dumps({"error": "connection", "cause": type(error.reason).__name__, "code": getattr(error.reason, "errno", None)}))
        raise SystemExit(1)
    except Exception as error:
        print(json.dumps({"error": type(error).__name__}))
        raise SystemExit(1)
