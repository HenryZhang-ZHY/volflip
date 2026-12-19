import { signal } from "nsh";
import { Bridge } from "volflip-native";

import {
  defaultDiscovery,
  defaultSnapshot,
  mergeSnapshot,
  type DiscoverySnapshot,
  type Host,
  type Snapshot,
} from "./types";

export const loaded = signal(false);
export const snapshot = signal<Snapshot>(defaultSnapshot);
export const hosts = signal<Host[]>([]);
export const hostsLoaded = signal(false);
export const hostsError = signal("");
export const logs = signal<string[]>([]);
export const notice = signal("");
export const focusOpen = signal(false);

let lastSnapshotRaw = "";
let noticeTimer: ReturnType<typeof setTimeout> | null = null;

export function parseReply(raw: string): any {
  try {
    return JSON.parse(raw);
  } catch {
    return { ok: false, error: "invalid_reply" };
  }
}

export function refreshSnapshot() {
  try {
    const raw = Bridge.call("snapshot", "");
    if (raw !== lastSnapshotRaw) {
      const parsed = parseReply(raw);
      const merged = mergeSnapshot(parsed);
      if (merged) {
        lastSnapshotRaw = raw;
        snapshot.set(merged);
      }
    }
  } catch {
    // The bridge is unavailable only while the host is starting.
  }
  if (!loaded()) loaded.set(true);
}

export function act(action: string, payload: Record<string, unknown> = {}): any {
  let reply: any = { ok: false, error: "bridge_error" };
  try {
    reply = parseReply(Bridge.call(action, JSON.stringify(payload)));
  } catch {
    reply = { ok: false, error: "bridge_error" };
  }
  refreshSnapshot();
  return reply;
}

export function showNotice(text: string) {
  notice.set(text);
  if (noticeTimer) clearTimeout(noticeTimer);
  noticeTimer = setTimeout(() => notice.set(""), 2200);
}

export function connectTo(host: Host) {
  const reply = act("connect", { address: host.address, name: host.name });
  if (!reply.ok) showNotice(reply.error ?? "connect_failed");
}

export function disconnectNow() {
  act("disconnect");
}

export async function requestBluetoothAccess(): Promise<boolean> {
  let ok = false;
  try {
    const sdk = snapshot().device.sdk;
    if (sdk > 0 && sdk < 31) {
      ok = await Bridge.requestPermission("bluetooth");
    } else {
      ok = await Bridge.requestNearby();
    }
  } catch {
    ok = false;
  }
  refreshSnapshot();
  if (ok && snapshot().permissions.notifications === "missing") {
    try {
      await Bridge.requestPermission("notifications");
    } catch {
      // Notifications are optional; the foreground service still runs.
    }
    refreshSnapshot();
  }
  return ok;
}

export function fetchDiscovery(): DiscoverySnapshot {
  try {
    const reply = parseReply(Bridge.call("discovered", ""));
    if (reply && reply.ok) {
      return {
        ...defaultDiscovery,
        ...reply,
        devices: Array.isArray(reply.devices) ? reply.devices : [],
      };
    }
  } catch {
    // Keep the last snapshot if the bridge is not ready yet.
  }
  return defaultDiscovery;
}

export function refreshHosts() {
  let reply: any = { ok: false, error: "bridge_error" };
  try {
    reply = parseReply(Bridge.call("hosts", ""));
  } catch {
    reply = { ok: false, error: "bridge_error" };
  }
  if (reply.ok) {
    hosts.set(reply.hosts ?? []);
    hostsError.set("");
  } else {
    hosts.set([]);
    hostsError.set(reply.error ?? "error");
  }
  hostsLoaded.set(true);
  refreshSnapshot();
}

export function setSetting(key: string, value: unknown) {
  const reply = act("setSetting", { key, value });
  if (!reply.ok) showNotice(reply.error ?? "setting_failed");
}

export function refreshLogs() {
  try {
    const reply = parseReply(Bridge.call("logs", ""));
    if (reply.ok) logs.set(reply.lines ?? []);
  } catch {
    // Keep the previous log lines if the bridge is busy.
  }
}

export function enterFocus() {
  focusOpen.set(true);
}

export function exitFocus() {
  focusOpen.set(false);
}
