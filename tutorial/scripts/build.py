from __future__ import annotations

import argparse
import html
import re
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "scripts" / "vendor"))

import mistune

CHAPTER_DIR = ROOT / "chapters"
BUILD_DIR = ROOT / "build"
OUTPUT_STEM = "用户管理系统教程"
EXPECTED_CHAPTERS = 20

CSS = r"""
:root{--bg:#f8fafc;--paper:#fff;--text:#1f2937;--muted:#64748b;--line:#e2e8f0;--blue:#2563eb;--blue-soft:#eff6ff;--code:#0f172a;--code-text:#e2e8f0;--warning:#b45309;--warning-bg:#fffbeb;--tip:#047857;--tip-bg:#ecfdf5}
*{box-sizing:border-box}html{scroll-behavior:smooth}body{margin:0;background:var(--bg);color:var(--text);font-family:"Microsoft YaHei","PingFang SC","Noto Sans CJK SC",sans-serif;line-height:1.85;font-size:16px}
.layout{display:grid;grid-template-columns:300px minmax(0,1fr);min-height:100vh}.sidebar{position:sticky;top:0;height:100vh;overflow:auto;background:#0f172a;color:#cbd5e1;padding:24px 18px;border-right:1px solid #1e293b}.brand{font-size:20px;font-weight:700;color:#fff;margin:0 8px 18px}.brand small{display:block;font-size:12px;font-weight:400;color:#94a3b8;margin-top:4px}.toc{list-style:none;padding:0;margin:0}.toc li{margin:3px 0}.toc a{display:block;color:#cbd5e1;text-decoration:none;padding:6px 9px;border-radius:7px;font-size:13px;line-height:1.5}.toc a:hover{background:#1e293b;color:#fff}.toc .level-1>a{font-weight:700;color:#fff;margin-top:12px}.toc .level-2>a{padding-left:18px}.toc .level-3>a{padding-left:30px;color:#94a3b8;font-size:12px}
.main{min-width:0}.paper{max-width:1080px;margin:32px auto;background:var(--paper);padding:56px 72px;box-shadow:0 12px 40px rgba(15,23,42,.08);border-radius:14px}.chapter{scroll-margin-top:24px}.chapter+.chapter{margin-top:72px;padding-top:56px;border-top:1px solid var(--line)}
h1,h2,h3,h4{line-height:1.35;color:#0f172a;scroll-margin-top:24px}h1{font-size:32px;margin:0 0 24px;padding-bottom:16px;border-bottom:3px solid var(--blue)}h2{font-size:25px;margin:44px 0 18px;padding-left:12px;border-left:5px solid var(--blue)}h3{font-size:20px;margin:30px 0 14px}h4{font-size:17px;margin:24px 0 10px}p{margin:12px 0}a{color:var(--blue);text-decoration:none}a:hover{text-decoration:underline}strong{color:#0f172a}blockquote{margin:20px 0;padding:14px 18px;background:var(--blue-soft);border-left:5px solid var(--blue);border-radius:0 9px 9px 0;color:#1e3a8a}blockquote p{margin:4px 0}
code{font-family:Consolas,"Cascadia Code",monospace;background:#f1f5f9;color:#0f172a;padding:2px 6px;border-radius:5px;font-size:.92em}pre{position:relative;margin:20px 0;padding:20px 22px;background:var(--code);color:var(--code-text);border-radius:11px;overflow:auto;line-height:1.65;box-shadow:inset 0 0 0 1px #1e293b}pre code{background:none;color:inherit;padding:0;font-size:14px;white-space:pre}table{width:100%;border-collapse:collapse;margin:20px 0;font-size:14px;display:block;overflow:auto}th,td{border:1px solid var(--line);padding:10px 12px;text-align:left;vertical-align:top}th{background:#f1f5f9;color:#0f172a;font-weight:700}tr:nth-child(even) td{background:#fafafa}ul,ol{padding-left:24px}li{margin:5px 0}img{max-width:100%;height:auto;display:block;margin:22px auto;border:1px solid var(--line);border-radius:10px;box-shadow:0 8px 22px rgba(15,23,42,.08)}figure{margin:26px 0}figure img{margin:0 auto}figcaption{text-align:center;color:var(--muted);font-size:13px;margin-top:10px}.meta{color:var(--muted);font-size:13.5px;padding-bottom:22px;border-bottom:1px solid var(--line);margin-bottom:34px}.footer-note{margin-top:60px;color:var(--muted);font-size:13px;text-align:center}hr{border:0;border-top:1px solid var(--line);margin:36px 0}.callout{margin:20px 0;padding:14px 18px;border-radius:9px;background:var(--warning-bg);border:1px solid #fcd34d;color:#78350f}.callout.tip{background:var(--tip-bg);border-color:#6ee7b7;color:#064e3b}.callout strong{color:inherit}.chapter-summary{margin-top:36px;padding:18px 20px;background:#f8fafc;border:1px solid var(--line);border-radius:10px}.chapter-summary h3{margin-top:0}.next{margin-top:20px;color:var(--muted);font-size:14px}
@media screen and (max-width:980px){.layout{display:block}.sidebar{position:relative;height:auto;max-height:280px}.paper{margin:16px;padding:32px 24px;border-radius:0;min-width:0;overflow-x:hidden}h1{font-size:27px}h2{font-size:22px}pre,table{max-width:100%}p,li,td,th{overflow-wrap:anywhere}}
@media print{@page{size:A4;margin:16mm 14mm 18mm}body{background:#fff;color:#000;font-size:10.5pt;line-height:1.65}.layout{display:block}.sidebar{display:none}.paper{max-width:none;margin:0;padding:0;box-shadow:none;border-radius:0}.chapter{page-break-before:always}.chapter:first-of-type{page-break-before:auto}.chapter+.chapter{margin-top:0;padding-top:0;border-top:0}h1{font-size:22pt;border-bottom:2px solid #2563eb}h2{font-size:16pt;margin-top:24pt}h3{font-size:13pt}h4{font-size:11.5pt}pre,table,figure,img,blockquote,.callout,.chapter-summary{page-break-inside:avoid}img{max-height:235mm;object-fit:contain}pre{white-space:pre-wrap;overflow:visible;background:#f8fafc;color:#0f172a;border:1px solid #cbd5e1;box-shadow:none}pre code{white-space:pre-wrap;font-size:8.5pt}code{font-size:9pt}table{font-size:9pt;display:table;overflow:visible;table-layout:fixed}th,td{padding:6px 7px;word-break:break-word}a{color:#000;text-decoration:none}.next{page-break-after:avoid}}
"""


