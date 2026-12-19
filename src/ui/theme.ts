import { token } from "nsh";

/** Semantic theme token accessor (colors come from theme.json). */
export function t(name: string): string {
  return token(name as any) as string;
}
