import { cleanup, effect, signal, Text, View } from "nsh";
import { BackHandler } from "nsh/mobile";

import { translator, type Translator } from "../i18n";
import { act, exitFocus, snapshot } from "../store";
import { keyGuide, usageLabel } from "../ui/derive";
import { ArrowLeft, ArrowRight, Icon, Volume2 } from "../ui/icons";
import { t } from "../ui/theme";

export function FocusScreen() {
  const tr: Translator = (key, vars) => translator(snapshot().locale)(key, vars);
  const pressing = signal(false);
  const now = signal(Date.now());

  effect(() => {
    const id = setInterval(() => now.set(Date.now()), 300);
    cleanup(() => clearInterval(id));
  });

  effect(() => {
    act("setFocusMode", { enabled: true });
    const stop = BackHandler.on("press", () => {
      exitFocus();
      return true;
    });
    cleanup(() => {
      if (typeof stop === "function") stop();
      act("setFocusMode", { enabled: false });
    });
  });

  const connected = () => snapshot().state === "connected";
  const reconnecting = () => snapshot().state === "connecting";
  const hostLabel = () =>
    snapshot().host?.name ?? snapshot().desiredHost?.name ?? tr("hostUnknown");
  const hasAction = () => {
    const last = snapshot().lastAction;
    return last.action != null && now() - last.at < 1600;
  };
  const actionIsNext = () => snapshot().lastAction.action === "next";
  const guide = () => keyGuide(snapshot(), tr);

  function statusText() {
    if (connected()) return tr("focusConnected", { name: hostLabel() });
    if (reconnecting()) return tr("focusReconnecting");
    return tr("focusDisconnected");
  }

  return (
    <View
      style={{
        flex: 1,
        backgroundColor: t("media"),
        paddingTop: 28,
        paddingBottom: 26,
        paddingLeft: 24,
        paddingRight: 24,
      }}
    >
      <View
        style={{
          flexDirection: "row",
          alignItems: "center",
          justifyContent: "space-between",
          gap: 12,
        }}
      >
        <Text
          style={{
            color: t("on-media"),
            fontSize: 12,
            fontWeight: "700",
            letterSpacing: 2.0,
            opacity: 0.62,
          }}
        >
          VOLFLIP
        </Text>
        <View style={{ flexDirection: "row", alignItems: "center", gap: 8 }}>
          <View
            style={{
              width: 8,
              height: 8,
              borderRadius: 4,
              backgroundColor: connected()
                ? t("success")
                : reconnecting()
                  ? t("warning")
                  : t("destructive"),
            }}
          />
          <Text
            style={{
              color: t("on-media"),
              fontSize: 13,
              fontWeight: "600",
              opacity: connected() ? 0.86 : 0.66,
              numberOfLines: 1,
            }}
          >
            {statusText()}
          </Text>
        </View>
      </View>

      <View
        style={{
          flex: 1,
          alignItems: "center",
          justifyContent: "center",
          gap: 16,
          paddingVertical: 20,
        }}
      >
        <If
          when={hasAction()}
          else={
            <View style={{ alignItems: "center", gap: 18 }}>
              <View style={{ opacity: 0.82 }}>
                <Icon icon={Volume2} size={64} tint={t("on-media")} weight={1.6} />
              </View>
              <Text
                style={{
                  color: t("on-media"),
                  fontSize: 25,
                  fontWeight: "700",
                  letterSpacing: -0.3,
                  textAlign: "center",
                }}
              >
                {tr("focusHint")}
              </Text>
            </View>
          }
        >
          <View style={{ alignItems: "center", gap: 14 }}>
            <View style={{ opacity: 0.94 }}>
              <Icon
                icon={actionIsNext() ? ArrowRight : ArrowLeft}
                size={86}
                tint={t("on-media")}
                weight={1.5}
              />
            </View>
            <Text
              style={{
                color: t("on-media"),
                fontSize: 34,
                fontWeight: "800",
                letterSpacing: -0.8,
                textAlign: "center",
              }}
            >
              {actionIsNext() ? tr("focusNext") : tr("focusPrev")}
            </Text>
            <Text
              style={{
                color: t("on-media"),
                fontSize: 12,
                fontFamily: "monospace",
                opacity: 0.55,
                letterSpacing: 0.4,
              }}
            >
              {tr("focusUsage", { usage: usageLabel(snapshot().lastAction.usage, tr) })}
            </Text>
          </View>
        </If>

        <If when={!connected()}>
          <View
            style={{
              marginTop: 10,
              paddingHorizontal: 16,
              paddingVertical: 10,
              borderRadius: 14,
              backgroundColor: "rgba(255,255,255,0.08)",
            }}
          >
            <Text
              style={{
                color: t("on-media"),
                fontSize: 13,
                fontWeight: "600",
                opacity: connected() ? 0.75 : 0.88,
                textAlign: "center",
              }}
            >
              {reconnecting() ? tr("focusReconnecting") : tr("focusDisconnected")}
            </Text>
          </View>
        </If>
      </View>

      <View style={{ gap: 16, alignItems: "center" }}>
        <View
          style={{
            flexDirection: "row",
            alignItems: "center",
            justifyContent: "center",
            gap: 18,
            opacity: connected() ? 0.62 : 0.35,
          }}
        >
          <Text style={{ color: t("on-media"), fontSize: 12 }}>
            {`${tr("volumeUp")} · ${guide().upTitle}`}
          </Text>
          <View style={{ width: 1, height: 12, backgroundColor: "rgba(255,255,255,0.22)" }} />
          <Text style={{ color: t("on-media"), fontSize: 12 }}>
            {`${tr("volumeDown")} · ${guide().downTitle}`}
          </Text>
        </View>

        <View
          role="button"
          accessibilityLabel={tr("focusExit")}
          onPressDown={() => pressing.set(true)}
          onPressUp={() => pressing.set(false)}
          onLongPress={() => {
            pressing.set(false);
            exitFocus();
          }}
          delayLongPress={650}
          activeStyle={{ opacity: 0.72 }}
          style={{
            height: 50,
            paddingHorizontal: 30,
            borderRadius: 25,
            borderWidth: 1,
            borderColor: "rgba(255,255,255,0.24)",
            alignItems: "center",
            justifyContent: "center",
          }}
        >
          <Text
            style={{
              color: t("on-media"),
              fontSize: 14,
              fontWeight: "600",
              letterSpacing: 0.2,
            }}
          >
            {pressing() ? tr("focusExitPressing") : tr("focusExit")}
          </Text>
        </View>
      </View>
    </View>
  );
}
