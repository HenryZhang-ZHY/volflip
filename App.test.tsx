import { expect, open, test } from "nsh/test";

test("connects a preview device and enters focus mode", async () => {
  const app = await open("./App.tsx");
  expect(app.texts()).toContain("把手机变成翻页器");
  await app.press("添加设备");
  await app.waitFor("Boox Palma");
  await app.press("Boox Palma");
  await app.waitFor("开始专注阅读");
  expect(app.texts()).toContain("Boox Palma");
  expect(app.texts()).toContain("已连接");
  await app.press("开始专注阅读");
  await app.waitFor("长按退出");
  await app.back();
  await app.waitFor("设置");
});

test("home explains the volume keys as a read-only side-key legend", async () => {
  const app = await open("./App.tsx");
  expect(app.texts()).toContain("按手机侧边的音量键翻页");
  expect(app.texts()).toContain("音量 +");
  expect(app.texts()).toContain("Page Down");
  expect(app.texts()).toContain("音量 −");
  expect(app.texts()).toContain("Page Up");
});

test("developer mode exposes diagnostics and test keys", async () => {
  const app = await open("./App.tsx");
  await app.press("设置 >> nth=0");
  await app.waitFor("开发者模式");
  await app.press("label:开发者模式");
  await app.waitFor("连接诊断");
  await app.press("连接诊断");
  await app.waitFor("连接日志");
  expect(app.texts()).toContain("复制日志");
  expect(app.texts()).toContain("分享日志");
  await app.press("返回");
  await app.waitFor("设置");
  expect(app.texts()).toContain("VolFlip 3.1.2");
});

test("adds a nearby device in the preview", async () => {
  const app = await open("./App.tsx");
  await app.press("添加设备");
  await app.waitFor("搜索附近设备");
  await app.press("搜索附近设备");
  await app.waitFor("MacBook Pro");
  await app.press("MacBook Pro");
  await app.waitFor("已配对设备");
  await app.waitFor("已连接");
});

test("add-device entry actions are stacked full-width buttons", async () => {
  const app = await open("./App.tsx");
  await app.press("添加设备");
  await app.waitFor("搜索附近设备");

  const discover = app.layout("role:button[让其他设备发现]")!;
  const search = app.layout("role:button[搜索附近设备]")!;
  expect(discover.width).toBeGreaterThan(300);
  expect(search.width).toBeGreaterThan(300);
  expect(discover.height).toBeLessThanOrEqual(56);
  expect(search.height).toBeLessThanOrEqual(56);
  expect(search.y).toBeGreaterThan(discover.y + discover.height);

  await app.press("搜索附近设备");
  await app.waitFor("停止搜索");
  const stop = app.layout("role:button[停止搜索]")!;
  expect(stop.width).toBeGreaterThan(300);
  expect(stop.height).toBeLessThanOrEqual(56);
  await app.press("停止搜索");
  await app.waitFor("搜索附近设备");
});

test("waiting for pairing can be cancelled", async () => {
  const app = await open("./App.tsx");
  await app.press("添加设备");
  await app.waitFor("让其他设备发现");
  await app.press("让其他设备发现");
  await app.waitFor("等待配对");
  expect(app.texts()).toContain("在另一台设备上选择 VolFlip");
  await app.press("取消");
  await app.waitFor("让其他设备发现");
});
