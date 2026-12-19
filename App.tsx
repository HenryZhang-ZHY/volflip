import { cleanup, effect, mount, platform, Text, View } from "nsh";
import { Window } from "nsh/desktop";
import { NavStack } from "nsh/base";
import { promptForUpdate } from "nsh/updater";

import { translator } from "./src/i18n";
import { nav } from "./src/nav";
import { DevicesScreen } from "./src/screens/DevicesScreen";
import { DiagnosticsScreen } from "./src/screens/DiagnosticsScreen";
import { FocusScreen } from "./src/screens/FocusScreen";
import { HomeScreen } from "./src/screens/HomeScreen";
import { SettingsScreen } from "./src/screens/SettingsScreen";
import {
  connectTo,
  focusOpen,
  loaded,
  notice,
  refreshSnapshot,
  snapshot,
} from "./src/store";
import { t } from "./src/ui/theme";

let autoConnectAttempted = false;

function MainShell() {
  return (
    <NavStack state={nav} style={{ flex: 1 }} class="bg-background">
      {(route) => {
        switch (route.name) {
          case "home":
            return <HomeScreen />;
          case "devices":
            return <DevicesScreen />;
          case "settings":
            return <SettingsScreen />;
          case "diagnostics":
            return <DiagnosticsScreen />;
        }
      }}
    </NavStack>
  );
}

function NoticeToast() {
  return (
    <If when={notice().length > 0}>
      <View
        style={{
          position: "absolute",
          left: 0,
          right: 0,
          bottom: 30,
          alignItems: "center",
          pointerEvents: "none",
        }}
      >
        <View
          style={{
            backgroundColor: t("primary"),
            paddingHorizontal: 16,
            paddingVertical: 10,
            borderRadius: 999,
          }}
        >
          <Text
            style={{
              color: t("primary-foreground"),
              fontSize: 13,
              fontWeight: "600",
            }}
          >
            {notice()}
          </Text>
        </View>
      </View>
    </If>
  );
}

function App() {
  // Poll the native side often enough for live connection feedback.
  effect(() => {
    refreshSnapshot();
    const id = setInterval(refreshSnapshot, 350);
    cleanup(() => clearInterval(id));
  });

  // Reconnect to the last reader once per app launch when auto-reconnect is on.
  effect(() => {
    const snap = snapshot();
    if (!loaded()) return;
    if (snap.state === "connected" || snap.state === "connecting") {
      autoConnectAttempted = true;
      return;
    }
    if (autoConnectAttempted) return;
    if (!snap.settings.autoConnect || !snap.settings.lastAddress) return;
    if (snap.permissions.bluetooth !== "granted" || !snap.bluetooth.enabled) return;
    if (snap.state === "idle" || snap.state === "ready" || snap.state === "failed") {
      autoConnectAttempted = true;
      connectTo({ address: snap.settings.lastAddress, name: snap.settings.lastName });
    }
  });

  // NSH's native update prompt checks GitHub Releases on Android.
  effect(() => {
    if (platform.os === "android") {
      void promptForUpdate({ quiet: true, locale: "zh-CN" });
    }
  });

  const web = platform.os === "web";

  return (
    <Window id="main" title="VolFlip" defaultSize={{ width: 460, height: 900 }}>
      <View
        style={{
          flex: 1,
          alignItems: web ? "center" : "stretch",
          backgroundColor: web ? t("muted") : t("background"),
        }}
      >
        <View
          style={{
            flex: 1,
            width: web ? 440 : "100%",
            backgroundColor: t("background"),
            overflow: "hidden",
          }}
        >
          <If
            when={loaded()}
            else={
              <View
                style={{
                  flex: 1,
                  alignItems: "center",
                  justifyContent: "center",
                  gap: 10,
                }}
              >
                <Text
                  style={{
                    color: t("foreground"),
                    fontSize: 30,
                    fontWeight: "800",
                    letterSpacing: -0.8,
                  }}
                >
                  VolFlip
                </Text>
                <Text style={{ color: t("muted-foreground"), fontSize: 13 }}>
                  {translator(snapshot().locale)("loading")}
                </Text>
              </View>
            }
          >
            <If when={focusOpen()} else={<MainShell />}>
              <FocusScreen />
            </If>
          </If>
          <NoticeToast />
        </View>
      </View>
    </Window>
  );
}

mount(App);
