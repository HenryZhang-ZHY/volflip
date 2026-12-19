import { Canvas, Scroll, Text, View } from "nsh";
import { NavPage } from "nsh/base";

import { translator, type Translator } from "../i18n";
import { nav } from "../nav";
import {
  act,
  connectTo,
  disconnectNow,
  enterFocus,
  requestBluetoothAccess,
  showNotice,
  snapshot,
} from "../store";
import { deviceSupported, errorText, keyGuide } from "../ui/derive";
import { PageHeader } from "../ui/header";
import {
  Accessibility,
  ArrowRight,
  Bluetooth,
  Bug,
  ChevronRight,
  Icon,
  Plus,
  Settings,
  Smartphone,
  Tablet,
  Volume2,
} from "../ui/icons";
import { Button, Card, Dot, IconButton, Pill } from "../ui/kit";
import { t } from "../ui/theme";

export function HomeScreen() {
  const tr: Translator = (key, vars) => translator(snapshot().locale)(key, vars);

  async function allowBluetooth() {
    const ok = await requestBluetoothAccess();
    if (!ok) showNotice(tr("noticePermissionDenied"));
  }

  function retryLast() {
    const snap = snapshot();
    const host = snap.desiredHost ?? {
      address: snap.settings.lastAddress,
      name: snap.settings.lastName,
    };
    if (host.address) connectTo(host);
    else nav.push({ name: "devices" });
  }

  const supported = () => deviceSupported(snapshot());
  const permissionMissing = () => snapshot().permissions.bluetooth !== "granted";
  const bluetoothOff = () =>
    snapshot().permissions.bluetooth === "granted" &&
    (!snapshot().bluetooth.available || !snapshot().bluetooth.enabled);
  const guide = () => keyGuide(snapshot(), tr);
  const openSettings = () => nav.push({ name: "settings" });
  const right = () => (
    <View style={{ flexDirection: "row", alignItems: "center" }}>
      <IconButton icon={Settings} label={tr("settings")} onPress={openSettings} />
    </View>
  );

  return (
    <NavPage
      title="VolFlip"
      header={<PageHeader title="VolFlip" right={right()} />}
      headerRight={right()}
      headerClass="bg-background text-foreground"
      class="bg-background"
      style={{ flex: 1 }}
    >
      <Scroll style={{ flex: 1 }} class="bg-background">
        <View style={{ padding: 20, paddingBottom: 40, gap: 14 }}>
          <If when={!supported()}>
            <Card style={{ gap: 12 }}>
              <View style={iconCircle()}>
                <Icon icon={Smartphone} tint={t("muted-foreground")} size={24} />
              </View>
              <Text style={heroTitle()}>{tr("unsupportedTitle")}</Text>
            </Card>
          </If>

          <If when={supported() && permissionMissing()}>
            <Card style={{ gap: 14 }}>
              <View style={brandIconCircle()}>
                <Icon icon={Bluetooth} tint={t("brand")} size={24} />
              </View>
              <Text style={heroTitle()}>{tr("permissionTitle")}</Text>
              <View style={{ gap: 10, marginTop: 4 }}>
                <Button
                  label={tr("permissionAction")}
                  variant="primary"
                  size="lg"
                  onPress={allowBluetooth}
                />
                <Button
                  label={tr("openAppSettings")}
                  variant="secondary"
                  size="md"
                  onPress={() => act("openAppSettings")}
                />
              </View>
            </Card>
          </If>

          <If when={supported() && bluetoothOff()}>
            <Card style={{ gap: 14 }}>
              <View style={iconCircle()}>
                <Icon icon={Bluetooth} tint={t("muted-foreground")} size={24} />
              </View>
              <Text style={heroTitle()}>{tr("bluetoothOffTitle")}</Text>
              <View style={{ gap: 10, marginTop: 4 }}>
                <Button
                  label={tr("bluetoothEnable")}
                  variant="primary"
                  size="lg"
                  onPress={() => act("requestEnableBluetooth")}
                />
                <Button
                  label={tr("bluetoothSettings")}
                  variant="secondary"
                  size="md"
                  onPress={() => act("openBluetoothSettings")}
                />
              </View>
            </Card>
          </If>

          <If
            when={
              supported() &&
              !permissionMissing() &&
              !bluetoothOff() &&
              snapshot().state === "connected"
            }
          >
            <Card style={{ gap: 16 }}>
              <View style={{ flexDirection: "row", alignItems: "center", justifyContent: "space-between" }}>
                <View style={{ flexDirection: "row", alignItems: "center", gap: 8 }}>
                  <Dot color={t("success")} />
                  <Text style={{ color: t("success"), fontSize: 13, fontWeight: "700", letterSpacing: 0.4 }}>
                    {tr("connected")}
                  </Text>
                </View>
                <Pill tone="brand">
                  {snapshot().settings.keyMode === "arrows" ? "← →" : "Page Up / Down"}
                </Pill>
              </View>
              <View>
                <Text
                  style={{
                    color: t("foreground"),
                    fontSize: 30,
                    fontWeight: "800",
                    letterSpacing: -0.8,
                    lineHeight: 35,
                    numberOfLines: 2,
                  }}
                >
                  {snapshot().host?.name ?? tr("hostUnknown")}
                </Text>
                <Text style={monoAddress()}>{snapshot().host?.address ?? ""}</Text>
              </View>
              <View style={{ gap: 10, marginTop: 2 }}>
                <Button
                  label={tr("startFocus")}
                  icon={ArrowRight}
                  variant="brand"
                  size="lg"
                  onPress={enterFocus}
                />
                <View style={{ flexDirection: "row", gap: 10 }}>
                  <Button
                    label={tr("changeDevice")}
                    variant="secondary"
                    size="md"
                    grow
                    onPress={() => nav.push({ name: "devices" })}
                  />
                  <Button
                    label={tr("disconnect")}
                    variant="danger"
                    size="md"
                    grow
                    onPress={disconnectNow}
                  />
                </View>
              </View>
            </Card>
          </If>

          <If
            when={
              supported() &&
              !permissionMissing() &&
              !bluetoothOff() &&
              snapshot().state === "connecting"
            }
          >
            <Card style={{ gap: 16 }}>
              <View style={{ flexDirection: "row", alignItems: "center", gap: 8 }}>
                <Dot color={t("brand")} />
                <Text style={{ color: t("brand"), fontSize: 13, fontWeight: "700", letterSpacing: 0.4 }}>
                  {snapshot().attempt > 0 ? tr("reconnecting") : tr("connecting")}
                </Text>
                <If when={snapshot().attempt > 0}>
                  <Text style={{ color: t("muted-foreground"), fontSize: 12, marginLeft: 4 }}>
                    {tr("attempt", { n: snapshot().attempt })}
                  </Text>
                </If>
              </View>
              <View>
                <Text style={hostTitle()}>
                  {snapshot().desiredHost?.name ?? snapshot().host?.name ?? tr("hostUnknown")}
                </Text>
                <Text style={monoAddress()}>
                  {snapshot().desiredHost?.address ?? snapshot().host?.address ?? ""}
                </Text>
              </View>
              <View style={{ flexDirection: "row", gap: 10 }}>
                <Button
                  label={tr("disconnect")}
                  variant="secondary"
                  size="md"
                  grow
                  onPress={disconnectNow}
                />
                <Button
                  label={tr("changeDevice")}
                  variant="ghost"
                  size="md"
                  grow
                  onPress={() => nav.push({ name: "devices" })}
                />
              </View>
            </Card>
          </If>

          <If
            when={
              supported() &&
              !permissionMissing() &&
              !bluetoothOff() &&
              snapshot().state === "failed"
            }
          >
            <Card style={{ gap: 14 }}>
              <View style={{ flexDirection: "row", alignItems: "center", gap: 8 }}>
                <Dot color={t("destructive")} />
                <Text style={{ color: t("destructive"), fontSize: 13, fontWeight: "700", letterSpacing: 0.4 }}>
                  {tr("failed")}
                </Text>
              </View>
              <Text
                style={{
                  color: t("foreground"),
                  fontSize: 25,
                  fontWeight: "800",
                  letterSpacing: -0.5,
                  numberOfLines: 2,
                }}
              >
                {snapshot().desiredHost?.name ?? snapshot().host?.name ?? tr("hostUnknown")}
              </Text>
              <Text style={{ color: t("muted-foreground"), fontSize: 14, lineHeight: 20 }}>
                {errorText(snapshot().lastError, tr)}
              </Text>
              <If when={snapshot().settings.developerMode}>
                <Text style={errorCode()}>
                  {`error=${snapshot().lastError ?? "unknown"}`}
                </Text>
              </If>
              <View style={{ gap: 10, marginTop: 2 }}>
                <Button
                  label={tr("reconnectLast", {
                    name:
                      snapshot().desiredHost?.name ??
                      snapshot().settings.lastName ??
                      tr("hostUnknown"),
                  })}
                  icon={Bluetooth}
                  variant="primary"
                  size="lg"
                  onPress={retryLast}
                />
                <View style={{ flexDirection: "row", gap: 10 }}>
                  <Button
                    label={tr("changeDevice")}
                    variant="secondary"
                    size="md"
                    grow
                    onPress={() => nav.push({ name: "devices" })}
                  />
                  <If when={snapshot().settings.developerMode}>
                    <Button
                      label={tr("diagnostics")}
                      variant="ghost"
                      size="md"
                      grow
                      onPress={() => nav.push({ name: "diagnostics" })}
                    />
                  </If>
                </View>
              </View>
            </Card>
          </If>

          <If
            when={
              supported() &&
              !permissionMissing() &&
              !bluetoothOff() &&
              snapshot().state === "unavailable" &&
              snapshot().reason !== "initializing" &&
              snapshot().reason !== "permissionRequired" &&
              snapshot().reason !== "bluetoothOff"
            }
          >
            <Card style={{ gap: 14 }}>
              <View style={iconCircle()}>
                <Icon icon={Bluetooth} tint={t("muted-foreground")} size={24} />
              </View>
              <Text style={heroTitle()}>{tr("profileTitle")}</Text>
              <Button
                label={tr("retry")}
                variant="primary"
                size="lg"
                onPress={retryLast}
                style={{ marginTop: 4 }}
              />
            </Card>
          </If>

          <If
            when={
              supported() &&
              !permissionMissing() &&
              !bluetoothOff() &&
              snapshot().state === "unavailable" &&
              snapshot().reason === "initializing"
            }
          >
            <Card style={{ gap: 10 }}>
              <Dot color={t("brand")} />
              <Text style={heroTitle()}>{tr("initializingTitle")}</Text>
            </Card>
          </If>

          <If
            when={
              supported() &&
              !permissionMissing() &&
              !bluetoothOff() &&
              (snapshot().state === "idle" || snapshot().state === "ready") &&
              snapshot().settings.lastAddress.length > 0
            }
          >
            <Card style={{ gap: 16 }}>
              <View style={{ flexDirection: "row", alignItems: "center", gap: 8 }}>
                <Dot color={t("muted-foreground")} />
                <Text style={{ color: t("muted-foreground"), fontSize: 13, fontWeight: "700", letterSpacing: 0.4 }}>
                  {tr("lastDevice")}
                </Text>
              </View>
              <View>
                <Text style={hostTitle()}>
                  {snapshot().settings.lastName || tr("hostUnknown")}
                </Text>
                <Text style={monoAddress()}>{snapshot().settings.lastAddress}</Text>
              </View>
              <View style={{ gap: 10 }}>
                <Button
                  label={tr("connectLast", {
                    name: snapshot().settings.lastName || tr("hostUnknown"),
                  })}
                  icon={Bluetooth}
                  variant="primary"
                  size="lg"
                  onPress={retryLast}
                />
                <Button
                  label={tr("changeDevice")}
                  variant="secondary"
                  size="md"
                  onPress={() => nav.push({ name: "devices" })}
                />
              </View>
            </Card>
          </If>

          <If
            when={
              supported() &&
              !permissionMissing() &&
              !bluetoothOff() &&
              (snapshot().state === "idle" || snapshot().state === "ready") &&
              snapshot().settings.lastAddress.length === 0
            }
          >
            <Card style={{ gap: 16 }}>
              <Text
                style={{
                  color: t("foreground"),
                  fontSize: 28,
                  fontWeight: "800",
                  letterSpacing: -0.7,
                  lineHeight: 34,
                }}
              >
                {tr("setupTitle")}
              </Text>
              <View
                style={{
                  flexDirection: "row",
                  alignItems: "center",
                  justifyContent: "center",
                  paddingVertical: 10,
                }}
              >
                <View
                  style={{
                    width: 64,
                    height: 64,
                    borderRadius: 20,
                    backgroundColor: t("accent"),
                    alignItems: "center",
                    justifyContent: "center",
                  }}
                >
                  <Icon icon={Smartphone} size={30} tint={t("brand")} />
                </View>
                <View
                  style={{
                    width: 120,
                    flexDirection: "row",
                    alignItems: "center",
                    paddingHorizontal: 8,
                  }}
                >
                  <View style={{ flex: 1, height: 2, backgroundColor: t("border") }} />
                  <View
                    style={{
                      width: 34,
                      height: 34,
                      borderRadius: 17,
                      backgroundColor: t("card"),
                      borderWidth: 1,
                      borderColor: t("border"),
                      alignItems: "center",
                      justifyContent: "center",
                    }}
                  >
                    <Icon icon={Bluetooth} size={16} tint={t("foreground")} />
                  </View>
                  <View style={{ flex: 1, height: 2, backgroundColor: t("border") }} />
                </View>
                <View
                  style={{
                    width: 64,
                    height: 64,
                    borderRadius: 20,
                    backgroundColor: t("muted"),
                    alignItems: "center",
                    justifyContent: "center",
                  }}
                >
                  <Icon icon={Tablet} size={30} tint={t("foreground")} />
                </View>
              </View>
              <Button
                label={tr("addDevice")}
                icon={Plus}
                variant="primary"
                size="lg"
                onPress={() => nav.push({ name: "devices" })}
              />
            </Card>
          </If>

          <Card style={{ gap: 13, padding: 18 }}>
            <View style={{ flexDirection: "row", alignItems: "center", gap: 8 }}>
              <Icon icon={Volume2} size={15} tint={t("muted-foreground")} />
              <Text
                style={{
                  flex: 1,
                  color: t("muted-foreground"),
                  fontSize: 13,
                  fontWeight: "600",
                  letterSpacing: 0.1,
                  numberOfLines: 1,
                }}
              >
                {tr("keyGuideHint")}
              </Text>
            </View>
            <View style={{ flexDirection: "row", alignItems: "center", gap: 16 }}>
              <VolumeKeyFigure />
              <View style={{ flex: 1, gap: 11 }}>
                <View style={keyLegendRow()}>
                  <Text style={keyLegendKey()}>{tr("volumeUp")}</Text>
                  <Text style={keyLegendArrow()}>→</Text>
                  <View style={{ flexDirection: "row", alignItems: "baseline", gap: 6 }}>
                    <Text style={keyLegendAction()}>{guide().upTitle}</Text>
                    <Text style={keyLegendUsage()}>{guide().upUsage}</Text>
                  </View>
                </View>
                <View style={keyLegendRow()}>
                  <Text style={keyLegendKey()}>{tr("volumeDown")}</Text>
                  <Text style={keyLegendArrow()}>→</Text>
                  <View style={{ flexDirection: "row", alignItems: "baseline", gap: 6 }}>
                    <Text style={keyLegendAction()}>{guide().downTitle}</Text>
                    <Text style={keyLegendUsage()}>{guide().downUsage}</Text>
                  </View>
                </View>
              </View>
            </View>
          </Card>

          <If
            when={
              snapshot().state === "connected" && !snapshot().service.accessibilityEnabled
            }
          >
            <View
              style={{
                flexDirection: "row",
                alignItems: "center",
                gap: 12,
                backgroundColor: t("card"),
                borderWidth: 1,
                borderColor: t("border"),
                borderRadius: 18,
                paddingHorizontal: 14,
                paddingVertical: 12,
              }}
            >
              <View
                style={{
                  width: 38,
                  height: 38,
                  borderRadius: 19,
                  backgroundColor: t("muted"),
                  alignItems: "center",
                  justifyContent: "center",
                }}
              >
                <Icon icon={Accessibility} tint={t("foreground")} size={19} />
              </View>
              <Text style={{ flex: 1, color: t("foreground"), fontSize: 15, fontWeight: "600" }}>
                {tr("accessibilityHomeTitle")}
              </Text>
              <Button
                label={tr("accessibilityEnable")}
                variant="secondary"
                size="sm"
                onPress={() => act("openAccessibilitySettings")}
              />
            </View>
          </If>

          <If when={snapshot().settings.developerMode}>
            <View
              role="button"
              onPress={() => nav.push({ name: "diagnostics" })}
              activeStyle={{ opacity: 0.7 }}
              style={{
                flexDirection: "row",
                alignItems: "center",
                gap: 12,
                backgroundColor: t("card"),
                borderWidth: 1,
                borderColor: t("border"),
                borderRadius: 18,
                paddingHorizontal: 14,
                paddingVertical: 12,
              }}
            >
              <View
                style={{
                  width: 38,
                  height: 38,
                  borderRadius: 19,
                  backgroundColor: t("muted"),
                  alignItems: "center",
                  justifyContent: "center",
                }}
              >
                <Icon icon={Bug} tint={t("foreground")} size={18} />
              </View>
              <Text style={{ flex: 1, color: t("foreground"), fontSize: 15, fontWeight: "600" }}>
                {tr("diagnostics")}
              </Text>
              <Icon icon={ChevronRight} size={18} tint={t("muted-foreground")} />
            </View>
          </If>
        </View>
      </Scroll>
    </NavPage>
  );
}