def slugify(text: str) -> str:
    text = re.sub(r"<[^>]+>", "", text)
    text = html.unescape(text).strip().lower()
    text = re.sub(r"[^\w\u4e00-\u9fff]+", "-", text)
    return text.strip("-") or "section"


def add_heading_ids(fragment: str) -> tuple[str, list[dict]]:
    headings: list[dict] = []
    used: dict[str, int] = {}

    def replace(match: re.Match[str]) -> str:
        level = int(match.group(1))
        inner = match.group(2)
        base = slugify(inner)
        count = used.get(base, 0)
        used[base] = count + 1
        heading_id = base if count == 0 else f"{base}-{count + 1}"
        plain = html.unescape(re.sub(r"<[^>]+>", "", inner)).strip()
        headings.append({"level": level, "text": plain, "id": heading_id})
        return f'<h{level} id="{heading_id}">{inner}</h{level}>'

    fragment = re.sub(r"<h([1-6])>(.*?)</h\1>", replace, fragment, flags=re.S)
    return fragment, headings


def wrap_images(fragment: str) -> str:
    def replace(match: re.Match[str]) -> str:
        attrs = match.group(1)
        src = re.search(r'src="([^"]+)"', attrs)
        alt = re.search(r'alt="([^"]*)"', attrs)
        if not src:
            return match.group(0)
        caption = html.unescape(alt.group(1)) if alt and alt.group(1) else "教程配图"
        return f'<figure><img {attrs}><figcaption>{html.escape(caption)}</figcaption></figure>'

    return re.sub(r"<img\s+([^>]*)/?>", replace, fragment)


def render_chapters(paths: list[Path]) -> tuple[str, str, list[dict]]:
    markdown = mistune.create_markdown(
        renderer="html",
        plugins=["table", "strikethrough", "task_lists", "url"],
    )
    merged: list[str] = []
    sections: list[str] = []
    toc: list[dict] = []

    for index, path in enumerate(paths, 1):
        text = path.read_text(encoding="utf-8").strip()
        merged.append(text)
        fragment = markdown(text)
        fragment, headings = add_heading_ids(fragment)
        fragment = wrap_images(fragment)
        chapter_id = f"chapter-{index:02d}"
        sections.append(f'<section class="chapter" id="{chapter_id}">{fragment}</section>')
        for heading in headings:
            if heading["level"] <= 2:
                toc.append({**heading, "chapter": index})

    return "\n\n---\n\n".join(merged), "\n".join(sections), toc


