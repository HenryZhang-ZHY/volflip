// A small set of Lucide-style icons (ISC) drawn on an NSH canvas.
import { Canvas, Path2D } from "nsh";

export type IconNode = readonly (readonly [string, Record<string, string | number | undefined>])[];

export const ArrowLeft: IconNode = [
  ["path", { d: "m12 19-7-7 7-7" }],
  ["path", { d: "M19 12H5" }],
];
export const ArrowRight: IconNode = [
  ["path", { d: "M5 12h14" }],
  ["path", { d: "m12 5 7 7-7 7" }],
];
export const ArrowUp: IconNode = [
  ["path", { d: "m5 12 7-7 7 7" }],
  ["path", { d: "M12 19V5" }],
];
export const ArrowDown: IconNode = [
  ["path", { d: "M12 5v14" }],
  ["path", { d: "m19 12-7 7-7-7" }],
];
export const Check: IconNode = [["path", { d: "M20 6 9 17l-5-5" }]];
export const ChevronLeft: IconNode = [["path", { d: "m15 18-6-6 6-6" }]];
export const ChevronRight: IconNode = [["path", { d: "m9 18 6-6-6-6" }]];
export const Bluetooth: IconNode = [
  ["path", { d: "m7 7 10 10-5 5V2l5 5L7 17" }],
];
export const Settings: IconNode = [
  [
    "path",
    {
      d: "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z",
    },
  ],
  ["circle", { cx: "12", cy: "12", r: "3" }],
];
export const Smartphone: IconNode = [
  ["rect", { width: "14", height: "20", x: "5", y: "2", rx: "2", ry: "2" }],
  ["path", { d: "M12 18h.01" }],
];
export const Tablet: IconNode = [
  ["rect", { width: "16", height: "20", x: "4", y: "2", rx: "2", ry: "2" }],
  ["line", { x1: "12", x2: "12.01", y1: "18", y2: "18" }],
];
export const Search: IconNode = [
  ["circle", { cx: "11", cy: "11", r: "8" }],
  ["path", { d: "m21 21-4.3-4.3" }],
];
export const SquareStop: IconNode = [
  ["rect", { width: "18", height: "18", x: "3", y: "3", rx: "2", ry: "2" }],
  ["rect", { width: "6", height: "6", x: "9", y: "9", rx: "1", ry: "1" }],
];
export const Radio: IconNode = [
  ["path", { d: "M4.9 19.1C1 15.2 1 8.8 4.9 4.9" }],
  ["path", { d: "M7.8 16.2c-2.3-2.3-2.3-6.1 0-8.5" }],
  ["circle", { cx: "12", cy: "12", r: "2" }],
  ["path", { d: "M16.2 7.8c2.3 2.3 2.3 6.1 0 8.5" }],
  ["path", { d: "M19.1 4.9C23 8.8 23 15.1 19.1 19" }],
];
export const Plus: IconNode = [
  ["path", { d: "M5 12h14" }],
  ["path", { d: "M12 5v14" }],
];
export const Accessibility: IconNode = [
  ["circle", { cx: "16", cy: "4", r: "1" }],
  ["path", { d: "m18 19 1-7-6 1" }],
  ["path", { d: "m5 8 3-3 5.5 3-2.36 3.5" }],
  ["path", { d: "M4.24 14.5a5 5 0 0 0 6.88 6" }],
  ["path", { d: "M13.76 17.5a5 5 0 0 0-6.88-6" }],
];
export const RefreshCw: IconNode = [
  ["path", { d: "M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8" }],
  ["path", { d: "M21 3v5h-5" }],
  ["path", { d: "M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16" }],
  ["path", { d: "M8 16H3v5" }],
];
export const Copy: IconNode = [
  ["rect", { width: "14", height: "14", x: "8", y: "8", rx: "2", ry: "2" }],
  ["path", { d: "M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2" }],
];
export const Share2: IconNode = [
  ["circle", { cx: "18", cy: "5", r: "3" }],
  ["circle", { cx: "6", cy: "12", r: "3" }],
  ["circle", { cx: "18", cy: "19", r: "3" }],
  ["path", { d: "m8.59 13.51 6.83 3.98" }],
  ["path", { d: "m15.41 6.51-6.82 3.98" }],
];
export const Trash2: IconNode = [
  ["path", { d: "M3 6h18" }],
  ["path", { d: "M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6" }],
  ["path", { d: "M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2" }],
  ["line", { x1: "10", x2: "10", y1: "11", y2: "17" }],
  ["line", { x1: "14", x2: "14", y1: "11", y2: "17" }],
];
export const Bug: IconNode = [
  ["path", { d: "m8 2 1.88 1.88" }],
  ["path", { d: "M14.12 3.88 16 2" }],
  ["path", { d: "M9 7.13v-1a3.003 3.003 0 1 1 6 0v1" }],
  ["path", { d: "M12 20c-3.3 0-6-2.7-6-6v-3a4 4 0 0 1 4-4h4a4 4 0 0 1 4 4v3c0 3.3-2.7 6-6 6" }],
  ["path", { d: "M12 20v-9" }],
  ["path", { d: "M6.53 9C4.6 8.8 3 7.1 3 5" }],
  ["path", { d: "M6 13H2" }],
  ["path", { d: "M3 21c0-2.1 1.7-3.9 3.8-4" }],
  ["path", { d: "M20.97 5c0 2.1-1.6 3.8-3.5 4" }],
  ["path", { d: "M22 13h-4" }],
  ["path", { d: "M17.2 17c2.1.1 3.8 1.9 3.8 4" }],
];
export const Info: IconNode = [
  ["circle", { cx: "12", cy: "12", r: "10" }],
  ["path", { d: "M12 16v-4" }],
  ["path", { d: "M12 8h.01" }],
];
export const Volume2: IconNode = [
  ["path", { d: "M11 4.702a.705.705 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.705.705 0 0 0 11 19.298z" }],
  ["path", { d: "M16 9a5 5 0 0 1 0 6" }],
  ["path", { d: "M19.364 18.364a9 9 0 0 0 0-12.728" }],
];
export const X: IconNode = [
  ["path", { d: "M18 6 6 18" }],
  ["path", { d: "m6 6 12 12" }],
];

