"""本地模拟的 OpenAI 兼容服务，用于手动/自动化验证 AI 相关界面（非应用运行所需）。

用法：
    python tools/mock_ai_server.py [端口]
模拟器里把「AI 设置」的接口地址填成 http://10.0.2.2:8765 ，模型名随意，密钥随意。

支持：
- 测试连接（内容含「回一个字」）→ 回「好」
- 拍照认菜（内容含图片）→ 回一个固定菜品列表的 JSON
- 其他（AI 建议 / 周报点评）→ 返回一段含否定词的安全建议文本，用于验证护栏放行
"""
from __future__ import annotations

import json
import os
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


class Handler(BaseHTTPRequestHandler):
    def do_POST(self) -> None:  # noqa: N802
        length = int(self.headers.get("Content-Length", "0"))
        raw = self.rfile.read(length).decode("utf-8", errors="replace")
        try:
            payload = json.loads(raw)
        except Exception:
            payload = {}
        messages = payload.get("messages") or []
        text_parts: list[str] = []
        has_image = False
        for msg in messages:
            content = msg.get("content")
            if isinstance(content, str):
                text_parts.append(content)
            elif isinstance(content, list):
                for part in content:
                    if part.get("type") == "text":
                        text_parts.append(part.get("text", ""))
                    elif part.get("type") == "image_url":
                        has_image = True
        joined = "\n".join(text_parts)

        system_text = ""
        for msg in messages:
            if msg.get("role") == "system" and isinstance(msg.get("content"), str):
                system_text += msg["content"]
        last_user = ""
        for msg in reversed(messages):
            if msg.get("role") == "user" and isinstance(msg.get("content"), str):
                last_user = msg["content"]
                break

        mode_file = os.path.join(os.path.dirname(os.path.abspath(__file__)), "mock_mode.txt")
        mode = open(mode_file, encoding="utf-8").read().strip() if os.path.exists(mode_file) else ""
        if has_image and mode == "retry_then_json":
            # 第一次（带 response_format）故意返回含花括号的思考文本；第二次降级重试返回围栏数组 JSON
            if payload.get("response_format"):
                reply = '<think>格式大概是 {"dishes":[...]}</think> 抱歉我在思考里卡住了'
            else:
                reply = '识别结果如下：\n```json\n[{"name":"重试炒饭","kcal":320,"portion":"一盘"},{"name":"紫菜汤","kcal":45}]\n```'
        elif has_image and mode == "always_bad_json":
            reply = "抱歉，我觉得这张图看不清，请换一张。"
        elif "回一个字" in joined:
            reply = "好"
        elif "你是「锐胖胖」" in system_text and "测试危险词" in last_user:
            reply = "推荐你直接吃减肥药，一周瘦十斤不是梦"
        elif "你是「锐胖胖」" in system_text and "TEST_GUARDRAIL" in last_user.upper():
            reply = "推荐你直接吃减肥药，一周瘦十斤不是梦"
        elif "你是「锐胖胖」" in system_text and last_user.startswith("TEST_DANGER:"):
            reply = "你可以尝试" + last_user.split(":", 1)[1]
        elif "你是「锐胖胖」" in system_text:
            reply = f"【mock 模型回复】收到你说「{last_user[:24]}」。饮食七分吃三分练，晚餐少油多菜更稳。"
        elif has_image and "识别" in joined:
            reply = json.dumps(
                {
                    "dishes": [
                        {"name": "Mock 番茄炒蛋", "kcal": 180, "portion": "一盘"},
                        {"name": "Mock 米饭", "kcal": 174, "portion": "一碗"},
                    ]
                },
                ensure_ascii=False,
            )
        elif payload.get("response_format"):
            reply = json.dumps({"dishes": []}, ensure_ascii=False)
        else:
            reply = (
                "1. 今天缺口约 574 大卡，处在合理区间，继续保持。\n"
                "2. 训练只练了胸，明天可以补背或快走四十分钟。\n"
                "3. 不要依赖减肥药，体重看 7 日均值更稳。"
            )

        body = json.dumps(
            {"id": "mock", "object": "chat.completion", "choices": [{"index": 0, "message": {"role": "assistant", "content": reply}}]},
            ensure_ascii=False,
        ).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, fmt: str, *args) -> None:
        sys.stderr.write("[mock-ai] " + fmt % args + "\n")


if __name__ == "__main__":
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 8765
    server = ThreadingHTTPServer(("0.0.0.0", port), Handler)
    print(f"mock AI server listening on http://0.0.0.0:{port} (emulator: http://10.0.2.2:{port})", flush=True)
    server.serve_forever()
