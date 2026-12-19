import { cleanup, effect, Scroll, Text, View } from "nsh";
import { NavPage } from "nsh/base";

import { translator, type Translator } from "../i18n";
import {
  act,
  logs,
  refreshLogs,
  showNotice,
  snapshot,
} from "../store";
import { stateLabel, usageLabel } from "../ui/derive";
import { PageHeader } from "../ui/header";
import { ArrowLeft, ArrowRight, Copy, Share2 } from "../ui/icons";
import { Button, Card, Divider, SectionLabel } from "../ui/kit";
import { t } from "../ui/theme";

export function DiagnosticsScreen() {
  const tr: Translator = (key, vars) => translator(snapshot().locale)(key, vars);

  effect(() => {
    refreshLogs();
    const id = setInterval(refreshLogs, 600);
    cleanup(() => clearInterval(id));
  });

  function copyLogs() {
    const reply = act("copyLogs");
    showNotice(reply.ok ? tr("noticeCopied") : tr("noticeError"));
  }

  function shareLogs() {
    const reply = act("shareLogs");
    showNotice(reply.ok ? tr("noticeShared") : tr("noticeError"));
  }

  function clearLogs() {
    const reply = act("clearLogs");
    refreshLogs();
    showNotice(reply.ok ? tr("noticeCleared") : tr("noticeError"));
  }

  function testTurn(action: "previous" | "next") {
    const reply = act("testTurn", { action });
    showNotice(reply.ok ? tr("noticeTestSent") : tr("noticeError"));
  }

  const errorValue = () => {
    const snap = snapshot();
    if (snap.lastError) return snap.lastError;
    return tr("diagNone");
  };

  const logText = () => {
    const lines = logs();
    return lines.length === 0 ? "" : lines.slice().reverse().join("\n");
  };

  return (
    <NavPage
      title={tr("diagTitle")}
      header={<PageHeader title={tr("diagTitle")} />}
      headerClass="bg-background text-foreground"
      class="bg-background"
      style={{ flex: 1 }}
    >
      <Scroll style={{ flex: 1 }} class="bg-background">
        <View style={{ padding: 20, paddingBottom: 44, gap: 14 }}>
          <SectionLabel>{tr("diagSummary")}</SectionLabel>
          <Card padding={0}>
            <InfoRow
              label={tr("diagState")}
              value={() => {
                const snap = snapshot();
                const base = stateLabel(snap, tr);
                if (snap.state === "connecting" && snap.attempt > 0) {
                  return `${base} · ${tr("attempt", { n: snap.attempt })}`;
                }
                return base;
              }}
            />
            <Divider />
            <InfoRow
              label={tr("diagHost")}
              value={() => {
                const snap = snapshot();
                const host = snap.host ?? snap.desiredHost;
                if (host) return `${host.name} · ${host.address}`;
                if (snap.settings.lastAddress) {
                  return `${snap.settings.lastName || tr("hostUnknown")} · ${snap.settings.lastAddress}`;
                }
                return tr("diagNone");
              }}
            />
            <Divider />
            <InfoRow
              label={tr("diagBluetooth")}
              value={() => {
                const snap = snapshot();
                const availability = snap.bluetooth.available
                  ? tr("diagAvailable")
                  : tr("diagUnavailable");
                const power = snap.bluetooth.enabled ? tr("diagOn") : tr("diagOff");
                if (snap.bluetooth.discoverable) {
                  return `${availability} · ${power} · ${tr("discoverableOn")}`;
                }
                return `${availability} · ${power}`;
              }}
            />
            <Divider />
            <InfoRow
              label={tr("diagPermission")}
              value={() => {
                const permissions = snapshot().permissions;
                const granted =
                  permissions.bluetooth === "granted" &&
                  permissions.scan === "granted" &&
                  permissions.advertise === "granted";
                return granted ? tr("diagGranted") : tr("diagMissing");
              }}
            />
            <Divider />
            <InfoRow
              label={tr("diagProfile")}
              value={() =>
                snapshot().service.profileRegistered
                  ? tr("diagRegistered")
                  : tr("diagUnregistered")
              }
            />
            <Divider />
            <InfoRow
              label={tr("diagService")}
              value={() =>
                snapshot().service.running
                  ? snapshot().service.pairing
                    ? `${tr("diagRunning")} · ${tr("pairingTitle")}`
                    : tr("diagRunning")
                  : tr("diagStopped")
              }
            />
            <Divider />
            <InfoRow
              label={tr("diagAccessibility")}
              value={() =>
                snapshot().service.accessibilityEnabled ? tr("diagOn") : tr("diagOff")
              }
            />
            <Divider />
            <InfoRow label={tr("diagAttempt")} value={() => String(snapshot().attempt)} />
            <Divider />
            <InfoRow label={tr("diagError")} value={errorValue} mono />
            <Divider />
            <InfoRow
              label={tr("diagDevice")}
              value={() => {
                const device = snapshot().device;
                const model = device.model || "—";
                const android = device.android ? `Android ${device.android}` : "";
                const sdk = device.sdk > 0 ? `SDK ${device.sdk}` : "";
                return [model, android, sdk].filter(Boolean).join(" · ");
              }}
            />
            <Divider />
            <InfoRow
              label={tr("diagApp")}
              value={() => {
                const app = snapshot().app;
                return `${app.version} (${app.build})`;
              }}
            />
          </Card>

          <SectionLabel>{tr("diagTest")}</SectionLabel>
          <Card padding={18} style={{ gap: 12 }}>
            <View style={{ flexDirection: "row", gap: 10 }}>
              <Button
                label={tr("diagTestPrev")}
                icon={ArrowLeft}
                variant="secondary"
                size="md"
                grow
                disabled={!snapshot().service.connected}
                onPress={() => testTurn("previous")}
              />
              <Button
                label={tr("diagTestNext")}
                icon={ArrowRight}
                variant="secondary"
                size="md"
                grow
                disabled={!snapshot().service.connected}
                onPress={() => testTurn("next")}
              />
            </View>
            <If when={snapshot().lastAction.seq > 0}>
              <Text style={{ color: t("muted-foreground"), fontSize: 11, fontFamily: "monospace" }}>
                {`lastAction=#${snapshot().lastAction.seq} ${snapshot().lastAction.action ?? ""} ${usageLabel(
                  snapshot().lastAction.usage,
                  tr,
                )}`}
              </Text>
            </If>
          </Card>

          <View
            style={{
              flexDirection: "row",
              alignItems: "center",
              justifyContent: "space-between",
              marginTop: 6,
              marginLeft: 4,
            }}
          >
            <View style={{ flexDirection: "row", alignItems: "baseline", gap: 8 }}>
              <Text style={{ color: t("muted-foreground"), fontSize: 12, fontWeight: "600", letterSpacing: 0.8 }}>
                {tr("diagLogs")}
              </Text>
              <Text style={{ color: t("muted-foreground"), fontSize: 11 }}>
                {tr("diagLogCount", { n: logs().length })}
              </Text>
            </View>
            <Button
              label={tr("diagClear")}
              variant="ghost"
              size="sm"
              onPress={clearLogs}
            />
          </View>
          <View style={{ flexDirection: "row", gap: 10 }}>
            <Button
              label={tr("diagCopy")}
              icon={Copy}
              variant="primary"
              size="md"
              grow
              onPress={copyLogs}
            />
            <Button
              label={tr("diagShare")}
              icon={Share2}
              variant="secondary"
              size="md"
              grow
              onPress={shareLogs}
            />
          </View>
          <View
            style={{
              backgroundColor: t("media"),
              borderRadius: 16,
              padding: 14,
              minHeight: 160,
            }}
          >
            <If
              when={logs().length > 0}
              else={
                <Text style={{ color: t("on-media"), opacity: 0.6, fontSize: 12 }}>
                  {tr("diagEmpty")}
                </Text>
              }
            >
              <Text
                style={{
                  color: t("on-media"),
                  fontSize: 10.5,
                  lineHeight: 16,
                  fontFamily: "monospace",
                }}
              >
                {logText()}
              </Text>
            </If>
          </View>
        </View>
      </Scroll>
    </NavPage>
  );
}

function InfoRow(props: { label: string; value: () => string; mono?: boolean }) {
  return (
    <View
      style={{
        flexDirection: "row",
        alignItems: "flex-start",
        gap: 12,
        paddingHorizontal: 18,
        paddingVertical: 13,
      }}
    >
      <Text
        style={{
          color: t("muted-foreground"),
          fontSize: 13,
          width: 112,
          lineHeight: 19,
        }}
      >
        {props.label}
      </Text>
      <Text
        style={{
          flex: 1,
          color: t("foreground"),
          fontSize: props.mono ? 11 : 13,
          lineHeight: 19,
          fontFamily: props.mono ? "monospace" : undefined,
          textAlign: "right",
        }}
      >
        {props.value()}
      </Text>
    </View>
  );
}
