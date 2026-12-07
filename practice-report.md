# 实验七 教室设备巡检拍照与历史详情

班级：软件工程创新班　姓名：黄博东　学号：202530224033　日期：2026-12-07

本实验延续校园巡检 App，在 `room-photo-student` 分支的 `room-lab` 工程上补全四处 TODO，完成「联网查询 → 巡检表单 → 拍照/相册 → 保存 → 历史详情 → 重启后核对」的完整链路。

## 运行环境

- JDK 21，Android SDK Platform 37，Android 模拟器（720 × 1280）。
- 后端：`python backend/server.py --port 8765`，宿主机 `http://127.0.0.1:8765/health` 返回 `{"status": "ok"}`。
- 查询 A203 返回 8 台设备；本次巡检对象为「通风设备」（任务 `A203-T002`，地址 `A203 第2巡检点`）。

## 四处 TODO 的实现

- **TODO 2**（`InspectionForm.kt`，`addPhotos`）：进入函数时按 `MAX_PHOTOS - photos.size` 计算本次剩余名额 `slots`，只用 `sources.take(slots)` 参与保存；拍照与相册合计最多 3 张。
- **TODO 1**（`InspectionForm.kt`，`picker` 回调）：把每个选中 URI 包装成延迟打开的 `InputStream`（`context.contentResolver.openInputStream(uri)`），交给同一个 `addPhotos`；取消选图时 URI 列表为空，直接返回，已有照片不受影响。
- **TODO 3**（`InspectionForm.kt`，保存按钮协程）：用 `task.id`、`task.deviceName`、表单中的地址/备注/巡检员和照片文件名构造 `InspectionRecord`，照片字段用 `joinToString("\n")` 按工程约定换行分隔；`dao.insert` 返回新 ID 后调用 `onSaved(recordId)` 进入详情。
- **TODO 4**（`InspectionHistoryScreen.kt`，`InspectionDetailScreen`）：`dao.observeById(id)` 得到 `Flow<InspectionRecord?>`，用 `remember(dao, id) { ... }.collectAsState(initial = null)` 转成 Compose 状态；记录不存在时显示「未找到该巡检记录」。

## 运行结果

1. 首页查询 A203，返回 8 台设备；点开「通风设备」进入表单。
2. App 内拍照 1 张，再从相册选 2 张，计数 `3 / 3`；删除 1 张后变为 `2 / 3`，两个按钮恢复可用，补选 1 张后回到 `3 / 3`。
3. 填写备注、把地址改为 `A203 第2巡检点（东侧通风口）` 后保存：历史记录新增 1 条（3 张照片），设备列表中该任务由「待巡检」变为「已完成」。
4. 结束进程后重新打开 App，从历史记录打开同一条：设备、地址、备注、3 张照片均与保存时一致。

### 截图 A：保存前的巡检表单

![保存前的巡检表单](room-lab/docs/screenshots/exp7_form.png)

### 截图 B：重启 App 后从历史记录打开的详情

![重启后的巡检详情](room-lab/docs/screenshots/exp7_detail.png)

## 思考题

相册返回的 `content://` URI 只是系统给的一次性访问凭证，指向相册数据库中的原图，App 不能把它当文件路径长期保存。选好照片后，App 在协程里用 `ContentResolver` 打开输入流，把字节复制到私有目录 `filesDir/inspection-photos` 下，文件名用随机 UUID，这一步之后照片才真正属于 App。Room 记录里存的既不是 URI 也不是图片本身，而是这些私有文件的文件名（多张用换行分隔）；打开详情时按文件名拼出私有目录路径再解码显示，所以 App 重启、甚至相册原图被删，巡检照片仍然可见。

