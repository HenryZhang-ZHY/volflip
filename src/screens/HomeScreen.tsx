import { Scroll, Text, View } from "nsh";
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
  Settings,
  Smartphone,
} from "../ui/icons";
import { Button, Card, Dot, IconButton, KeyCap, Pill } from "../ui/kit";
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
          {/* Unsupported Android version */}
          <If when={!supported()}>
            <Card style={{ gap: 12 }}>
              <View
                style={{
                  width: 48,
                  height: 48,
                  borderRadius: 24,
                  backgroundColor: t("muted"),
                  alignItems: "center",
                  justifyContent: "center",
                }}
              >
                <Icon icon={Smartphone} tint={t("muted-foreground")} size={24} />
              </View>
              <Text style={{ color: t("foreground"), fontSize: 24, fontWeight: "800", letterSpacing: -0.5 }}>
                {tr("unsupportedTitle")}
              </Text>
              <Text style={{ color: t("muted-foreground"), fontSize: 14, lineHeight: 21 }}>
                {tr("unsupportedBody")}
              </Text>
            </Card>
          </If>

          {/* Permission required */}
          <If when={supported() && permissionMissing()}>
            <Card style={{ gap: 14 }}>
              <View
                style={{
                  width: 48,
                  height: 48,
                  borderRadius: 24,
                  backgroundColor: t("accent"),
                  alignItems: "center",
                  justifyContent: "center",
                }}
              >
                <Icon icon={Bluetooth} tint={t("brand")} size={24} />
              </View>
              <Text style={{ color: t("foreground"), fontSize: 24, fontWeight: "800", letterSpacing: -0.5 }}>
                {tr("permissionTitle")}
              </Text>
              <Text style={{ color: t("muted-foreground"), fontSize: 14, lineHeight: 21 }}>
                {tr("permissionBody")}
              </Text>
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

          {/* Bluetooth off */}
          <If when={supported() && bluetoothOff()}>
            <Card style={{ gap: 14 }}>
              <View
                style={{
                  width: 48,
                  height: 48,
                  borderRadius: 24,
                  backgroundColor: t("muted"),
                  alignItems: "center",
                  justifyContent: "center",
                }}
              >
                <Icon icon={Bluetooth} tint={t("muted-foreground")} size={24} />
              </View>
              <Text style={{ color: t("foreground"), fontSize: 24, fontWeight: "800", letterSpacing: -0.5 }}>
                {tr("bluetoothOffTitle")}
              </Text>
              <Text style={{ color: t("muted-foreground"), fontSize: 14, lineHeight: 21 }}>
                {tr("bluetoothOffBody")}
              </Text>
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

          {/* Connected */}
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
                <Text
                  style={{
                    color: t("muted-foreground"),
                    fontSize: 11,
                    fontFamily: "monospace",
                    marginTop: 6,
                    letterSpacing: 0.3,
                  }}
                >
                  {snapshot().host?.address ?? ""}
                </Text>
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

          {/* Connecting */}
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
                <Text
                  style={{
                    color: t("foreground"),
                    fontSize: 28,
                    fontWeight: "800",
                    letterSpacing: -0.6,
                    numberOfLines: 2,
                  }}
                >
                  {snapshot().desiredHost?.name ?? snapshot().host?.name ?? tr("hostUnknown")}
                </Text>
                <Text
                  style={{
                    color: t("muted-foreground"),
                    fontSize: 11,
                    fontFamily: "monospace",
                    marginTop: 6,
                  }}
                >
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

          {/* Failed */}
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
              <Text style={{ color: t("muted-foreground"), fontSize: 14, lineHeight: 21 }}>
                {errorText(snapshot().lastError, tr)}
              </Text>
              <If when={snapshot().settings.developerMode}>
                <Text
                  style={{
                    color: t("muted-foreground"),
                    fontSize: 11,
                    fontFamily: "monospace",
                    backgroundColor: t("muted"),
                    paddingHorizontal: 10,
                    paddingVertical: 6,
                    borderRadius: 8,
                    alignSelf: "flex-start",
                  }}
                >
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

          {/* Bluetooth HID service unavailable */}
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
            <Card style={{ gap: 12 }}>
              <View
                style={{
                  width: 48,
                  height: 48,
                  borderRadius: 24,
                  backgroundColor: t("muted"),
                  alignItems: "center",
                  justifyContent: "center",
                }}
              >
                <Icon icon={Bluetooth} tint={t("muted-foreground")} size={24} />
              </View>
              <Text style={{ color: t("foreground"), fontSize: 23, fontWeight: "800", letterSpacing: -0.5 }}>
                {tr("profileTitle")}
              </Text>
              <Text style={{ color: t("muted-foreground"), fontSize: 14, lineHeight: 21 }}>
                {tr("profileBody")}
              </Text>
              <Button
                label={tr("retry")}
                variant="primary"
                size="lg"
                onPress={retryLast}
                style={{ marginTop: 4 }}
              />
            </Card>
          </If>

          {/* Initializing */}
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
              <Text style={{ color: t("foreground"), fontSize: 23, fontWeight: "800" }}>
                {tr("initializingTitle")}
              </Text>
              <Text style={{ color: t("muted-foreground"), fontSize: 14, lineHeight: 21 }}>
                {tr("initializingBody")}
              </Text>
            </Card>
          </If>

          {/* Idle / ready with a remembered device */}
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
                <Text
                  style={{
                    color: t("foreground"),
                    fontSize: 28,
                    fontWeight: "800",
                    letterSpacing: -0.6,
                    numberOfLines: 2,
                  }}
                >
                  {snapshot().settings.lastName || tr("hostUnknown")}
                </Text>
                <Text
                  style={{
                    color: t("muted-foreground"),
                    fontSize: 11,
                    fontFamily: "monospace",
                    marginTop: 6,
                  }}
                >
                  {snapshot().settings.lastAddress}
                </Text>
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

          {/* First-run / no remembered device */}
          <If
            when={
              supported() &&
              !permissionMissing() &&
              !bluetoothOff() &&
              (snapshot().state === "idle" || snapshot().state === "ready") &&
              snapshot().settings.lastAddress.length === 0
            }
          >
            <Card style={{ gap: 18 }}>
              <View style={{ gap: 8 }}>
                <Text
                  style={{
                    color: t("brand"),
                    fontSize: 12,
                    fontWeight: "700",
                    letterSpacing: 1.2,
                  }}
                >
                  {tr("setupEyebrow")}
                </Text>
                <Text
                  style={{
                    color: t("foreground"),
                    fontSize: 30,
                    fontWeight: "800",
                    letterSpacing: -0.8,
                    lineHeight: 36,
                  }}
                >
                  {tr("setupTitle")}
                </Text>
                <Text style={{ color: t("muted-foreground"), fontSize: 15, lineHeight: 22 }}>
                  {tr("setupBody")}
                </Text>
              </View>
              <Button
                label={tr("chooseDevice")}
                icon={Bluetooth}
                variant="primary"
                size="lg"
                onPress={() => nav.push({ name: "devices" })}
              />
            </Card>

            <Card style={{ gap: 16, padding: 18 }}>
              <Step index="1" title={tr("step1Title")} body={tr("step1Body")} />
              <Step index="2" title={tr("step2Title")} body={tr("step2Body")} />
              <Step index="3" title={tr("step3Title")} body={tr("step3Body")} />
            </Card>
          </If>

          {/* Volume key guide */}
          <Card style={{ gap: 14, padding: 18 }}>
            <Text style={{ color: t("foreground"), fontSize: 14, fontWeight: "700", letterSpacing: 0.1 }}>
              {tr("keyGuideTitle")}
            </Text>
            <View style={{ flexDirection: "row", gap: 10 }}>
              <View
                style={{
                  flex: 1,
                  backgroundColor: t("muted"),
                  borderRadius: 16,
                  padding: 14,
                  gap: 8,
                }}
              >
                <KeyCap label={tr("volumeUp")} />
                <Text style={{ color: t("foreground"), fontSize: 18, fontWeight: "700", letterSpacing: -0.2 }}>
                  {guide().upTitle}
                </Text>
                <Text style={{ color: t("muted-foreground"), fontSize: 11, fontFamily: "monospace" }}>
                  {guide().upUsage}
                </Text>
              </View>
              <View
                style={{
                  flex: 1,
                  backgroundColor: t("muted"),
                  borderRadius: 16,
                  padding: 14,
                  gap: 8,
                }}
              >
                <KeyCap label={tr("volumeDown")} />
                <Text style={{ color: t("foreground"), fontSize: 18, fontWeight: "700", letterSpacing: -0.2 }}>
                  {guide().downTitle}
                </Text>
                <Text style={{ color: t("muted-foreground"), fontSize: 11, fontFamily: "monospace" }}>
                  {guide().downUsage}
                </Text>
              </View>
            </View>
            <Text style={{ color: t("muted-foreground"), fontSize: 12, lineHeight: 18 }}>
              {tr("keyGuideHint")}
            </Text>
          </Card>

          {/* Optional accessibility service hint, only while connected */}
          <If
            when={
              snapshot().state === "connected" && !snapshot().service.accessibilityEnabled
            }
          >
            <Card style={{ gap: 12, padding: 18 }}>
              <View style={{ flexDirection: "row", alignItems: "center", gap: 12 }}>
                <View
                  style={{
                    width: 40,
                    height: 40,
                    borderRadius: 20,
                    backgroundColor: t("muted"),
                    alignItems: "center",
                    justifyContent: "center",
                  }}
                >
                  <Icon icon={Accessibility} tint={t("foreground")} size={20} />
                </View>
                <Text
                  style={{
                    flex: 1,
                    color: t("foreground"),
                    fontSize: 15,
                    fontWeight: "700",
                  }}
                >
                  {tr("accessibilityHomeTitle")}
                </Text>
              </View>
              <Text style={{ color: t("muted-foreground"), fontSize: 13, lineHeight: 20 }}>
                {tr("accessibilityHomeBody")}
              </Text>
              <Button
                label={tr("accessibilityEnable")}
                variant="secondary"
                size="sm"
                onPress={() => act("openAccessibilitySettings")}
                style={{ alignSelf: "flex-start" }}
              />
            </Card>
          </If>

          {/* Developer mode diagnostics entry */}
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
                paddingHorizontal: 16,
                paddingVertical: 14,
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
              <View style={{ flex: 1 }}>
                <Text style={{ color: t("foreground"), fontSize: 15, fontWeight: "600" }}>
                  {tr("diagnostics")}
                </Text>
                <Text style={{ color: t("muted-foreground"), fontSize: 12, marginTop: 2 }}>
                  {tr("devModeOn")}
                </Text>
              </View>
              <Icon icon={ChevronRight} tint={t("muted-foreground")} size={18} />
            </View>
          </If>
        </View>
      </Scroll>
    </NavPage>
  );
}

function Step(props: { index: string; title: string; body: string }) {
  return (
    <View style={{ flexDirection: "row", gap: 12, alignItems: "flex-start" }}>
      <View
        style={{
          width: 26,
          height: 26,
          borderRadius: 13,
          backgroundColor: t("accent"),
          alignItems: "center",
          justifyContent: "center",
          marginTop: 1,
        }}
      >
        <Text style={{ color: t("brand"), fontSize: 12, fontWeight: "800" }}>{props.index}</Text>
      </View>
      <View style={{ flex: 1, gap: 2 }}>
        <Text style={{ color: t("foreground"), fontSize: 15, fontWeight: "600" }}>
          {props.title}
        </Text>
        <Text style={{ color: t("muted-foreground"), fontSize: 13, lineHeight: 19 }}>
          {props.body}
        </Text>
      </View>
    </View>
  );
}
