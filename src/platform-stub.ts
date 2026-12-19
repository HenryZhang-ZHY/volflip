// Browser preview stand-in for the Android-only `volflip-native` Rust bridge.
// It mirrors the JSON protocol of PlatformBridge.java closely enough to click
// through every screen and state while developing the UI on the web.

type Host = { address: string; name: string };

const sampleHosts: Host[] = [
  { address: "A4:C1:38:7B:21:90", name: "Boox Palma" },
  { address: "D8:3A:DD:11:6C:42", name: "Kindle Scribe" },
  { address: "70:4F:57:2A:9E:10", name: "书房 iPad" },
];
const sampleNearby = [
  { address: "3C:22:FB:81:44:2A", name: "MacBook Pro", rssi: -48, bondState: 10 },
  { address: "E4:5F:01:9C:30:77", name: "ThinkPad X1", rssi: -63, bondState: 10 },
];

const settings = {
  keyMode: "page" as "page" | "arrows",
  reverse: false,
  haptics: true,
  autoConnect: true,
  developerMode: false,
  lastAddress: "",
  lastName: "",
};

const state: any = {
  state: "idle",
  reason: null,
  host: null as Host | null,
  desiredHost: null as Host | null,
  lastError: null as string | null,
  attempt: 0,
  permissions: {
    bluetooth: "granted",
    scan: "granted",
    advertise: "granted",
    notifications: "granted",
  },
  bluetooth: { available: true, enabled: true, discoverable: false, scanning: false },
  service: {
    running: false,
    profileRegistered: false,
    connected: false,
    pairing: false,
    accessibilityEnabled: false,
  },
  lastAction: { seq: 0, action: null as string | null, usage: "", at: 0 },
  device: { model: "Web preview", android: "14", sdk: 34 },
  app: { version: "3.1.1", build: 5 },
  locale: "zh" as "zh" | "en",
};

const logs: string[] = [];
let connectTimer: ReturnType<typeof setTimeout> | null = null;
let scanTimer: ReturnType<typeof setTimeout> | null = null;
let pairTimer: ReturnType<typeof setTimeout> | null = null;
let scanning = false;
let discoverable = false;
let pairingAddress = "";
let pairingName = "";
let bondVersion = 0;
let discoveredDevices: any[] = [];
let actionSeq = 0;

function log(tag: string, message: string) {
  const now = new Date();
  const time = `${now.toTimeString().slice(0, 8)}.${String(now.getMilliseconds()).padStart(3, "0")}`;
  logs.push(`${time} [${tag}] ${message}`);
  if (logs.length > 400) logs.splice(0, logs.length - 400);
}

log("app", "browser preview started");
log("settings", "defaults loaded");

function snapshot() {
  return {
    ok: true,
    ...state,
    bluetooth: { ...state.bluetooth, discoverable, scanning },
    settings: { ...settings },
    logCount: logs.length,
  };
}

function cancelConnection() {
  if (connectTimer) {
    clearTimeout(connectTimer);
    connectTimer = null;
  }
}

function cancelScan() {
  if (scanTimer) {
    clearTimeout(scanTimer);
    scanTimer = null;
  }
  scanning = false;
}

function cancelPair() {
  if (pairTimer) {
    clearTimeout(pairTimer);
    pairTimer = null;
  }
}

function usageFor(action: "next" | "previous") {
  if (settings.keyMode === "arrows") {
    return action === "next" ? "RIGHT_ARROW" : "LEFT_ARROW";
  }
  return action === "next" ? "PAGE_DOWN" : "PAGE_UP";
}

