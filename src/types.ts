export type Host = {
  address: string;
  name: string;
};

export type ConnectionState =
  | "idle"
  | "ready"
  | "connecting"
  | "connected"
  | "failed"
  | "unavailable";

export type Settings = {
  keyMode: "page" | "arrows";
  reverse: boolean;
  haptics: boolean;
  autoConnect: boolean;
  developerMode: boolean;
  lastAddress: string;
  lastName: string;
};

export type Snapshot = {
  ok: boolean;
  state: ConnectionState;
  reason: string | null;
  host: Host | null;
  desiredHost: Host | null;
  lastError: string | null;
  attempt: number;
  settings: Settings;
  permissions: {
    bluetooth: "granted" | "missing";
    notifications: "granted" | "missing";
  };
  bluetooth: {
    available: boolean;
    enabled: boolean;
  };
  service: {
    running: boolean;
    profileRegistered: boolean;
    connected: boolean;
    accessibilityEnabled: boolean;
  };
  lastAction: {
    seq: number;
    action: string | null;
    usage: string;
    at: number;
  };
  device: {
    model: string;
    android: string;
    sdk: number;
  };
  app: {
    version: string;
    build: number;
  };
  locale: "zh" | "en";
  logCount: number;
};

export const defaultSnapshot: Snapshot = {
  ok: true,
  state: "idle",
  reason: null,
  host: null,
  desiredHost: null,
  lastError: null,
  attempt: 0,
  settings: {
    keyMode: "page",
    reverse: false,
    haptics: true,
    autoConnect: true,
    developerMode: false,
    lastAddress: "",
    lastName: "",
  },
  permissions: {
    bluetooth: "missing",
    notifications: "missing",
  },
  bluetooth: {
    available: true,
    enabled: false,
  },
  service: {
    running: false,
    profileRegistered: false,
    connected: false,
    accessibilityEnabled: false,
  },
  lastAction: {
    seq: 0,
    action: null,
    usage: "",
    at: 0,
  },
  device: {
    model: "",
    android: "",
    sdk: 0,
  },
  app: {
    version: "3.0.0",
    build: 3,
  },
  locale: "zh",
  logCount: 0,
};

export function mergeSnapshot(raw: unknown): Snapshot | null {
  if (raw == null || typeof raw !== "object") return null;
  const value = raw as Partial<Snapshot>;
  if (typeof value.state !== "string") return null;
  return {
    ...defaultSnapshot,
    ...value,
    settings: { ...defaultSnapshot.settings, ...(value.settings ?? {}) },
    permissions: { ...defaultSnapshot.permissions, ...(value.permissions ?? {}) },
    bluetooth: { ...defaultSnapshot.bluetooth, ...(value.bluetooth ?? {}) },
    service: { ...defaultSnapshot.service, ...(value.service ?? {}) },
    lastAction: { ...defaultSnapshot.lastAction, ...(value.lastAction ?? {}) },
    device: { ...defaultSnapshot.device, ...(value.device ?? {}) },
    app: { ...defaultSnapshot.app, ...(value.app ?? {}) },
  };
}
