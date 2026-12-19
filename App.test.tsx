import { expect, open, test } from "nsh/test";

test("connects a preview device and enters focus mode", async () => {
  const app = await open("./App.tsx");
  expect(app.texts()).toContain("把手机变成翻页器");
  await app.press("选择设备");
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
  await app.waitFor("打开连接诊断");
  await app.press("打开连接诊断");
  await app.waitFor("连接日志");
  expect(app.texts()).toContain("复现问题后，复制或分享日志发给开发者。日志只保存在本机。");
  expect(app.texts()).toContain("复制日志");
  expect(app.texts()).toContain("分享日志");
  await app.press("返回");
  await app.waitFor("设置");
  expect(app.texts()).toContain("VolFlip 3.0.0 · 本地离线运行");
});