function iconCircle() {
  return {
    width: 48,
    height: 48,
    borderRadius: 24,
    backgroundColor: t("muted"),
    alignItems: "center" as const,
    justifyContent: "center" as const,
  };
}

function brandIconCircle() {
  return {
    width: 48,
    height: 48,
    borderRadius: 24,
    backgroundColor: t("accent"),
    alignItems: "center" as const,
    justifyContent: "center" as const,
  };
}

function heroTitle() {
  return {
    color: t("foreground"),
    fontSize: 24,
    fontWeight: "800" as const,
    letterSpacing: -0.5,
  };
}

function hostTitle() {
  return {
    color: t("foreground"),
    fontSize: 28,
    fontWeight: "800" as const,
    letterSpacing: -0.6,
    numberOfLines: 2,
  };
}

function monoAddress() {
  return {
    color: t("muted-foreground"),
    fontSize: 11,
    fontFamily: "monospace",
    marginTop: 6,
    letterSpacing: 0.3,
  };
}

function errorCode() {
  return {
    color: t("muted-foreground"),
    fontSize: 11,
    fontFamily: "monospace",
    backgroundColor: t("muted"),
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 8,
    alignSelf: "flex-start" as const,
  };
}

function keyLegendRow() {
  return {
    flexDirection: "row" as const,
    alignItems: "baseline" as const,
    gap: 8,
  };
}