function handle(action: string, payload: string): string {
  let args: any = {};
  try {
    args = payload ? JSON.parse(payload) : {};
  } catch {
    args = {};
  }
  switch (action) {
    case "snapshot":
      return JSON.stringify(snapshot());
    case "hosts": {
      if (state.permissions.bluetooth !== "granted") {
        return JSON.stringify({ ok: false, error: "permission_required" });
      }
      if (!state.bluetooth.enabled) {
        return JSON.stringify({ ok: false, error: "bluetooth_off" });
      }
      log("bridge", `listed ${sampleHosts.length} paired device(s)`);
      return JSON.stringify({ ok: true, hosts: sampleHosts });
    }
    case "discovered":
      return JSON.stringify({
        ok: true,
        scanning,
        discoverable,
        pairing: state.service.pairing,
        pairingAddress,
        pairingName,
        bondVersion,
        devices: discoveredDevices,
      });
    case "startScan":
      cancelScan();
      discoveredDevices = [];
      scanning = true;
      log("pairing", "startDiscovery -> true");
      scanTimer = setTimeout(() => {
        scanTimer = null;
        scanning = false;
        discoveredDevices = sampleNearby.map((d) => ({ ...d }));
        log("pairing", "discovery finished");
        for (const d of discoveredDevices) {
          log("pairing", `found ${d.name} ${d.address} rssi=${d.rssi} bond=NONE`);
        }
      }, 900);
      return JSON.stringify({ ok: true });
    case "stopScan":
      cancelScan();
      log("pairing", "stop discovery");
      return JSON.stringify({ ok: true });
    case "pairDevice": {
      cancelScan();
      pairingAddress = args.address || "";
      pairingName = args.name || "Bluetooth device";
      discoveredDevices = discoveredDevices.map((d) =>
        d.address === pairingAddress ? { ...d, bondState: 11 } : d,
      );
      log("pairing", `pair requested ${pairingName} ${pairingAddress} bond=NONE`);
      log("pairing", `createBond(${pairingAddress}) -> true`);
      const host: Host = { address: pairingAddress, name: pairingName };
      cancelPair();
      pairTimer = setTimeout(() => {
        pairTimer = null;
        discoveredDevices = discoveredDevices.map((d) =>
          d.address === pairingAddress ? { ...d, bondState: 12 } : d,
        );
        if (!sampleHosts.some((h) => h.address === host.address)) sampleHosts.push(host);
        pairingAddress = "";
        pairingName = "";
        bondVersion++;
        log("pairing", `bond ${host.name} ${host.address} BONDING -> BONDED`);
        log("pairing", `bonded; connecting ${host.address}`);
        state.desiredHost = host;
        state.host = null;
        state.state = "connecting";
        state.service = { ...state.service, running: true, profileRegistered: true, pairing: false };
        log("bridge", `connect requested host=${host.address}`);
        connectTimer = setTimeout(() => {
          connectTimer = null;
          state.state = "connected";
          state.host = host;
          state.service = { ...state.service, connected: true };
          settings.lastAddress = host.address;
          settings.lastName = host.name;
          log("state", `connected host=${host.address} name=${host.name}`);
        }, 650);
      }, 1000);
      return JSON.stringify({ ok: true });
    }
    case "startPairing":
      cancelScan();
      discoverable = true;
      state.service = { ...state.service, pairing: true, running: true, profileRegistered: true };
      log("pairing", "pairing mode requested");
      log("pairing", "discoverable prompt requested (120s)");
      return JSON.stringify({ ok: true });
    case "stopPairing":
      discoverable = false;
      pairingAddress = "";
      pairingName = "";
      log("pairing", "stop pairing requested");
      if (state.state === "connected" || state.state === "connecting") {
        state.service = { ...state.service, pairing: false };
      } else {
        state.service = { ...state.service, pairing: false, running: false, profileRegistered: false };
        state.state = "ready";
      }
      return JSON.stringify({ ok: true });
    case "connect": {
      const host: Host = { address: args.address, name: args.name || "Bluetooth device" };
      if (state.permissions.bluetooth !== "granted") {
        return JSON.stringify({ ok: false, error: "permission_required" });
      }
      if (!state.bluetooth.enabled) {
        return JSON.stringify({ ok: false, error: "bluetooth_off" });
      }
      cancelConnection();
      cancelScan();
      cancelPair();
      discoverable = false;
      pairingAddress = "";
      pairingName = "";
      state.service = { ...state.service, pairing: false };
      state.desiredHost = host;
      state.host = null;
      state.lastError = null;
      state.attempt = 0;
      state.state = "connecting";
      state.service = {
        ...state.service,
        running: true,
        profileRegistered: true,
        connected: false,
        pairing: false,
      };
      log("bridge", `connect requested host=${host.address}`);
      log("service", "connect requested host=" + host.address + " name=" + host.name);
      log("service", "HID profile connected");
      log("service", "registerApp -> true");
      log("hid", "onAppStatusChanged registered=true plugged=null");
      log("service", "hid.connect(" + host.address + ") -> true attempt=0");
      connectTimer = setTimeout(() => {
        connectTimer = null;
        state.state = "connected";
        state.host = host;
        state.desiredHost = host;
        state.service = { ...state.service, running: true, profileRegistered: true, connected: true };
        settings.lastAddress = host.address;
        settings.lastName = host.name;
        log("hid", "host " + host.address + " state=CONNECTED");
        log("state", "connected host=" + host.address + " name=" + host.name);
        log("service", "connected host=" + host.address + " name=" + host.name);
      }, 650);
      return JSON.stringify({ ok: true });
    }
    case "disconnect": {
      cancelConnection();
      cancelScan();
      cancelPair();
      discoverable = false;
      pairingAddress = "";
      pairingName = "";
      const old = state.host ?? state.desiredHost;
      state.state = "ready";
      state.host = null;
      state.desiredHost = null;
      state.attempt = 0;
      state.lastError = null;
      state.service = { ...state.service, running: false, profileRegistered: false, connected: false };
      state.service = { ...state.service, pairing: false };
      log("bridge", "disconnect requested");
      if (old) log("service", "hid.disconnect(" + old.address + ") -> true");
      log("state", "ready");
      return JSON.stringify({ ok: true });
    }
    case "setSetting": {
      const key = args.key;
      if (key === "forgetHost") {
        settings.lastAddress = "";
        settings.lastName = "";
      } else if (key in settings) {
        (settings as any)[key] = args.value;
      } else {
        return JSON.stringify({ ok: false, error: "unknown_setting" });
      }
      log("settings", `${key}=${JSON.stringify(args.value)}`);
      return JSON.stringify({ ok: true });
    }
    case "setFocusMode":
      log("focus", "focus mode " + (args.enabled ? "on" : "off"));
      return JSON.stringify({ ok: true });
    case "requestEnableBluetooth":
      state.bluetooth = { ...state.bluetooth, enabled: true };
      log("bridge", "bluetooth enable prompt requested");
      log("service", "Bluetooth is off");
      return JSON.stringify({ ok: true });
    case "openBluetoothSettings":
      log("bridge", "opened bluetooth settings");
      return JSON.stringify({ ok: true });
    case "openAccessibilitySettings":
      log("bridge", "opened accessibility settings");
      // In the browser preview, pretend the user enabled it after a return.
      state.service = { ...state.service, accessibilityEnabled: !state.service.accessibilityEnabled };
      log("accessibility", state.service.accessibilityEnabled ? "service connected" : "service disabled");
      return JSON.stringify({ ok: true });
    case "openAppSettings":
      log("bridge", "opened app settings");
      return JSON.stringify({ ok: true });
    case "logs":
      return JSON.stringify({ ok: true, lines: [...logs] });
    case "clearLogs":
      logs.length = 0;
      log("diag", "log cleared by user");
      return JSON.stringify({ ok: true });
    case "copyLogs":
      log("diag", "log copied to clipboard");
      return JSON.stringify({ ok: true });
    case "shareLogs":
      log("diag", "log shared");
      return JSON.stringify({ ok: true });
    case "testTurn": {
      if (state.state !== "connected") {
        return JSON.stringify({ ok: false, error: "not_connected" });
      }
      const direction = args.action === "previous" || args.action === "prev" ? "previous" : "next";
      actionSeq += 1;
      state.lastAction = {
        seq: actionSeq,
        action: direction,
        usage: usageFor(direction),
        at: Date.now(),
      };
      log("key", "developer-test -> " + direction + " " + usageFor(direction));
      log("hid", "sendReport ok " + usageFor(direction));
      return JSON.stringify({ ok: true });
    }
    default:
      return JSON.stringify({ ok: false, error: "unknown_action:" + action });
  }
}

export const Bridge = {
  call(action: string, payload: string): string {
    return handle(action, payload);
  },
  async requestPermission(kind: string): Promise<boolean> {
    if (kind === "notifications") {
      state.permissions.notifications = "granted";
    } else {
      if (state.permissions.bluetooth !== "granted") {
        log("bridge", "BLUETOOTH_CONNECT permission requested");
      }
      state.permissions.bluetooth = "granted";
    }
    return true;
  },
  async requestNearby(): Promise<boolean> {
    state.permissions.bluetooth = "granted";
    state.permissions.scan = "granted";
    state.permissions.advertise = "granted";
    log("bridge", "Nearby devices permissions granted");
    return true;
  },
};
