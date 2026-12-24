import {
  Armchair,
  Drill,
  Droplets,
  KeyRound,
  LayoutGrid,
  PaintRoller,
  Refrigerator,
  Snowflake,
  Zap,
  type LucideIcon,
} from 'lucide-react';

const categories: [RegExp, LucideIcon, number][] = [
  [/gia dụng|tủ lạnh|máy giặt/u, Refrigerator, 3],
  [/máy lạnh|điều hòa/u, Snowflake, 2],
  [/điện/u, Zap, 0],
  [/nước|thông tắc/u, Droplets, 1],
  [/khóa/u, KeyRound, 4],
  [/sơn|chống thấm/u, PaintRoller, 5],
  [/mộc|nội thất/u, Armchair, 6],
  [/khoan|lắp đặt/u, Drill, 7],
];

function matchCategory(name: string) {
  return categories.find(([pattern]) => pattern.test(name.toLocaleLowerCase('vi')));
}

export function categoryIcon(name: string): LucideIcon {
  return matchCategory(name)?.[1] ?? LayoutGrid;
}

/** Cell in the 4 × 2 photo sheet, numbered left to right. */
export function categoryPhoto(name: string) {
  return matchCategory(name)?.[2];
}
