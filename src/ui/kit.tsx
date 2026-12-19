import type { JSX } from "nsh";
import { Text, View } from "nsh";
import { Switch } from "nsh/base";

import { Icon, type IconNode } from "./icons";
import { t } from "./theme";

export type ButtonVariant = "primary" | "brand" | "secondary" | "ghost" | "danger";

const buttonSizes = {
  lg: { height: 54, paddingHorizontal: 20, borderRadius: 17, fontSize: 16 },
  md: { height: 46, paddingHorizontal: 16, borderRadius: 14, fontSize: 15 },
  sm: { height: 36, paddingHorizontal: 12, borderRadius: 11, fontSize: 13 },
} as const;

function variantColors(variant: ButtonVariant) {
  switch (variant) {
    case "brand":
      return { background: t("brand"), foreground: t("primary-foreground"), border: "transparent" };
    case "secondary":
      return { background: t("card"), foreground: t("foreground"), border: t("border") };
    case "ghost":
      return { background: "transparent", foreground: t("muted-foreground"), border: "transparent" };
    case "danger":
      return { background: "transparent", foreground: t("destructive"), border: t("border") };
    case "primary":
    default:
      return { background: t("primary"), foreground: t("primary-foreground"), border: "transparent" };
  }
}

export function Button(props: {
  label: string;
  onPress: () => void;
  variant?: ButtonVariant;
  size?: "lg" | "md" | "sm";
  icon?: IconNode;
  disabled?: boolean;
  grow?: boolean;
  style?: any;
}) {
  const size = buttonSizes[props.size ?? "md"];
  const colors = variantColors(props.variant ?? "primary");
  const height = size.height;
  const paddingHorizontal = size.paddingHorizontal;
  const borderRadius = size.borderRadius;
  const fontSize = size.fontSize;
  return (
    <View
      role="button"
      accessibilityLabel={props.label}
      disabled={props.disabled}
      onPress={props.disabled ? undefined : props.onPress}
      activeStyle={{ opacity: 0.72 }}
      style={[
        {
          height,
          paddingHorizontal,
          borderRadius,
          backgroundColor: colors.background,
          borderWidth: 1,
          borderColor: colors.border,
          flexDirection: "row",
          alignItems: "center",
          justifyContent: "center",
          gap: 8,
        },
        props.disabled ? { opacity: 0.42 } : null,
        props.grow ? { flex: 1 } : null,
        props.style ?? null,
      ]}
    >
      <If when={props.icon}>
        <Icon icon={props.icon!} size={size.fontSize + 3} tint={colors.foreground} />
      </If>
      <Text
        style={{
          color: colors.foreground,
          fontSize,
          fontWeight: "600",
          letterSpacing: 0.1,
          numberOfLines: 1,
        }}
      >
        {props.label}
      </Text>
    </View>
  );
}

export function IconButton(props: {
  icon: IconNode;
  label: string;
  onPress: () => void;
  tint?: string;
  size?: number;
}) {
  const size = props.size ?? 20;
  return (
    <View
      role="button"
      accessibilityLabel={props.label}
      onPress={props.onPress}
      activeStyle={{ opacity: 0.55 }}
      hitSlop={8}
      style={{
        width: 44,
        height: 44,
        borderRadius: 22,
        alignItems: "center",
        justifyContent: "center",
      }}
    >
      <Icon icon={props.icon} size={size} tint={props.tint ?? t("foreground")} />
    </View>
  );
}

export function HeaderTextButton(props: { label: string; onPress: () => void }) {
  return (
    <Text
      role="button"
      onPress={props.onPress}
      style={{
        color: t("brand"),
        fontSize: 15,
        fontWeight: "600",
        paddingHorizontal: 8,
        paddingVertical: 8,
      }}
    >
      {props.label}
    </Text>
  );
}

export function Card(props: { children?: JSX.Element | JSX.Element[]; style?: any; padding?: number }) {
  return (
    <View
      style={[
        {
          backgroundColor: t("card"),
          borderWidth: 1,
          borderColor: t("border"),
          borderRadius: 22,
          padding: props.padding ?? 20,
        },
        props.style ?? null,
      ]}
    >
      {props.children}
    </View>
  );
}

export function SectionLabel(props: { children: string }) {
  return (
    <Text
      style={{
        color: t("muted-foreground"),
        fontSize: 12,
        fontWeight: "600",
        letterSpacing: 0.8,
        marginLeft: 4,
        marginTop: 6,
      }}
    >
      {props.children}
    </Text>
  );
}

