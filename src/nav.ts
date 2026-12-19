import { createNavStack } from "nsh/base";

export type Route =
  | { name: "home" }
  | { name: "devices" }
  | { name: "settings" }
  | { name: "diagnostics" };

export const nav = createNavStack<Route>([{ name: "home" }]);