const ICON_BOX = 24;
const parsed = new Map<string, Path2D>();

function pathOf(d: string) {
  let path = parsed.get(d);
  if (!path) {
    path = new Path2D(d);
    parsed.set(d, path);
  }
  return path;
}

const attrNumber = (attrs: Record<string, string | number | undefined>, name: string, fallback = 0) => {
  const value = attrs[name];
  return value == null ? fallback : Number(value);
};

const TURN = Math.PI * 2;

function drawElement(tag: string, attrs: Record<string, string | number | undefined>, cx: any, fill: boolean) {
  const paint = () => (fill ? cx.fill() : cx.stroke());
  if (tag === "path") {
    const d = String(attrs.d ?? "");
    if (!d) return;
    const drawn = pathOf(d);
    if (fill) cx.fill(drawn);
    else cx.stroke(drawn);
    return;
  }
  cx.beginPath();
  if (tag === "circle") {
    cx.arc(attrNumber(attrs, "cx"), attrNumber(attrs, "cy"), attrNumber(attrs, "r"), 0, TURN);
  } else if (tag === "rect") {
    cx.roundRect(
      attrNumber(attrs, "x"),
      attrNumber(attrs, "y"),
      attrNumber(attrs, "width"),
      attrNumber(attrs, "height"),
      attrNumber(attrs, "rx", attrNumber(attrs, "ry")),
    );
  } else if (tag === "line") {
    cx.moveTo(attrNumber(attrs, "x1"), attrNumber(attrs, "y1"));
    cx.lineTo(attrNumber(attrs, "x2"), attrNumber(attrs, "y2"));
  } else {
    return;
  }
  paint();
}

export function Icon(props: {
  icon: IconNode;
  size?: number;
  tint: string;
  weight?: number;
  fill?: boolean;
}) {
  const size = props.size ?? 20;
  return (
    <Canvas
      style={{ pointerEvents: "none", width: size, height: size }}
      draw={(cx: any, { width }: { width: number }) => {
        cx.scale(width / ICON_BOX, width / ICON_BOX);
        cx.strokeStyle = props.tint;
        cx.fillStyle = props.tint;
        cx.lineWidth = props.weight ?? 2;
        cx.lineCap = "round";
        cx.lineJoin = "round";
        for (const [tag, attrs] of props.icon) {
          drawElement(tag, attrs, cx, props.fill === true);
        }
      }}
    />
  );
}