export function Divider() {
  return <View style={{ height: 1, backgroundColor: t("border") }} />;
}

export function Toggle(props: { checked: boolean; onChange: (checked: boolean) => void; label: string }) {
  return (
    <Switch
      checked={props.checked}
      accessibilityLabel={props.label}
      onChange={(event: { checked: boolean }) => props.onChange(event.checked)}
      trackClass="w-12 h-7 rounded-full bg-border checked:bg-brand p-0.5"
      thumbClass="w-6 h-6 rounded-full bg-card checked:translate-x-5"
    />
  );
}

export function Pill(props: {
  children: string;
  tone?: "neutral" | "brand" | "success" | "warning" | "danger";
}) {
  const tone = props.tone ?? "neutral";
  const color =
    tone === "brand"
      ? t("brand")
      : tone === "success"
        ? t("success")
        : tone === "warning"
          ? t("warning")
          : tone === "danger"
            ? t("destructive")
            : t("muted-foreground");
  const background =
    tone === "neutral" ? t("muted") : tone === "brand" ? t("accent") : t("muted");
  return (
    <View
      style={{
        paddingHorizontal: 10,
        paddingVertical: 4,
        borderRadius: 999,
        backgroundColor: background,
        alignSelf: "flex-start",
      }}
    >
      <Text style={{ color, fontSize: 12, fontWeight: "600", letterSpacing: 0.2 }}>
        {props.children}
      </Text>
    </View>
  );
}

export function Dot(props: { color?: string; size?: number }) {
  const size = props.size ?? 9;
  return (
    <View
      style={{
        width: size,
        height: size,
        borderRadius: size / 2,
        backgroundColor: props.color ?? t("brand"),
      }}
    />
  );
}

export function KeyCap(props: { label: string }) {
  return (
    <View
      style={{
        paddingHorizontal: 10,
        paddingVertical: 5,
        borderRadius: 9,
        backgroundColor: t("card"),
        borderWidth: 1,
        borderColor: t("border"),
      }}
    >
      <Text style={{ color: t("foreground"), fontSize: 12, fontWeight: "700", letterSpacing: 0.2 }}>
        {props.label}
      </Text>
    </View>
  );
}

export function EmptyCard(props: {
  icon: IconNode;
  title: string;
  children?: JSX.Element;
}) {
  return (
    <Card style={{ alignItems: "center", paddingVertical: 26, paddingHorizontal: 22 }}>
      <View
        style={{
          width: 56,
          height: 56,
          borderRadius: 28,
          backgroundColor: t("accent"),
          alignItems: "center",
          justifyContent: "center",
          marginBottom: 14,
        }}
      >
        <Icon icon={props.icon} size={24} tint={t("brand")} />
      </View>
      <Text
        style={{
          color: t("foreground"),
          fontSize: 19,
          fontWeight: "700",
          textAlign: "center",
          letterSpacing: -0.2,
        }}
      >
        {props.title}
      </Text>
      <If when={props.children}>
        <View style={{ marginTop: 20, alignSelf: "stretch", gap: 10 }}>{props.children}</View>
      </If>
    </Card>
  );
}

export function ActionTile(props: {
  icon: IconNode;
  label: string;
  onPress: () => void;
  variant?: "brand" | "secondary";
  disabled?: boolean;
}) {
  const brand = props.variant === "brand";
  return (
    <View
      role="button"
      accessibilityLabel={props.label}
      disabled={props.disabled}
      onPress={props.disabled ? undefined : props.onPress}
      activeStyle={{ opacity: 0.72 }}
      style={[
        {
          flex: 1,
          height: 112,
          borderRadius: 20,
          padding: 14,
          justifyContent: "space-between",
          backgroundColor: brand ? t("brand") : t("card"),
          borderWidth: 1,
          borderColor: brand ? t("brand") : t("border"),
        },
        props.disabled ? { opacity: 0.42 } : null,
      ]}
    >
      <View
        style={{
          width: 38,
          height: 38,
          borderRadius: 19,
          alignItems: "center",
          justifyContent: "center",
          backgroundColor: brand ? "rgba(255,255,255,0.18)" : t("muted"),
        }}
      >
        <Icon
          icon={props.icon}
          size={20}
          tint={brand ? t("primary-foreground") : t("foreground")}
        />
      </View>
      <Text
        style={{
          color: brand ? t("primary-foreground") : t("foreground"),
          fontSize: 15,
          fontWeight: "700",
          letterSpacing: -0.1,
          numberOfLines: 2,
        }}
      >
        {props.label}
      </Text>
    </View>
  );
}
