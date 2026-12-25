# 实验三设计与图件源文件

本目录保存《软件工程导论》实验三“软件实现”的图件源文件和数据库元数据。

## 设计图

`diagrams/` 中每张图同时提供可编辑的 `.drawio` 和导出的 `.png`：

- 图1 核心领域类图
- 图2 提交预约活动图
- 图3 扫码签到顺序图
- 图4 核心业务实体 E-R 图
- 图5 辅助实体 E-R 图

draw.io 版本为 33.0.6。图6 为 Git 提交记录的控制台输出整理图（`图6-Git提交记录.png`）。

## 数据库元数据

- `schema_columns.json`：从当前 MySQL `seat_guard` 的 `information_schema.COLUMNS` 导出的 114 个字段；
- `schema_fks.json`：当前 6 个物理外键；
- `schema.sql`：当前表结构的 DDL 导出。

实验报告正文：`../../实验报告-座位管家-实验三.docx`。