def build_toc(items: list[dict]) -> str:
    parts = ['<ul class="toc">']
    for item in items:
        level = min(item["level"], 3)
        parts.append(
            f'<li class="level-{level}"><a href="#{item["id"]}">{html.escape(item["text"])}</a></li>'
        )
    parts.append("</ul>")
    return "".join(parts)


def validate(paths: list[Path], merged: str, build_dir: Path) -> list[str]:
    errors: list[str] = []
    if len(paths) != EXPECTED_CHAPTERS:
        errors.append(f"章节数量应为 {EXPECTED_CHAPTERS}，实际为 {len(paths)}")

    placeholders = re.findall(r"TODO|TBD|待补充|截图：|表情包", merged)
    if placeholders:
        errors.append(f"存在未完成占位：{sorted(set(placeholders))}")

    for image in re.findall(r"!\[[^\]]*\]\(([^)]+)\)", merged):
        if image.startswith(("http://", "https://", "data:")):
            continue
        image_path = (build_dir / image.split("#", 1)[0]).resolve()
        if not image_path.exists():
            errors.append(f"图片不存在：{image}")

    for path in paths:
        if not re.search(r"^#\s+", path.read_text(encoding="utf-8"), flags=re.M):
            errors.append(f"章节缺少一级标题：{path.name}")
    return errors


def make_html(title: str, toc_html: str, content_html: str, minutes: int) -> str:
    return f"""<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{html.escape(title)}</title>
<style>{CSS}</style>
</head>
<body>
<div class="layout">
<aside class="sidebar">
  <div class="brand">用户管理系统<small>Spring Boot 4 + Vue 3 全栈实战</small></div>
  {toc_html}
</aside>
<main class="main">
  <article class="paper">
  <div class="meta">2026-11-25 整理 · Spring Boot 4 + Vue 3 · 零基础友好 · 预计阅读 {minutes} 分钟</div>
  {content_html}
  <div class="footer-note">本文由教程作者整理 · 转载请注明出处</div>
  </article>
</main>
</div>
</body>
</html>
"""


def export_pdf(html_path: Path, pdf_path: Path) -> None:
    chrome = Path("C:/Program Files/Google/Chrome/Application/chrome.exe")
    if not chrome.exists():
        chrome = Path("C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe")
    if not chrome.exists():
        raise FileNotFoundError("未找到 Chrome 或 Edge，无法导出 PDF")

    profile = Path(tempfile.mkdtemp(prefix="user-info-tutorial-chrome-"))
    command = [
        str(chrome),
        "--headless=new",
        "--disable-gpu",
        "--no-sandbox",
        "--no-pdf-header-footer",
        "--virtual-time-budget=8000",
        f"--user-data-dir={profile}",
        f"--print-to-pdf={pdf_path}",
        html_path.as_uri(),
    ]
    result = subprocess.run(command, capture_output=True, text=True, timeout=180)
    if result.returncode != 0 or not pdf_path.exists():
        raise RuntimeError(f"PDF 导出失败：{result.stderr or result.stdout}")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--no-pdf", action="store_true")
    args = parser.parse_args()

    paths = sorted(CHAPTER_DIR.glob("[0-9][0-9]-*.md"))
    if not paths:
        print("未找到章节文件")
        return 1

    BUILD_DIR.mkdir(parents=True, exist_ok=True)
    merged, content_html, toc = render_chapters(paths)
    errors = validate(paths, merged, BUILD_DIR)
    if errors:
        print("构建前检查失败：")
        for error in errors:
            print(f"- {error}")
        return 1

    markdown_path = BUILD_DIR / f"{OUTPUT_STEM}.md"
    html_path = BUILD_DIR / f"{OUTPUT_STEM}.html"
    pdf_path = BUILD_DIR / f"{OUTPUT_STEM}.pdf"

    markdown_path.write_text(merged, encoding="utf-8")
    minutes = max(1, len(re.sub(r"\s+", "", merged)) // 400)
    html_path.write_text(
        make_html(f"{OUTPUT_STEM}（2026 版）", build_toc(toc), content_html, minutes),
        encoding="utf-8",
    )

    if not args.no_pdf:
        export_pdf(html_path, pdf_path)

    print(f"章节：{len(paths)}")
    print(f"Markdown：{markdown_path}")
    print(f"HTML：{html_path}")
    if not args.no_pdf:
        print(f"PDF：{pdf_path}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
