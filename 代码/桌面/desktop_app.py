# -*- coding: utf-8 -*-
"""Q2 桌面 exe 壳：pywebview 套 Spring Boot Web 应用（四端同构的桌面端）。"""
import urllib.request
import webview

URL = "http://127.0.0.1:8081"
TITLE = "Q2 乡镇负责人计提测算 · 桌面端"


def is_alive():
    try:
        with urllib.request.urlopen(URL + "/api/health", timeout=2) as r:
            return r.status == 200
    except Exception:
        return False


if is_alive():
    webview.create_window(TITLE, URL, width=1280, height=820, min_size=(900, 600))
else:
    html = """<!doctype html><html lang="zh-CN"><meta charset="utf-8">
    <title>Q2 计提测算系统</title>
    <body style="font-family:Microsoft YaHei;padding:40px;background:#f5f3fa;color:#1f2937">
    <h2>本地业务服务尚未启动</h2>
    <p>请执行 <code>java -jar D:\\ContestSubmit\\Q2\\代码\\后端\\target\\commission-system-1.0.0.jar</code> 启动服务，然后关闭本窗口并重新打开。</p>
    <p>服务地址：http://127.0.0.1:8081</p>
    </body></html>"""
    webview.create_window(TITLE, html=html, width=760, height=360)
webview.start()
