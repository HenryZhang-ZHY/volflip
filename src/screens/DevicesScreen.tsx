import type { Host } from "../types";
import { computed, effect, Scroll, Text, View } from "nsh";
import { NavPage } from "nsh/base";

import { translator, type Translator } from "../i18n";
import { nav } from "../nav";
import {
  act,
  connectTo,
  hosts,
  hostsError,
  hostsLoaded,
  refreshHosts,
  requestBluetoothAccess,
  showNotice,
  snapshot,
} from "../store";
import { PageHeader } from "../ui/header";
import { Bluetooth, ChevronRight, Icon, RefreshCw, Smartphone } from "../ui/icons";
import { Button, Card, EmptyCard, Pill } from "../ui/kit";
import { t } from "../ui/theme";

export function DevicesScreen() {
  const tr: Translator = (key, vars) => translator(snapshot().locale)(key, vars);
  const canList = computed(
    () =>
      snapshot().permissions.bluetooth === "granted" &&
      snapshot().bluetooth.available &&
      snapshot().bluetooth.enabled,
  );

  effect(() => {
    if (canList()) refreshHosts();
  });

  async function allowBluetooth() {
    const ok = await requestBluetoothAccess();
    if (!ok) showNotice(tr("noticePermissionDenied"));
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
          <Text style={{ color: t("muted-foreground"), fontSize: 13, lineHeight: 20 }}>
            {tr("devicesSubtitle")}
          </Text>

          <If when={snapshot().permissions.bluetooth !== "granted"}>
            <EmptyCard
              icon={Bluetooth}
              title={tr("permissionTitle")}
              body={tr("permissionBody")}
            >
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
              snapshot().permissions.bluetooth === "granted" &&
              !snapshot().bluetooth.available
            }
          >
            <EmptyCard icon={Smartphone} title={tr("profileTitle")} body={tr("profileBody")} />
          </If>

          <If
            when={
              snapshot().permissions.bluetooth === "granted" &&
              snapshot().bluetooth.available &&
              !snapshot().bluetooth.enabled
            }
          >
            <EmptyCard
              icon={Bluetooth}
              title={tr("bluetoothOffTitle")}
              body={tr("bluetoothOffBody")}
            >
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

          <If when={canList() && !hostsLoaded()}>
            <Card style={{ flexDirection: "row", alignItems: "center", gap: 12, padding: 18 }}>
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
                <Icon icon={RefreshCw} tint={t("muted-foreground")} size={18} />
              </View>
              <Text style={{ color: t("muted-foreground"), fontSize: 14 }}>
                {tr("devicesLoading")}
              </Text>
            </Card>
          </If>

          <If
            when={
              canList() &&
              hostsLoaded() &&
              hostsError() === "" &&
              hosts().length === 0
            }
          >
            <EmptyCard
              icon={Bluetooth}
              title={tr("devicesEmptyTitle")}
              body={tr("devicesEmptyBody")}
            >
              <Button
                label={tr("pairInSettings")}
                icon={Bluetooth}
                variant="primary"
                size="lg"
                onPress={() => act("openBluetoothSettings")}
              />
              <Button
                label={tr("refreshList")}
                variant="secondary"
                size="md"
                onPress={refreshHosts}
              />
            </EmptyCard>
          </If>

          <If when={canList() && hostsLoaded() && hosts().length > 0}>
            <View style={{ gap: 10 }}>
              <Each of={hosts()}>
                {(item) => <HostRow host={item()} />}
              </Each>
            </View>
          </If>

          <If when={canList()}>
            <View style={{ gap: 10, marginTop: 4 }}>
              <Text
                style={{
                  color: t("muted-foreground"),
                  fontSize: 12,
                  lineHeight: 18,
                  paddingHorizontal: 4,
                }}
              >
                {tr("pairHelp")}
              </Text>
              <View style={{ flexDirection: "row", gap: 10 }}>
                <Button
                  label={tr("pairInSettings")}
                  variant="secondary"
                  size="md"
                  grow
                  onPress={() => act("openBluetoothSettings")}
                />
                <Button
                  label={tr("refreshList")}
                  variant="ghost"
                  size="md"
                  grow
                  onPress={refreshHosts}
                />
              </View>
            </View>
          </If>
        </View>
      </Scroll>
    </NavPage>
  );
}

function HostRow(props: { host: Host }) {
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
        paddingVertical: 14,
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
