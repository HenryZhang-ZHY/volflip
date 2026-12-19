import type { DiscoveredDevice, DiscoverySnapshot, Host } from "../types";
import { cleanup, computed, effect, Scroll, signal, Text, View } from "nsh";
import { NavPage } from "nsh/base";

import { defaultDiscovery } from "../types";
import { translator, type Translator } from "../i18n";
import { nav } from "../nav";
import {
  act,
  connectTo,
  fetchDiscovery,
  hosts,
  refreshHosts,
  requestBluetoothAccess,
  showNotice,
  snapshot,
} from "../store";
import { PageHeader } from "../ui/header";
import {
  Bluetooth,
  ChevronRight,
  Icon,
  Radio,
  Search,
  Smartphone,
  SquareStop,
} from "../ui/icons";
import { Button, Card, Dot, EmptyCard, Pill, SectionLabel } from "../ui/kit";
import { t } from "../ui/theme";

export function DevicesScreen() {
  const tr: Translator = (key, vars) => translator(snapshot().locale)(key, vars);
  const discovery = signal<DiscoverySnapshot>(defaultDiscovery);
  const scanRequested = signal(false);
  let lastBondVersion = -1;

  const canList = computed(
    () =>
      snapshot().permissions.bluetooth === "granted" &&
      snapshot().bluetooth.available &&
      snapshot().bluetooth.enabled,
  );
  const ready = () => canList() && !nearbyMissing();

  effect(() => {
    if (canList()) refreshHosts();
  });

  effect(() => {
    const poll = () => {
      const next = fetchDiscovery();
      discovery.set(next);
      if (next.bondVersion !== lastBondVersion) {
        if (lastBondVersion !== -1) {
          refreshHosts();
          if (!next.scanning && next.devices.filter((d) => d.bondState !== 12).length === 0) {
            scanRequested.set(false);
          }
        }
        lastBondVersion = next.bondVersion;
      }
    };
    poll();
    const id = setInterval(poll, 600);
    cleanup(() => {
      clearInterval(id);
      if (scanRequested()) act("stopScan");
      if (snapshot().service.pairing || discovery().pairing) act("stopPairing");
    });
  });

  const nearbyMissing = () => {
    const snap = snapshot();
    if (snap.device.sdk > 0 && snap.device.sdk < 31) {
      return snap.permissions.bluetooth !== "granted";
    }
    return (
      snap.permissions.bluetooth !== "granted" ||
      snap.permissions.scan !== "granted" ||
      snap.permissions.advertise !== "granted"
    );
  };
  const scanSupported = () => {
    const sdk = snapshot().device.sdk;
    return sdk === 0 || sdk >= 31;
  };
  const pairingActive = () => snapshot().service.pairing || discovery().pairing;
  const nearby = () => discovery().devices.filter((d) => d.bondState !== 12);
  const showNearby = () =>
    scanRequested() || discovery().scanning || nearby().length > 0;

  async function allowBluetooth() {
    const ok = await requestBluetoothAccess();
    if (!ok) showNotice(tr("noticePermissionDenied"));
  }

  async function startDiscoverable() {
    if (nearbyMissing()) {
      const ok = await requestBluetoothAccess();
      if (!ok) {
        showNotice(tr("noticePermissionDenied"));
        return;
      }
    }
    const reply = act("startPairing");
    if (!reply.ok) showNotice(tr("noticeError"));
  }

  async function startScan() {
    if (nearbyMissing()) {
      const ok = await requestBluetoothAccess();
      if (!ok) {
        showNotice(tr("noticePermissionDenied"));
        return;
      }
    }
    const reply = act("startScan");
    if (reply.ok) {
      scanRequested.set(true);
      discovery.set({ ...discovery(), scanning: true });
    } else if (reply.error === "permission_required") {
      showNotice(tr("noticePermissionDenied"));
    } else {
      showNotice(tr("noticeScanFailed"));
    }
  }

  function stopScan() {
    act("stopScan");
    discovery.set({ ...discovery(), scanning: false });
    scanRequested.set(false);
  }

  async function startSearch() {
    if (discovery().scanning) stopScan();
    else await startScan();
  }

  function pairWith(device: DiscoveredDevice) {
    const reply = act("pairDevice", { address: device.address, name: device.name });
    if (!reply.ok) {
      showNotice(
        reply.error === "permission_required"
          ? tr("noticePermissionDenied")
          : tr("noticePairFailed"),
      );
      return;
    }
    discovery.set({
      ...discovery(),
      pairingAddress: device.address,
      pairingName: device.name,
    });
  }

  return (
    <NavPage
      title={tr("devicesTitle")}
      header={<PageHeader title={tr("devicesTitle")} />}
      headerClass="bg-background text-foreground"
      class="bg-background"
      style={{ flex: 1 }}
    >
      <Scroll style={{ flex: 1 }} class="bg-background">
        <View style={{ padding: 20, paddingBottom: 40, gap: 14 }}>
          <If when={nearbyMissing()}>
            <EmptyCard icon={Bluetooth} title={tr("permissionTitle")}>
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
            </EmptyCard>
          </If>

          <If
            when={
              !nearbyMissing() &&
              !snapshot().bluetooth.available
            }
          >
            <EmptyCard icon={Smartphone} title={tr("profileTitle")} />
          </If>

          <If
            when={
              !nearbyMissing() &&
              snapshot().bluetooth.available &&
              !snapshot().bluetooth.enabled
            }
          >
            <EmptyCard icon={Bluetooth} title={tr("bluetoothOffTitle")}>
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
            </EmptyCard>
          </If>

          <If when={ready() && pairingActive()}>
            <Card style={{ borderColor: t("brand"), gap: 14 }}>
              <View style={{ flexDirection: "row", alignItems: "center", gap: 12 }}>
                <View
                  style={{
                    width: 44,
                    height: 44,
                    borderRadius: 22,
                    backgroundColor: t("accent"),
                    alignItems: "center",
                    justifyContent: "center",
                  }}
                >
                  <Icon icon={Radio} size={22} tint={t("brand")} />
                </View>
                <View style={{ flex: 1, gap: 2 }}>
                  <Text style={{ color: t("foreground"), fontSize: 18, fontWeight: "700" }}>
                    {tr("pairingTitle")}
                  </Text>
                  <Text style={{ color: t("foreground"), fontSize: 14 }}>
                    {tr("pairingInstruction")}
                  </Text>
                </View>
              </View>
              <View
                style={{
                  flexDirection: "row",
                  alignItems: "center",
                  justifyContent: "space-between",
                }}
              >
                <View style={{ flexDirection: "row", alignItems: "center", gap: 6 }}>
                  <Dot
                    size={7}
                    color={snapshot().bluetooth.discoverable ? t("success") : t("warning")}
                  />
                  <Text style={{ color: t("muted-foreground"), fontSize: 12 }}>
                    {snapshot().bluetooth.discoverable
                      ? tr("discoverableOn")
                      : tr("discoverableWaiting")}
                  </Text>
                </View>
                <Button
                  label={tr("cancel")}
                  variant="ghost"
                  size="sm"
                  onPress={() => act("stopPairing")}
                />
              </View>
            </Card>
          </If>

          <If when={ready() && !pairingActive()}>
            <View style={{ gap: 10 }}>
              <Button
                label={tr("makeDiscoverable")}
                icon={Radio}
                variant="brand"
                size="lg"
                onPress={startDiscoverable}
              />
              <If when={scanSupported()}>
                <Button
                  icon={discovery().scanning ? SquareStop : Search}
                  label={discovery().scanning ? tr("stopSearch") : tr("searchNearby")}
                  variant="secondary"
                  size="lg"
                  onPress={startSearch}
                />
              </If>
            </View>
          </If>

          <If when={ready() && !pairingActive() && showNearby()}>
            <View style={{ gap: 8 }}>
              <View
                style={{
                  flexDirection: "row",
                  alignItems: "center",
                  justifyContent: "space-between",
                }}
              >
                <SectionLabel>{tr("nearbyTitle")}</SectionLabel>
                <If when={!discovery().scanning && nearby().length > 0}>
                  <Button
                    label={tr("rescan")}
                    variant="ghost"
                    size="sm"
                    onPress={startScan}
                  />
                </If>
              </View>
              <If
                when={nearby().length === 0}
                else={
                  <View style={{ gap: 10 }}>
                    <Each of={nearby()}>
                      {(item) => <NearbyRow device={item()} />}
                    </Each>
                  </View>
                }
              >
                <Card style={{ padding: 18, alignItems: "center" }}>
                  <Text style={{ color: t("muted-foreground"), fontSize: 14 }}>
                    {discovery().scanning ? tr("nearbyScanning") : tr("nearbyEmpty")}
                  </Text>
                </Card>
              </If>
            </View>
          </If>

          <If when={ready() && hosts().length > 0}>
            <View style={{ gap: 8 }}>
              <SectionLabel>{tr("hostsTitle")}</SectionLabel>
              <View style={{ gap: 10 }}>
                <Each of={hosts()}>
                  {(item) => <PairedRow host={item()} />}
                </Each>
              </View>
            </View>
          </If>

          <If when={ready() && !pairingActive()}>
            <Button
              label={tr("systemBluetoothSettings")}
              variant="ghost"
              size="sm"
              onPress={() => act("openBluetoothSettings")}
              style={{ alignSelf: "center" }}
            />
          </If>
        </View>
      </Scroll>
    </NavPage>
  );

  function NearbyRow(props: { device: DiscoveredDevice }) {
    const tr: Translator = (key, vars) => translator(snapshot().locale)(key, vars);
    const bonding = () =>
      discovery().pairingAddress === props.device.address ||
      props.device.bondState === 11;
    return (
      <View
        role="button"
        accessibilityLabel={props.device.name}
        onPress={() => {
          if (!bonding()) pairWith(props.device);
        }}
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
          paddingVertical: 13,
        }}
      >
        <View
          style={{
            width: 42,
            height: 42,
            borderRadius: 21,
            backgroundColor: t("muted"),
            alignItems: "center",
            justifyContent: "center",
          }}
        >
          <Icon icon={Bluetooth} size={20} tint={t("muted-foreground")} />
        </View>
        <View style={{ flex: 1, gap: 3 }}>
          <Text
            style={{
              color: t("foreground"),
              fontSize: 16,
              fontWeight: "600",
              numberOfLines: 1,
            }}
          >
            {props.device.name || tr("deviceUnnamed")}
          </Text>
          <Text
            style={{
              color: t("muted-foreground"),
              fontSize: 11,
              fontFamily: "monospace",
              letterSpacing: 0.2,
            }}
          >
            {props.device.address}
          </Text>
        </View>
        <If when={bonding()}>
          <Pill tone="brand">{tr("pairing")}</Pill>
        </If>
        <If when={!bonding()}>
          <View
            style={{
              height: 34,
              paddingHorizontal: 14,
              borderRadius: 12,
              backgroundColor: t("accent"),
              alignItems: "center",
              justifyContent: "center",
            }}
          >
            <Text style={{ color: t("brand"), fontSize: 13, fontWeight: "700" }}>
              {tr("pair")}
            </Text>
          </View>
        </If>
      </View>
    );
  }

  function PairedRow(props: { host: Host }) {
    const tr: Translator = (key, vars) => translator(snapshot().locale)(key, vars);
    const connected = () =>
      snapshot().state === "connected" && snapshot().host?.address === props.host.address;
    const connecting = () =>
      snapshot().state === "connecting" &&
      snapshot().desiredHost?.address === props.host.address;
    return (
      <View
        role="button"
        accessibilityLabel={props.host.name}
        onPress={() => {
          connectTo(props.host);
          nav.pop();
        }}
        activeStyle={{ opacity: 0.7 }}
        style={{
          flexDirection: "row",
          alignItems: "center",
          gap: 12,
          backgroundColor: t("card"),
          borderWidth: 1,
          borderColor: connected() ? t("brand") : t("border"),
          borderRadius: 18,
          paddingHorizontal: 16,
          paddingVertical: 13,
        }}
      >
        <View
          style={{
            width: 42,
            height: 42,
            borderRadius: 21,
            backgroundColor: connected() ? t("accent") : t("muted"),
            alignItems: "center",
            justifyContent: "center",
          }}
        >
          <Icon
            icon={Bluetooth}
            size={20}
            tint={connected() ? t("brand") : t("muted-foreground")}
          />
        </View>
        <View style={{ flex: 1, gap: 3 }}>
          <Text
            style={{
              color: t("foreground"),
              fontSize: 16,
              fontWeight: "600",
              numberOfLines: 1,
            }}
          >
            {props.host.name || tr("deviceUnnamed")}
          </Text>
          <Text
            style={{
              color: t("muted-foreground"),
              fontSize: 11,
              fontFamily: "monospace",
              letterSpacing: 0.2,
            }}
          >
            {props.host.address}
          </Text>
        </View>
        <If when={connected()}>
          <Pill tone="success">{tr("deviceConnectedBadge")}</Pill>
        </If>
        <If when={!connected() && connecting()}>
          <Pill tone="brand">{tr("deviceConnectingBadge")}</Pill>
        </If>
        <If when={!connected() && !connecting()}>
          <Icon icon={ChevronRight} size={18} tint={t("muted-foreground")} />
        </If>
      </View>
    );
  }
}
