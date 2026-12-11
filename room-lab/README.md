# 校园巡检 App（room-lab）

本目录包含课程实验与综合大作业使用的巡检 App 工程。当前 `big-project` 分支在实验七（拍照与历史详情）的基础上继续实现大作业：底部三栏导航（设备巡检 / 历史记录 / 当天行程）、设备查询与本地完成状态、照片导入（系统相机与相册，最多 3 张）、Room 历史与详情、GPS 连续定位与轨迹保存回看。

## 运行环境

- JDK 21，Android SDK Platform 37（compileSdk 37，minSdk 24）。
- 教学后端：在本目录运行 `python backend/server.py`，宿主机打开 http://127.0.0.1:8765/health 应返回 `{"status": "ok"}`。
- 模拟器通过 `10.0.2.2:8765` 访问后端（`app/src/main/res/xml/network_security_config.xml` 已放行该域名的明文 HTTP）。

## 运行步骤

1. 启动后端 `python backend/server.py`；
2. Android Studio 打开 `room-lab`，等待 Gradle 同步；
3. 运行到模拟器，首页输入 `A203`，点击「查询设备」，返回 8 台设备；
4. 点开一台设备，填写备注、添加照片（系统相机 / 相册，合计最多 3 张），保存后进入详情；
5. 底部「历史记录」按天查看记录；「当天行程」授予定位权限后开始记录，结束并保存后可回看轨迹。

## 代码结构

| 文件 | 职责 |
| --- | --- |
| MainActivity.kt | 入口、页面状态（tab / 选中任务 / 详情 ID）、定位权限与 GPS 采样 |
| PatrolScreen.kt | 三栏底部导航、设备查询与列表、巡检员设置卡片 |
| InspectionForm.kt | 巡检表单：照片导入（addPhotos 共用 3 张名额）、备注与地址、写入 Room |
| InspectionCamera.kt | 系统相机拍照（TakePicture + FileProvider 临时文件） |
| InspectionHistoryScreen.kt | 历史列表与详情（observeAll / observeById） |
| InspectionRecord.kt / InspectionRecordDao.kt / InspectionDatabase.kt | Room 实体、DAO、数据库（记录 + 行程） |
| trip/InspectionTrip.kt | 行程与轨迹点实体、DAO（@Transaction 保存）、GPS 采样与过滤 |
| trip/TripScreen.kt / trip/TripSketch.kt | 当天行程页与轨迹示意（按经纬度等比缩绘） |
| InspectorNameStore.kt | DataStore 保存巡检员姓名 |
| InspectionNetwork.kt | OkHttp + 协程请求 `/api/tasks`，解析 JSON |

## 分支说明

- `room-photo-student`：实验七的起点工程；
- `big-project`：综合大作业，在上面的基础上增加导航、轨迹等模块。
