import type { JSX } from "nsh";
import { Text, View } from "nsh";

import { translator } from "../i18n";
import { nav } from "../nav";
import { snapshot } from "../store";
import { ChevronLeft } from "./icons";
import { IconButton } from "./kit";
import { t } from "./theme";

export function PageHeader(props: { title: string; right?: JSX.Element }) {
  return (
    <View
      style={{
        height: 56,
        paddingHorizontal: 12,
        flexDirection: "row",
        alignItems: "center",
        gap: 4,
        borderBottomWidth: 1,
        borderColor: t("border"),
        backgroundColor: t("background"),
      }}
    >
      <If when={nav.routes().length > 1}>
        <IconButton
          icon={ChevronLeft}
          label={translator(snapshot().locale)("back")}
          onPress={() => nav.pop()}
        />
      </If>
      <Text
        style={{
          flex: 1,
          color: t("foreground"),
          fontSize: 18,
          fontWeight: "700",
          letterSpacing: -0.2,
          numberOfLines: 1,
        }}
      >
        {props.title}
      </Text>
      <If when={props.right}>
        <View style={{ paddingRight: 4 }}>{props.right}</View>
      </If>
    </View>
  );
}
