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
  expect(app.texts()).toContain("VolFlip 3.1.1");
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
