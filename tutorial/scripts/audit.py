from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CHAPTER_DIR = ROOT / "chapters"
BUILD_DIR = ROOT / "build"
REQUIRED_SECTIONS = ["本章学什么", "原理解析", "学习技巧", "反问", "扩展任务", "本节小结"]
FORBIDDEN_WORDS = ["首先", "其次", "综上所述", "值得注意的是", "本文将介绍", "让我们一起来", "希望本文", "您"]
EMOJI = re.compile("[\U0001F300-\U0001FAFF\u2600-\u27BF]")


def main() -> int:
    paths = sorted(CHAPTER_DIR.glob("[0-9][0-9]-*.md"))
    errors: list[str] = []
    warnings: list[str] = []
    total_chars = 0
    total_images = 0

    if len(paths) != 20:
        errors.append(f"章节数量应为 20，实际为 {len(paths)}")

    for path in paths:
        text = path.read_text(encoding="utf-8")
        chars = len(re.sub(r"\s+", "", text))
        total_chars += chars
        total_images += len(re.findall(r"!\[[^\]]*\]\([^)]+\)", text))
        if chars < 1800:
            errors.append(f"{path.name} 内容过短：{chars} 字符")
        for section in REQUIRED_SECTIONS:
            if section not in text:
                errors.append(f"{path.name} 缺少固定环节：{section}")
        if text.count("```") % 2:
            errors.append(f"{path.name} 代码块未闭合")
        for word in FORBIDDEN_WORDS:
            if word in text:
                warnings.append(f"{path.name} 包含 AI 腔或不自然用语：{word}")
        if EMOJI.search(text):
            errors.append(f"{path.name} 包含 emoji，当前交付要求不使用 emoji")
        if re.search(r"TODO|TBD|待补充|截图：|表情包", text):
            errors.append(f"{path.name} 包含未完成占位")

    for name in ["用户管理系统教程.md", "用户管理系统教程.html", "用户管理系统教程.pdf"]:
        path = BUILD_DIR / name
        if not path.exists() or path.stat().st_size == 0:
            errors.append(f"产物缺失或为空：{path}")
        elif name.endswith(".pdf") and not path.read_bytes().startswith(b"%PDF"):
            errors.append(f"PDF 文件头异常：{path}")

    print(f"章节数：{len(paths)}")
    print(f"正文字符数：{total_chars}")
    print(f"图片引用数：{total_images}")
    if warnings:
        print("提醒：")
        for warning in warnings:
            print(f"- {warning}")
    if errors:
        print("审计失败：")
        for error in errors:
            print(f"- {error}")
        return 1
    print("审计通过")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
