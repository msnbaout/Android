"""教学后端：设备查询与拍照巡检的复习用服务。

路由：
  GET /health                                              -> {"status": "ok"}
  GET /api/tasks?room=A203                                 -> {"room": "A203", "tasks": [8 项]}
  GET /api/tasks?room=A204                                 -> {"room": "A204", "tasks": [2 项]}
  GET /api/tasks?room=A203&scenario=empty                  -> 空数组
  GET /api/tasks?room=A203&scenario=error                  -> HTTP 500

设备状态由本服务统一给出；App 端用 Room 里已有的记录把设备行显示成「已完成」。
启动： python server.py            默认监听 127.0.0.1:8765
  模拟器里的 10.0.2.2 指向宿主机的 127.0.0.1；真机调试时用 --bind 0.0.0.0 并在防火墙放行 8765。
"""
import argparse
import json
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlsplit

DEVICES = [
    ("实验台电源", "配电"),
    ("通风设备", "通风"),
    ("消防应急照明", "消防"),
    ("实验室温湿度传感器", "环境监测"),
    ("东侧实验台多功能供电控制设备及安全保护模块", "配电"),
    ("门窗状态传感器", "安防"),
    ("网络交换机", "网络"),
    ("灭火器", "消防"),
]


def build_tasks(room: str) -> list:
    # A203 登记 8 台设备，A204 登记 2 台；状态按序号给出：每 3 台有 1 台为已完成
    count = 8 if room == "A203" else 2
    tasks = []
    for index in range(count):
        name, category = DEVICES[index]
        tasks.append({
            "id": f"{room}-T{index + 1:03d}",
            "deviceName": name,
            "category": category,
            "location": f"{room} 第{index + 1}巡检点",
            "status": "已完成" if index % 3 == 0 else "待巡检",
        })
    return tasks


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        url = urlsplit(self.path)
        args = {k: v[0] for k, v in parse_qs(url.query).items()}
        room = args.get("room", "A203")
        scenario = args.get("scenario", "normal")
        status = 200
        if url.path == "/health":
            data = {"status": "ok"}
        elif url.path != "/api/tasks":
            status, data = 404, {"error": "not found"}
        elif room not in ("A203", "A204"):
            status, data = 400, {"error": "unknown room"}
        elif scenario == "error":
            status, data = 500, {"error": "教学用服务器错误，请重试"}
        elif scenario == "empty":
            data = {"room": room, "tasks": []}
        else:
            data = {"room": room, "tasks": build_tasks(room)}
        body = json.dumps(data, ensure_ascii=False).encode("utf-8")
        try:
            self.send_response(status)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
            result = "sent"
        except (BrokenPipeError, ConnectionResetError, ConnectionAbortedError):
            result = "client_disconnected"
        print(json.dumps(dict(time=datetime.now(timezone.utc).isoformat(), path=url.path,
                              room=room, scenario=scenario, status=status, result=result),
                         ensure_ascii=False), flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--port", type=int, default=8765)
    parser.add_argument("--bind", default="127.0.0.1")
    options = parser.parse_args()
    print(f"Teaching server http://{options.bind}:{options.port}", flush=True)
    print("  /api/tasks?room=A203  -> 8 台设备    /api/tasks?room=A204 -> 2 台", flush=True)
    ThreadingHTTPServer((options.bind, options.port), Handler).serve_forever()
