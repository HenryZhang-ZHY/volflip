import type { ViewStyle } from "nsh";
import { Scroll, Text, View } from "nsh";
import { NavPage } from "nsh/base";

import { translator, type Translator } from "../i18n";
import { nav } from "../nav";
import { act, setSetting, snapshot } from "../store";
import { PageHeader } from "../ui/header";
import { ChevronRight, Icon } from "../ui/icons";
import { Button, Card, Divider, Pill, SectionLabel, Toggle } from "../ui/kit";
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
            <View style={{ padding: 18 }}>
              <Text style={{ color: t("foreground"), fontSize: 15, fontWeight: "600" }}>
                {tr("keyModeLabel")}
              </Text>
              <Text
                style={{
                  color: t("muted-foreground"),
                  fontSize: 13,
                  lineHeight: 19,
                  marginTop: 4,
                }}
              >
                {tr("keyModeDesc")}
              </Text>
              <View
                style={{
                  flexDirection: "row",
                  backgroundColor: t("muted"),
                  borderRadius: 14,
                  padding: 3,
                  gap: 4,
                  marginTop: 12,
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
              desc={tr("reverseDesc")}
              checked={() => snapshot().settings.reverse}
              onChange={(value) => setSetting("reverse", value)}
            />
            <Divider />
            <SwitchRow
              title={tr("hapticsLabel")}
              desc={tr("hapticsDesc")}
              checked={() => snapshot().settings.haptics}
              onChange={(value) => setSetting("haptics", value)}
            />
          </Card>

          <SectionLabel>{tr("sectionConnection")}</SectionLabel>
          <Card padding={0}>
            <SwitchRow
              title={tr("autoConnectLabel")}
              desc={tr("autoConnectDesc")}
              checked={() => snapshot().settings.autoConnect}
              onChange={(value) => setSetting("autoConnect", value)}
            />
            <Divider />
            <View style={{ padding: 18 }}>
              <Text style={{ color: t("foreground"), fontSize: 15, fontWeight: "600" }}>
                {tr("rememberedLabel")}
              </Text>
              <If
                when={snapshot().settings.lastAddress.length > 0}
                else={
                  <Text
                    style={{
                      color: t("muted-foreground"),
                      fontSize: 13,
                      marginTop: 4,
                    }}
                  >
                    {tr("rememberedNone")}
                  </Text>
                }
              >
                <View
                  style={{
                    flexDirection: "row",
                    alignItems: "center",
                    gap: 10,
                    marginTop: 8,
                  }}
                >
                  <View style={{ flex: 1, gap: 2 }}>
                    <Text
                      style={{
                        color: t("foreground"),
                        fontSize: 14,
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
                  </View>
                  <Button
                    label={tr("forget")}
                    variant="danger"
                    size="sm"
                    onPress={() => setSetting("forgetHost", true)}
                  />
                </View>
              </If>
            </View>
          </Card>

          <SectionLabel>{tr("sectionAccessibility")}</SectionLabel>
          <Card padding={0}>
            <View style={{ padding: 18, gap: 10 }}>
              <View style={{ flexDirection: "row", alignItems: "flex-start", gap: 12 }}>
                <View style={{ flex: 1 }}>
                  <Text style={{ color: t("foreground"), fontSize: 15, fontWeight: "600" }}>
                    {tr("accessibilityLabel")}
                  </Text>
                  <Text
                    style={{
                      color: t("muted-foreground"),
                      fontSize: 13,
                      lineHeight: 19,
                      marginTop: 4,
                    }}
                  >
                    {tr("accessibilityDesc")}
                  </Text>
                </View>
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
              <If when={snapshot().service.accessibilityEnabled}>
                <Pill tone="success">{tr("accessibilityEnabled")}</Pill>
              </If>
            </View>
          </Card>

          <SectionLabel>{tr("sectionDeveloper")}</SectionLabel>
          <Card padding={0}>
            <SwitchRow
              title={tr("devModeLabel")}
              desc={tr("devModeDesc")}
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
                  paddingHorizontal: 18,
                  paddingVertical: 16,
                }}
              >
                <View style={{ flex: 1 }}>
                  <Text style={{ color: t("foreground"), fontSize: 15, fontWeight: "600" }}>
                    {tr("openDiagnostics")}
                  </Text>
                  <Text
                    style={{
                      color: t("muted-foreground"),
                      fontSize: 12,
                      lineHeight: 17,
                      marginTop: 3,
                    }}
                  >
                    {tr("diagnosticsHint")}
                  </Text>
                </View>
                <Icon icon={ChevronRight} size={18} tint={t("muted-foreground")} />
              </View>
            </If>
          </Card>

          <SectionLabel>{tr("sectionAbout")}</SectionLabel>
          <Card padding={18}>
            <Text style={{ color: t("foreground"), fontSize: 14, fontWeight: "600" }}>
              {tr("aboutLine", { version: snapshot().app.version })}
            </Text>
            <Text
              style={{
                color: t("muted-foreground"),
                fontSize: 12,
                lineHeight: 18,
                marginTop: 6,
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

function SwitchRow(props: {
  title: string;
  desc: string;
  checked: () => boolean;
  onChange: (checked: boolean) => void;
}) {
  return (
    <View
      style={{
        flexDirection: "row",
        alignItems: "center",
        gap: 14,
        paddingHorizontal: 18,
        paddingVertical: 15,
      }}
    >
      <View style={{ flex: 1 }}>
        <Text style={{ color: t("foreground"), fontSize: 15, fontWeight: "600" }}>
          {props.title}
        </Text>
        <Text
          style={{
            color: t("muted-foreground"),
            fontSize: 13,
            lineHeight: 19,
            marginTop: 3,
          }}
        >
          {props.desc}
        </Text>
      </View>
      <Toggle checked={props.checked()} onChange={props.onChange} label={props.title} />
    </View>
  );
}
