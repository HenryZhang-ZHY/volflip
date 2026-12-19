import type { Snapshot } from "../types";
import type { Translator } from "../i18n";

export function errorText(code: string | null, tr: Translator): string {
  if (!code) return tr("failedDefaultBody");
  switch (code) {
    case "connection_timeout":
      return tr("failedDefaultBody");
    case "permission_required":
      return tr("failedPermissionBody");
    case "bluetooth_off":
      return tr("failedBluetoothOffBody");
    case "not_paired":
      return tr("failedDefaultBody");
    case "profile_lost":
    case "profile_proxy_failed":
    case "profile_proxy_error":
    case "profile_unavailable":
    case "profile_unregistered":
    case "registration_rejected":
    case "registration_error":
    case "profile_registered":
      return tr("failedProfileBody");
    default:
      return tr("failedDefaultBody");
  }
}

export function usageLabel(usage: string, tr: Translator): string {
  switch (usage) {
    case "PAGE_DOWN":
      return tr("keyPageDown");
    case "PAGE_UP":
      return tr("keyPageUp");
    case "RIGHT_ARROW":
      return tr("keyRight");
    case "LEFT_ARROW":
      return tr("keyLeft");
    default:
      return usage || "—";
  }
}

export type KeyGuide = {
  upTitle: string;
  upUsage: string;
  downTitle: string;
  downUsage: string;
};

export function keyGuide(snap: Snapshot, tr: Translator): KeyGuide {
  const reverse = snap.settings.reverse;
  const mode = snap.settings.keyMode;
  const upNext = !reverse;
  const titleFor = (next: boolean) => (next ? tr("nextPage") : tr("previousPage"));
  const usageFor = (next: boolean) => {
    if (mode === "arrows") return next ? tr("keyRight") : tr("keyLeft");
    return next ? tr("keyPageDown") : tr("keyPageUp");
  };
  return {
    upTitle: titleFor(upNext),
    upUsage: usageFor(upNext),
    downTitle: titleFor(!upNext),
    downUsage: usageFor(!upNext),
  };
}

export function hostName(snap: Snapshot, tr: Translator): string {
  return snap.host?.name ?? snap.desiredHost?.name ?? snap.settings.lastName ?? tr("hostUnknown");
}

export function stateLabel(snap: Snapshot, tr: Translator): string {
  if (snap.state === "connected") return tr("connected");
  if (snap.state === "connecting") {
    return snap.attempt > 0 ? tr("reconnecting") : tr("connecting");
  }
  if (snap.state === "failed") return tr("failed");
  if (snap.state === "unavailable") {
    switch (snap.reason) {
      case "permissionRequired":
        return tr("permissionTitle");
      case "bluetoothOff":
        return tr("bluetoothOffTitle");
      case "profileUnavailable":
        return tr("profileTitle");
      case "initializing":
        return tr("initializingTitle");
      default:
        return tr("unavailable");
    }
  }
  return tr("ready");
}

export function deviceSupported(snap: Snapshot): boolean {
  // SDK 0 means the browser preview / test stub.
  return snap.device.sdk === 0 || snap.device.sdk >= 28;
}