function keyLegendKey() {
  return {
    color: t("foreground"),
    fontSize: 14,
    fontWeight: "600" as const,
    lineHeight: 20,
  };
}

function keyLegendArrow() {
  return {
    color: t("faint"),
    fontSize: 13,
    lineHeight: 20,
  };
}

function keyLegendAction() {
  return {
    color: t("foreground"),
    fontSize: 18,
    fontWeight: "700" as const,
    lineHeight: 24,
    letterSpacing: -0.2,
  };
}

function keyLegendUsage() {
  return {
    color: t("muted-foreground"),
    fontSize: 11,
    lineHeight: 16,
    fontFamily: "monospace",
    letterSpacing: 0.2,
  };
}

function VolumeKeyFigure() {
  return (
    <Canvas
      style={{ width: 48, height: 84, flexShrink: 0, opacity: 0.72 }}
      draw={(cx: any) => {
        cx.strokeStyle = t("foreground");
        cx.lineWidth = 1.5;
        cx.lineCap = "round";
        cx.lineJoin = "round";

        // Phone silhouette.
        cx.beginPath();
        cx.roundRect(5.75, 5.75, 25.5, 72.5, 8.25);
        cx.stroke();
        cx.beginPath();
        cx.moveTo(13, 14);
        cx.lineTo(24, 14);
        cx.stroke();

        // Side volume rocker with + and −.
        cx.beginPath();
        cx.roundRect(31, 18, 12, 47, 6);
        cx.stroke();
        cx.beginPath();
        cx.moveTo(37, 29);
        cx.lineTo(37, 37);
        cx.moveTo(33, 33);
        cx.lineTo(41, 33);
        cx.moveTo(33, 51);
        cx.lineTo(41, 51);
        cx.stroke();
      }}
    />
  );
}
