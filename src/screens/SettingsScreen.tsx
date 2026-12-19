import type { ViewStyle } from "nsh";
import { Scroll, Text, View } from "nsh";
import { NavPage } from "nsh/base";

import { translator, type Translator } from "../i18n";
import { nav } from "../nav";
import { act, setSetting, snapshot } from "../store";
import { PageHeader } from "../ui/header";
import { Bug, ChevronRight, Icon } from "../ui/icons";
import { Button, Card, Divider, Dot, SectionLabel, Toggle } from "../ui/kit";
import { t } from "../ui/theme";

export function SettingsScreen() {
  const tr: Translator = (key, vars) => translator(snapshot().locale)(key, vars);

  function segmentStyle(selected: boolean): ViewStyle {
    return {
      flex: 1,
      height: 38,
      borderRadius: 11,
      alignItems: "center",
      justifyContent: "center",
      backgroundColor: selected ? t("card") : "transparent",
      borderWidth: selected ? 1 : 0,
      borderColor: t("border"),
    };
  }

  return (
    <NavPage
      title={tr("settingsTitle")}
      header={<PageHeader title={tr("settingsTitle")} />}
      headerClass="bg-background text-foreground"
      class="bg-background"
      style={{ flex: 1 }}
    >
      <Scroll style={{ flex: 1 }} class="bg-background">
        <View style={{ padding: 20, paddingBottom: 44, gap: 8 }}>
          <SectionLabel>{tr("sectionKeys")}</SectionLabel>
          <Card padding={0}>
            <View style={{ padding: 16 }}>
              <Text style={rowTitle()}>{tr("keyModeLabel")}</Text>
              <View
                style={{
                  flexDirection: "row",
                  backgroundColor: t("muted"),
                  borderRadius: 14,
                  padding: 3,
                  gap: 4,
                  marginTop: 10,
                }}
              >
                <View
                  role="button"
                  accessibilityLabel={tr("keyModePage")}
                  onPress={() => setSetting("keyMode", "page")}
                  activeStyle={{ opacity: 0.65 }}
                  style={segmentStyle(snapshot().settings.keyMode === "page")}
                >
                  <Text
                    style={{
                      color:
                        snapshot().settings.keyMode === "page"
                          ? t("foreground")
                          : t("muted-foreground"),
                      fontSize: 13,
                      fontWeight: "600",
                    }}
                  >
                    {tr("keyModePage")}
                  </Text>
                </View>
                <View
                  role="button"
                  accessibilityLabel={tr("keyModeArrows")}
                  onPress={() => setSetting("keyMode", "arrows")}
                  activeStyle={{ opacity: 0.65 }}
                  style={segmentStyle(snapshot().settings.keyMode === "arrows")}
                >
                  <Text
                    style={{
                      color:
                        snapshot().settings.keyMode === "arrows"
                          ? t("foreground")
                          : t("muted-foreground"),
                      fontSize: 13,
                      fontWeight: "600",
                    }}
                  >
                    {tr("keyModeArrows")}
                  </Text>
                </View>
              </View>
            </View>
            <Divider />
            <SwitchRow
              title={tr("reverseLabel")}
              checked={() => snapshot().settings.reverse}
              onChange={(value) => setSetting("reverse", value)}
            />
            <Divider />
            <SwitchRow
              title={tr("hapticsLabel")}
              checked={() => snapshot().settings.haptics}
              onChange={(value) => setSetting("haptics", value)}
            />
          </Card>

          <SectionLabel>{tr("sectionConnection")}</SectionLabel>
          <Card padding={0}>
            <SwitchRow
              title={tr("autoConnectLabel")}
              checked={() => snapshot().settings.autoConnect}
              onChange={(value) => setSetting("autoConnect", value)}
            />
            <Divider />
            <View
              style={{
                padding: 16,
                flexDirection: "row",
                alignItems: "center",
                gap: 12,
              }}
            >
              <View style={{ flex: 1, gap: 3 }}>
                <Text style={{ color: t("muted-foreground"), fontSize: 12 }}>
                  {tr("rememberedLabel")}
                </Text>
                <If
                  when={snapshot().settings.lastAddress.length > 0}
                  else={
                    <Text style={{ color: t("foreground"), fontSize: 15, fontWeight: "600" }}>
                      {tr("rememberedNone")}
                    </Text>
                  }
                >
                  <Text
                    style={{
                      color: t("foreground"),
                      fontSize: 15,
                      fontWeight: "600",
                      numberOfLines: 1,
                    }}
                  >
                    {snapshot().settings.lastName || tr("hostUnknown")}
                  </Text>
                  <Text
                    style={{
                      color: t("muted-foreground"),
                      fontSize: 11,
                      fontFamily: "monospace",
                    }}
                  >
                    {snapshot().settings.lastAddress}
                  </Text>
                </If>
              </View>
              <If when={snapshot().settings.lastAddress.length > 0}>
                <Button
                  label={tr("forget")}
                  variant="danger"
                  size="sm"
                  onPress={() => setSetting("forgetHost", true)}
                />
              </If>
            </View>
          </Card>

          <SectionLabel>{tr("sectionAccessibility")}</SectionLabel>
          <Card padding={16}>
            <View style={{ flexDirection: "row", alignItems: "center", gap: 10 }}>
              <Text style={{ flex: 1, ...rowTitle() }}>{tr("accessibilityLabel")}</Text>
              <If when={snapshot().service.accessibilityEnabled}>
                <Dot size={7} color={t("success")} />
              </If>
              <Button
                label={
                  snapshot().service.accessibilityEnabled
                    ? tr("accessibilityManage")
                    : tr("accessibilityGo")
                }
                variant="secondary"
                size="sm"
                onPress={() => act("openAccessibilitySettings")}
              />
            </View>
          </Card>

          <SectionLabel>{tr("sectionDeveloper")}</SectionLabel>
          <Card padding={0}>
            <SwitchRow
              title={tr("devModeLabel")}
              checked={() => snapshot().settings.developerMode}
              onChange={(value) => setSetting("developerMode", value)}
            />
            <If when={snapshot().settings.developerMode}>
              <Divider />
              <View
                role="button"
                onPress={() => nav.push({ name: "diagnostics" })}
                activeStyle={{ opacity: 0.7 }}
                style={{
                  flexDirection: "row",
                  alignItems: "center",
                  gap: 12,
                  paddingHorizontal: 16,
                  paddingVertical: 14,
                }}
              >
                <View
                  style={{
                    width: 34,
                    height: 34,
                    borderRadius: 17,
                    backgroundColor: t("muted"),
                    alignItems: "center",
                    justifyContent: "center",
                  }}
                >
                  <Icon icon={Bug} size={17} tint={t("foreground")} />
                </View>
                <Text style={{ flex: 1, color: t("foreground"), fontSize: 15, fontWeight: "600" }}>
                  {tr("openDiagnostics")}
                </Text>
                <Icon icon={ChevronRight} size={18} tint={t("muted-foreground")} />
              </View>
            </If>
          </Card>

          <SectionLabel>{tr("sectionAbout")}</SectionLabel>
          <Card padding={16}>
            <Text style={{ color: t("foreground"), fontSize: 14, fontWeight: "600" }}>
              {tr("aboutLine", { version: snapshot().app.version })}
            </Text>
            <Text
              style={{
                color: t("muted-foreground"),
                fontSize: 12,
                marginTop: 4,
              }}
            >
              {tr("privacyLine")}
            </Text>
          </Card>
        </View>
      </Scroll>
    </NavPage>
  );
}

function rowTitle() {
  return {
    color: t("foreground"),
    fontSize: 15,
    fontWeight: "600" as const,
  };
}

function SwitchRow(props: {
  title: string;
  checked: () => boolean;
  onChange: (checked: boolean) => void;
}) {
  return (
    <View
      style={{
        flexDirection: "row",
        alignItems: "center",
        gap: 14,
        paddingHorizontal: 16,
        paddingVertical: 13,
      }}
    >
      <Text style={{ flex: 1, ...rowTitle() }}>{props.title}</Text>
      <Toggle checked={props.checked()} onChange={props.onChange} label={props.title} />
    </View>
  );
}
