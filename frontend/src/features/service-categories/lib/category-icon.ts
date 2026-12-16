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

const categoryIcons: [RegExp, LucideIcon][] = [
  [/gia dụng|tủ lạnh|máy giặt/u, Refrigerator],
  [/máy lạnh|điều hòa/u, Snowflake],
  [/điện/u, Zap],
  [/nước|thông tắc/u, Droplets],
  [/khóa/u, KeyRound],
  [/sơn|chống thấm/u, PaintRoller],
  [/mộc|nội thất/u, Armchair],
  [/khoan|lắp đặt/u, Drill],
];

export function categoryIcon(name: string): LucideIcon {
  return (
    categoryIcons.find(([pattern]) => pattern.test(name.toLocaleLowerCase('vi')))?.[1] ?? LayoutGrid
  );
}
